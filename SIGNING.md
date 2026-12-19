# Android release signing

JoyfulNotes must keep using its existing Android signing identity so that APK updates install over existing copies and preserve app data. Do not generate a replacement key or change the alias/password during this migration.

## Required GitHub Actions secrets

Add these four **repository Actions secrets** in [JoyfulNote → Settings → Secrets and variables → Actions](https://github.com/JoyfulAs/JoyfulNote/settings/secrets/actions):

- `ANDROID_SIGNING_KEYSTORE_BASE64`: Base64 encoding of the existing `app/inkpdf.keystore` file.
- `ANDROID_SIGNING_STORE_PASSWORD`: the existing keystore password.
- `ANDROID_SIGNING_KEY_ALIAS`: the existing key alias.
- `ANDROID_SIGNING_KEY_PASSWORD`: the existing key password.

Do not paste any of these values into an issue, pull request, chat, workflow log, or committed file. The Gradle build decodes the keystore only into the ignored `app/build/secure-signing/` build directory.

To produce the Base64 value in a trusted local terminal (do not print it into a shared log):

- macOS/Linux: `base64 < app/inkpdf.keystore | tr -d '\\n'`
- PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("app/inkpdf.keystore"))`

Use the values already associated with the existing key. Use the exact alias and passwords from the existing signing configuration; verify them against the current keystore rather than changing them.

## Build behavior

When all four environment variables are present, Gradle signs the release APK with the existing key. When none are present, Gradle's release output is **unsigned** and must never be distributed or installed as an update. The workflow uses the separately debug-signed APK for fresh-install emulator testing, skips only the signed-upgrade compatibility portion, and blocks public releases. Supplying only some values is a configuration error. Debug builds use Android's standard debug key, not the release key. The debug APK cannot update an installation signed with the release key.

## Important history limitation

Removing `app/inkpdf.keystore` from the current source tree does not erase it from earlier Git commits. The key file and its previous hard-coded password remain retrievable from repository history until that history is deliberately rewritten. Because this is the signing identity used by existing installs, do **not** rotate it casually: a different key normally prevents existing installs from accepting updates. Treat repository access as sensitive until history cleanup and the release-secret migration are complete.
