#!/usr/bin/env bash
# 豆包电脑版(Android) 手工构建脚本：aapt2 -> javac -> d8 -> zipalign -> apksigner
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
BT=/home/user/sdk/android-14
PLATFORM=/home/user/sdk/android-35/android.jar
JAVAC=/home/user/sdk/jdk-17.0.21.1+2/bin/javac
OUT="$ROOT/build"
APK_OUT="$ROOT/../豆包电脑版-v2.0.0.apk"
KS="$ROOT/keystore.jks"
KS_PASS="doubao123"

rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "[1/7] aapt2 compile"
"$BT/aapt2" compile --dir "$ROOT/res" -o "$OUT/res.zip"

echo "[2/7] aapt2 link"
"$BT/aapt2" link -o "$OUT/base.apk" \
  -I "$PLATFORM" \
  --manifest "$ROOT/AndroidManifest.xml" \
  --java "$OUT/gen" \
  -A "$ROOT/assets" \
  "$OUT/res.zip"

echo "[3/7] javac"
find "$ROOT/src" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
"$JAVAC" --release 8 -Xlint:-options -encoding UTF-8 \
  -classpath "$PLATFORM" \
  -d "$OUT/classes" @"$OUT/sources.txt"

echo "[4/7] d8"
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
"$BT/d8" --release --lib "$PLATFORM" --min-api 26 --output "$OUT/dex" $(cat "$OUT/classes.txt")

echo "[5/7] add classes.dex"
( cd "$OUT/dex" && zip -q -j "$OUT/base.apk" classes.dex )
"$BT/zipalign" -f -p 4 "$OUT/base.apk" "$OUT/aligned.apk"

echo "[6/7] sign"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass "$KS_PASS" -keypass "$KS_PASS" \
    -alias doubaopc -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=chunai, OU=LNP, O=LNP, L=Yinchuan, ST=Ningxia, C=CN"
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --ks-key-alias doubaopc --out "$APK_OUT" "$OUT/aligned.apk"

echo "[7/7] verify"
"$BT/apksigner" verify --print-certs "$APK_OUT" | head -3
ls -la "$APK_OUT"
