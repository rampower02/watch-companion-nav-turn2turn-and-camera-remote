#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Creates a new signing key and its password, and helps to save both on GitHub.
# Run it on your own computer: Ubuntu on Windows (WSL), Git Bash, macOS or Linux. Needs openssl.
set -euo pipefail
cd "$(dirname "$0")"
umask 077
command -v openssl >/dev/null || { echo "openssl is missing: sudo apt update && sudo apt install openssl"; exit 1; }
if [ -e bip6.keystore ]; then
  old="old-$(date +%Y%m%d-%H%M%S).keystore"
  mv bip6.keystore "$old"
  echo "The key that was here is now called $old."
fi
# Letters and digits only: nothing to mistype, and nothing the signing tool rejects.
KEYSTORE_PASS=${KEYSTORE_PASS:-$(openssl rand -hex 16)}
if printf %s "$KEYSTORE_PASS" | LC_ALL=C grep -q '[^ -~]'; then
  echo "Use only unaccented letters, digits and symbols like ! # % - _ in the password."; exit 1
fi
export KEYSTORE_PASS
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
printf '[req]\ndistinguished_name=dn\nprompt=no\n[dn]\nCN=Watch Companion\n' > "$tmp/req.cnf"
openssl req -x509 -newkey rsa:4096 -sha256 -days 10000 -nodes -config "$tmp/req.cnf" \
  -keyout "$tmp/key.pem" -out "$tmp/cert.pem" 2>/dev/null
openssl pkcs12 -export -name bip6 -inkey "$tmp/key.pem" -in "$tmp/cert.pem" -passout env:KEYSTORE_PASS -out bip6.keystore
openssl pkcs12 -in bip6.keystore -passin env:KEYSTORE_PASS -noout
openssl base64 -A -in bip6.keystore -out bip6.keystore.base64
printf %s "$KEYSTORE_PASS" > bip6.keystore.password.txt

copy() { # to the clipboard, where there is one
  if command -v clip.exe >/dev/null; then clip.exe < "$1"
  elif command -v pbcopy >/dev/null; then pbcopy < "$1"
  else return 1; fi 2>/dev/null
}
step() { # secret name, file
  echo
  if copy "$2"; then echo "$1 is copied. Paste it on GitHub as the secret $1 and save."
  else echo "Copy the content of android/$2 into the secret $1 and save."; fi
  if [ -t 0 ]; then read -r -p "Then press Enter here. " _; fi
}
echo "The new key is ready. Open your repository on GitHub:"
echo "Settings > Secrets and variables > Actions. Create or update these two secrets."
step KEYSTORE_BASE64 bip6.keystore.base64
step KEYSTORE_PASS bip6.keystore.password.txt
cat <<'T'

Now copy these two files somewhere safe, outside this folder. Without them you cannot update the app:
  android/bip6.keystore
  android/bip6.keystore.password.txt
Then delete the password file and bip6.keystore.base64 from this folder. Never commit or share them.
T
