#!/usr/bin/env bash
set -euo pipefail

[[ $# == 2 ]] || { echo 'Usage: sign-demo.sh unsigned.apk signed.apk' >&2; exit 2; }
[[ -n "${DEMO_KEYSTORE_BASE64:-}" && -n "${DEMO_KEYSTORE_PASSWORD:-}" ]] ||
  { echo 'Missing Demo signing secrets' >&2; exit 1; }
[[ "${DEMO_SIGNING_CERT_SHA256:-}" =~ ^[[:xdigit:]]{64}$ ]] ||
  { echo 'Missing or invalid Demo certificate fingerprint' >&2; exit 1; }

umask 077
scratch="$(mktemp -d)"
trap 'rm -rf -- "$scratch"' EXIT
if ! printf '%s' "$DEMO_KEYSTORE_BASE64" | base64 --decode > "$scratch/demo.p12" 2>"$scratch/error"; then
  echo 'Invalid encoded Demo keystore' >&2
  exit 1
fi
unset DEMO_KEYSTORE_BASE64
tools="${ANDROID_HOME:?}/build-tools/35.0.0"
if ! "$tools/apksigner" sign --ks "$scratch/demo.p12" --ks-type PKCS12 --ks-key-alias parking-demo \
    --ks-pass env:DEMO_KEYSTORE_PASSWORD --key-pass env:DEMO_KEYSTORE_PASSWORD \
    --out "$scratch/signed.apk" "$1" >"$scratch/sign.log" 2>&1; then
  echo 'Demo signing failed. Check the PKCS12 credential and alias.' >&2
  exit 1
fi
unset DEMO_KEYSTORE_PASSWORD
report="$("$tools/apksigner" verify --verbose --print-certs "$scratch/signed.apk")"
[[ "$(sed -n 's/^Number of signers: //p' <<<"$report")" == 1 ]]
fingerprint="$(sed -n 's/^Signer #1 certificate SHA-256 digest: //p' <<<"$report")"
[[ "${fingerprint,,}" == "${DEMO_SIGNING_CERT_SHA256,,}" ]] ||
  { echo 'Demo signing certificate does not match the pinned fingerprint' >&2; exit 1; }
grep -Fqx 'Verified using v2 scheme (APK Signature Scheme v2): true' <<<"$report"
mv -- "$scratch/signed.apk" "$2"
