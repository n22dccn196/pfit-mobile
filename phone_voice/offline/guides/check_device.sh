#!/usr/bin/env bash
# Requires the existing offline/route ARM score binary and an Android device.
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${ANDROID_SERIAL:?Select the device connected by USB}"
model=${EMBEDDING:-$HOME/pfit_deploy_v2/app_server/models/qwen3-embedding-0.6b-q4_k_m.gguf}
echo "17c3e3f2eaabc6e321702b4a13680d042e72afc5d602f359f27a670c3e54718c  $model" | sha256sum -c -
d=$(mktemp -d)
remote=
cleanup() {
    if [[ "$remote" =~ ^/data/local/tmp/guides\.[a-zA-Z0-9]+$ ]]; then
        adb shell "cd $remote && rm -f classes.dex score embedding.gguf index.tsv strings.txt vectors && cd .. && rmdir $remote"
    fi
    rm -rf -- "$d"
}
trap cleanup EXIT
python3 offline/guides/search_input.py >"$d/index.tsv"
cut -f3 "$d/index.tsv" >"$d/strings.txt"
javac -source 8 -target 8 -d "$d" offline/guides/GuideSearch.java offline/compound/CompoundPlan.java
java -cp out/r8.jar com.android.tools.r8.D8 --min-api 26 --lib "${ANDROID_JAR:-$HOME/Android/Sdk/platforms/android-34/android.jar}" --output "$d" "$d"/vn/e07/voice/*.class
remote=$(adb shell mktemp -d /data/local/tmp/guides.XXXXXXXX | tr -d '\r')
[[ "$remote" =~ ^/data/local/tmp/guides\.[a-zA-Z0-9]+$ ]]
adb push "$model" "$remote/embedding.gguf"
adb push "$d"/{index.tsv,strings.txt,classes.dex} out/route/score "$remote/"
adb shell "cd $remote && chmod 400 classes.dex && chmod 700 score &&
    ./score embedding.gguf embed <strings.txt >vectors &&
    CLASSPATH=$remote/classes.dex app_process /system/bin vn.e07.voice.GuideSearch index.tsv vectors 2026-12-23T10:00"
