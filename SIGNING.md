# Android release signing

This repository signs release APKs with its own key, kept only in GitHub Actions secrets. The key file is not in the repository and never was.

Every release must use the same key. Android refuses to update an installed app whose signature differs, so if the key is lost, everyone has to uninstall (losing app data) and reinstall. Keep a copy of the keystore file somewhere private, outside GitHub.

## Secrets (Settings > Secrets and variables > Actions)
- `ANDROID_SIGNING_KEYSTORE_BASE64`: Base64 of the keystore file.
- `ANDROID_SIGNING_STORE_PASSWORD`: the keystore password.
- `ANDROID_SIGNING_KEY_ALIAS`: the key alias.
- `ANDROID_SIGNING_KEY_PASSWORD`: the key password.

Never paste these into an issue, pull request, chat, workflow log or committed file.

## Build behavior
With all four secrets present the release APK is signed with the key. With none present the release output is unsigned and cannot be installed; the workflow then needs `allow_unsigned` and the debug APK is used for testing. Supplying only some values is an error. Debug APKs use a throwaway debug key, so they can never update a release install.

## Publishing
Run Actions > Build APK with `publish` ticked, on `main`. A release is created only if the emulator test passes. The in-app "Check for updates" reads the newest release of this repository.
