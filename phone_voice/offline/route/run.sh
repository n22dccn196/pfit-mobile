#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
d=out/route
embedding=${EMBEDDING:-$HOME/pfit_deploy_v2/app_server/models/qwen3-embedding-0.6b-q4_k_m.gguf}
echo "17c3e3f2eaabc6e321702b4a13680d042e72afc5d602f359f27a670c3e54718c  $embedding" | sha256sum -c -
echo "74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db  $d/instruct.gguf" | sha256sum -c -
cut -f2 offline/route/cases.tsv >"$d/requests"
{ printf '%s\n' 'Mở ứng dụng đồng hồ để xem giờ' 'Xem danh sách báo thức đã đặt' 'Tính phép nhân hai số bằng máy tính'; cat "$d/requests"; } >"$d/search"
dir=$(adb shell mktemp -d /data/local/tmp/route.XXXXXXXX | tr -d '\r')
[[ $dir =~ ^/data/local/tmp/route\.[a-zA-Z0-9]+$ ]]
trap 'adb shell rm -rf "$dir"' EXIT
adb push "$d"/{score,requests,search} "$dir/"
adb shell chmod 700 "$dir/score"
for mode in embed classify; do
    model=$embedding
    data=search
    if [[ $mode == classify ]]; then model="$d/instruct.gguf"; data=requests; fi
    adb push "$model" "$dir/model.gguf"
    adb shell "cd $dir && ./score model.gguf $mode <$data" >"$d/$mode.txt" 2>"$d/$mode.log"
    adb shell rm "$dir/model.gguf"
done
