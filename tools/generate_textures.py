#!/usr/bin/env python3
"""Generates original Minecraft-scale pixel art textures for the Living Grimoire table overlay,
grimoire pages, and rune masks. Deterministic and zero third-party assets.

    python3 tools/generate_textures.py
    python3 tools/generate_textures.py --check
"""
import argparse
import os
import sys

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "immersive_enchanting", "textures", "table")


def make_table_overlay():
    """64x64 fitted obsidian rim, pale-gold cuts, shallow near cradle, dark inlay grooves and 3 socket bezels."""
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()

    # Outer dark obsidian rim bevel (subtle fitted overlay preserving vanilla red cloth center).
    for y in range(64):
        for x in range(64):
            border = min(x, y, 63 - x, 63 - y)
            if border < 4:
                shade = 18 + (border * 4) + ((x * 7 + y * 13) % 7)
                px[x, y] = (shade, shade - 4, shade + 6, 225)
            elif border == 4:
                px[x, y] = (14, 10, 20, 210)

    # Short pale-gold decorative rim cuts along the four edges.
    gold_hi = (224, 198, 134, 235)
    gold_lo = (164, 134, 78, 220)
    for offset in (8, 22, 36, 50):
        for k in range(6):
            px[offset + k, 2] = gold_hi if k % 2 == 0 else gold_lo
            px[offset + k, 61] = gold_hi if k % 2 == 0 else gold_lo
            px[2, offset + k] = gold_hi if k % 2 == 0 else gold_lo
            px[61, offset + k] = gold_hi if k % 2 == 0 else gold_lo

    # Quiet dark stone inlay field across the play center so colored runes and dark outlines read in daylight.
    for y in range(10, 44):
        for x in range(10, 50):
            grain = ((x * 17 + y * 31) % 9) - 4
            px[x, y] = (24 + grain, 18 + grain // 2, 28 + grain, 135)

    # Subtle carved track grooves (unlit dark channels).
    for gx in (15, 25, 35, 45):
        for y in range(11, 44):
            px[gx, y] = (12, 9, 16, 175)
            px[gx + 1, y] = (16, 12, 22, 145)

    # Shallow dark item cradle at the near edge (y = 44..58, x = 13..50).
    for y in range(44, 58):
        for x in range(13, 51):
            edge = min(x - 13, 50 - x, y - 44, 57 - y)
            if edge == 0:
                px[x, y] = (168, 140, 84, 225)
            elif edge == 1:
                px[x, y] = (34, 26, 38, 235)
            else:
                g = ((x * 11 + y * 5) % 5)
                px[x, y] = (15 + g, 12 + g, 20 + g, 235)

    # Three recessed lapis socket bezels along the right shoulder.
    sockets = [(53, 38), (55, 45), (53, 52)]
    for cx, cy in sockets:
        for dy in range(-3, 4):
            for dx in range(-3, 4):
                d = max(abs(dx), abs(dy))
                if d == 3 and (abs(dx) + abs(dy) < 6):
                    px[cx + dx, cy + dy] = (162, 138, 88, 235)
                elif d == 2:
                    px[cx + dx, cy + dy] = (28, 30, 44, 240)
                elif d <= 1:
                    px[cx + dx, cy + dy] = (12, 14, 24, 245)

    return img


def make_grimoire_pages():
    """128x64 open parchment pages with aged grain, gutter shadow, and inset page frames."""
    img = Image.new("RGBA", (128, 64), (226, 209, 170, 255))
    px = img.load()

    for y in range(64):
        for x in range(128):
            grain = ((x * 29 + y * 43 + (x ^ y) * 7) % 13) - 6
            # Spine gutter darkening at x = 60..67.
            gutter = abs(x - 63.5)
            shade = 0
            if gutter < 5:
                shade = int((5 - gutter) * 9)
            # Subtle parchment edge vignette.
            edge = min(x, y, 127 - x, 63 - y)
            if edge < 3:
                shade += (3 - edge) * 10
            r = max(0, min(255, 228 + grain - shade))
            g = max(0, min(255, 211 + grain - shade))
            b = max(0, min(255, 172 + grain - shade))
            px[x, y] = (r, g, b, 255)

    draw = ImageDraw.Draw(img)
    # Fine warm ink border on left and right pages.
    draw.rectangle([4, 4, 58, 59], outline=(138, 108, 72, 220))
    draw.rectangle([69, 4, 123, 59], outline=(138, 108, 72, 220))
    return img


def make_rune_atlas():
    """64x64 crisp white/alpha rune glyph masks (4 glyphs in 16x16 tiles, plus outline row)."""
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    white = (255, 255, 255, 255)
    dark = (20, 18, 28, 220)

    # Row 0 (y=0..15): solid filled runes with dark center cutouts (triangle, diamond, circle, 4-point star).
    draw.polygon([(8, 2), (14, 13), (2, 13)], fill=white)
    draw.rectangle([7, 8, 9, 10], fill=dark)

    draw.polygon([(24, 2), (30, 8), (24, 14), (18, 8)], fill=white)
    draw.rectangle([23, 7, 25, 9], fill=dark)

    draw.ellipse([34, 2, 46, 14], fill=white)
    draw.ellipse([38, 6, 42, 10], fill=dark)

    draw.polygon([(56, 1), (58, 6), (63, 8), (58, 10), (56, 15), (54, 10), (49, 8), (54, 6)], fill=white)
    draw.rectangle([55, 7, 57, 9], fill=dark)

    # Row 1 (y=16..31): open outlines for contact receptors.
    draw.polygon([(8, 18), (14, 29), (2, 29)], outline=white)
    draw.polygon([(24, 18), (30, 24), (24, 30), (18, 24)], outline=white)
    draw.ellipse([34, 18, 46, 30], outline=white)
    draw.polygon([(56, 17), (58, 22), (63, 24), (58, 26), (56, 31), (54, 26), (49, 24), (54, 22)], outline=white)

    return img


FILES = {
    "table_overlay.png": make_table_overlay,
    "grimoire_pages.png": make_grimoire_pages,
    "rune_atlas.png": make_rune_atlas,
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    if args.check:
        missing = [name for name in FILES if not os.path.exists(os.path.join(OUT, name))]
        for name in missing:
            print("missing", name)
        print(f"{len(FILES) - len(missing)}/{len(FILES)} textures present")
        return 1 if missing else 0
    os.makedirs(OUT, exist_ok=True)
    for name, fn in FILES.items():
        path = os.path.join(OUT, name)
        fn().save(path)
        print(f"wrote {os.path.relpath(path, ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
