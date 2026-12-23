#!/usr/bin/env python3
"""Source of the Wardrobe logo. Writes the SVGs in svg/ and the Android icon foreground.

Needs fonttools (pip install fonttools) to outline the name. Run: python3 design/logo/build.py
"""
from math import sqrt
from pathlib import Path

from fontTools.misc.transform import Transform
from fontTools.pens.boundsPen import BoundsPen
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
COLOURS = {"denim": "#2A4C8F", "black": "#000000", "white": "#FFFFFF"}
C, S = 0.5, sqrt(3) / 2  # cos and sin of 60 degrees: every diagonal in the mark


def num(v):
    return f"{v:.2f}".rstrip("0").rstrip(".")


def mark(h, r, t=(1, 0, 0), arm=116, valley=104):
    """Outline of the hanging W.

    h: half the line thickness. r: radius of both hook curves, which are equal circles.
    arm: length of an outer stroke. valley: distance between the two feet.
    t: scale, then x and y offset. The central peak sits at (0, 0) before t is applied.
    """
    k, ox, oy = t
    P = lambda x, y: f"{num(x * k + ox)} {num(y * k + oy)}"
    A = lambda rad, large, sweep, x, y: f"A{num(rad * k)} {num(rad * k)} 0 {large} {sweep} {P(x, y)}"
    foot = valley / 2, valley / 2 / C * S
    end = foot[0] + arm * C, foot[1] - arm * S
    ox2, oy2 = h * S, h * C              # offset across a diagonal stroke
    notch = foot[1] - h / C              # inside corner above each foot
    peak_y = -h / C                      # upper edge of the inner strokes at x = 0
    join = peak_y + h * S / C            # where the stem meets them
    # Lower hook curve ends on the stem, centred at (r, sy). It meets the upper curve at 60 degrees.
    sy = join - 0.6 * h
    cy = sy - 2 * r * S                  # centre of the upper hook curve, at x = 0
    big, small = r + h, r - h
    d = [
        "M" + P(-big, cy),
        A(big, 1, 1, big * C, cy + big * S),
        A(small, 0, 0, h, sy),
        "L" + P(h, join),
        "L" + P(foot[0], notch),
        "L" + P(end[0] - ox2, end[1] - oy2),
        A(h, 0, 1, end[0] + ox2, end[1] + oy2),
        "L" + P(foot[0] + ox2, foot[1] + oy2),
        A(h, 0, 1, foot[0] - ox2, foot[1] + oy2),
        "L" + P(0, h / C),
        "L" + P(-foot[0] + ox2, foot[1] + oy2),
        A(h, 0, 1, -foot[0] - ox2, foot[1] + oy2),
        "L" + P(-end[0] - ox2, end[1] + oy2),
        A(h, 0, 1, -end[0] + ox2, end[1] - oy2),
        "L" + P(-foot[0], notch),
        "L" + P(-h, join),
        "L" + P(-h, sy),
        A(big, 0, 1, small * C, cy + small * S),
        A(small, 1, 0, -small, cy),
        A(h, 0, 1, -big, cy),
        "Z",
    ]
    box = (-end[0] - h, cy - big, end[0] + h, foot[1] + h)
    return " ".join(d), box


REGULAR = dict(h=12, r=27)
REVERSED = dict(h=11.25, r=27)           # white on dark looks heavier, so it is drawn thinner
SMALL = dict(h=15, r=32, arm=112)        # 24 px and below: thicker, with a more open hook


def centred(spec, size, scale):
    """The mark with its bounding box centred on a size x size canvas."""
    _, b = mark(**spec)
    return mark(**spec, t=(scale, size / 2 - scale * (b[0] + b[2]) / 2, size / 2 - scale * (b[1] + b[3]) / 2))[0]


def font():
    f = TTFont(ROOT / "design/fonts/bricolage_grotesque.ttf")
    return instantiateVariableFont(f, {"opsz": 48, "wght": 600, "wdth": 100})


FONT = font()
GLYPHS, CMAP = FONT.getGlyphSet(), FONT.getBestCmap()
KERN = {"W": -5, "d": -1}                # tightening after a letter, at a cap height of 104


