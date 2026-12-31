#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_HOME:-/opt/android-sdk}"
BT="$SDK/build-tools/35.0.0"
PLATFORM="$SDK/platforms/android-34/android.jar"
BUILD="$PROJECT_DIR/build"
OUT_APK="$PROJECT_DIR/FireTVBtRemote.apk"
KEYSTORE="$BUILD/debug.keystore"

rm -rf "$BUILD/compiled_res" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$BUILD/unsigned.apk" "$BUILD/aligned.apk"
mkdir -p "$BUILD/compiled_res" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"

echo "1/6 Compiling resources with aapt2..."
"$BT/aapt2" compile --dir "$PROJECT_DIR/res" -o "$BUILD/compiled_res.zip"

echo "2/6 Linking resources & generating R.java..."
"$BT/aapt2" link \
  -o "$BUILD/unsigned.apk" \
  -I "$PLATFORM" \
  --manifest "$PROJECT_DIR/AndroidManifest.xml" \
  --java "$BUILD/gen" \
  --auto-add-overlay \
  "$BUILD/compiled_res.zip"

echo "3/6 Compiling Java sources..."
javac --release 8 \
  -cp "$PLATFORM" \
  -d "$BUILD/classes" \
  "$PROJECT_DIR"/src/com/firetv/btremote/*.java \
  "$BUILD/gen"/com/firetv/btremote/R.java

echo "4/6 Converting classes to DEX with d8..."
find "$BUILD/classes" -name "*.class" > "$BUILD/classlist.txt"
"$BT/d8" --min-api 28 --lib "$PLATFORM" --output "$BUILD/dex" $(cat "$BUILD/classlist.txt")

echo "5/6 Packaging classes.dex & aligning APK..."
(cd "$BUILD/dex" && zip -q -u "$BUILD/unsigned.apk" classes.dex)
"$BT/zipalign" -f -p 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

echo "6/6 Signing APK..."
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -v \
    -keystore "$KEYSTORE" \
    -storepass android \
    -alias androiddebugkey \
    -keypass android \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=Fire TV BT Remote,O=Local,C=IN" >/dev/null 2>&1
fi

"$BT/apksigner" sign \
  --ks "$KEYSTORE" \
  --ks-pass pass:android \
  --ks-key-alias androiddebugkey \
  --key-pass pass:android \
  --out "$OUT_APK" \
  "$BUILD/aligned.apk"

echo "SUCCESS: $OUT_APK"
ls -lh "$OUT_APK"
