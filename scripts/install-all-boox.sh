#!/usr/bin/env bash
set -euo pipefail

# Installs all 5 QALAM E-Ink Suite APKs onto a connected Boox Go 7 (or any Android 8+ E-Ink device) via ADB.
# Usage: ./scripts/install-all-boox.sh [release|debug]

VARIANT="${1:-release}"
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

if ! command -v adb >/dev/null 2>&1; then
  echo "Error: adb not found in PATH. Install Android Platform Tools first."
  exit 1
fi

DEVICE_COUNT="$(adb devices | awk 'NR>1 && $2=="device" {count++} END {print count+0}')"
if [ "$DEVICE_COUNT" -eq 0 ]; then
  echo "No authorized Android/Boox device found over ADB."
  echo "On your Boox Go 7: Settings -> System Settings -> Enable USB Debugging, connect USB-C, and accept the RSA prompt."
  exit 1
fi

echo "Connected device(s):"
adb devices -l

APPS=("app-qalam" "app-astrolb" "app-bayan" "app-waraq" "app-kitab" "app-mihrab")
for app in "${APPS[@]}"; do
  APK="$ROOT_DIR/$app/build/outputs/apk/$VARIANT/$app-$VARIANT.apk"
  if [ ! -f "$APK" ]; then
    echo "Missing APK: $APK (run ./gradlew assemble${VARIANT^} first)"
    exit 1
  fi
  echo "-> Installing $app ($VARIANT)..."
  adb install -r "$APK"
done

echo ""
echo "All 5 QALAM E-Ink Suite apps installed cleanly!"
echo "Recommended Boox Go 7 E-Ink Center settings: Refresh Mode = Regal/Normal; Side Buttons = Page Turn or Volume."
