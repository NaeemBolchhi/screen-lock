#!/usr/bin/env bash
# Builds a signed release APK using only the JDK and the Android SDK tools.
# Usage: ANDROID_HOME=/path/to/sdk bash build.sh [build-number]
set -euo pipefail
cd "$(dirname "$0")"

NUMBER="${1:-1}"
VERSION="$(tr -d '[:space:]' < VERSION)"
OUT="build/ScreenLock-v${VERSION}-${NUMBER}-universal.apk"

SDK="${ANDROID_HOME:?Set ANDROID_HOME to your Android SDK folder}"
TOOLS="${BUILD_TOOLS:-$(ls -d "$SDK"/build-tools/* | sort -V | tail -n 1)}"
ANDROID_JAR="${ANDROID_JAR:-$(ls -d "$SDK"/platforms/android-[0-9]* | sort -V | tail -n 1)/android.jar}"

# Signing: your own key if all four variables are set, the public test key if none are.
set_count=0
for v in KEYSTORE_BASE64 KEYSTORE_PASSWORD KEY_ALIAS KEY_PASSWORD; do
  if [ -n "${!v:-}" ]; then set_count=$((set_count + 1)); fi
done
rm -rf build
mkdir -p build/classes build/dex
case "$set_count" in
  4)
    echo "Signing with your release key"
    KEYSTORE=build/release.keystore
    trap 'rm -f build/release.keystore' EXIT
    printf '%s' "$KEYSTORE_BASE64" | base64 --decode > "$KEYSTORE"
    ;;
  0)
    echo "::warning::No signing secrets found, signing with the public test key"
    KEYSTORE=keys/test.p12
    KEYSTORE_PASSWORD=android
    KEY_ALIAS=test
    KEY_PASSWORD=android
    ;;
  *)
    echo "::error::Only some signing secrets are set. Set all four, or none." >&2
    exit 1
    ;;
esac
export KEYSTORE_PASSWORD KEY_PASSWORD

# Resources and manifest
"$TOOLS/aapt2" compile --dir app/res -o build/res.zip
"$TOOLS/aapt2" link -o build/unaligned.apk -I "$ANDROID_JAR" \
  --manifest app/AndroidManifest.xml \
  --min-sdk-version 26 --target-sdk-version 34 \
  --version-code "$NUMBER" --version-name "$VERSION" \
  --java build/gen \
  build/res.zip

# Code
javac -nowarn -g:none -source 8 -target 8 -bootclasspath "$ANDROID_JAR" \
  -d build/classes $(find app/java build/gen -name '*.java')
# Resource IDs are already inlined, so the generated R classes can be dropped
find build/classes \( -name 'R.class' -o -name 'R$*.class' \) -delete
"$TOOLS/d8" --release --min-api 26 --lib "$ANDROID_JAR" \
  --output build/dex $(find build/classes -name '*.class')

zip -q -j -9 build/unaligned.apk build/dex/classes.dex

# Align and sign
"$TOOLS/zipalign" -f 4 build/unaligned.apk build/aligned.apk
"$TOOLS/apksigner" sign --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
  --ks-pass env:KEYSTORE_PASSWORD --key-pass env:KEY_PASSWORD \
  --v1-signing-enabled false --v4-signing-enabled false \
  --out "$OUT" build/aligned.apk
"$TOOLS/apksigner" verify "$OUT"
echo "Built $OUT ($(wc -c < "$OUT") bytes)"
