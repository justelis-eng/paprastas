#!/bin/bash
# Builds both variants and writes paprastas.json (for the in-app updater) into ./release/
set -euo pipefail
cd "$(dirname "$0")"
bash build_paprastas.sh >/dev/null
NOSMS=1 bash build_paprastas.sh >/dev/null
mkdir -p release
cp Paprastas.apk Paprastas_be_SMS.apk release/
CODE=$(aapt dump badging release/Paprastas.apk | sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p")
NAME=$(aapt dump badging release/Paprastas.apk | sed -n "s/.*versionName='\([^']*\)'.*/\1/p")
cat > release/paprastas.json <<JSON
{
  "versionCode": $CODE,
  "versionName": "$NAME",
  "apk": "Paprastas_be_SMS.apk",
  "sha256": "$(sha256sum release/Paprastas_be_SMS.apk | cut -d' ' -f1)",
  "apkFull": "Paprastas.apk",
  "sha256Full": "$(sha256sum release/Paprastas.apk | cut -d' ' -f1)"
}
JSON
echo "Release $NAME ($CODE) ready in $(pwd)/release"
