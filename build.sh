#!/bin/bash
# Needs: aapt, dalvik-exchange (dx), zipalign, apksigner, an android.jar, JDK
set -e
cd "$(dirname "$0")"
JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
rm -rf build && mkdir -p build/gen build/classes
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I "$JAR"
javac -nowarn -source 8 -target 8 -classpath "$JAR" -d build/classes src/com/isaac/oware/*.java build/gen/com/isaac/oware/R.java
dalvik-exchange --dex --min-sdk-version=21 --output=build/classes.dex build/classes
aapt package -f -M AndroidManifest.xml -S res -I "$JAR" -F build/unsigned.apk
(cd build && zip -q unsigned.apk classes.dex)
zipalign -f -p 4 build/unsigned.apk build/aligned.apk
[ -f oware.keystore ] || keytool -genkeypair -keystore oware.keystore -storepass oware123 -keypass oware123 \
  -alias oware -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Isaac, C=KE"
apksigner sign --ks oware.keystore --ks-pass pass:oware123 --out build/Oware.apk build/aligned.apk
apksigner verify --verbose build/Oware.apk
