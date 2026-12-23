#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
d=out/et
case ${1:-ffn} in
    ffn) probe=ETProbe; cases=(1 32); files=("$d"/{ffn1.pte,ffn32.pte,vectors1.bin,vectors32.bin}) ;;
    operators|attention)
        probe=OperatorProbe
        cases=(full sliding vision pointer tile)
        if [[ $1 == operators ]]; then cases+=(language_model vision_tower); fi
        files=()
        for name in "${cases[@]}"; do files+=(out/dma/"$name".{pte,in,ref}); done ;;
    *) exit 2 ;;
esac
jarpath=${ANDROID_JAR:-$HOME/Android/Sdk/platforms/android-34/android.jar}
java -jar "$d/ecj.jar" -11 -proc:none -cp "$d/classes.jar:$d/kotlin.jar" -d "$d" "offline/et/$probe.java"
java -cp "$d/r8.jar" com.android.tools.r8.D8 --min-api 26 --lib "$jarpath" --output "$d" "$d"/"$probe.class" "$d"/{classes.jar,loader.jar,fb.jar} "$d/kotlin.jar"
dir=$(adb shell mktemp -d /data/local/tmp/etprobe.XXXXXXXX | tr -d '\r')
[[ "$dir" =~ ^/data/local/tmp/etprobe\.[a-zA-Z0-9]+$ ]]
trap 'adb shell rm -rf "$dir"' EXIT
adb push "$d/classes.dex" "${files[@]}" "$d"/jni/arm64-v8a/{libc++_shared,libexecutorch,libfbjni}.so "$dir/" >/dev/null
adb shell "cd $dir && chmod 400 classes.dex"
for rows in "${cases[@]}"; do
    adb shell "cd $dir && LD_LIBRARY_PATH=$dir CLASSPATH=$dir/classes.dex app_process -Djava.library.path=$dir /system/bin $probe $rows"
done
