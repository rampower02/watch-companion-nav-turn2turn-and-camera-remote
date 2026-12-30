#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Used by GitHub to turn the two secrets into bip6.keystore. Prints what is wrong, never the secrets.
# Leaves the cleaned password in the file named by the first argument.
set -euo pipefail
cd "$(dirname "$0")"
umask 077
fail() { echo "::error::$1"; rm -f bip6.keystore; exit 1; }
[ -n "${KEYSTORE_BASE64:-}" ] || fail "The secret KEYSTORE_BASE64 is missing or empty."
[ -n "${KEYSTORE_PASS:-}" ] || fail "The secret KEYSTORE_PASS is missing or empty."

# Copying can add line breaks, spaces around the text, or invisible characters.
clean=$(printf %s "$KEYSTORE_PASS" | LC_ALL=C tr -cd ' -~' | sed 's/^ *//; s/ *$//')
[ -z "$clean" ] || echo "::add-mask::$clean"
[ "$clean" = "$KEYSTORE_PASS" ] || echo "::warning::KEYSTORE_PASS contains line breaks, outer spaces or special characters. They were ignored."

printf %s "$KEYSTORE_BASE64" | LC_ALL=C tr -cd 'A-Za-z0-9+/=' | base64 -d > bip6.keystore 2>/dev/null \
  || fail "KEYSTORE_BASE64 is not complete: copy the whole content of bip6.keystore.base64 again."
openssl asn1parse -inform DER -in bip6.keystore >/dev/null 2>&1 \
  || fail "KEYSTORE_BASE64 is not a key: copy the whole content of bip6.keystore.base64 again. Are the two secrets swapped?"
KEYSTORE_PASS=$clean openssl pkcs12 -in bip6.keystore -passin env:KEYSTORE_PASS -noout >/dev/null 2>&1 \
  || fail "The password does not open this key. The two secrets must come from the same run of new-key.sh: update both."
printf %s "$clean" > "$1"
echo "The key and the password match."
