#!/bin/sh
# Needs: aapt, dalvik-exchange (dx), zipalign, apksigner, JDK, android.jar
set -e
SDK=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
rm -rf out && mkdir -p out/classes
javac -nowarn -Xlint:-options -source 8 -target 8 -bootclasspath "$SDK" -d out/classes src/com/miro/tegragrid/*.java
dalvik-exchange --dex --output=out/classes.dex out/classes
aapt package -f -M AndroidManifest.xml -I "$SDK" -A assets -F out/raw.apk
(cd out && aapt add raw.apk classes.dex >/dev/null)
zipalign -f 4 out/raw.apk out/aligned.apk
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias k -keyalg RSA -keysize 2048 -validity 10000 -dname CN=TegraGrid
apksigner sign --ks debug.keystore --ks-pass pass:android --min-sdk-version 14 --out out/TegraGrid.apk out/aligned.apk
