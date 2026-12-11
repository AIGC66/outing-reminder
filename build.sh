#!/bin/bash
# 出门物品提醒 — 手工编译打包脚本（不用 Gradle：内存小，javac + d8 + aapt2）
# 用法：bash build.sh   （需 JDK 17 + Android SDK，见 README.md）
set -e
export LANG=C.UTF-8 LC_ALL=C.UTF-8
cd "$(dirname "$0")"

SDK="${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}"
BT="$SDK/build-tools/34.0.0"
PLATFORM_JAR="$SDK/platforms/android-34/android.jar"
AAPT2="$BT/aapt2"
D8="$BT/d8"
ZIPALIGN="$BT/zipalign"
APKSIGNER="$BT/apksigner"

for f in "$PLATFORM_JAR" "$AAPT2" "$D8" "$ZIPALIGN" "$APKSIGNER"; do
  [ -e "$f" ] || { echo "缺失: $f"; exit 1; }
done
command -v javac keytool >/dev/null || { echo "缺失 javac/keytool，请先装 JDK 17"; exit 1; }

PKG="com.nih.outingreminder"
OUT="$HOME/workspace/your_files/出门物品提醒.apk"
KEYSTORE="build/release.keystore"
STOREPASS="outing123"
KEYPASS="outing123"

rm -rf build/gen build/classes build/dex build/compiled.zip build/app-unsigned.apk build/app.apk build/app-aligned.apk
mkdir -p build/gen build/classes build/dex

echo "== 1/6 aapt2 compile 资源 =="
"$AAPT2" compile --dir res -o build/compiled.zip

echo "== 2/6 aapt2 link 生成 R.java 与未签名 APK =="
"$AAPT2" link -o build/app-unsigned.apk \
  --manifest AndroidManifest.xml \
  -I "$PLATFORM_JAR" \
  -R build/compiled.zip \
  --auto-add-overlay \
  --java build/gen

echo "== 3/6 javac 编译源码（含 R.java）=="
find src build/gen -name "*.java" > build/sources.txt
javac -encoding UTF-8 -source 8 -target 8 -nowarn \
  -classpath "$PLATFORM_JAR" \
  -d build/classes @build/sources.txt

echo "== 4/6 d8 生成 classes.dex =="
"$D8" --min-api 21 --lib "$PLATFORM_JAR" \
  --output build/dex $(find build/classes -name "*.class")

echo "== 5/6 打包 dex 进 APK 并 zipalign =="
cp build/app-unsigned.apk build/app.apk
cd build/dex && zip -q ../app.apk classes.dex && cd ../..
"$ZIPALIGN" -f 4 build/app.apk build/app-aligned.apk

echo "== 6/6 生成 keystore（如无）并签名 =="
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -noprompt -keystore "$KEYSTORE" -alias outing \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$STOREPASS" -keypass "$KEYPASS" \
    -dname "CN=nih, OU=outing-reminder, O=nih, C=CN"
fi
"$APKSIGNER" sign --ks "$KEYSTORE" --ks-pass "pass:$STOREPASS" \
  --key-pass "pass:$KEYPASS" --out "$OUT" build/app-aligned.apk
rm -f "$OUT.idsig"  # v4 签名附带文件，安装不需要

echo "== 验证 =="
"$APKSIGNER" verify --verbose "$OUT" | head -8
"$AAPT2" dump badging "$OUT" | grep -E "package:|sdkVersion|targetSdkVersion|application-label"
unzip -l "$OUT" | grep -E "classes.dex|AndroidManifest.xml|res/|resources.arsc"
ls -lh "$OUT"
echo "完成：$OUT"
