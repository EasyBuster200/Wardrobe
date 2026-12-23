# Wardrobe logo

The W of Wardrobe is the hanger: its middle peak grows into the hook. See it all in [board.png](board.png).

## Which file to use

| For | File |
| --- | --- |
| Most places | `wardrobe-horizontal` |
| Narrow or square spaces | `wardrobe-stacked` |
| Where the name is already next to it | `wardrobe-symbol` |
| Symbol at 24 px or smaller | `wardrobe-symbol-small` (thicker, with a more open hook) |
| The name alone | `wardrobe-name` |
| A website | everything in `web/`; `head-snippet.html` has the tags |

SVGs are in `svg/`. PNGs of the first three are in `png/`, with transparent backgrounds.

## Colour

| File ending | Colour | Use on |
| --- | --- | --- |
| `-denim` | `#2A4C8F` (RGB 42, 76, 143) | White and light grey |
| `-white` | `#FFFFFF` | Denim, dark grey and black |
| `-black` | `#000000` | One-colour printing on light paper |

Denim on the app's dark background has a contrast of only 2.3:1, so use white there. The white symbol is drawn slightly thinner because white on dark looks heavier; don't recolour the denim file to get it.

## Space and size

- Keep empty space around the logo equal to the width of the hook.
- Smallest sizes: horizontal 100 px wide, stacked 64 px wide, symbol 16 px.

## Please don't

- Stretch, rotate or outline it, or add shadows or gradients.
- Use other colours, or put it on a busy photo.
- Retype the name in a font. Its letters are Bricolage Grotesque with adjusted spacing, saved as shapes.

## Changing it

`build.py` is the source. It writes `svg/`, the SVGs in `web/` the app icon (`app/src/main/res/drawable/ic_launcher_foreground.xml`) and the symbol shown inside the app (`logo_symbol_denim.xml` and `logo_symbol_white.xml`, next to it). Then `export.js` writes the PNGs and `favicon.ico`.

```
pip install fonttools
python3 design/logo/build.py
node design/logo/export.js   # needs Playwright with Chromium
```

Android's themed icons reuse the same drawing and colour it to match the wallpaper.

The first round of ideas is in `concepts/`. The logo has not been checked against existing trademarks.
