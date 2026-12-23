#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${ANDROID_SERIAL:?Select the test device}"
d=out/native
mode=${1:-compact-guided}
policy=${2:-stream}
repack=
if [[ ${DMA_REPACK:-0} == 1 ]]; then repack=DMA_REPACK=1; fi
case $mode in compact-guided|guided|compact-goal|goal) ;; *) exit 2;; esac
case $policy in stream|mapped) ;; *) exit 2;; esac
(cd "$d" && head -2 ../../offline/native/input.sha256 | sha256sum -c -)
dir=$(adb -s "$ANDROID_SERIAL" shell mktemp -d /data/local/tmp/dmanative.XXXXXXXX | tr -d '\r')
[[ "$dir" =~ ^/data/local/tmp/dmanative\.[a-zA-Z0-9]+$ ]]
trap 'adb -s "$ANDROID_SERIAL" shell "cd $dir && find . -maxdepth 1 -type f -delete && cd .. && rmdir $dir"' EXIT
adb -s "$ANDROID_SERIAL" push "$d"/{weights.bin,index,probe,readout} "$d/$mode".{input,head} "$dir/"
adb -s "$ANDROID_SERIAL" shell "cd $dir && chmod 700 probe readout && $repack ./probe $mode $policy && ./readout $mode.head last.hidden" |tee "$d/$mode-$policy.log"
adb -s "$ANDROID_SERIAL" pull "$dir/last.hidden" "$d/$mode.hidden"
