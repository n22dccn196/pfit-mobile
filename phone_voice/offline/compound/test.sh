#!/usr/bin/env bash
# No UI actions, launches or writes to calendar, alarms or notes.
set -euo pipefail
cd "$(dirname "$0")/../.."
d=$(mktemp -d)
remote=
cleanup() {
    if [[ "$remote" =~ ^/data/local/tmp/plancheck\.[a-zA-Z0-9]+$ ]]; then
        adb shell "rm -f '$remote/classes.dex'; rmdir '$remote'"
    fi
    rm -rf -- "$d"
}
trap cleanup EXIT
python3 offline/trials/validate.py
python3 offline/guides/generate.py >"$d/variants.jsonl"
wc -l <"$d/variants.jsonl"
javac -source 8 -target 8 -d "$d" offline/compound/*.java
java -cp "$d" vn.e07.voice.PlanProbe
if [[ ${1:-host} == device ]]; then
    : "${ANDROID_SERIAL:?Select the Tab A9}"
    jarpath=${ANDROID_JAR:-$HOME/Android/Sdk/platforms/android-34/android.jar}
    java -cp out/r8.jar com.android.tools.r8.D8 --min-api 26 --lib "$jarpath" --output "$d" "$d"/vn/e07/voice/*.class
    remote=$(adb shell mktemp -d /data/local/tmp/plancheck.XXXXXXXX | tr -d '\r')
    [[ "$remote" =~ ^/data/local/tmp/plancheck\.[a-zA-Z0-9]+$ ]]
    adb push "$d/classes.dex" "$remote/"
    adb shell "cd '$remote' && chmod 400 classes.dex && CLASSPATH='$remote/classes.dex' app_process /system/bin vn.e07.voice.PlanProbe"
fi
