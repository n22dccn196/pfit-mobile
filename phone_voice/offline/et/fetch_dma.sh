#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
mkdir -p out/dma/examples
cd out/dma
url=https://huggingface.co/tuanhqv123/DMA-2B/resolve/7f86675c93237388ca070d0d2b73cc78e3f5d12b
while read -r digest path; do
    if [[ ! -f "$path" ]]; then
        curl --retry 2 -fsSL "$url/$path" -o "$path.part"
        echo "$digest  $path.part" | sha256sum -c -
        mv "$path.part" "$path"
    else
        echo "$digest  $path" | sha256sum -c -
    fi
done < ../../offline/et/source.sha256
