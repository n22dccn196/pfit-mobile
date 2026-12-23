#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=out/offline
mkdir -p "$out"
javac -source 8 -target 8 -d "$out" offline/*.java
java -cp out/r8.jar com.android.tools.r8.D8 --min-api 26 --lib "$HOME/Android/Sdk/platforms/android-34/android.jar" --output "$out" "$out"/*.class
dir=$(adb shell mktemp -d /data/local/tmp/e07probe.XXXXXXXX | tr -d '\r')
[[ "$dir" =~ ^/data/local/tmp/e07probe\.[a-zA-Z0-9]+$ ]]
trap 'adb shell rm -rf "$dir"' EXIT
adb push "$out/classes.dex" "$dir/" >/dev/null
adb shell chmod 400 "$dir/classes.dex"
for bits in 16 8 4; do test -s "$out/ffn$bits.bin" || { echo "Missing ffn$bits.bin" >&2; exit 1; }; done
adb push "$out"/ffn*.bin "$dir/" >/dev/null
adb shell "cd $dir && CLASSPATH=$dir/classes.dex app_process /system/bin LayerProbe"
adb shell "cd $dir && CLASSPATH=$dir/classes.dex app_process /system/bin GuideTest"
