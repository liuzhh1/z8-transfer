#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to r27c or newer on Linux x86_64}"
bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
work="$(mktemp -d)"; trap 'rm -rf "$work"' EXIT
cd "$work"
tar -xzf "$root/third_party/libraw/LibRaw-0.22.3.tar.gz"
cd LibRaw-0.22.3
make -f Makefile.dist -j"${JOBS:-3}" lib/libraw.a CXX="$bin/aarch64-linux-android29-clang++" CC="$bin/aarch64-linux-android29-clang" AR="$bin/llvm-ar" RANLIB="$bin/llvm-ranlib" CFLAGS="-O2 -fPIC -I. -w -ffunction-sections -fdata-sections" LDADD="" > "$work/compile.log" || { tail -40 "$work/compile.log"; exit 1; }
out="$root/app/src/main/jniLibs/arm64-v8a/libz8pixel.so"
mkdir -p "$(dirname "$out")"
"$bin/aarch64-linux-android29-clang++" -std=c++17 -O2 -fPIC -shared -fvisibility=hidden -static-libstdc++ -I. "$root/app/src/main/cpp/pixelshift.cpp" lib/libraw.a -lm -lz -llog -Wl,-z,max-page-size=16384,--gc-sections,--exclude-libs,ALL -o "$out"
"$bin/llvm-strip" --strip-unneeded "$out"
