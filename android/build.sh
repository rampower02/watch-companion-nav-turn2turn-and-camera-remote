#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Builds and signs the APK without Android Studio.
# Needs: javac, aapt2, dalvik-exchange, zipalign, apksigner, android-framework-res (Ubuntu packages) and
#   ANDROID_JAR = android.jar from the SDK, or Robolectric's android-all from Maven Central.
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_JAR:?set ANDROID_JAR}"
: "${KEYSTORE_PASS:?set KEYSTORE_PASS (signing key password)}"; export KEYSTORE_PASS
: "${FRAMEWORK_RES:=/usr/share/android-framework-res/framework-res.apk}"
rm -rf build && mkdir -p build/classes
[ -f assets/nav.zip ] && [ -f assets/camera.zip ] || { echo "First: cd ../watch && npm install && npm run build"; exit 1; }
aapt2 compile --dir res -o build/res.zip
aapt2 link -I "$FRAMEWORK_RES" --manifest AndroidManifest.xml -A assets -o build/app.apk build/res.zip
javac -nowarn -Xlint:-options -encoding UTF-8 --release 8 -cp "$ANDROID_JAR" -d build/classes src/io/github/rampower02/watchcompanion/*.java
dalvik-exchange --dex --min-sdk-version=28 --output=build/classes.dex build/classes
(cd build && zip -qj app.apk classes.dex)
zipalign -f 4 build/app.apk build/aligned.apk
# Updates need this same key: keep it. For a public release make your own with new-key.sh first.
[ -f bip6.keystore ] || keytool -genkeypair -keystore bip6.keystore -storepass:env KEYSTORE_PASS -alias bip6 \
  -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Watch Companion" 2>/dev/null
apksigner sign --ks bip6.keystore --ks-pass env:KEYSTORE_PASS --out ../WatchCompanion.apk build/aligned.apk
apksigner verify --verbose ../WatchCompanion.apk | head -4
