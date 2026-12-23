<h1>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="design/logo/svg/wardrobe-horizontal-white.svg">
    <img src="design/logo/svg/wardrobe-horizontal-denim.svg" width="360" alt="Wardrobe">
  </picture>
</h1>

An Android app for keeping photos of your clothes and putting outfits together from them.
It removes the background from each photo on the phone itself. There is no account, and your clothes are never uploaded.

<p>
  <img src="docs/images/wardrobe.png" width="250" alt="The wardrobe: a grid of clothes with their backgrounds removed, and category filters above">
  <img src="docs/images/outfit.png" width="250" alt="An outfit canvas with a striped jumper, jeans and a trainer arranged on it">
  <img src="docs/images/cutout.png" width="250" alt="Fixing a cutout with an erase and restore brush">
</p>

*Shown with drawn example clothes.*

## What it does

- **Add clothes** from the camera or gallery, up to 50 photos at a time. The background is removed for you.
- **Fix a cutout** by erasing or restoring parts with a brush, or keep the original photo.
- **Sort clothes** into categories and sub-categories, and change those to suit your wardrobe.
- **Find clothes** by category, colour, season or words in your notes.
- **Build outfits** on a free canvas: drag, resize, rotate and layer pieces, then save them with occasions and seasons to find them by.
- **Share an outfit** as a picture, or save it to your gallery.
- **Back up** everything to one zip file, and restore from it. The app reminds you when it has been a month.
- **Update** from inside the app.

## Install

You need Android 8.0 or later. The app isn't on Google Play.

1. On your phone, open the [latest release](https://github.com/EasyBuster200/wardrobe/releases/latest) and download the `.apk` file.
2. Open the file. If Android asks, allow your browser to install apps.
3. Later versions are offered in the app: tap **Update** and confirm when Android asks. The first time, Android wants you to allow Wardrobe to install apps. You can also look under **Settings > Check for updates**.

To update from a version before 1.3.1, download the new APK the same way and install it over the old app. Your wardrobe is kept.

Your clothes and outfits exist only on your phone, so export a backup now and then under **Settings > Backup and restore**.
Uninstalling the app deletes them.

## Privacy

The app uses the internet only to ask GitHub whether there is a new version, and to download it.
Pictures leave the phone only when you share or back them up yourself. The app collects nothing, and has no ads or tracking.

## Build it yourself

You need JDK 17 or later and the Android SDK (platform 36).

```sh
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # no phone or emulator needed
```

A build of your own is signed with a different key, so it can't be installed over a released version. Uninstall that one first, after exporting a backup.
If you publish a fork, change `applicationId` and `UPDATE_REPOSITORY` in [`app/build.gradle.kts`](app/build.gradle.kts), so that it looks for updates in your own repository.

It is written in Kotlin with Jetpack Compose. The code is in `app/src/main/java/io/github/easybuster200/wardrobe`:

| Folder | What is in it |
| --- | --- |
| `data` | Database, settings, backups and filters |
| `image` | Reading photos and removing backgrounds |
| `ui` | Screens |
| `update` | Finding, downloading and checking new versions |

More: [design](design/README.md), [releases and signing](docs/signing.md) and [future features](docs/future-features.md).

## Licence

Wardrobe is under the [MIT licence](LICENSE). It includes work by others, under their own licences:

| Work | Used for | Licence |
| --- | --- | --- |
| [U²-Net](https://github.com/xuebinqin/U-2-Net), small model, from [rembg](https://github.com/danielgatis/rembg/releases/tag/v0.0.0) | Removing backgrounds | Apache 2.0 |
| [ONNX Runtime](https://github.com/microsoft/onnxruntime) | Running that model | MIT |
| [Material Symbols](https://github.com/google/material-design-icons) | Icons | [Apache 2.0](design/icons/LICENSE) |
| [Bricolage Grotesque](https://github.com/ateliertriay/bricolage) | Headings | [OFL 1.1](design/fonts/OFL-bricolage.txt) |
| [Instrument Sans](https://github.com/Instrument/instrument-sans) | Text | [OFL 1.1](design/fonts/OFL-instrument.txt) |
