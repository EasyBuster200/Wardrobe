# Design spec

Units are dp, type is sp. Values live in [tokens.json](tokens.json); this file says how to use them.

## Colour

Token names are Material 3 `ColorScheme` roles. Extra tokens go in a `WardrobeColors` holder.

| Token | Use |
| --- | --- |
| `surface` | Screen background |
| `surfaceContainerLow` / `surfaceContainer` / `surfaceContainerHigh` | Sheets / navigation bar, cards, tool bar / dialogs |
| `onSurface`, `onSurfaceVariant` | Text, secondary text |
| `primary` | Buttons, FAB, filter count, selection frame, progress. Never decoration |
| `secondaryContainer` | Selected chip and navigation item |
| `error`, `errorContainer` | Destructive confirm, failure cards |
| `garmentMat` | Behind every garment: tiles, detail, canvas, thumbnails |
| `garmentHalo` | Soft shadow following the cutout's shape |
| `garmentRim` | 1dp edge following the cutout's shape (stronger in dark) |

**No dynamic colour.** Wallpaper-tinted surfaces would change how clothes look.

### Light and dark garments

Against the mat, a white garment has only 1.3:1 in light theme and a black one 2.2:1 in dark theme. No single mat colour is strong for both, so the edge does the rest:

- When a cutout is saved, pre-render its edge mask with `Bitmap.extractAlpha` and a `BlurMaskFilter` (software bitmap; works from API 26).
- Draw order: halo (mask tinted `garmentHalo`, offset 2dp down, 4dp blur), rim (1dp, `garmentRim`), cutout.
- Never tint, filter or dim the garment itself.
- A garment the same grey as the mat relies on the edge alone. Check this with real photos on a device.

Original photos kept without background removal are centre-cropped to fill the tile, with no halo.

## Theme

Settings offers three choices: **Follow phone** (default), **Light**, **Dark**. The choice is saved on the phone (DataStore), applies at once, and drives the status and navigation bar icon colour too. On API 31+ also pass it to `UiModeManager.setApplicationNightMode`, so the splash screen matches.

## Type

Bricolage Grotesque for `display*`, `headline*`, `titleLarge`. Instrument Sans for the rest. Both are variable TTFs in `res/font`, weights set with `FontVariation` (API 26+). Sentence case everywhere. Text scales with the system font size; no fixed-height text containers.

| Role | Used for |
| --- | --- |
| `headlineMedium` | Top-level screen titles |
| `titleLarge` | Titles of pushed screens |
| `headlineSmall` | Empty states, dialog titles |
| `bodyLarge` | Empty-state text, sheet rows |
| `bodyMedium` | Dialog and card text |
| `labelLarge` | Buttons, chips |
| `labelMedium` | Navigation labels |

## Spacing, shape, elevation

- 4dp base: 4, 8, 12, 16, 24, 32, 48. Screen margin 16, grid gutter 8.
- Space shows grouping: less inside a group than between groups. A title sits 8 above its chips or swatches, groups are 24 apart. Swatches line up with the margin by their circle, not their touch target.
- Shape: chips and fields 8, tiles 12, FAB, cards, canvas and large previews 16, sheets and dialogs 28, buttons full.
- Elevation is mostly tonal (surface containers). Shadow only for the FAB (level 3), a piece being dragged (level 3), sheets and dialogs (Material defaults).

## Icons

Material Symbols Rounded, weight 400, 24dp, from `icons/`. Filled variant only for the selected navigation item. Icon-only buttons always have a `contentDescription`.

## Motion

| Moment | Motion |
| --- | --- |
| Background removed (the one showpiece) | Original background fades out, garment scales 1 to 1.06 to 1. About 900ms, once |
| Pick up a piece on the canvas | Scale to 1.04, halo deepens, 100ms |
| Open an item from the grid | Shared-element transition of the cutout, 250ms |
| Sheets, dialogs, snackbars, navigation | Material 3 defaults |

Easing: standard `(0.2, 0, 0, 1)`, enter `(0.05, 0.7, 0.1, 1)`, exit `(0.3, 0, 0.8, 0.15)`. When the system's "Remove animations" is on (animator duration scale 0), show end states directly.

## Components

| Component | Compose | Notes |
| --- | --- | --- |
| Top bar | `TopAppBar` | 64dp. Settings icon on top-level screens opens Settings |
| Navigation | `NavigationBar` | Two items: Wardrobe, Outfits |
| Add | `ExtendedFloatingActionButton` | Collapses to icon on scroll. Grid has 88dp bottom padding |
| Category filter | `LazyRow` of `FilterChip` | Single choice, starts on All. Selected shows a check, not colour alone |
| Garment tile | custom | 3:4, mat, 8dp inset, radius 12. Three columns, `Adaptive(104.dp)` |
| Outfit card | custom | 3:4 canvas render, name below in `titleSmall`, two columns. Tap opens; long press or overflow for edit, duplicate, delete |
| Buttons | `Button`, `OutlinedButton`, `TextButton` | 48dp high. One filled button per screen or dialog |
| Text field | `OutlinedTextField` | Notes, outfit name |
| Colour swatch | custom | 32dp circle in 48dp target, ring when selected, announced by colour name. Wraps if needed |
| Season | `FilterChip` in `FlowRow` | Multiple choice |
| Theme choice | `RadioButton` rows | Whole 56dp row is the target (`selectable`) |
| Dialog | `AlertDialog` | Destructive confirm uses `error` |
| Snackbar | `SnackbarHost` | Undo for deleting an outfit |

## Screens

