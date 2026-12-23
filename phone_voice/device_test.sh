#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
# Run on the selected Android device without opening the microphone.
if adb shell settings get secure enabled_accessibility_services | grep -q vn.e07.voice; then
    echo "Instrumentation restarts E07. Run the decoder test before enabling accessibility."
    exit 2
fi
jarpath=${ANDROID_JAR:-$HOME/Android/Sdk/platforms/android-34/android.jar}
mkdir -p out/test/assets
python3 - <<'PY'
import tarfile, wave
with tarfile.open("out/deps/model.tar.bz2") as t:
    wav = next(m for m in t if m.name.endswith("/test_wavs/2.wav"))
    with wave.open(t.extractfile(wav)) as w:
        assert (w.getframerate(), w.getnchannels(), w.getsampwidth(), w.getnframes()) == (16000,1,2,24800)
        open("out/test/assets/sample.pcm","wb").write(w.readframes(w.getnframes()))
PY
javac -classpath "$jarpath:out/classes:out/deps/*" -d out/test tests/DecodeTest.java
java -cp out/r8.jar com.android.tools.r8.D8 --min-api 26 --lib "$jarpath" --output out/test out/test/vn/e07/voice/DecodeTest.class
aapt package -f -M tests/AndroidManifest.xml -A out/test/assets -I "$jarpath" -F out/test/test.apk
(cd out/test && aapt add test.apk classes.dex)
apksigner sign --ks private/sign.jks --ks-pass pass:android out/test/test.apk
adb install --no-incremental -r out/test/test.apk
trap 'adb uninstall vn.e07.voice.test' EXIT
result=$(adb shell am instrument -w vn.e07.voice.test/vn.e07.voice.DecodeTest)
echo "$result"
grep -q "sample=PASS" <<<"$result"
adb shell am start -W -n vn.e07.voice/.Main
sleep 6
ui=$(adb exec-out uiautomator dump /dev/tty)
for label in ZipFormer Google "BẤM ĐỂ NÓI" "Sẵn sàng"; do
    grep -q "$label" <<<"$ui" || { echo "Missing: $label"; exit 1; }
done
