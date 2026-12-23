#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
mkdir -p out/et
cd out/et
fetch() {
    local url="$2"
    [[ $url == https://* ]] || url="https://repo.maven.apache.org/maven2/$2"
    if [[ ! -f "$1" ]]; then
        curl -fsSL --retry 2 "$url" -o "$1.part"
        mv "$1.part" "$1"
    fi
    echo "$3  $1" | sha256sum -c -
}
fetch r8.jar https://storage.googleapis.com/r8-releases/raw/8.13.17/r8.jar 98b7741c0ed50bf86174bea93a62d1879e838fae6d7166fd4fac2787e11b3572
fetch kotlin.jar org/jetbrains/kotlin/kotlin-stdlib/2.2.21/kotlin-stdlib-2.2.21.jar 6558a3d233da56a20934b32159f9db5f86ed5816ef098f78a2c223dc6abb79dd
fetch et.aar org/pytorch/executorch-android/1.5.1/executorch-android-1.5.1.aar d67d39eb51e00c996162e1d9898519a622918b20e4e18ea479f5fee4fe920e72
fetch fb.aar com/facebook/fbjni/fbjni/0.7.0/fbjni-0.7.0.aar 7e319ae110ac5e5ef18904170aea5c3e753e915d196699d7fd39d36c8e1dfe36
fetch loader.jar com/facebook/soloader/nativeloader/0.10.5/nativeloader-0.10.5.jar 971ded86009c0ac56fb2275e128f852e7dcbc41a40cd799688f8a1aebde5195d
fetch ecj.jar org/eclipse/jdt/ecj/3.40.0/ecj-3.40.0.jar 05cc22a24e7982970f63a405fc6c820bc80b806f27f3c5a6236fc475f8f7152b
unzip -oq et.aar classes.jar 'jni/arm64-v8a/*'
unzip -p fb.aar classes.jar >fb.jar
unzip -oq fb.aar 'jni/arm64-v8a/*'
