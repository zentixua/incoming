# /// script
# dependencies = ["pillow", "numpy"]
# ///
"""Numpy port of fx.fsh nativeSprite: 12 seeds on sky blue and dark, tinted 0.22 grey like a soot puff and 0.6 like dust."""
import numpy as np, sys
from PIL import Image
def fract(x): return x - np.floor(x)
def h(p): return fract(np.sin(p[...,0]*127.1 + p[...,1]*311.7) * 43758.5453)
def noise(p):
    i = np.floor(p); f = p - i; u = f*f*(3-2*f)
    a = h(i); b = h(i+[1,0]); c = h(i+[0,1]); d = h(i+[1,1])
    return (a*(1-u[...,0]) + b*u[...,0])*(1-u[...,1]) + (c*(1-u[...,0]) + d*u[...,0])*u[...,1]
def sprite(seed, n=16):
    t = np.stack(np.meshgrid(np.arange(n), np.arange(n)), -1).astype(float)
    c = (t + 0.5) / n - 0.5
    o = np.array([seed*7.13, seed*3.71])
    # cumulus of discs: a middle one and four around it (seeded angle, offset and radius), in sprite half-widths
    d = np.full(c.shape[:2], 9.0)
    for k in range(5):
        ang = 6.283 * h(o + 0.13 * k + 0.05)
        off = 0.0 if k == 0 else 0.17 + 0.12 * h(o + 0.17 * k + 0.31)
        rad = (0.30 + 0.06 * h(o + 0.7)) if k == 0 else 0.12 + 0.08 * h(o + 0.19 * k + 0.53)
        ck = np.array([np.cos(ang), np.sin(ang) * 0.8 - 0.06]) * off
        d = np.minimum(d, np.linalg.norm(c - ck, axis=-1) / rad)
    d = d + 0.18 * (noise(t * 0.5 + o[::-1]) - 0.5)
    alpha = (d < 1.0).astype(float)
    light = 0.5 - 0.6*c[...,1] - 0.3*c[...,0] + 0.4*(noise(t*0.45 + o + 5.0) - 0.5) - 0.5*np.maximum(d - 0.7, 0)
    tone = np.where(light > 0.6, 1.0, np.where(light > 0.45, 0.91, np.where(light > 0.3, 0.83, 0.76)))
    return tone, alpha
S = 8
rows = []
for bg, tint in [((120,160,255), 1.0), ((120,160,255), 0.45), ((120,160,255), 0.75), ((30,30,34), 1.0)]:
    row = []
    for s in range(12):
        tone, al = sprite(s)
        col = np.array(bg, float)[None,None,:]*(1-al[...,None]) + (255*tone*tint)[...,None]*al[...,None]
        im = np.kron(col, np.ones((S,S,1)))
        row.append(np.pad(im, ((4,4),(4,4),(0,0)), constant_values=0))
    rows.append(np.concatenate(row, 1))
Image.fromarray(np.concatenate(rows, 0).astype(np.uint8)).save(sys.argv[1])
