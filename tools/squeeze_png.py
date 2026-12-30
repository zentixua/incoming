#!/usr/bin/env -S uv run --script
# /// script
# dependencies = ["numpy", "Pillow", "pyoxipng"]
# ///
"""The pictures of our mods packed tighter, every pixel as it was; run after a generator (gen_*.py, bake_fx/pack.py) has written some.

  uv run tools/squeeze_png.py            all pictures of the mod and its libraries
"""
import io
import pathlib

import numpy as np
import oxipng
from PIL import Image

MOD = pathlib.Path(__file__).resolve().parent.parent / "mod"


def pixels(data):
    return np.asarray(Image.open(io.BytesIO(data)).convert("RGBA"))


before = after = 0
for p in sorted([*MOD.glob("src/main/resources/**/*.png"), *MOD.glob("*/src/*/resources/**/*.png")]):
    old = p.read_bytes()
    # colours stay colours: Java reads a grey picture through another curve
    new = oxipng.optimize_from_memory(old, level=6, grayscale_reduction=False, strip=oxipng.StripChunks.safe())
    if not np.array_equal(pixels(old), pixels(new)):
        raise SystemExit(f"{p}: a pixel changed")
    if len(new) < len(old):
        p.write_bytes(new)
    before, after = before + len(old), after + min(len(old), len(new))
print(f"{before / 2**20:.2f} MB, now {after / 2**20:.2f} MB")
