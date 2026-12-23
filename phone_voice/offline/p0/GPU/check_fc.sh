#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../../.."
: "${ANDROID_SERIAL:?select device}"
ndk=${ANDROID_NDK_HOME:-$PWD/out/android-ndk-r27c}
cxx=$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android34-clang++
mkdir -p out/p0/GPU
"$ndk/shader-tools/linux-x86_64/glslc" offline/p0/GPU/fc.comp -o out/p0/GPU/fc.spv
"$cxx" -O3 -static-libstdc++ offline/p0/GPU/vk_fc.cpp -lvulkan -o out/p0/GPU/vk_fc
"$cxx" -O3 -static-libstdc++ offline/p0/GPU/fc.cpp -lneuralnetworks -o out/p0/GPU/fc
d=$(adb shell mktemp -d /data/local/tmp/fc.XXXXXXXX|tr -d '\r')
[[ "$d" =~ ^/data/local/tmp/fc\.[a-zA-Z0-9]+$ ]]
trap 'adb shell "rm -rf $d"' EXIT
adb push out/p0/GPU/{fc,fc.spv,vk_fc} "$d/"
adb shell "cd $d && chmod 700 fc vk_fc && ./fc && ./vk_fc"
