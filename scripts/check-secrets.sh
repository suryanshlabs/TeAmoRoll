#!/usr/bin/env bash
# Fail when tracked files contain tokens, private keys, keystore blobs or email addresses.
set -euo pipefail

cd "$(git rev-parse --show-toplevel)"
FILES=$(git ls-files | grep -v -E '^(scripts/check-secrets\.sh|extensions/datasets/)' || true)
FAILED=0

scan() {
  local label="$1"
  local pattern="$2"
  local hits
  hits=$(grep -nIE "$pattern" $FILES 2>/dev/null || true)
  if [ -n "$hits" ]; then
    echo "SECRET CHECK FAILED ($label):"
    echo "$hits"
    FAILED=1
  fi
}

scan "GitHub personal token" 'ghp_[A-Za-z0-9]{20,}'
scan "GitHub fine-grained token" 'github_pat_[A-Za-z0-9_]{20,}'
scan "Private key block" 'BEGIN (RSA |EC |DSA |OPENSSH )?PRIVATE KEY'
scan "Keystore password assignment" 'TEAMO_KEYSTORE_PASSWORD[[:space:]]*=[[:space:]]*[^ $]'
scan "Keystore base64 blob" 'TEAMO_KEYSTORE_BASE64[[:space:]]*=[[:space:]]*[A-Za-z0-9+/]{40,}'

KEYSTORES=$(git ls-files | grep -iE '\.(jks|keystore|p12|pfx)$' || true)
if [ -n "$KEYSTORES" ]; then
  echo "SECRET CHECK FAILED (keystore file tracked):"
  echo "$KEYSTORES"
  FAILED=1
fi

# Email addresses are personal data. noreply addresses and the debug-only
# placeholder are allowed.
EMAIL_HITS=$(grep -nIE '[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}' $FILES 2>/dev/null \
  | grep -vE 'noreply@|users\.noreply\.github\.com' || true)
if [ -n "$EMAIL_HITS" ]; then
  echo "SECRET CHECK FAILED (email address in tracked file):"
  echo "$EMAIL_HITS"
  FAILED=1
fi

if [ "$FAILED" -ne 0 ]; then
  exit 1
fi
echo "Secret check passed: no tokens, private keys, keystores or email addresses in tracked files."
