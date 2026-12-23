#!/usr/bin/env bash
# Fetch only the requested PFIT Mobile release group; verify before extraction.
set -euo pipefail
cd "$(dirname "$0")/.."
sums="$PWD/../model/SHA256SUMS"
url=https://github.com/n22dccn196/pfit-mobile/releases/download/dma-v1
mkdir -p out/download
fetch() {
    local name=$1
    (cd out/download
    local expected
    expected=$(awk -v f="$name" '$2==f {print $1}' "$sums")
    [[ ${#expected} == 64 ]]
    if [[ ! -s $name ]]; then
        curl -fL --retry 3 "$url/$name" -o "$name.part"
        echo "$expected  $name.part" | sha256sum -c -
        mv "$name.part" "$name"
    fi
    echo "$expected  $name" | sha256sum -c -)
}
case ${1:-} in
    phone)
        fetch PFIT-Mobile-Dev.apk
        fetch weights.bin
        ;;
    q4)
        fetch pfit-dma-q4.tar.zst
        mkdir -p out/native
        tar --zstd -xf out/download/pfit-dma-q4.tar.zst -C out/native
        (cd out/native && head -2 ../../offline/native/input.sha256 | sha256sum -c -)
        ;;
    original)
        for n in 00 01 02 03 04 05; do fetch "pfit-dma-original.tar.zst.part-$n"; done
        mkdir -p out/dma
        cat out/download/pfit-dma-original.tar.zst.part-0[0-5] | zstd -dc | tar -xf - -C out/dma
        (cd out/dma && grep '  model.safetensors$' ../../offline/et/source.sha256 | sha256sum -c -)
        ;;
    ffn)
        fetch pfit-ffn-experiments.tar.zst
        mkdir -p out/ffn
        tar --zstd -xf out/download/pfit-ffn-experiments.tar.zst -C out/ffn
        ;;
    *) echo "usage: bash dev/fetch.sh phone|q4|original|ffn" >&2; exit 2 ;;
esac
