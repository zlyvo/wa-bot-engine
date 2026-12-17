#!/usr/bin/env bash
set -euo pipefail
umask 077
: "${WA_BOT_SIGNING:?Set the private WA_BOT_SIGNING secret}"
WA_BOT_SIGNING="$(printf '%s' "$WA_BOT_SIGNING" | tr -d '[:space:]')"
[[ "$WA_BOT_SIGNING" == *:* ]] || exit 1
temp=$(mktemp -d)
trap 'rm -f "$temp/key.p12" "$temp/pass"; rmdir "$temp"' EXIT
printf '%s' "${WA_BOT_SIGNING%%:*}" > "$temp/pass"
printf '%s' "${WA_BOT_SIGNING#*:}" | base64 --decode > "$temp/key.p12"
unset WA_BOT_SIGNING
signer="$ANDROID_HOME/build-tools/35.0.0/apksigner"
"$signer" sign --ks "$temp/key.p12" --ks-pass "file:$temp/pass" --ks-key-alias wabot --out "$2" "$1"
cert=$("$signer" verify --print-certs "$2" | awk '/certificate SHA-256 digest:/ {print $NF}')
test "$cert" = e8c1b3924e0adc27d4bed800546fc2a5b6159e577df17a0503f77b03f45cab56
