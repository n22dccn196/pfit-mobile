#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${ANDROID_SERIAL:?Select test device}"
d=out/native
live=out/live
[[ -s "$live/compact-guided.input" && -s "$live/compact-guided.head" ]]
mkdir -p out/jni-test
javac -source 8 -target 8 -d out/jni-test offline/native/{JniProbe,DmaRuntime}.java
java -cp out/r8.jar com.android.tools.r8.D8 --min-api 34 --lib "$HOME/Android/Sdk/platforms/android-34/android.jar" --output out/jni-test out/jni-test/vn/e07/voice/offline/*.class
dir=$(adb shell mktemp -d /data/local/tmp/dmajni.XXXXXXXX | tr -d '\r')
[[ "$dir" =~ ^/data/local/tmp/dmajni\.[a-zA-Z0-9]+$ ]]
trap 'adb shell "rm -rf $dir"' EXIT
adb push out/jni-test/classes.dex out/lib/arm64-v8a/libdma2b.so "$d"/{weights.bin,index,readout} "$live"/{compact-guided.input,compact-guided.head} "$dir/"
adb shell "cd $dir && chmod 444 classes.dex && CLASSPATH=$dir/classes.dex app_process -Djava.library.path=$dir /system/bin vn.e07.voice.offline.JniProbe $dir"
adb pull "$dir/last.hidden" "$live/compact-guided.hidden" >/dev/null
"$d/readout" "$live/compact-guided.head" "$live/compact-guided.hidden"
HF_HUB_OFFLINE=1 OMP_NUM_THREADS=6 out/et/env/bin/python offline/native/fixture.py --sony-home --decode compact-guided
