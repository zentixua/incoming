# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "warp-lang", "pillow"]
# ///
"""The film of Grable beside a solved cloud at 14, 18 and 22 s: uv run tools/nuke_solve/beside.py <film.png> <run folder> <out.png>

One scale for both: a metre is the same everywhere. The film's own scale comes from its cap, 1130 m wide at 22 s (radius 390 m at 12 s, 660 m at 30 s:
docs/design/nuke-mushroom.md, straight between them).
"""
import sys

import numpy as np
import warp as wp
from PIL import Image, ImageDraw, ImageFont

from look import draw

FILM_CAP, GROUND = 460, 1085      # pixels of film.png: the cap's width at 22 s, the ground's line


def main(film, run, out):
    f = Image.open(film).convert("RGB")
    wide = 800 / FILM_CAP * 1130     # metres across one panel
    font = ImageFont.truetype("/usr/share/fonts/TTF/DejaVuSans-Bold.ttf", 30) if __import__("os").path.exists(
        "/usr/share/fonts/TTF/DejaVuSans-Bold.ttf") else ImageFont.load_default(30)
    W, top = 560, 60
    H = int(GROUND * W / 800)
    o = Image.new("RGB", (3 * W + 20, 2 * (H + top)), "white")
    d = ImageDraw.Draw(o)
    for n, t in enumerate((14, 18, 22)):
        a = f.crop((800 * n, 0, 800 * n + 800, GROUND)).resize((W, H), Image.LANCZOS)
        z = np.load(f"{run}/air-{t:05.1f}.npz")
        rho = z["rho"].astype(np.float32) + z["rho0"]
        v = [wp.array(z[k].astype(np.float32) * rho, dtype=float) for k in ("gas", "dust")]
        b = Image.fromarray(draw(*v, float(z["h"]), wide, wide * H / W, W))
        x = n * (W + 10)
        o.paste(a, (x, top))
        o.paste(b.resize((W, H)), (x, H + 2 * top))
        d.text((x + 10, 12), f"Съёмка, {t} с", font=font, fill="black")
        d.text((x + 10, H + top + 12), f"Расчёт, {t} с", font=font, fill="black")
    o.save(out)


if __name__ == "__main__":
    wp.config.quiet = True
    main(*sys.argv[1:4])
