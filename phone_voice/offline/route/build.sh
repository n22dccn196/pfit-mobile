#!/usr/bin/env bash
# Ubuntu 24.04 amd64. Keep toolchain isolated under ignored out/.
set -euo pipefail
cd "$(dirname "$0")/../.."
mkdir -p out/route
cd out/route
uv pip install --python ../et/env/bin/python cmake==3.31.10 ninja==1.13.2
curl -fsSL https://codeload.github.com/ggml-org/llama.cpp/tar.gz/refs/tags/b6000 -o src.tgz
echo '9be103102d597a9820a525158f91d349ba84e19e12a9177bd591b67c82d2fc0f  src.tgz' | sha256sum -c -
tar -xzf src.tgz
for pkg in binutils-aarch64-linux-gnu cpp-13-aarch64-linux-gnu gcc-13-aarch64-linux-gnu g++-13-aarch64-linux-gnu libgcc-13-dev-arm64-cross libstdc++-13-dev-arm64-cross libc6-dev-arm64-cross linux-libc-dev-arm64-cross libc6-arm64-cross; do
  path=$(apt-cache show "$pkg"|awk '/^Filename:/{if (!seen++) print $2}')
  hash=$(apt-cache show "$pkg"|awk '/^SHA256:/{if (!seen++) print $2}')
  curl -fsSL "https://archive.ubuntu.com/ubuntu/$path" -o "$pkg.deb"
  echo "$hash  $pkg.deb"|sha256sum -c -
  dpkg-deb -x "$pkg.deb" toolchain
done
root=$PWD/toolchain
export PATH="$PWD/../et/env/bin:$root/usr/bin:$PATH"
export LD_LIBRARY_PATH="$root/usr/lib/x86_64-linux-gnu"
cmake -S llama.cpp-b6000 -B build -GNinja -DCMAKE_SYSTEM_NAME=Linux -DCMAKE_SYSTEM_PROCESSOR=aarch64 -DCMAKE_C_COMPILER=aarch64-linux-gnu-gcc-13 -DCMAKE_CXX_COMPILER=aarch64-linux-gnu-g++-13 -DCMAKE_SYSROOT="$root" -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF -DGGML_NATIVE=OFF -DGGML_OPENMP=OFF -DLLAMA_CURL=OFF -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_EXAMPLES=OFF -DLLAMA_BUILD_TOOLS=OFF -DGGML_CPU_ARM_ARCH=armv8.2-a+dotprod+fp16 -DCMAKE_EXE_LINKER_FLAGS=-static
cmake --build build --target llama -j4
aarch64-linux-gnu-g++-13 --sysroot="$root" -std=c++17 -O2 -static -o score ../../offline/route/score.cpp -Illama.cpp-b6000/include -Illama.cpp-b6000/ggml/include -Wl,--start-group build/src/libllama.a build/ggml/src/libggml*.a -Wl,--end-group -ldl -lpthread