| Screen | Normal | Empty | Loading | Error |
| --- | --- | --- | --- | --- |
| Wardrobe | Chips, grid, FAB | "No clothes yet", take photo or choose from gallery. Empty filter: "No shoes yet" and Add clothes | Bare mat tiles until thumbnails decode; no spinner | Unreadable image: tile with warning icon, tap to replace or delete |
| Add | Bottom sheet: camera, gallery | | "Removing the background", progress, Keep original photo | Failure card, Retake or Use photo. Storage full: "Not enough space to save. Free some and try again." keeps the form |
| Item details | Preview, category and sub-category (required, new ones can be made on the spot), colour, season, notes, Save | | | Save disabled until a sub-category is picked, and while a new name is typed but not added |
| Adding several | "Item 2 of 12", Skip, Save and next. The next two photos are prepared in the background | | | As Add. Closing asks "Stop adding?" |
| Fix cutout | Photo with erased parts as a 25% ghost, Erase or Restore, brush size, undo, two-finger zoom, Done | | Progress circle | "Nothing is left. Restore part of the garment first." Leaving with changes: "Discard changes?" |
| Search and filter | Search and Filter icons on Wardrobe. Search looks in category, colour and notes, ignoring accents. Filter sheet: colours and seasons, several of each, with a live count | "Nothing matches", Show all clothes | | |
| Backup reminder | Card above the category filter: "Time for a backup", Later or Back up. Shown when something was added since a backup (or first item) over 30 days old. Later hides it for 7 days | | | |
| Finding outfits | Search and Filter as on Wardrobe. Words also match the clothes in the outfit, and stay when switching tabs. Filter sheet: occasions and seasons | "Nothing matches", Show all outfits | | |
| Outfits with this | On Item: a row of its outfits, then New outfit with this, which opens the canvas with the piece on it | Only the button | | |
| Outfit picture | Share picture or Save picture in an outfit's menu. 1080 x 1440 PNG on the light mat. Saving needs Android 10 | | | "Couldn't make the picture. Try again." |
| Category filter | A row of categories. Choosing one replaces the row by an arrow chip with its name (back to all), All, and its sub-categories. One choice at a time. The phone's Back button leads back too. The same in the outfit canvas's clothes sheet | "No boots yet" | | |
| Categories | From Settings. Rows with counts; the menu has Rename, Move up, Move down, Delete. Tapping a category opens its sub-categories | | | Deleting one with clothes asks where to move them. The last one can't be deleted |
| Update | Over Wardrobe, Outfits and Settings only. "Update available", Later or Update. "Allow updates" first if Android needs it. Then Android's install screen. Later asks again after a day | Settings: "You have the latest version" | Download progress with Cancel | "Update not installed" with the reason: Later, Try again or Open release page. The daily check fails silently |
| Item | Large cutout, facts, edit, delete | | | Delete dialog names the outfits that lose it |
| Outfit canvas | Canvas, tool bar, wardrobe strip | Hint on canvas: "Tap clothes below to add them" | | Leaving with changes: "Discard changes?" |
| Outfits | Grid, New outfit | "No outfits yet". With no clothes either, button reads Add clothes | As Wardrobe | |
| Settings | Theme choice, Backup and restore row | | | |
| Backup | Export card, Restore card | | Determinate progress with count; Back asks before cancelling | "Couldn't restore that file... Nothing on this phone has changed." Export failure: "Couldn't save the backup. Choose another location." |

Restore always confirms with counts from both sides. Restore must be all-or-nothing so the error text stays true. After export: snackbar "Backup saved".

The preview draws the main states. The screens added in 1.1, empty filter, unreadable image, storage full, canvas hint, discard dialog and export failure are specified here only.

### Outfit canvas

- Fixed 3:4 canvas. Store each piece as centre x and y (fraction of canvas), width (fraction of canvas width), rotation and z, so outfits look the same on any screen.
- Tap in the strip adds a piece at the centre, on top. The "+" opens the full wardrobe with category filter.
- Drag to move; pinch to resize and rotate; corner handles (16dp visible, 48dp target) resize.
- Tool bar acts on the selected piece: forward, back, smaller, larger, rotate 15 degrees, remove.
- When a cutout is cropped differently, its pieces are moved and resized so the garment stays where it was.
- Save asks for a name, pre-filled "Outfit 1", and optional occasions and seasons.
- Unsaved work is kept if Android closes the app in the background.

## Accessibility

- Text at least 4.5:1, outlines and selection at least 3:1. `tools/build.py` checks this in both themes.
- Touch targets at least 48dp, including chips (32dp visual) and handles.
- Garments are announced by category, colour and notes, for example "Tops, brown, wool jumper".
- Canvas pieces expose TalkBack custom actions: move left, right, up, down, and every tool bar action.
- Painting on a cutout needs sight and touch. Retaking the photo and keeping the original are the alternatives.
- No meaning by colour alone.

## Compose mapping

```kotlin
@Composable
fun WardrobeTheme(mode: ThemeMode = ThemeMode.System, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val colors = if (dark) DarkColors else LightColors          // darkColorScheme / lightColorScheme from tokens.json
    val extra = if (dark) DarkGarment else LightGarment         // garmentMat, garmentHalo, garmentRim
    CompositionLocalProvider(LocalGarmentColors provides extra) {
        MaterialTheme(colorScheme = colors, typography = WardrobeType, shapes = WardrobeShapes, content = content)
    }
}
```

`tokens.json` alpha colours are `#RRGGBBAA`; Compose's `Color(0x...)` wants `0xAARRGGBB`.
