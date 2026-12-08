import sys, os, numpy as np
from PIL import Image
W = np.array([0.2126, 0.7152, 0.0722])
def load(d, shot):
    f = [x for x in os.listdir(d) if x.startswith(shot)][0]
    return np.asarray(Image.open(os.path.join(d, f)).convert('RGB')).astype(float) @ W
def spot(L, y0, y1, x0, x1, pad=20):
    peak = np.percentile(L[y0:y1, x0:x1], 95)
    ring = L[y0-pad:y1+pad, x0-pad:x1+pad].copy(); ring[pad:-pad, pad:-pad] = np.nan
    return peak, np.nanmedian(ring)
shot = sys.argv[1]
for d in sys.argv[2:]:
    L = load(d, shot)
    o = spot(L, 460, 500, 847, 887); ft = spot(L, 575, 650, 897, 937)
    print(f"{d:40s} oval {o[0]:.0f} vs {o[1]:.0f}   foot {ft[0]:.0f} vs {ft[1]:.0f}")
