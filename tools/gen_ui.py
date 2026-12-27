# /// script
# dependencies = ["numpy", "pillow"]
# ///
"""Sprites of the mod's interface (textures/gui/sprites): panel, launch button, map arrow. Drawn here from noise and
bevels, nothing taken from the game's textures. Run: uv run tools/gen_ui.py"""
import json
from pathlib import Path

import numpy as np
from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "mod/src/main/resources/assets/incoming/textures/gui/sprites"


def grain(w, h, seed, amp):
    """Fine concrete-like grain, tiling, slightly drawn out along x."""
    n = np.random.default_rng(seed).standard_normal((h, w))
    n = n + 0.6 * np.roll(n, 1, 1)
    return np.round(n / n.std() * amp)


def save(name, a, border):
    Image.fromarray(np.clip(a, 0, 255).astype("uint8"), "RGBA").save(OUT / f"{name}.png", optimize=True)
    if border:
        h, w = a.shape[:2]
        meta = {"gui": {"scaling": {"type": "nine_slice", "width": w, "height": h, "border": border}}}
        (OUT / f"{name}.png.mcmeta").write_text(json.dumps(meta, indent=2) + "\n")


def plate(w, h, base, light, dark, seed, amp):
    a = np.full((h, w, 4), 255.0)
    a[..., :3] = np.array(base) + grain(w, h, seed, amp)[..., None]
    return a, np.array(light), np.array(dark)


def panel():
    base = (66, 67, 69)
    a, hi, lo = plate(64, 64, base, (108, 110, 113), (38, 39, 41), 3, 1.3)
    a[1:3, 1:-1, :3] = hi
    a[1:-1, 1:3, :3] = hi
    a[-3:-1, 2:-1, :3] = lo
    a[2:-1, -3:-1, :3] = lo
    a[2, -3, :3] = a[-3, 2, :3] = base
    a[0] = a[-1] = (0, 0, 0, 255)
    a[:, 0] = a[:, -1] = (0, 0, 0, 255)
    for y in (0, -1):
        for x in (0, -1):
            a[y, x] = 0
    save("panel", a, 3)


def launch(name, base, light, dark, edge):
    a, hi, lo = plate(200, 20, base, light, dark, 5, 3.0)
    a[1, 1:-1, :3] = hi
    a[1:-1, 1, :3] = hi
    a[-3:-1, 1:-1, :3] = lo
    a[1:-1, -2, :3] = lo
    a[0] = a[-1] = edge
    a[:, 0] = a[:, -1] = edge
    save(name, a, 3)


def arrow():
    rows = ["....K....", "...KWK...", "...KWK...", "..KWWWK..", "..KWWWK..", ".KWWWWWK.", ".KWWKWWK.", "KWKK.KKWK", "KK.....KK"]
    a = np.zeros((9, 9, 4))
    for y, r in enumerate(rows):
        for x, c in enumerate(r):
            if c != ".":
                a[y, x] = (20, 20, 22, 255) if c == "K" else (255, 255, 255, 255)
    save("map_arrow", a, 0)


OUT.mkdir(parents=True, exist_ok=True)
panel()
launch("launch", (178, 40, 28), (232, 84, 66), (112, 22, 16), (0, 0, 0, 255))
launch("launch_highlighted", (196, 50, 36), (244, 104, 84), (128, 28, 20), (255, 255, 255, 255))
launch("launch_empty", (92, 28, 23), (128, 44, 36), (58, 18, 15), (0, 0, 0, 255))
arrow()


def eyepiece(s=256):
    """Binocular eyepiece: clear inside, a soft edge, dark beyond. Drawn 1.44 screen heights wide."""
    y, x = np.mgrid[0:s, 0:s] + 0.5
    r = np.hypot(x - s / 2, y - s / 2) / (s / 2)
    t = np.clip((r - 0.72) / 0.24, 0, 1)
    a = np.zeros((s, s, 4))
    a[..., :3] = (8, 10, 14)
    a[..., 3] = 0xB0 * t * t * (3 - 2 * t)
    Image.fromarray(np.round(a).astype("uint8"), "RGBA").save(OUT.parent / "eyepiece.png", optimize=True)


eyepiece()
