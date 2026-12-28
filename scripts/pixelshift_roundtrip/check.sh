#!/usr/bin/env bash
# Usage: after :app:compileBetaKotlin, set JAVA_HOME, KOTLIN_STDLIB (/.../kotlin-stdlib-x.y.z.jar),
# then bash scripts/pixelshift_roundtrip/check.sh /path/to/raw.pixls.us-6617-Z8-lossless.NEF
# Simulated phases for the full-size plumbing test; a camera pixel-shift sequence is NOT fabricated or claimed.
set -euo pipefail
: "${JAVA_HOME:?JDK 17+ required}" "${KOTLIN_STDLIB:?Path to kotlin-stdlib JAR required}"
root="$(cd "$(dirname "$0")/../.." && pwd)"; raw="$(realpath "${1:?Need the reference NEF file}")"
sum="$(sha256sum "$raw" | cut -d' ' -f1)"
[[ "$sum" = c13a8675294456b9c979e6c1e556951654f35377b2870af2874bfb556f21ce40 ]] || { echo "Not raw.pixls.us fixture 6617" >&2; exit 2; }
work="$(mktemp -d)"; trap 'rm -rf "$work"' EXIT;cd "$work";mkdir -p tests-out downloads
ln -s "$raw" downloads/Z8-ordinary-lossless.NEF
tar -xzf "$root/third_party/libraw/LibRaw-0.22.3.tar.gz"
lib="$PWD/LibRaw-0.22.3"
make -s -C "$lib" -j"${JOBS:-2}" -f Makefile.dist lib/libraw.a CFLAGS='-O2 -fPIC -I. -w' LDADD=''
opts=(-std=c++17 -O2 -I"$lib" -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux")
g++ "${opts[@]}" "$root/scripts/pixelshift_raster_test.cpp" "$lib/lib/libraw.a" -lm -lpthread -o tests-out/pstest
tests-out/pstest "$PWD/tests-out"
g++ "${opts[@]}" -fPIC -shared "$root/app/src/main/cpp/pixelshift.cpp" "$lib/lib/libraw.a" -lm -lpthread -o tests-out/libz8pixel.so
python3 "$root/scripts/pixelshift_roundtrip/meta-fixture.py"
cls="$root/app/build/tmp/kotlin-classes/beta:$KOTLIN_STDLIB"
"$JAVA_HOME/bin/javac" -encoding UTF-8 -cp "$cls" -d tests-out "$root/scripts/pixelshift_roundtrip/Round.java"
"$JAVA_HOME/bin/java" --add-opens java.base/java.io=ALL-UNNAMED -Djava.library.path="$PWD/tests-out" -cp "$cls:tests-out" Round
g++ "${opts[@]}" "$root/scripts/pixelshift_roundtrip/read_dng.cpp" "$lib/lib/libraw.a" -lm -lpthread -o tests-out/inspect
tests-out/inspect tests-out/fixture-linear.dng
