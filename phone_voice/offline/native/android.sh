#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
export PATH="$PWD/out/et/env/bin:$PATH"
ndk=${ANDROID_NDK_HOME:-$PWD/out/android-ndk-r27c}
src=out/route/llama.cpp-b6000
build=out/android-dma
cmake -S "$src" -B "$build" -GNinja -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-34 -DANDROID_STL=c++_static \
  -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF -DCMAKE_POSITION_INDEPENDENT_CODE=ON \
  -DGGML_NATIVE=OFF -DGGML_OPENMP=OFF -DLLAMA_CURL=OFF -DLLAMA_BUILD_TESTS=OFF \
  -DLLAMA_BUILD_EXAMPLES=OFF -DLLAMA_BUILD_TOOLS=OFF -DGGML_CPU_ARM_ARCH=armv8.2-a+dotprod+fp16
cmake --build "$build" --target ggml -j4
mkdir -p out/lib/arm64-v8a
"$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android34-clang++" \
  -std=c++17 -O3 -fPIC -shared -static-libstdc++ -DDMA_JNI -I"$src/ggml/include" \
  offline/native/{probe,jni}.cpp -Wl,--no-undefined -Wl,--start-group "$build"/ggml/src/libggml*.a \
  -Wl,--end-group -llog -ldl -o out/lib/arm64-v8a/libdma2b.so
