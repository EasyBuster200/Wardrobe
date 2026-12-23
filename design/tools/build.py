#!/usr/bin/env python3
"""Single source for the design tokens and icons.

Writes tokens.json, tokens.js (read by preview.html), icons/*.xml (Android
vector drawables) and prints the contrast report. Usage:

    python3 design/tools/build.py [path-to-material-symbols/rounded]
"""
import json, pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent

# ---------------------------------------------------------------- colour
NEUTRALS = {
    "studio": {
        "light": dict(surface="#FAFAFA", surfaceContainerLowest="#FFFFFF", surfaceContainerLow="#F4F4F4",
                      surfaceContainer="#EFEFEF", surfaceContainerHigh="#E9E9E9", surfaceContainerHighest="#E3E3E3",
                      onSurface="#1B1B1B", onSurfaceVariant="#474747", outline="#737373", outlineVariant="#C8C8C8",
                      inverseSurface="#2F2F2F", inverseOnSurface="#F2F2F2", garmentMat="#D8D8D8"),
        "dark": dict(surface="#121212", surfaceContainerLowest="#0D0D0D", surfaceContainerLow="#1A1A1A",
                     surfaceContainer="#1F1F1F", surfaceContainerHigh="#292929", surfaceContainerHighest="#343434",
                     onSurface="#E7E7E7", onSurfaceVariant="#C4C4C4", outline="#909090", outlineVariant="#474747",
                     inverseSurface="#E7E7E7", inverseOnSurface="#2F2F2F", garmentMat="#505050"),
    },
    "linen": {
        "light": dict(surface="#FBF9F6", surfaceContainerLowest="#FFFFFF", surfaceContainerLow="#F6F3EE",
                      surfaceContainer="#F1EDE7", surfaceContainerHigh="#EBE7E0", surfaceContainerHighest="#E5E0D9",
                      onSurface="#1F1B16", onSurfaceVariant="#4C463D", outline="#7A7267", outlineVariant="#CFC7BA",
                      inverseSurface="#34302A", inverseOnSurface="#F6F0E8", garmentMat="#DCD6CC"),
        "dark": dict(surface="#15130F", surfaceContainerLowest="#0F0D0A", surfaceContainerLow="#1D1B17",
                     surfaceContainer="#221F1B", surfaceContainerHigh="#2C2925", surfaceContainerHighest="#37342F",
                     onSurface="#EAE4DB", onSurfaceVariant="#CCC4B8", outline="#968E82", outlineVariant="#4C463D",
                     inverseSurface="#EAE4DB", inverseOnSurface="#34302A", garmentMat="#545048"),
    },
}
ACCENTS = {
    "denim": {
        "light": dict(primary="#2A4C8F", onPrimary="#FFFFFF", primaryContainer="#D9E3F8", onPrimaryContainer="#0E2654",
                      inversePrimary="#AFC6F5"),
        "dark": dict(primary="#AFC6F5", onPrimary="#0E2654", primaryContainer="#28416F", onPrimaryContainer="#D9E3F8",
                     inversePrimary="#2A4C8F"),
    },
    "bottle": {
        "light": dict(primary="#1D6349", onPrimary="#FFFFFF", primaryContainer="#CDEBDD", onPrimaryContainer="#06301F",
                      inversePrimary="#8FD5B5"),
        "dark": dict(primary="#8FD5B5", onPrimary="#063323", primaryContainer="#1F4D3B", onPrimaryContainer="#CDEBDD",
                     inversePrimary="#1D6349"),
    },
    "plum": {
        "light": dict(primary="#7A2E5D", onPrimary="#FFFFFF", primaryContainer="#F6D9E8", onPrimaryContainer="#3D0B2A",
                      inversePrimary="#F0B0D2"),
        "dark": dict(primary="#F0B0D2", onPrimary="#47102F", primaryContainer="#63294D", onPrimaryContainer="#F6D9E8",
                     inversePrimary="#7A2E5D"),
    },
}
FIXED = {
    "light": dict(error="#B3261E", onError="#FFFFFF", errorContainer="#F9DEDC", onErrorContainer="#410E0B",
                  scrim="#000000", garmentHalo="#00000059", garmentRim="#00000024"),
    "dark": dict(error="#F2B8B5", onError="#601410", errorContainer="#8C1D18", onErrorContainer="#F9DEDC",
                 scrim="#000000", garmentHalo="#00000080", garmentRim="#FFFFFF4D"),
}
DEFAULT = ("studio", "denim")


def scheme(mood, accent, theme):
    c = {**NEUTRALS[mood][theme], **ACCENTS[accent][theme], **FIXED[theme]}
    c.update(background=c["surface"], onBackground=c["onSurface"],
             secondary=c["primary"], onSecondary=c["onPrimary"],
             secondaryContainer=c["primaryContainer"], onSecondaryContainer=c["onPrimaryContainer"],
             tertiary=c["primary"], onTertiary=c["onPrimary"])
    return c


def lum(h):
    def ch(v):
        v /= 255
        return v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4
    r, g, b = (ch(int(h[i:i + 2], 16)) for i in (1, 3, 5))
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def ratio(a, b):
    hi, lo = sorted((lum(a), lum(b)), reverse=True)
    return (hi + 0.05) / (lo + 0.05)


