# Wardrobe app design

A sideloaded Android app (Kotlin, Jetpack Compose, Material 3) that keeps a wardrobe of clothing photos and the outfits made from them. Clothes and outfits never leave the phone.

**Direction: the fitting-room mat.** The clothes are the only colourful thing on screen. Surfaces are pure neutrals, so garment colour is not shifted. Every cutout rests on the same grey mat with a soft edge, in light and dark. One accent marks what can be tapped.

## Files

| File | What it is |
| --- | --- |
| [spec.md](spec.md) | Foundations, components, screens, accessibility, Compose mapping |
| [tokens.json](tokens.json) | Colour, type, spacing, shape, elevation, motion, sizes (default choices) |
| [preview.html](preview.html) | Clickable preview; open in a browser from this folder |
| `fonts/` | Bricolage Grotesque and Instrument Sans variable TTFs, with OFL licences |
| `icons/` | Material Symbols Rounded as Android vector drawables, with licence |
| [logo/](logo/README.md) | Logo and app icon: files, usage guide and their source |
| [tools/build.py](tools/build.py) | Source of the colour values; regenerates tokens and checks contrast |

After changing a token: `python3 design/tools/build.py` (add the path to the `rounded/` folder of `@material-symbols/svg-400` only when adding icons).

## Decisions

Confirmed by the user:

| Decision | Choice |
| --- | --- |
| Accent | Denim `#2A4C8F` |
| Surfaces | Studio (pure grey) |
| Theme | Follows the phone, with a switch in Settings |
| Outfit building | Free canvas |
| Background removal | Segmentation model bundled in the APK |

## App plan (confirmed)

- Native Android in Kotlin and Jetpack Compose, Android 8+, sideloaded. One user per phone.
- All data stays on the phone: Room database, images in private app storage. The internet is used only to check for and download app updates. Android always asks before installing: Play Protect blocked version 1.3.0, which tried to skip that.
- Add clothes from the system camera or gallery. The background is removed on the phone, with the original photo kept as a fallback. Category is required; colour, season and notes are optional.
- Wardrobe: photo grid filtered by category; edit and delete, with a warning if the item is in an outfit.
- Outfits: free canvas to drag, resize, rotate and layer pieces, then name and save; reopen, edit, duplicate or delete.
- Backup: export everything to one zip and restore from it.
- Added in 1.1: several photos in one go, fixing a cutout by hand, changing an item's photo, and finding clothes by colour, season and words.
- Added in 1.2: updates from inside the app.
- Added in 1.3: occasions and seasons for outfits, outfit pictures, outfits per item, a backup reminder, and keeping unfinished outfits.
- Added in 1.4: sub-categories, and categories you can change. Every item needs a sub-category, and every category has at least one.
- Out of scope: accounts and sync. Ideas for later are in [future features](../docs/future-features.md).

## Background removal

The model ships inside the APK, so it works offline from the first launch and does not rely on Google Play services. (ML Kit's Subject Segmentation was set aside because it appears to [download its model on first use](https://developers.google.com/ml-kit/vision/subject-segmentation/android).)

Still to do at the start of the build: pick the model by testing candidates on photos of real clothes, including white and black items. Check each for cutout quality, time per photo on the target phone, APK size and a licence that allows bundling. A small salient-object model such as U²-Net's lightweight variant is a reasonable first candidate. The screens are the same whichever model is chosen.
