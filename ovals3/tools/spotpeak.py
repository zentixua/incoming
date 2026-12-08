# Spot peak vs surrounding column: inside the grey smoke column (box x560-1000), the 30-px spot whose mean luma
# most exceeds the median luma of the column pixels 30-60 px around it. Prints peak (spot p95), ring median, ratio.
import sys, os, numpy as np
from PIL import Image
from scipy.ndimage import uniform_filter
W = np.array([0.2126, 0.7152, 0.0722])
def frame(d, shot):
    f = [x for x in os.listdir(d) if x.startswith(shot)][0]
    return np.asarray(Image.open(os.path.join(d, f)).convert('RGB')).astype(float)
def spot(a):
    a = a[:, 560:1000]; L = a @ W
    col = (a.max(2) - a.min(2) < 22) & (a[..., 2] - a[..., 0] < 20)   # grey smoke, not blue sky
    m = col.astype(float)
    mean_s = uniform_filter(L * m, 31) / np.maximum(uniform_filter(m, 31), 1e-3)
    best = None
    for y in range(61, L.shape[0] - 61, 4):
        for x in range(61, L.shape[1] - 61, 4):
            if m[y-15:y+16, x-15:x+16].mean() < 0.9: continue
            ring = np.concatenate([L[y-60:y+61, x-60:x+61][~np.pad(np.ones((61, 61), bool), 30)].ravel()])
            rm = col[y-60:y+61, x-60:x+61][~np.pad(np.ones((61, 61), bool), 30)].ravel()
            if rm.mean() < 0.5: continue
            r = np.median(ring[rm]); s = mean_s[y, x]
            if best is None or s - r > best[0]: best = (s - r, y, x, r)
    _, y, x, r = best
    return np.percentile(L[y-15:y+16, x-15:x+16], 95), r, y, x + 560
shot = sys.argv[1]
for d in sys.argv[2:]:
    p, r, y, x = spot(frame(d, shot))
    print(f"{shot} {d:34s} spot {p:5.0f} vs column {r:5.0f}  ({p/r:.2f})  at x{x} y{y}")