SURFACES = ["surface", "surfaceContainerLow", "surfaceContainer", "surfaceContainerHigh", "surfaceContainerHighest"]
PAIRS = [(f, b, 4.5) for f in ("onSurface", "onSurfaceVariant", "primary", "error") for b in SURFACES]
PAIRS += [("onPrimary", "primary", 4.5), ("onPrimaryContainer", "primaryContainer", 4.5),
          ("onError", "error", 4.5), ("onErrorContainer", "errorContainer", 4.5),
          ("inverseOnSurface", "inverseSurface", 4.5), ("inversePrimary", "inverseSurface", 4.5)]
PAIRS += [("outline", b, 3.0) for b in SURFACES[:4]]
PAIRS += [("primary", "garmentMat", 3.0)]  # selection frame and handles on the mat


def check():
    bad = []
    for mood in NEUTRALS:
        for accent in ACCENTS:
            for theme in ("light", "dark"):
                c = scheme(mood, accent, theme)
                for f, b, need in PAIRS:
                    r = ratio(c[f], c[b])
                    if r < need:
                        bad.append(f"{mood}/{accent}/{theme}: {f} on {b} = {r:.2f} (needs {need})")
    print(f"{len(PAIRS)} pairs x {len(NEUTRALS) * len(ACCENTS) * 2} schemes, {len(bad)} failing")
    print("\n".join(bad))
    print("Garment against mat (studio):")
    for theme in ("light", "dark"):
        mat = NEUTRALS["studio"][theme]["garmentMat"]
        for name, col in (("white", "#F7F7F5"), ("black", "#161616")):
            print(f"  {theme:5} {name}: {ratio(col, mat):.2f}:1")
    return not bad


# ---------------------------------------------------------------- the rest
BRIC, INST = "Bricolage Grotesque", "Instrument Sans"
TYPE = {  # M3 role: (family, sp, line sp, weight, tracking sp)
    "displaySmall": (BRIC, 36, 40, 700, -0.5), "headlineMedium": (BRIC, 28, 34, 700, -0.25),
    "headlineSmall": (BRIC, 24, 30, 600, 0), "titleLarge": (BRIC, 20, 26, 600, 0),
    "titleMedium": (INST, 16, 22, 600, 0), "titleSmall": (INST, 14, 20, 600, 0),
    "bodyLarge": (INST, 16, 24, 400, 0), "bodyMedium": (INST, 14, 20, 400, 0), "bodySmall": (INST, 12, 16, 400, 0.1),
    "labelLarge": (INST, 14, 20, 600, 0.1), "labelMedium": (INST, 12, 16, 600, 0.2), "labelSmall": (INST, 11, 16, 600, 0.2),
}
SPACING = dict(xs=4, sm=8, md=12, lg=16, xl=24, xxl=32, xxxl=48)
SHAPE = dict(extraSmall=4, small=8, medium=12, large=16, extraLarge=28, full=999)
ELEVATION = dict(level0=0, level1=1, level2=3, level3=6, level4=8)
MOTION = {
    "duration": dict(short=100, medium=250, long=400),
    "easing": dict(standard=[0.2, 0, 0, 1], enter=[0.05, 0.7, 0.1, 1], exit=[0.3, 0, 0.8, 0.15]),
}
SIZE = dict(touchTarget=48, icon=24, gridGutter=8, gridColumns=3, screenMargin=16, fab=56,
            buttonHeight=48, chipHeight=32, topBar=64, navBar=80, garmentInset=8, canvasAspect=0.75)

ICONS = ["checkroom", "style", "add", "photo_camera", "photo_library", "arrow_back", "close", "check", "edit",
         "delete", "content_copy", "settings", "upload_file", "download", "more_vert", "flip_to_front",
         "flip_to_back", "rotate_right", "zoom_in", "zoom_out", "warning", "error", "refresh", "wand_stars"]


def icons(src):
    out, js = ROOT / "icons", {}
    for name in ICONS:
        for suffix in ("", "-fill") if name in ("checkroom", "style") else ("",):
            svg = (pathlib.Path(src) / f"{name}{suffix}.svg").read_text()
            d = "".join(re.findall(r'<path d="([^"]+)"', svg))
            key = name + suffix.replace("-", "_")
            js[key] = d
            mirrored = '\n    android:autoMirrored="true"' if name == "arrow_back" else ""
            (out / f"ic_{key}.xml").write_text(
                f'''<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="960" android:viewportHeight="960"{mirrored}>
    <group android:translateY="960">
        <path android:fillColor="#FF000000" android:pathData="{d}"/>
    </group>
</vector>
''')
    return js


def main():
    js_file = ROOT / "tokens.js"
    if len(sys.argv) > 1:
        paths = icons(sys.argv[1])
    else:
        paths = json.loads(js_file.read_text().split("=", 1)[1].rstrip(";\n"))["icons"]
    tokens = {
        "color": {t: scheme(*DEFAULT, t) for t in ("light", "dark")},
        "type": {k: dict(zip(("family", "size", "lineHeight", "weight", "tracking"), v)) for k, v in TYPE.items()},
        "spacing": SPACING, "shape": SHAPE, "elevation": ELEVATION, "motion": MOTION, "size": SIZE,
    }
    (ROOT / "tokens.json").write_text(json.dumps(tokens, indent=2) + "\n")
    all_schemes = {m: {a: {t: scheme(m, a, t) for t in ("light", "dark")} for a in ACCENTS} for m in NEUTRALS}
    js_file.write_text("window.TOKENS=" + json.dumps({**tokens, "schemes": all_schemes, "icons": paths}) + ";\n")
    sys.exit(0 if check() else 1)


main()
