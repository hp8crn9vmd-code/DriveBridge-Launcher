#!/usr/bin/env bash
set -euo pipefail
umask 077
mkdir -p integrity-evidence app/src/androidTest/assets
scratch=$(mktemp -d)
trap 'rm -rf "$scratch"' EXIT
export DBL_STORE_PASSWORD=qa-temporary-password
export DBL_KEY_PASSWORD="$DBL_STORE_PASSWORD"
export DBL_KEY_ALIAS=qa
for key in same different; do
  keytool -genkeypair -keystore "$scratch/$key.p12" -storetype PKCS12 -storepass "$DBL_STORE_PASSWORD" -keypass "$DBL_KEY_PASSWORD" -alias qa -dname "CN=Ephemeral QA $key" -keyalg RSA -keysize 2048 -validity 2 -noprompt
done
export DBL_STORE_FILE="$scratch/same.p12"
./gradlew --no-daemon :app:assembleRelease -PqaCandidate
cp app/build/outputs/apk/release/app-release.apk app/src/androidTest/assets/good.apk
export DBL_STORE_FILE="$scratch/different.p12"
./gradlew --no-daemon :app:assembleRelease -PqaCandidate
cp app/build/outputs/apk/release/app-release.apk app/src/androidTest/assets/wrong.apk
export DBL_STORE_FILE="$scratch/same.p12"
./gradlew --no-daemon :app:assembleRelease
cp app/build/outputs/apk/release/app-release.apk integrity-evidence/installed.apk
cp integrity-evidence/installed.apk app/src/androidTest/assets/old.apk
python3 - <<'PY'
import struct,zipfile
from pathlib import Path
root=Path("app/src/androidTest/assets")
raw=bytearray((root/"good.apk").read_bytes())
with zipfile.ZipFile(root/"good.apk") as z:
    entry=z.getinfo("classes.dex")
    p=entry.header_offset
    assert raw[p:p+4]==b"PK\x03\x04"
    name,extra=struct.unpack_from("<HH",raw,p+26)
    offset=p+30+name+extra+entry.compress_size//2
    raw[offset]^=1
(root/"tampered.apk").write_bytes(raw)
PY
signer=$(find "$ANDROID_HOME/build-tools" -name apksigner -type f | sort -V | tail -1)
for name in good wrong old; do
  "$signer" verify --verbose --print-certs "app/src/androidTest/assets/$name.apk" > "integrity-evidence/$name-signature.txt"
done
if "$signer" verify app/src/androidTest/assets/tampered.apk > integrity-evidence/tampered-signature.txt 2>&1; then
  echo "Tampered fixture still verifies; refusing invalid test" >&2; exit 1
fi
./gradlew --no-daemon :app:assembleReleaseAndroidTest
testapk=$(find app/build/outputs/apk/androidTest -name '*.apk' -type f | head -1)
test -n "$testapk"
"$signer" sign --ks "$DBL_STORE_FILE" --ks-key-alias qa --ks-pass env:DBL_STORE_PASSWORD --key-pass env:DBL_KEY_PASSWORD --out integrity-evidence/probe.apk "$testapk"
"$signer" verify --verbose --print-certs integrity-evidence/probe.apk > integrity-evidence/probe-signature.txt
sha256sum app/src/androidTest/assets/*.apk > integrity-evidence/fixture-sha256.txt
