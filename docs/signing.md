# Signing key

Android only installs an update over an app if both are signed with the same key. Create it once,
keep a copy somewhere safe, and give it to GitHub as two secrets. Never commit it.

**If you lose the key or password, later versions can't update the app.** You would have to
uninstall it (export a backup first) and install again.

## 1. Create the key

On a computer with Java (Android Studio includes `keytool`, in its `jbr/bin` folder):

    keytool -genkeypair -keystore wardrobe.p12 -storetype PKCS12 -alias wardrobe \
      -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Wardrobe"

It asks for a password twice. Use a long one, letters and digits, and save it in a password manager.
The alias must be `wardrobe`.

## 2. Turn the key file into text

macOS:

    base64 -i wardrobe.p12 | pbcopy

Linux:

    base64 -w0 wardrobe.p12

Windows (PowerShell):

    [Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\wardrobe.p12")) | Set-Clipboard

## 3. Add the secrets

On GitHub, open the repository, then **Settings > Secrets and variables > Actions >
New repository secret**. Add both:

| Name | Value |
| --- | --- |
| `SIGNING_KEYSTORE_BASE64` | the text from step 2 |
| `SIGNING_PASSWORD` | the password from step 1 |

Keep `wardrobe.p12` and the password backed up.

## 4. Publish

Open **Actions**, choose the latest **Build and release** run and **Re-run all jobs**.
The APK appears under **Releases**.

## Later releases

Raise `VERSION_NAME` in `version.properties` and push to `main`. Phones with version 1.2 or later tell their owner about the update.

The app reads the releases of the repository named by `UPDATE_REPOSITORY` in `app/build.gradle.kts`, without
signing in. **That repository must be public**, or phones will never see an update.
