#!/usr/bin/env bash
# Builds a signed release APK of O Dialer without Gradle / the Android SDK manager.
#
# Requirements (Debian/Ubuntu): sudo apt install aapt apksigner zipalign dalvik-exchange openjdk-17-jdk
# android.jar files are taken from $SDK_DIR (default: build/sdk) and downloaded from the
# public Reginer/aosp-android-jar mirror when missing.
#
# Usage:   scripts/build-apk.sh
# Env:     KEYSTORE, KS_PASS, KEY_ALIAS, KEY_PASS   (default: keystore/odialer-release.jks)
#          VERSION_CODE, VERSION_NAME
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APP="$ROOT/app/src/main"
OUT="$ROOT/build/apk"
SDK_DIR="${SDK_DIR:-$ROOT/build/sdk}"
PKG="com.kushal.odialer"
MIN_SDK=29
TARGET_SDK=35
VERSION_CODE="${VERSION_CODE:-2}"
VERSION_NAME="${VERSION_NAME:-1.1.0}"
KEYSTORE="${KEYSTORE:-$ROOT/keystore/odialer-release.jks}"
KS_PASS="${KS_PASS:-odialer123}"
KEY_ALIAS="${KEY_ALIAS:-odialer}"
KEY_PASS="${KEY_PASS:-$KS_PASS}"
DEST="${DEST:-$ROOT/release/ODialer-v$VERSION_NAME.apk}"

# aapt2 from Debian cannot parse the API 35 resource table, so resources link
# against API 34 while Java compiles against API 35.
RES_JAR="$SDK_DIR/android-34.jar"
API_JAR="$SDK_DIR/android-35.jar"
mkdir -p "$SDK_DIR"
for api in 34 35; do
  f="$SDK_DIR/android-$api.jar"
  if [ ! -s "$f" ]; then
    echo "Downloading android-$api.jar ..."
    curl -fL --retry 3 -o "$f" "https://raw.githubusercontent.com/Reginer/aosp-android-jar/main/android-$api/android.jar"
  fi
done

DX="$(command -v d8 || true)"
[ -z "$DX" ] && DX="$(command -v dalvik-exchange || command -v dx)"

rm -rf "$OUT"
mkdir -p "$OUT/res" "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "==> Preparing manifest"
sed "s#<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\">#<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"$PKG\">#" \
  "$APP/AndroidManifest.xml" > "$OUT/AndroidManifest.xml"

echo "==> Compiling resources"
aapt2 compile --dir "$APP/res" -o "$OUT/res/compiled.zip"

echo "==> Linking resources"
aapt2 link -I "$RES_JAR" \
  --manifest "$OUT/AndroidManifest.xml" \
  --min-sdk-version $MIN_SDK --target-sdk-version $TARGET_SDK \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --java "$OUT/gen" --auto-add-overlay \
  -o "$OUT/base.apk" "$OUT/res/compiled.zip"

echo "==> Compiling Java"
find "$APP/java" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -nowarn -encoding UTF-8 -source 8 -target 8 -Xlint:-options \
  -bootclasspath "$API_JAR" -classpath "$API_JAR" \
  -d "$OUT/classes" @"$OUT/sources.txt"

echo "==> Dexing"
if [ "$(basename "$DX")" = "d8" ]; then
  "$DX" --release --min-api $MIN_SDK --lib "$API_JAR" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
else
  "$DX" --dex --min-sdk-version=26 --output="$OUT/dex/classes.dex" "$OUT/classes"
fi

echo "==> Packaging"
cp "$OUT/base.apk" "$OUT/unaligned.apk"
(cd "$OUT/dex" && zip -q -X "$OUT/unaligned.apk" classes*.dex)
zipalign -f -p 4 "$OUT/unaligned.apk" "$OUT/aligned.apk"

echo "==> Signing"
mkdir -p "$(dirname "$DEST")"
apksigner sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --ks-key-alias "$KEY_ALIAS" --key-pass "pass:$KEY_PASS" \
  --min-sdk-version $MIN_SDK --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false \
  --out "$DEST" "$OUT/aligned.apk"
apksigner verify "$DEST"
echo "Built $DEST"
