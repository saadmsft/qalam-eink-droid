#!/usr/bin/env bash
set -euo pipefail

# Generates a local, gitignored Android release keystore and keystore.properties
# for signing all 5 QALAM E-Ink Suite APKs. Never commit signing/ or keystore.properties!

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SIGN_DIR="$ROOT_DIR/signing"
KEYSTORE="$SIGN_DIR/qalam-suite-release.keystore"
PROPS="$ROOT_DIR/keystore.properties"

mkdir -p "$SIGN_DIR"

if [ -f "$KEYSTORE" ]; then
  echo "Keystore already exists at $KEYSTORE"
  exit 0
fi

read -rsp "Enter keystore password (min 6 chars): " PASS
echo ""
ALIAS="qalam_suite"

keytool -genkeypair -v \
  -keystore "$KEYSTORE" \
  -alias "$ALIAS" \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -storepass "$PASS" \
  -keypass "$PASS" \
  -dname "CN=QALAM E-Ink Suite, OU=Open Source, O=QALAM, C=US"

cat > "$PROPS" <<EOF
storeFile=$KEYSTORE
storePassword=$PASS
keyAlias=$ALIAS
keyPassword=$PASS
EOF

chmod 600 "$PROPS" "$KEYSTORE"
echo "Created gitignored signing config at $PROPS"
