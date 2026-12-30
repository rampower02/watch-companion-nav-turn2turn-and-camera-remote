#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Creates a new signing key. Run it on your own computer (macOS, Linux, or Git Bash on Windows; needs openssl).
# Choose a long password and keep both somewhere safe: without them you cannot update the app.
set -euo pipefail
cd "$(dirname "$0")"
umask 077
[ ! -e bip6.keystore ] || { echo "bip6.keystore already exists: move it somewhere safe first."; exit 1; }
if [ -z "${KEYSTORE_PASS:-}" ]; then
  read -r -s -p "New password (at least 12 characters): " KEYSTORE_PASS; echo
  read -r -s -p "Again: " again; echo
  [ "$KEYSTORE_PASS" = "$again" ] || { echo "The passwords differ."; exit 1; }
fi
[ "${#KEYSTORE_PASS}" -ge 12 ] || { echo "Too short."; exit 1; }
# Android's signing tool rejects anything else, such as accented letters.
if printf %s "$KEYSTORE_PASS" | LC_ALL=C grep -q '[^ -~]'; then
  echo "Use only unaccented letters, digits and symbols like ! # % - _ (no à, é, €, £)."; exit 1
fi
export KEYSTORE_PASS
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
printf '[req]\ndistinguished_name=dn\nprompt=no\n[dn]\nCN=Watch Companion\n' > "$tmp/req.cnf"
openssl req -x509 -newkey rsa:4096 -sha256 -days 10000 -nodes -config "$tmp/req.cnf" \
  -keyout "$tmp/key.pem" -out "$tmp/cert.pem" 2>/dev/null
openssl pkcs12 -export -name bip6 -inkey "$tmp/key.pem" -in "$tmp/cert.pem" -passout env:KEYSTORE_PASS -out bip6.keystore
openssl base64 -A -in bip6.keystore -out bip6.keystore.base64
cat <<'T'
Created android/bip6.keystore. Back it up, with its password, outside this folder.

To let GitHub build signed releases, add two repository secrets
(Settings > Secrets and variables > Actions):
  KEYSTORE_BASE64   the content of android/bip6.keystore.base64
  KEYSTORE_PASS     the password
Then delete bip6.keystore.base64. Never commit either file.
T
