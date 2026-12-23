# Wardrobe

A sideloaded Android app (8.0+) that keeps photos of your clothes and the outfits you make from them.
Everything stays on the phone: the app has no internet permission.

- Install: download the APK from this repository's Releases on your phone and open it.
- Releases and signing: [docs/signing.md](docs/signing.md)
- Design: [design/README.md](design/README.md)
- Future features: [docs/future-features.md](docs/future-features.md)
- Build: `./gradlew testDebugUnitTest assembleDebug` (needs the Android SDK)

Background removal uses [U²-Net](https://github.com/xuebinqin/U-2-Net) (small variant, Apache 2.0),
taken from the [rembg](https://github.com/danielgatis/rembg/releases/tag/v0.0.0) release `u2netp.onnx`.
