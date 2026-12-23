#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../../out/route"
root=$PWD/toolchain
export PATH="$root/usr/bin:$PATH" LD_LIBRARY_PATH="$root/usr/lib/x86_64-linux-gnu"
aarch64-linux-gnu-g++-13 --sysroot="$root" -std=c++17 -O3 -march=armv8.2-a+dotprod+fp16 -fno-math-errno -fassociative-math -fno-signed-zeros -fno-trapping-math -static -o ../native/probe ../../offline/native/probe.cpp -Illama.cpp-b6000/ggml/include -Wl,--start-group build/ggml/src/libggml*.a -Wl,--end-group -ldl -lpthread
aarch64-linux-gnu-g++-13 --sysroot="$root" -std=c++17 -O3 -static -o ../native/readout ../../offline/native/readout.cpp
