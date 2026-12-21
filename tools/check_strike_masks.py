"""Verify the production smoke screenshots. Run with the instance directory and Pillow."""
import json
import sys
from pathlib import Path

from PIL import Image

root = Path(sys.argv[1])
data = json.loads((root / "smoketest/smoketest-result.json").read_text())
if not data["pass"]:
    raise SystemExit("Smoke run incomplete")
checks = data["checks"]


def frame(name):
    with Image.open(root / "screenshots" / f"smoketest_{name}.png") as image:
        return image.convert("RGB")


reference = frame("mask_empty")
frames = {name: frame(name) for name in (
    "mask_sword", "mask_glint", "mask_large", "mask_oversized", "contact_1499", "contact_1500", "contact_1501")}
scale = checks["gui_scale"]
for lane, color in enumerate(("75c5ff", "ffc443", "4fddba", "f49ac7")):
    rgb = tuple(bytes.fromhex(color))
    x, y = checks[f"strike_{lane}"]
    if abs(checks[f"key_{lane}"][0] - x) * scale > 1:
        raise SystemExit(f"Lane {lane}: key not centered")
    cx, cy, radius = round(x * scale), round(y * scale), round(12 * scale)
    # Measure the actual rendered white edges independently of the layout diagnostics.
    key_y = round(checks[f"key_{lane}"][1] * scale)
    edges = [i for i in range(cx - radius, cx + radius + 1)
             if frames["mask_glint"].getpixel((i, key_y)) == (255, 255, 255)]
    if len(edges) < 2 * scale or abs((edges[0] + edges[-1] + 1) / 2 - cx) > 1:
        raise SystemExit(f"Lane {lane}: rendered keycap misaligned")
    mask = [(i, j) for j in range(cy - radius, cy + radius)
            for i in range(cx - radius, cx + radius) if reference.getpixel((i, j)) == rgb]
    if len(mask) < 20 * scale ** 2:
        raise SystemExit(f"Lane {lane}: insufficient visible rim in the reference")
    for name, image in frames.items():
        missing = sum(image.getpixel(point) != rgb for point in mask)
        if missing:
            raise SystemExit(f"{name} lane {lane}: lost {missing}/{len(mask)} opaque rim pixels")
    print(f"Lane {lane + 1} at ({cx}, {cy}): {len(mask)} rim pixels retained in all {len(frames)} frames, key at {(edges[0] + edges[-1] + 1) / 2:g}")

# Locate the sides at strike height, then verify the whole border, independent of translated text width.
white = (255, 255, 255)
last_x, strike_y = checks["strike_3"]
for grade in ("perfect", "good", "graze", "miss", "chord", "mixed"):
    image = frame("live_" + grade)
    for row in range(2 if grade == "mixed" else 1):
        top = round((strike_y - 7 + row * 16) * scale)
        bottom = top + round(15 * scale) - 1
        y = (top + bottom) // 2
        sides = [x for x in range(round((last_x + 12) * scale), image.width) if image.getpixel((x, y)) == white]
        if len(sides) != 2 * scale:
            raise SystemExit(f"{grade} row {row}: missing white notice edges")
        left, right = sides[0], sides[-1]
        if (any(image.getpixel((x, y)) != white for y in (top, bottom) for x in range(left, right + 1))
                or any(image.getpixel((x, y)) != white for x in (left, right) for y in range(top, bottom + 1))):
            raise SystemExit(f"{grade} row {row}: incomplete white notice border")
print("White notice borders retained for all grades and both mixed chord rows")
