#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../../.."
: "${ANDROID_SERIAL:?Select device}"
work=$PWD/out/p0/GPU
run=$(mktemp -d "$work/run.XXXXXXXX")
echo "$run"
(cd out/native && head -4 ../../offline/native/input.sha256 | sha256sum -c -)
mkdir -p "$run/out/native"
ln -s "$PWD/out/dma" "$run/out/dma"
ln -s "$PWD/offline" "$run/offline"
ln -s "$PWD/out/native/compact-guided.input" "$run/out/native/compact-guided.input"
javac -source 8 -target 8 -d "$run" offline/native/{JniProbe,DmaRuntime}.java
java -cp out/r8.jar com.android.tools.r8.D8 --min-api 34 --lib "$HOME/Android/Sdk/platforms/android-34/android.jar" --output "$run" "$run"/vn/e07/voice/offline/*.class
d=$(adb shell mktemp -d /data/local/tmp/dmavk.XXXXXXXX |tr -d '\r')
[[ "$d" =~ ^/data/local/tmp/dmavk\.[a-zA-Z0-9]+$ ]]
trap 'adb shell "rm -rf $d"' EXIT
adb push "$run/classes.dex" "$work/libdma2b.so" out/native/{weights.bin,index,readout,compact-guided.input,compact-guided.head} "$d/"
adb shell "cd $d && chmod 444 classes.dex && chmod 700 readout && sha256sum libdma2b.so && CLASSPATH=$d/classes.dex app_process -Djava.library.path=$d /system/bin vn.e07.voice.offline.JniProbe $d && ./readout compact-guided.head last.hidden" |tee "$run/run.log"
grep -Eq 'Vulkan Q4_0 calls=[1-9]' "$run/run.log"
adb pull "$d/last.hidden" "$run/out/native/compact-guided.hidden"
p=$PWD/out/et/env/bin/python
cd "$run"
HF_HUB_OFFLINE=1 OMP_NUM_THREADS=6 "$p" offline/native/fixture.py --decode compact-guided
"$p" offline/native/compare.py --root out |grep '^compact-guided:' |tee comparison.txt
"$p" -c 'import json; r=json.loads(open("comparison.txt").read().split(": ",1)[1]); assert r["input_tokens"]["match"] and all(r["correct"][k] for k in ("target","action","geometry"))'
