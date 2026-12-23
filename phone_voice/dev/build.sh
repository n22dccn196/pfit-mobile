#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
jar=${ANDROID_JAR:-$HOME/Android/Sdk/platforms/android-34/android.jar}
mkdir -p out/dev/classes out/dev-assets private
if [[ ! -s out/dev-assets/index ]]; then
    curl -fsSL --retry 3 https://github.com/n22dccn196/pfit-mobile/releases/download/dma-v1/pfit-sample.tar.zst -o out/dev/sample.tar.zst
    sha256sum -c dev/archive.sha256
    tar --zstd -xf out/dev/sample.tar.zst -C out/dev-assets
fi
(cd out/dev-assets && sha256sum -c ../../dev/sample.sha256)
if [[ ! -s out/route/llama.cpp-b6000/CMakeLists.txt ]]; then
    mkdir -p out/route
    git clone --depth 1 --branch b6000 https://github.com/ggml-org/llama.cpp.git out/route/llama.cpp-b6000
fi
javac -source 8 -target 8 -classpath "$jar" -d out/dev/classes dev/DevActivity.java offline/native/DmaRuntime.java offline/live/DmaDecoder.java
d8 --min-api 34 --lib "$jar" --output out/dev $(find out/dev/classes -name '*.class')
bash offline/native/android.sh
aapt package -f -A out/dev-assets -M dev/AndroidManifest.xml -I "$jar" -F out/dev/base.apk
(cd out/dev && aapt add base.apk classes.dex)
(cd out && aapt add dev/base.apk lib/arm64-v8a/libdma2b.so)
zipalign -f 4 out/dev/base.apk out/dev/aligned.apk
if [[ ! -f private/dev.jks ]]; then
    keytool -genkeypair -keystore private/dev.jks -alias dev -keyalg RSA -validity 3650 -dname CN=PFIT -storepass android -keypass android
fi
apksigner sign --ks private/dev.jks --ks-pass pass:android --out out/PFIT-Mobile-Dev.apk out/dev/aligned.apk
apksigner verify --verbose out/PFIT-Mobile-Dev.apk
