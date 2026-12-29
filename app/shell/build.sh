#!/usr/bin/env bash
# Builds app/shell/out/bloodycocoon.apk. Needs Blood, a JDK, and an Android SDK with the NDK, build-tools and a platform.
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:?set ANDROID_HOME to the Android SDK}"
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-$(ls -d "$sdk"/ndk/* | sort -V | tail -1)}"
tools="$(ls -d "$sdk"/build-tools/* | sort -V | tail -1)"
jar="$(ls -d "$sdk"/platforms/* | sort -V | tail -1)/android.jar"
export BUILD_TOOLS="$tools"
exe() { if [ -x "$tools/$1" ]; then "$tools/$@"; elif [ -f "$tools/$1.exe" ]; then local n="$1"; shift; "$tools/$n.exe" "$@"; else local n="$1"; shift; "$tools/$n.bat" "$@"; fi; }
rm -rf out/classes out/dex; mkdir -p out/classes out/dex out/lib/arm64-v8a

# The library takes longest, so the rest is made meanwhile.
(cd ../.. && blood build bloody.shell.main --emit cdylib --target android-arm64 -o app/shell/out/lib/arm64-v8a/libbloody.so) & library=$!

javac -nowarn --release 17 -cp "$jar" -d out/classes $(find java -name '*.java') 2>&1 | grep -v '^Note:' || true
exe d8 --release --min-api 28 --lib "$jar" --output out/dex $(find out/classes -name '*.class')

exe aapt2 compile --dir res -o out/res.zip
exe aapt2 link -o out/raw.apk -I "$jar" --manifest AndroidManifest.xml -A assets -0 so -0 ttf -0 wav out/res.zip

wait "$library"
strip="$(ls "$ANDROID_NDK_HOME"/toolchains/llvm/prebuilt/*/bin/llvm-strip* | head -1)"
"$strip" --strip-unneeded out/lib/arm64-v8a/libbloody.so

(cd out && cp dex/classes.dex . && jar -uf0M raw.apk classes.dex lib/arm64-v8a/libbloody.so)
exe zipalign -f -P 16 4 out/raw.apk out/aligned.apk

key="${KEYSTORE:-out/debug.keystore}"
[ -f "$key" ] || keytool -genkeypair -keystore "$key" -storepass android -alias debug -keyalg RSA -validity 10000 -dname "CN=Android Debug" >/dev/null 2>&1
exe apksigner sign --ks "$key" --ks-pass pass:"${KEYSTORE_PASS:-android}" --out out/bloodycocoon.apk out/aligned.apk
ls -l out/bloodycocoon.apk