def name(cap, x, base):
    """'Wardrobe' as outlines, with its ink starting at x. Returns the path and its right edge."""
    k = cap / FONT["OS/2"].sCapHeight
    pen, box = SVGPathPen(GLYPHS, ntos=num), BoundsPen(GLYPHS)
    left = BoundsPen(GLYPHS)
    GLYPHS[CMAP[ord("W")]].draw(left)
    x -= left.bounds[0] * k
    for ch in "Wardrobe":
        g = GLYPHS[CMAP[ord(ch)]]
        t = Transform(k, 0, 0, -k, x, base)
        g.draw(TransformPen(pen, t))
        g.draw(TransformPen(box, t))
        x += g.width * k + KERN.get(ch, 0) * cap / 104
    return pen.getCommands(), box.bounds[2]


def svg(file, w, h, *paths):
    for colour, value in COLOURS.items():
        body = "".join(f'\n  <path fill="{value}" d="{p(colour) if callable(p) else p}"/>' for p in paths)
        (HERE / "svg" / f"{file}-{colour}.svg").write_text(
            f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {num(w)} {num(h)}" width="{num(w)}" height="{num(h)}"'
            f' role="img">\n  <title>Wardrobe</title>{body}\n</svg>\n')


def main():
    (HERE / "svg").mkdir(exist_ok=True)
    spec = lambda c: REVERSED if c == "white" else REGULAR
    svg("wardrobe-symbol", 256, 256, lambda c: centred(spec(c), 256, 1))
    svg("wardrobe-symbol-small", 256, 256, lambda c: centred(SMALL, 256, 1))

    # Side by side: the W and the name stand on the same baseline.
    _, b = mark(**REGULAR)
    pad, gap, cap = 8, 40, 104
    base = pad - b[1] + b[3]
    d, right = name(cap, pad + b[2] - b[0] + gap, base)
    svg("wardrobe-horizontal", right + pad, base + pad,
        lambda c: mark(**spec(c), t=(1, pad - b[0], pad - b[1]))[0], d)

    # Stacked: the symbol is centred over the name.
    cap = 76
    _, right = name(cap, pad, 0)
    width = right + pad
    base = pad + b[3] - b[1] + 40 + cap
    d, _ = name(cap, pad, base)
    svg("wardrobe-stacked", width, base + pad,
        lambda c: mark(**spec(c), t=(1, width / 2, pad - b[1]))[0], d)

    d, right = name(104, pad, pad + 108)
    svg("wardrobe-name", right + pad, 104 + 4 + 2 * pad, d)

    # Web: a browser-tab icon that turns white on dark tabs, and two tiles.
    web = HERE / "web"
    web.mkdir(exist_ok=True)
    head = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256" role="img">\n  <title>Wardrobe</title>\n'
    denim = COLOURS["denim"]
    (web / "favicon.svg").write_text(
        head + f'  <style>path{{fill:{denim}}}@media (prefers-color-scheme:dark){{path{{fill:#fff}}}}</style>\n'
        f'  <path d="{centred(SMALL, 256, 1)}"/>\n</svg>\n')
    for file, radius, scale in (("tile-rounded", 56, 0.64), ("tile-square", 0, 0.64), ("tile-maskable", 0, 0.54)):
        (web / f"{file}.svg").write_text(
            head + f'  <rect width="256" height="256" rx="{radius}" fill="{denim}"/>\n'
            f'  <path fill="#FFFFFF" d="{centred(REVERSED, 256, scale)}"/>\n</svg>\n')

    # Android adaptive icon: 108 dp canvas, everything inside the 66 dp safe circle.
    icon = centred(REVERSED, 108, 0.18)
    (ROOT / "app/src/main/res/drawable/ic_launcher_foreground.xml").write_text(
        '<!-- The hanging W. Written by design/logo/build.py -->\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="108dp" android:height="108dp"\n'
        '    android:viewportWidth="108" android:viewportHeight="108">\n'
        f'    <path android:fillColor="#FFFFFFFF" android:pathData="{icon}"/>\n</vector>\n')

    # The symbol inside the app, for light and dark surfaces.
    for colour in ("denim", "white"):
        (ROOT / f"app/src/main/res/drawable/logo_symbol_{colour}.xml").write_text(
            '<!-- The hanging W. Written by design/logo/build.py -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="96dp" android:height="96dp"\n'
            '    android:viewportWidth="256" android:viewportHeight="256">\n'
            f'    <path android:fillColor="{COLOURS[colour]}" android:pathData="{centred(spec(colour), 256, 1)}"/>\n</vector>\n')


if __name__ == "__main__":
    main()
