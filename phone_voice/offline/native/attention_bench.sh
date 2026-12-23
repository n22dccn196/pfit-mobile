#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${ANDROID_SERIAL:?Select Android ARM64 device}"
ndk=${ANDROID_NDK_HOME:-$PWD/out/android-ndk-r27c}
"$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android34-clang++" -O3 -std=c++17 -static-libstdc++ offline/native/attention_bench.cpp -o out/native/attention_bench
head -c 21528 out/native/compact-guided.input >out/native/mask.input
dir=$(adb shell mktemp -d /data/local/tmp/dmarows.XXXXXXXX | tr -d '\r')
[[ "$dir" =~ ^/data/local/tmp/dmarows\.[a-zA-Z0-9]+$ ]]
trap 'adb shell "rm -rf $dir"' EXIT
adb push out/native/{attention_bench,mask.input} "$dir/"
adb shell "cd $dir && chmod 700 attention_bench && ./attention_bench mask.input"
