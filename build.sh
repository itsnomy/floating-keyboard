#!/usr/bin/env bash
# Build Floating Keyboard APK (Termux or Linux/CI with Android build-tools)
# Requires: aapt2, javac, dx|d8, python3, apksigner, keytool
set -euo pipefail
cd "$(dirname "$0")"

APP_ID="com.sis.flkb"
NAME="FloatingKeyboard-1.4"
OUT="$PWD/$NAME.apk"
KS="keystore.jks"
KS_PASS="vanta2026"
ALIAS="vanta"

echo "[1/6] resources"
rm -rf build && mkdir -p build/gen build/classes build/dex
aapt2 compile --dir res -o build/res.zip
aapt2 link \
  -o build/base.apk \
  -I android.jar \
  --manifest AndroidManifest.xml \
  --java build/gen \
  --min-sdk-version 24 \
  --target-sdk-version 34 \
  --version-code 5 --version-name 1.4 \
  --auto-add-overlay \
  build/res.zip

echo "[2/6] java"
javac -source 8 -target 8 -bootclasspath android.jar -encoding UTF-8 \
  -d build/classes \
  build/gen/"${APP_ID//.//}"/R.java \
  src/"${APP_ID//.//}"/Theme.java \
  src/"${APP_ID//.//}"/Prefs.java \
  src/"${APP_ID//.//}"/VoiceCommands.java \
  src/"${APP_ID//.//}"/VoiceAssistant.java \
  src/"${APP_ID//.//}"/TypeAccessibilityService.java \
  src/"${APP_ID//.//}"/FloatingKeyboardService.java \
  src/"${APP_ID//.//}"/SettingsActivity.java 2>&1 | grep -v "bootstrap class path" || true

echo "[3/6] dex"
if command -v dx >/dev/null 2>&1; then
  dx --dex --min-sdk-version=24 --output=build/classes.dex build/classes
elif command -v d8 >/dev/null 2>&1; then
  d8 --min-api 24 --output build/ $(find build/classes -type f -name '*.class')
else
  echo "error: neither dx nor d8 found" >&2
  exit 1
fi
ls -lh build/classes.dex | awk '{print "      "$5" classes.dex"}'

echo "[4/6] package"
python3 repack.py build/base.apk "build/classes.dex:classes.dex" build/unaligned.apk

echo "[5/6] sign"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -alias "$ALIAS" \
    -storepass "$KS_PASS" -keypass "$KS_PASS" \
    -keyalg RSA -keysize 2048 -validity 10950 \
    -dname "CN=VANTA, OU=Bench, O=Floating Keyboard, L=Lahore, C=PK" >/dev/null 2>&1
fi
apksigner sign --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$OUT" build/unaligned.apk

echo "[6/6] verify"
apksigner verify --verbose --print-certs "$OUT" | head -10
echo
ls -lh "$OUT" | awk '{print "APK: "$9"  "$5}'
