#!/usr/bin/env python3
"""Check the release catalog locally or compare it with GitHub using gh (read only)."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[1]
CATALOG = ROOT / "docs/releases"


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def check_catalog():
    data = json.loads((CATALOG / "manifest.json").read_text(encoding="utf-8"))
    latest = data["latest_github_release"]
    packages = data["packages"]
    expected = {}
    for item in packages:
        name = item["apk_name"]
        require(name not in expected, f"Duplicate APK: {name}")
        require(name.startswith(f"Z8Transfer-{item['version']}") and name.endswith(".apk"), name)
        require(re.fullmatch("[0-9a-f]{64}", item["sha256"]), name)
        require(item["size_bytes"] > 0, name)
        if item.get("notes"):
            require((CATALOG / item["notes"]).is_file(), f"Missing notes for {name}")
        expected[name] = item["sha256"]
    lines = (CATALOG / "apk-checksums.sha256").read_text(encoding="utf-8").splitlines()
    require(sorted(lines) == sorted(f"{sha}  {n}" for n, sha in expected.items()), "Checksum catalog drift")
    public = [p for p in packages if p["github_release_status"] == "published"]
    current = [p for p in public if p["version"] == latest]
    require(current and all(not p["github_prerelease"] for p in current), "Latest must be a published GitHub release")
    gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    require(re.search(r'(?m)^\s*versionName\s*=\s*"' + re.escape(latest[1:]) + '"', gradle), "Wrong versionName")
    for item in current:
        require(re.search(r'(?m)^\s*versionCode\s*=\s*' + str(item["version_code"]) + r'\s*$', gradle), "Wrong versionCode")
        require(item["github_download_url"] in readme.split("\n## ", 1)[0], "README download mismatch")
        require(item["sha256"] in (CATALOG / item["notes"]).read_text(encoding="utf-8"), "Release notes mismatch")
    return latest, public


def check_remote(latest, public, releases, latest_tag, tags):
    require(latest == latest_tag, f"GitHub Latest is {latest_tag}, expected {latest}")
    published = {r["tag_name"]: r for r in releases if not r["draft"]}
    require(set(published) == {p["version"] for p in public}, "Published tags differ from catalog")
    for tag, release in published.items():
        rows = [p for p in public if p["version"] == tag]
        assets = {a["name"]: a for a in release["assets"] if a["name"].endswith(".apk")}
        require(set(assets) == {p["apk_name"] for p in rows}, f"Missing or unexpected APK on {tag}")
        for row in rows:
            name = row["apk_name"]
            asset = assets[name]
            require(asset["state"] == "uploaded" and asset["size"] == row["size_bytes"], f"Wrong size or state: {name}")
            require(asset["digest"] == "sha256:" + row["sha256"], f"Wrong digest: {name}")
            require(asset["browser_download_url"] == row["github_download_url"], f"Wrong URL: {name}")
            require(release["prerelease"] == row["github_prerelease"], f"Wrong channel: {tag}")
            if row.get("release_commit"):
                require(tags.get(tag) == row["release_commit"], f"Moved tag: {tag}")


def api(path):
    result = subprocess.check_output(["gh", "api", "repos/liuzhh1/z8-transfer/" + path], cwd=ROOT)
    return json.loads(result)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--github", action="store_true", help="require gh authentication")
    parser.add_argument("--apk", type=Path, help="check the original APK file against its catalog entry")
    args = parser.parse_args()
    latest, public = check_catalog()
    if args.apk:
        match = next((p for p in public if p["apk_name"] == args.apk.name), None)
        require(match and match["version"] == latest, "Unexpected latest APK name")
        require(args.apk.stat().st_size == match["size_bytes"], "APK size mismatch")
        require(hashlib.sha256(args.apk.read_bytes()).hexdigest() == match["sha256"], "APK digest mismatch")
    if args.github:
        tags = {s["ref"].removeprefix("refs/tags/"): s["object"]["sha"] for s in api("git/matching-refs/tags/")}
        releases = []
        page = 1
        while True:
            batch = api(f"releases?per_page=100&page={page}")
            releases.extend(batch)
            if len(batch) < 100:
                break
            page += 1
        check_remote(latest, public, releases, api("releases/latest")["tag_name"], tags)
        # Compare the tagged source against the archived app tree, even when main moves.
        def app_tree(ref):
            tree = api(f"git/trees/{ref}")["tree"]
            return next(x["sha"] for x in tree if x["path"] == "app")

        source = next(p for p in public if p["version"] == latest)["source_commit"]
        require(latest in tags and app_tree(tags[latest]) == app_tree(source),
                "Tagged app differs from source snapshot")
    print(f"{latest}: {len(public)} published APKs in catalog. Checks passed.")


if __name__ == "__main__":
    main()
