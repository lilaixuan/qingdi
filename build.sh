#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_SDK_ROOT:-/opt/android-sdk}"
BT="$SDK/build-tools/35.0.0"
AAPT2="${AAPT2:-/usr/bin/aapt2}"
ZIPALIGN="${ZIPALIGN:-/usr/bin/zipalign}"
APKSIGNER="${APKSIGNER:-/usr/bin/apksigner}"
AJ="${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-29/android.jar}"
BUILD="$ROOT/build"
OUT="$ROOT/qingdi-express.apk"

rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$ROOT/keystore"

echo "[1/6] 编译资源"
"$AAPT2" compile --dir "$ROOT/res" -o "$BUILD/res.zip"

echo "[2/6] 链接资源与清单"
"$AAPT2" link \
  -o "$BUILD/app-unsigned.apk" \
  -I "$AJ" \
  --manifest "$ROOT/AndroidManifest.xml" \
  --java "$BUILD/gen" \
  --min-sdk-version 23 \
  --target-sdk-version 34 \
  --version-code 3 \
  --version-name 1.1.0 \
  "$BUILD/res.zip"

echo "[3/6] 编译 Java"
javac -source 8 -target 8 -encoding UTF-8 \
  -classpath "$AJ" \
  -d "$BUILD/classes" \
  "$BUILD/gen/com/qingdi/express/R.java" \
  "$ROOT"/src/com/qingdi/express/*.java

echo "[4/6] 生成 dex"
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 \
  --release --min-api 23 --lib "$AJ" \
  --output "$BUILD/dex" \
  "$BUILD"/classes/com/qingdi/express/*.class

(cd "$BUILD" && zip -q -j app-unsigned.apk dex/classes.dex)

echo "[5/6] 对齐"
"$ZIPALIGN" -f 4 "$BUILD/app-unsigned.apk" "$BUILD/app-aligned.apk"

if [ ! -f "$ROOT/keystore/qingdi.jks" ]; then
  echo "[6/6] 生成签名证书"
  keytool -genkeypair -v \
    -keystore "$ROOT/keystore/qingdi.jks" \
    -alias qingdi \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass qingdi2026 -keypass qingdi2026 \
    -dname "CN=QingDi Express, OU=Mobile, O=QingDi, L=CN, ST=CN, C=CN"
else
  echo "[6/6] 使用已有签名证书"
fi

"$APKSIGNER" sign \
  --ks "$ROOT/keystore/qingdi.jks" \
  --ks-key-alias qingdi \
  --ks-pass pass:qingdi2026 \
  --key-pass pass:qingdi2026 \
  --out "$OUT" \
  "$BUILD/app-aligned.apk"

"$APKSIGNER" verify --verbose "$OUT"
echo
echo "APK: $OUT"
ls -lh "$OUT"
