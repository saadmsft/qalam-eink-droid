#!/usr/bin/env bash
set -euo pipefail

# Builds a Universal (Apple Silicon arm64 + Intel x86_64) native macOS QALAM.app
# bundling the Warm Yellowish E-Ink Studio web app and packages a clean drag-to-Applications .dmg.

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
BUILD_DIR="$SCRIPT_DIR/build"
APP_BUNDLE="$BUILD_DIR/QALAM.app"
DMG_STAGE="$BUILD_DIR/dmg-stage"
VERSION="1.0.0"
DMG_OUT="$BUILD_DIR/QALAM-EInk-v${VERSION}-macOS-Universal.dmg"

rm -rf "$BUILD_DIR"
mkdir -p "$APP_BUNDLE/Contents/MacOS" "$APP_BUNDLE/Contents/Resources/webapp" "$DMG_STAGE"

SDK_PATH="$(xcrun --show-sdk-path --sdk macosx)"
echo "Using macOS SDK: $SDK_PATH"

echo "1/5 Compiling Swift arm64 slice..."
swiftc -O \
  -target arm64-apple-macosx13.0 \
  -sdk "$SDK_PATH" \
  -framework Cocoa -framework WebKit -framework UniformTypeIdentifiers \
  "$SCRIPT_DIR/Sources/main.swift" \
  -o "$BUILD_DIR/QALAM-arm64"

echo "2/5 Compiling Swift x86_64 slice..."
swiftc -O \
  -target x86_64-apple-macosx13.0 \
  -sdk "$SDK_PATH" \
  -framework Cocoa -framework WebKit -framework UniformTypeIdentifiers \
  "$SCRIPT_DIR/Sources/main.swift" \
  -o "$BUILD_DIR/QALAM-x86_64"

echo "3/5 Creating Universal Binary via lipo..."
lipo -create "$BUILD_DIR/QALAM-arm64" "$BUILD_DIR/QALAM-x86_64" -output "$APP_BUNDLE/Contents/MacOS/QALAM"
chmod +x "$APP_BUNDLE/Contents/MacOS/QALAM"
lipo -info "$APP_BUNDLE/Contents/MacOS/QALAM"

echo "4/5 Bundling Warm E-Ink Studio assets & generating QALAM.icns..."
cp "$SCRIPT_DIR/Info.plist" "$APP_BUNDLE/Contents/Info.plist"
cp -R "$ROOT_DIR/docs/app/"* "$APP_BUNDLE/Contents/Resources/webapp/"
python3 "$SCRIPT_DIR/make_icon.py" "$APP_BUNDLE/Contents/Resources/QALAM.icns"

# Clean ad-hoc signature so macOS launches cleanly
codesign --force --deep --sign - "$APP_BUNDLE"
codesign --verify --deep --strict "$APP_BUNDLE"

echo "5/5 Packaging compressed Universal DMG..."
cp -R "$APP_BUNDLE" "$DMG_STAGE/QALAM.app"
ln -s /Applications "$DMG_STAGE/Applications"
cat > "$DMG_STAGE/README-INSTALL.txt" <<'EOF'
QALAM E-Ink Studio for macOS (Universal: Apple Silicon & Intel)
===============================================================

1. Drag QALAM.app into the Applications folder.
2. Open QALAM from Applications (first launch on unsigned community build:
   Right-click QALAM.app -> Open -> Open).
3. All Margin Notes, Tadabbur reflections, and Paper reviews save natively to:
   ~/Documents/QalamVault/
4. Drop any EPUB, MOBI, PDF, FB2, HTML, Markdown, or TXT book onto the KITAB tab!
EOF

hdiutil create \
  -volname "QALAM E-Ink Studio" \
  -srcfolder "$DMG_STAGE" \
  -ov \
  -format UDZO \
  -imagekey zlib-level=9 \
  "$DMG_OUT"

echo ""
echo "DONE! Built Universal macOS DMG:"
ls -lh "$DMG_OUT"
