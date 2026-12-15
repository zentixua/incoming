# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "pillow"]
# ///
"""Smoke-options P2 kill gate 1, old-smoke structure (docs/design/smoke-options.md section 9): a probe frame against the
3.15.2 (main) frame of the same scene, camera and second, sky rows only (above the horizon; vanilla clouds off).

  uv run tools/smoke_probe/structure.py PROBE.png MAIN.png [--json FILE]

Contrast c = (luma - row median) / row median (Rec. 709 luma of the 8-bit frame). Numbers per frame:
- energy: band-pass energy of c, sum over the sky rows of (G1.5 c - G6 c)^2 (Gaussian blurs of 1.5 and 6 px): structure
  from 3 to about 20 px, above the march's per-pixel grain (a grainy frame does not pass on noise alone);
- silhouette: the largest connected region of |c| >= 0.05 (the harness's VISIBLE) with c blurred by 3 px first (the
  structure scale: 3.15.2's young cloud dithers its march, and a 1 px contour follows that grain); its aspect (major /
  minor axis of the moment ellipse); roughness = its boundary length over the boundary of the moment-equivalent
  ellipse (an ellipse about 1.0, billowed edges well above); misfit = area of (silhouette XOR moment ellipse) /
  silhouette area. roughness1 is the same at a 1 px blur, for the record.
Gate: energy >= main's and roughness >= main's (the old smoke carries at least the structure 3.15.2 shows, and is not an
ellipse). Exit 1 on a failed gate.
"""
from __future__ import annotations

import argparse
import json
import math
import sys
from collections import deque
from pathlib import Path

import numpy as np
from PIL import Image

VISIBLE = 0.05


def luma(path: Path) -> np.ndarray:
    a = np.asarray(Image.open(path).convert("RGB"), dtype=np.float64)
    return a[..., 0] * 0.2126 + a[..., 1] * 0.7152 + a[..., 2] * 0.0722


def horizon(path: Path) -> int:
    a = np.asarray(Image.open(path).convert("RGB"), dtype=np.float32)
    g = np.median(a[..., 1] - a[..., 2], axis=1)
    rows = np.flatnonzero(g > 0)
    return int(rows[0]) if rows.size else a.shape[0]


def blur(a: np.ndarray, s: float) -> np.ndarray:
    r = int(math.ceil(3 * s))
    k = np.exp(-0.5 * (np.arange(-r, r + 1) / s) ** 2)
    k /= k.sum()
    p = np.pad(a, r, mode="edge")
    p = np.apply_along_axis(lambda v: np.convolve(v, k, mode="valid"), 1, p)
    return np.apply_along_axis(lambda v: np.convolve(v, k, mode="valid"), 0, p)


def largest(mask: np.ndarray) -> np.ndarray:
    seen = np.zeros_like(mask, dtype=bool)
    best: list[tuple[int, int]] = []
    h, w = mask.shape
    for y0, x0 in zip(*np.nonzero(mask)):
        if seen[y0, x0]:
            continue
        comp = []
        q = deque([(y0, x0)])
        seen[y0, x0] = True
        while q:
            y, x = q.popleft()
            comp.append((y, x))
            for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                ny, nx = y + dy, x + dx
                if 0 <= ny < h and 0 <= nx < w and mask[ny, nx] and not seen[ny, nx]:
                    seen[ny, nx] = True
                    q.append((ny, nx))
        if len(comp) > len(best):
            best = comp
    out = np.zeros_like(mask, dtype=bool)
    if best:
        ys, xs = zip(*best)
        out[list(ys), list(xs)] = True
    return out


JUDGE_BLUR = 3.0


def numbers(path: Path, rows: int) -> dict:
    """energy, area and the silhouette at the judge's blur, plus roughness1 at 1 px."""
    out = shape(path, rows, JUDGE_BLUR)
    return out | {"roughness1": shape(path, rows, 1.0)["roughness"]}


def shape(path: Path, rows: int, mask_blur: float) -> dict:
    f = luma(path)[:rows]
    med = np.median(f, axis=1, keepdims=True)
    c = (f - med) / np.maximum(med, 1.0)
    band = blur(c, 1.5) - blur(c, 6.0)
    energy = float((band ** 2).sum())
    m = largest(np.abs(blur(c, mask_blur)) >= VISIBLE)
    area = int(m.sum())
    out = {"energy": energy, "area": area}
    if area < 50:
        return out | {"aspect": None, "roughness": None, "misfit": None}
    ys, xs = np.nonzero(m)
    cy, cx = ys.mean(), xs.mean()
    cov = np.cov(np.vstack([xs - cx, ys - cy]))
    ev, evec = np.linalg.eigh(cov)
    a, b = 2 * math.sqrt(max(ev[1], 1e-9)), 2 * math.sqrt(max(ev[0], 1e-9))
    # the moment ellipse scaled to the silhouette's area
    k = math.sqrt(area / (math.pi * a * b))
    a, b = a * k, b * k
    edge = m & ~(np.roll(m, 1, 0) & np.roll(m, -1, 0) & np.roll(m, 1, 1) & np.roll(m, -1, 1))
    perim = float(edge.sum())
    ell = math.pi * (3 * (a + b) - math.sqrt((3 * a + b) * (a + 3 * b)))
    yy, xx = np.mgrid[0:m.shape[0], 0:m.shape[1]]
    u = (xx - cx) * evec[0, 1] + (yy - cy) * evec[1, 1]
    v = (xx - cx) * evec[0, 0] + (yy - cy) * evec[1, 0]
    inside = (u / a) ** 2 + (v / b) ** 2 <= 1
    misfit = float((inside ^ m).sum()) / area
    return out | {"aspect": a / b, "roughness": perim / ell, "misfit": misfit}


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("probe")
    ap.add_argument("main")
    ap.add_argument("--json")
    x = ap.parse_args(argv)
    rows = min(horizon(Path(x.probe)), horizon(Path(x.main)))
    p, m = numbers(Path(x.probe), rows), numbers(Path(x.main), rows)
    ok = p["energy"] >= m["energy"] and p["roughness"] is not None and m["roughness"] is not None and p["roughness"] >= m["roughness"]
    res = {"probe": x.probe, "main": x.main, "rows": rows, "p2": p, "main3152": m, "pass": bool(ok)}
    def fmt(d):
        r = lambda k: "-" if d[k] is None else f"{d[k]:.3f}"
        return (f"energy {d['energy']:.1f} area {d['area']} aspect {r('aspect')} roughness {r('roughness')} (1 px {r('roughness1')})"
                f" misfit {r('misfit')}")
    print(f"{Path(x.probe).name}: P2 {fmt(p)} | main {fmt(m)} -> {'PASS' if ok else 'FAIL'}")
    if x.json:
        with open(x.json, "a") as fh:
            fh.write(json.dumps(res) + "\n")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
