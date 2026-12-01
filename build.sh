#!/usr/bin/env bash
# 极黑时钟 —— 无 Gradle 的手工构建脚本（aapt2 + javac + d8 + apksigner）
set -euo pipefail

export JAVA_HOME="${JAVA_HOME:-/home/user/jdk/jdk-17.0.21.1+2}"
export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-/home/user/sdk}"
BT="$ANDROID_SDK_ROOT/build-tools/34.0.0"
PLATFORM="$ANDROID_SDK_ROOT/platforms/android-36/android.jar"
PATH="$JAVA_HOME/bin:$PATH"

cd "$(dirname "$0")"
OUT=build
rm -rf "$OUT"
mkdir -p "$OUT/res" "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "[1/6] aapt2 compile"
"$BT/aapt2" compile --dir res -o "$OUT/res/compiled.zip"

echo "[2/6] aapt2 link"
"$BT/aapt2" link \
  -I "$PLATFORM" \
  --manifest AndroidManifest.xml \
  --java "$OUT/gen" \
  --auto-add-overlay \
  -o "$OUT/base.apk" \
  "$OUT/res/compiled.zip"

echo "[3/6] javac"
find src "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
"$JAVA_HOME/bin/javac" -source 8 -target 8 -nowarn \
  -bootclasspath "$PLATFORM" \
  -d "$OUT/classes" \
  -encoding UTF-8 \
  @"$OUT/sources.txt" 2> "$OUT/javac.log" || { cat "$OUT/javac.log"; exit 1; }
grep -v 'bootstrap class path' "$OUT/javac.log" || true

echo "[4/6] d8"
CLASS_COUNT=$(find "$OUT/classes" -name '*.class' | wc -l)
[ "$CLASS_COUNT" -gt 0 ] || { echo "no class files"; exit 1; }
"$BT/d8" --release --min-api 21 --lib "$PLATFORM" \
  --output "$OUT/dex" \
  $(find "$OUT/classes" -name '*.class')
[ -f "$OUT/dex/classes.dex" ] || { echo "dex missing"; exit 1; }

echo "[5/6] package + zipalign"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
( cd "$OUT/dex" && zip -q -j "../unsigned.apk" classes.dex )
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

echo "[6/6] sign"
if [ ! -f keystore.jks ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -v -keystore keystore.jks -storepass darkclock \
    -alias darkclock -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=DarkClock, OU=Personal, O=Personal, L=GZ, C=CN" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks keystore.jks --ks-pass pass:darkclock --key-pass pass:darkclock \
  --v1-signing-enabled true --v2-signing-enabled true \
  --out "极黑时钟-v4.5.apk" "$OUT/aligned.apk"

"$BT/apksigner" verify --print-certs "极黑时钟-v4.5.apk" | head -3
echo "OK -> $(pwd)/极黑时钟-v4.5.apk"
ls -lh "极黑时钟-v4.5.apk"
