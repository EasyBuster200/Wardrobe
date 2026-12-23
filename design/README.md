# Wardrobe app design

A sideloaded Android app (Kotlin, Jetpack Compose, Material 3) that keeps a wardrobe of clothing photos and the outfits made from them. Nothing leaves the phone.

**Direction: the fitting-room mat.** The clothes are the only colourful thing on screen. Surfaces are pure neutrals, so garment colour is not shifted. Every cutout rests on the same grey mat with a soft edge, in light and dark. One accent marks what can be tapped.

## Files

| File | What it is |
| --- | --- |
| [spec.md](spec.md) | Foundations, components, screens, accessibility, Compose mapping |
| [tokens.json](tokens.json) | Colour, type, spacing, shape, elevation, motion, sizes (default choices) |
| [preview.html](preview.html) | Clickable preview; open in a browser from this folder |
| `fonts/` | Bricolage Grotesque and Instrument Sans variable TTFs, with OFL licences |
| `icons/` | Material Symbols Rounded as Android vector drawables, with licence |
| [tools/build.py](tools/build.py) | Source of the colour values; regenerates tokens and checks contrast |

After changing a token: `python3 design/tools/build.py` (add the path to the `rounded/` folder of `@material-symbols/svg-400` only when adding icons).

## Open decisions

| Decision | Recommendation | Alternatives |
| --- | --- | --- |
| Accent | Denim `#2A4C8F` | Bottle green `#1D6349`, Plum `#7A2E5D` |
| Surfaces | Studio (pure grey) | Linen (warm grey) |
| Theme | Follow the phone | Always light |
| Outfit building | Free canvas | Fixed top/bottom/shoes slots |

The plan these screens follow has not yet been confirmed.

## To settle before building

ML Kit's Subject Segmentation appears to ship only as a model that Google Play services downloads on first use ([docs](https://developers.google.com/ml-kit/vision/subject-segmentation/android), [installation paths](https://developers.google.com/ml-kit/tips/installation-paths)). A sideloaded offline app would then need Google Play services and one moment of connectivity. To be offline from the first launch, bundle a segmentation model in the APK instead and test its quality on real clothes. The screens are the same either way.
