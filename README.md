# Wardrobe

A sideloaded Android app (8.0+) that keeps photos of your clothes and the outfits you make from them.
Your clothes and outfits stay on the phone. The app uses the internet only to look for new versions of itself.

- Install: download the APK from this repository's Releases on your phone and open it.
- Update: the app offers new versions itself (or Settings > Check for updates), from version 1.2 on
- Releases and signing: [docs/signing.md](docs/signing.md)
- Design: [design/README.md](design/README.md)
- Build: `./gradlew testDebugUnitTest assembleDebug` (needs the Android SDK)

Background removal uses [U²-Net](https://github.com/xuebinqin/U-2-Net) (small variant, Apache 2.0),
taken from the [rembg](https://github.com/danielgatis/rembg/releases/tag/v0.0.0) release `u2netp.onnx`.
