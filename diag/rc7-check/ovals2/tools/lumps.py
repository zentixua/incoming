# /// script
# dependencies = ["pillow", "numpy", "scipy"]
# ///
"""lumps.py a.png b.png x0 y0 x1 y1 [crop.png]: smoke on the sunlit half of a trail (right of each row's smoke middle,
sun from the east = frame right) in a box: lump contrast = std(luma - 15 px box blur) / mean luma; plus mean |a - b| over
all smoke pixels; optional side-by-side crop ×2."""
import sys
import numpy as np
from PIL import Image
from scipy.ndimage import uniform_filter
x0, y0, x1, y1 = map(int, sys.argv[3:7])
def load(p):
    return np.asarray(Image.open(p).convert("RGB")).astype(float)[y0:y1, x0:x1]
def smoke(im):
    mx, mn = im.max(2), im.min(2)
    return (mx - mn < 30) & (mn < 235)
ims = [load(p) for p in sys.argv[1:3]]
masks = [smoke(i) for i in ims]
for name, im, m in zip(("a", "b"), ims, masks):
    luma = im @ [0.2126, 0.7152, 0.0722]
    lit = np.zeros_like(m)
    for r in range(m.shape[0]):
        cols = np.nonzero(m[r])[0]
        if len(cols) > 6:
            mid = (cols[0] + cols[-1]) / 2
            lit[r, cols[cols > mid]] = True
    hp = luma - uniform_filter(luma, 15)
    print(f"{name}: lit-side px {lit.sum()}, mean luma {luma[lit].mean():.1f}, lump contrast {hp[lit].std() / luma[lit].mean():.4f}")
both = masks[0] | masks[1]
print(f"mean |a-b| over smoke px: {np.abs(ims[0] - ims[1]).mean(2)[both].mean():.2f} /255 ({both.sum()} px)")
if len(sys.argv) > 7:
    a, b = (Image.open(p).crop((x0, y0, x1, y1)) for p in sys.argv[1:3])
    w = Image.new("RGB", (2 * a.width + 6, a.height), "black"); w.paste(a, (0, 0)); w.paste(b, (a.width + 6, 0))
    w.resize((w.width * 2, w.height * 2), Image.NEAREST).save(sys.argv[7])
