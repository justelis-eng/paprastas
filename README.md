# Paprastas

Simple Android home screen (launcher) for an elderly user: big tiles, forgiving touch handling,
Lithuanian labels, hidden helper screen (tap the clock 7 times).

## Releases and updates
Every push to `main` builds both variants on GitHub Actions and publishes a release
(if `versionCode` in `paprastas/AndroidManifest.xml` is new):

- `Paprastas.apk` – full build (with SMS reader)
- `Paprastas_be_SMS.apk` – no SMS reader (installs normally, Play Protect friendly)
- `paprastas.json` – version info used by the in-app updater

Phones with "Update source" set to this repository update themselves.

## Signing key
Releases are signed with the key from the `KEYSTORE_B64` Actions secret.
**Never commit the keystore.** Keep a backup: without the same key, phones can't update.
