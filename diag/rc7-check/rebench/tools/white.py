# /// script
# dependencies = ["pillow", "numpy"]
# ///
"""white.py before.png after.png x0 y0 x1 y1 [crop_out.png]: near-white, low-saturation pixels (smoke drawn white) and mean
brightness inside a box, before and after; optional side-by-side crop (×2)."""
import sys
import numpy as np
from PIL import Image
b, a = sys.argv[1], sys.argv[2]
x0, y0, x1, y1 = map(int, sys.argv[3:7])
for name, p in (("before", b), ("after", a)):
    im = np.asarray(Image.open(p).convert("RGB")).astype(float)[y0:y1, x0:x1]
    mx, mn = im.max(2), im.min(2)
    white = (mn > 215) & (mx - mn < 18)
    grey = (mx - mn < 30) & (mn < 215)  # smoke, not sky (sky is saturated blue)
    print(f"{name}: white px {white.sum()} ({100 * white.mean():.2f} % of box), smoke-grey mean {im.mean(2)[grey].mean():.1f}, grey px {grey.sum()}")
if len(sys.argv) > 7:
    ib, ia = Image.open(b).crop((x0, y0, x1, y1)), Image.open(a).crop((x0, y0, x1, y1))
    w = Image.new("RGB", (2 * ib.width + 6, ib.height), "black"); w.paste(ib, (0, 0)); w.paste(ia, (ib.width + 6, 0))
    w.resize((w.width * 2, w.height * 2), Image.NEAREST).save(sys.argv[7])
