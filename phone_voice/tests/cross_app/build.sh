#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
out=../../out/cross-app
jar=${ANDROID_JAR:-$HOME/Android/Sdk/platforms/android-34/android.jar}
mkdir -p "$out"
if [[ ! -f "$out/test.jks" ]]; then
  keytool -genkeypair -alias test -keyalg RSA -keystore "$out/test.jks" -storepass android -keypass android -dname CN=Test -validity 365
fi
for app in Inbox Calendar; do
  dir="$out/$app"
  mkdir -p "$dir"
  cat >"$dir/AndroidManifest.xml" <<XML
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="local.pfit.${app,,}" android:versionCode="1" android:versionName="1">
<uses-sdk android:minSdkVersion="34" android:targetSdkVersion="34"/>
<application android:label="Test $app" android:allowBackup="false" android:debuggable="true" android:theme="@android:style/Theme.Material.Light.NoActionBar">
<activity android:name=".$app" android:exported="true">
<intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
</activity></application></manifest>
XML
  javac -source 8 -target 8 -cp "$jar" -d "$dir" "$app.java"
  d8 --min-api 34 --lib "$jar" --output "$dir" "$dir"/local/pfit/*/*.class
  aapt package -f -M "$dir/AndroidManifest.xml" -I "$jar" -F "$dir/base.apk"
  (cd "$dir" && aapt add base.apk classes.dex)
  zipalign -f 4 "$dir/base.apk" "$dir/aligned.apk"
  apksigner sign --ks "$out/test.jks" --ks-pass pass:android --out "$dir.apk" "$dir/aligned.apk"
done
