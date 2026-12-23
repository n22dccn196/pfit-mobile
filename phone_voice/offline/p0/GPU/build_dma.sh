#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../../.."
ndk=${ANDROID_NDK_HOME:-$PWD/out/android-ndk-r27c}
src=out/route/llama.cpp-b6000
build=out/android-dma
work=out/p0/GPU
mkdir -p "$work"
"$ndk/shader-tools/linux-x86_64/glslc" -mfmt=c offline/p0/GPU/q4.comp -o "$work/q4.inc"
"$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android34-clang++" \
  -std=c++17 -O3 -fPIC -shared -static-libstdc++ -DDMA_JNI -DDMA_VK -I"$src/ggml/include" -I"$work" \
  offline/native/{probe,jni}.cpp -Wl,--no-undefined -Wl,--start-group "$build"/ggml/src/libggml*.a \
  -Wl,--end-group -llog -ldl -lvulkan -o "$work/libdma2b.so"
