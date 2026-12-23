#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p out/{deps,assets,lib/arm64-v8a}
cd out/deps
fetch() {
    if [[ ! -s "$1" ]]; then
        curl -fsSL --retry 2 "$2" -o "$1.part"
        mv "$1.part" "$1"
    fi
    echo "$3  $1" | sha256sum -c -
}
fetch ../r8.jar https://storage.googleapis.com/r8-releases/raw/8.13.17/r8.jar 98b7741c0ed50bf86174bea93a62d1879e838fae6d7166fd4fac2787e11b3572
base=https://github.com/k2-fsa/sherpa-onnx/releases/download
fetch ../assets/silero_vad.onnx "$base/asr-models/silero_vad.onnx" 9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6
fetch model.tar.bz2 "$base/asr-models/sherpa-onnx-zipformer-vi-30M-int8-2026-02-09.tar.bz2" da8b637947091829d7ee9eda23da2a4ec7caa399233a3f4e34eb719fb2ea6b9b
fetch asr.aar "$base/v2.0.4/sherpa-onnx-static-link-onnxruntime-2.0.4.aar" 0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087
fetch kotlin.jar https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/2.2.21/kotlin-stdlib-2.2.21.jar 6558a3d233da56a20934b32159f9db5f86ed5816ef098f78a2c223dc6abb79dd
unzip -p asr.aar classes.jar >asr.jar
unzip -p asr.aar jni/arm64-v8a/libsherpa-onnx-jni.so >../lib/arm64-v8a/libsherpa-onnx-jni.so
tar xjf model.tar.bz2 -C ../assets --strip-components=1 --wildcards '*/encoder.int8.onnx' '*/decoder.onnx' '*/joiner.int8.onnx' '*/tokens.txt'
