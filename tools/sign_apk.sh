#!/usr/bin/env bash
set -euo pipefail
umask 077
export PATH="${ANDROID_HOME:?}/build-tools/35.0.0:$PATH"
mode=${1:-debug}
apk=app/build/outputs/apk/release/app-release-unsigned.apk
manifest=app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml
python3 tools/check_privacy.py "$manifest" "$apk"
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
keystore="$work/signing.jks"
case "$mode" in
  debug)
    export STORE_PASSWORD=android KEY_PASSWORD=android KEY_ALIAS=androiddebugkey
    keytool -genkeypair -keystore "$keystore" -storetype JKS -alias "$KEY_ALIAS" \
      -storepass:env STORE_PASSWORD -keypass:env KEY_PASSWORD -keyalg RSA -keysize 3072 \
      -validity 3650 -dname "CN=Android Debug,O=Android,C=US" -noprompt
    expected=$(keytool -exportcert -keystore "$keystore" -storepass:env STORE_PASSWORD \
      -alias "$KEY_ALIAS" | sha256sum | cut -d' ' -f1)
    ;;
  release)
    : "${STORE_PASSWORD:?}" "${KEY_PASSWORD:?}" "${KEY_ALIAS:?}" "${CERT_SHA256:?}"
    printf '%s' "${KEYSTORE_BASE64:?}" | base64 --decode > "$keystore"
    unset KEYSTORE_BASE64
    expected=$CERT_SHA256
    ;;
  *) echo "Use debug or release" >&2; exit 2 ;;
esac
name="Expressive-Offline-$mode.apk"
apksigner sign --ks "$keystore" --ks-key-alias "$KEY_ALIAS" --ks-pass env:STORE_PASSWORD \
  --key-pass env:KEY_PASSWORD --out "$work/$name" "$apk"
unset STORE_PASSWORD KEY_PASSWORD KEY_ALIAS
python3 tools/verify_apk.py "$work/$name" "$expected"
python3 tools/check_privacy.py "$manifest" "$work/$name"
mkdir -p dist
cp "$work/$name" "dist/$name"
(cd dist && sha256sum "$name" > "$name.sha256" && sha256sum -c "$name.sha256")
