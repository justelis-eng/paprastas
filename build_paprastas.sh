#!/bin/bash
# Usage: build_paprastas.sh            -> Paprastas.apk (full, with SMS reader)
#        NOSMS=1 build_paprastas.sh    -> Paprastas_be_SMS.apk (no READ_SMS, passes Play Protect sideload check)
set -euo pipefail
cd "$(dirname "$0")/paprastas"
SDK=/usr/lib/android-sdk/platforms/android-23/android.jar
OUT=../Paprastas.apk
rm -rf build && mkdir -p build/gen build/obj
MANIFEST=AndroidManifest.xml
if [ "${NOSMS:-0}" = "1" ]; then
    grep -Ev 'android.permission.(READ_SMS|SEND_SMS|RECEIVE_SMS)' AndroidManifest.xml > build/AndroidManifest.xml
    MANIFEST=build/AndroidManifest.xml
    OUT=../Paprastas_be_SMS.apk
fi

aapt package -f -m -J build/gen -M "$MANIFEST" -S res -A assets -I "$SDK" -F build/app.unaligned.apk

javac -encoding UTF-8 -nowarn -Xlint:-options -source 8 -target 8 -bootclasspath "$SDK" -d build/obj \
    $(find src build/gen -name '*.java')

dalvik-exchange --dex --min-sdk-version=26 --output=build/classes.dex build/obj
(cd build && aapt add -f app.unaligned.apk classes.dex >/dev/null)

zipalign -f -p 4 build/app.unaligned.apk build/app.aligned.apk
if [ ! -f ../paprastas.keystore ] && [ -n "${CI:-}" ]; then
    echo "ERROR: paprastas.keystore missing (set the KEYSTORE_B64 secret). Refusing to sign with a new key." >&2
    exit 1
fi
if [ ! -f ../paprastas.keystore ]; then
    keytool -genkeypair -keystore ../paprastas.keystore -storepass paprastas -keypass paprastas \
        -alias paprastas -keyalg RSA -keysize 2048 -validity 36500 -dname "CN=Paprastas" 2>/dev/null
fi
apksigner sign --ks ../paprastas.keystore --ks-pass pass:paprastas --key-pass pass:paprastas \
    --ks-key-alias paprastas --out "$OUT" build/app.aligned.apk
echo "Built $(cd .. && pwd)/$(basename "$OUT")"
