#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
src=out/route/llama.cpp-b6000
dir=out/dev-host
mkdir -p "$dir"
(cd out/native && head -2 ../../offline/native/input.sha256 | sha256sum -c -)
(cd out/dev-assets && sha256sum -c ../../dev/sample.sha256)
cmake -S "$src" -B "$dir" -GNinja -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF -DGGML_OPENMP=OFF -DLLAMA_CURL=OFF -DLLAMA_BUILD_TOOLS=OFF -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_EXAMPLES=OFF
cmake --build "$dir" --target ggml -j4
g++ -std=c++17 -O3 -o "$dir/probe" offline/native/probe.cpp -I"$src/ggml/include" -Wl,--start-group "$dir"/ggml/src/libggml*.a -Wl,--end-group -ldl -pthread
javac -d "$dir" dev/HostCheck.java offline/live/DmaDecoder.java
cd "$dir"
ln -sf ../native/weights.bin weights.bin
ln -sf ../native/index index
ln -sf ../dev-assets/compact-guided.{head,input} .
./probe compact-guided stream
java -cp . vn.e07.voice.HostCheck
