#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
jarpath=${ANDROID_JAR:-$HOME/Android/Sdk/platforms/android-34/android.jar}
: "${VOICE_IP:?Set VOICE_IP to the private IPv4 address of this host}"
url=$(python3 -c 'from endpoint import URL; print(URL)')
mkdir -p private/res/raw out/classes
if [[ ! -f private/sign.jks ]]; then
    keytool -genkeypair -keystore private/sign.jks -alias demo -keyalg RSA -validity 3650 -dname CN=E07 -storepass android -keypass android
fi
if [[ ! -s private/token ]]; then openssl rand -hex 32 > private/token; fi
if ! openssl x509 -in private/res/raw/demo.pem -checkend 86400 -noout >/dev/null 2>&1 ||
   ! openssl x509 -in private/res/raw/demo.pem -checkip "$VOICE_IP" -noout | grep -q "does match"; then
    openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -days 90 -subj /CN=E07 -addext "subjectAltName=IP:$VOICE_IP" -out private/res/raw/demo.pem -keyout private/key.pem
fi
printf 'package vn.e07.voice; class Config { static final String URL="%s", TOKEN="%s"; }\n' "$url" "$(cat private/token)" > out/Config.java
bash dependencies.sh
rm -f out/classes/vn/e07/voice/*.class
aapt package -f -A out/assets -M AndroidManifest.xml -S res -S private/res -I "$jarpath" -F out/base.apk -J out
javac -source 8 -target 8 -classpath "$jarpath:out/deps/*" -d out/classes Main.java Assistant.java Voice.java Marker.java Edge.java out/R.java LocalVoice.java PhoneService.java offline/guides/GuideCatalog.java offline/guides/DmaGuidance.java offline/live/DmaImage.java offline/live/DmaDecoder.java offline/native/DmaRuntime.java OfflineCompound.java offline/compound/CompoundPlan.java AutoPolicy.java PermissionWait.java TaskProgress.java RouteGuard.java Pane.java VoiceDraft.java AlarmRequest.java LocalPlan.java AgentSession.java out/Config.java
java -cp out/r8.jar com.android.tools.r8.D8 --min-api 26 --lib "$jarpath" --output out out/deps/*.jar out/classes/vn/e07/voice/*.class out/classes/vn/e07/voice/offline/DmaRuntime*.class
bash offline/native/android.sh
(cd out && aapt add base.apk classes.dex lib/arm64-v8a/libsherpa-onnx-jni.so lib/arm64-v8a/libdma2b.so)
zipalign -f 4 out/base.apk out/aligned.apk
apksigner sign --ks private/sign.jks --ks-pass pass:android --out out/E07.apk out/aligned.apk
apksigner verify --verbose out/E07.apk
