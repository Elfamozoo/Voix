#!/bin/bash
# Manual APK build (no Gradle: Java has no direct network egress in this VM).
# Pipeline: aapt2 -> javac -> d8 -> zip -> zipalign -> apksigner.
set -euo pipefail
cd "$(dirname "$0")"
source "$HOME/workspace/tools/tinyasr-env.sh"
BT="$ANDROID_HOME/build-tools/35.0.1"
ANDROID_JAR="$ANDROID_HOME/platforms/android-35/android.jar"
BUILD=build
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"

echo "== native JNI =="
mkdir -p "$BUILD/lib/arm64-v8a"
CLANG="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android26-clang++"
"$CLANG" -O2 -fPIC -shared -std=c++17 -static-libstdc++ -I../vendor/tinyasr/include \
  -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" \
  jni/voix_jni.cpp ../vendor/tinyasr/target/aarch64-linux-android/release/libtinyasr.a \
  -o "$BUILD/lib/arm64-v8a/libvoix.so" -llog -landroid -ldl -lm

echo "== aapt2 compile/link =="
"$BT/aapt2" compile --dir res -o "$BUILD/res.zip"
"$BT/aapt2" link -o "$BUILD/voix-base.apk" -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml -A assets -0 gz \
  --java "$BUILD/gen" "$BUILD/res.zip"

echo "== javac =="
find src "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
javac -encoding UTF-8 -source 17 -target 17 -cp "$ANDROID_JAR" -d "$BUILD/classes" @"$BUILD/sources.txt"

echo "== d8 =="
"$BT/d8" --release --lib "$ANDROID_JAR" --output "$BUILD/dex" \
  $(find "$BUILD/classes" -name '*.class')

echo "== package =="
cp "$BUILD/voix-base.apk" "$BUILD/voix-unsigned.apk"
(cd "$BUILD/dex" && zip -q ../voix-unsigned.apk classes.dex)
(cd "$BUILD" && zip -q voix-unsigned.apk lib/arm64-v8a/libvoix.so)
"$BT/zipalign" -f -p 4 "$BUILD/voix-unsigned.apk" "$BUILD/voix-aligned.apk"

echo "== sign =="
KEYSTORE="$BUILD/voix-debug.keystore"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -keystore "$KEYSTORE" -storepass voixvoix -keypass voixvoix \
    -alias voix -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Voix, O=Illyes, C=FR" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:voixvoix --key-pass pass:voixvoix \
  --out "$BUILD/Voix.apk" "$BUILD/voix-aligned.apk"
"$BT/apksigner" verify --verbose "$BUILD/Voix.apk" | head -5
ls -lh "$BUILD/Voix.apk"
