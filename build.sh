#!/bin/bash
# Manual Android build (no Gradle): aapt2 + javac + d8 + apksigner.
# Needs JDK 17 and Android SDK platform 34 + build-tools 34.0.0.
set -e
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-/opt/jdk17}"
export PATH="$JAVA_HOME/bin:$PATH"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/android-sdk}}"
BT="$SDK/build-tools/34.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"

rm -rf build
mkdir -p build/gen build/classes build/dex

"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/unsigned.apk \
  -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml \
  --java build/gen \
  --min-sdk-version 24 \
  --target-sdk-version 34 \
  build/res.zip

find src build/gen -name '*.java' > build/sources.txt
javac -source 8 -target 8 -bootclasspath "$ANDROID_JAR" \
  -d build/classes @build/sources.txt

find build/classes -name '*.class' > build/classes.txt
"$BT/d8" --min-api 24 --lib "$ANDROID_JAR" --output build/dex @build/classes.txt

python3 - <<'PY'
import zipfile
with zipfile.ZipFile('build/unsigned.apk', 'a', zipfile.ZIP_DEFLATED) as z:
    z.write('build/dex/classes.dex', 'classes.dex')
PY

"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk

if [ ! -f debug.keystore ]; then
  keytool -genkeypair -keystore debug.keystore \
    -storepass android -keypass android -alias androiddebugkey \
    -dname "CN=Android Debug,O=SYBER,C=PK" \
    -keyalg RSA -keysize 2048 -validity 10000
fi

"$BT/apksigner" sign --ks debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out SyberLudo.apk build/aligned.apk

"$BT/apksigner" verify --verbose SyberLudo.apk
"$BT/aapt2" dump badging SyberLudo.apk | head -5
ls -lh SyberLudo.apk
sha256sum SyberLudo.apk
