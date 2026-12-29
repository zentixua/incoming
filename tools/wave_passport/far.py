"""The far roll: its crest line, humps, light, and lumps followed over the crest. `uv run tools/wave_passport/far.py <take> ...`

A frame is laid out by angle, so the camera does not turn; the crest is the lowest clear edge between the dark face and the light top (dynamic programming along the azimuth); lumps are followed by a template, forth and
back, and told by the time since they passed the crest. Speeds ahead come from the shift aside, by the distance the front has at its known speed.
"""
# /// script
# dependencies = ["numpy", "opencv-python-headless", "scipy"]
# ///
import sys
from multiprocessing import Pool

import cv2
import numpy as np
from scipy.signal import find_peaks

from source import Take

A = np.radians(np.linspace(-2, 64, 1650))
ZOOM = 3
STEPS = 177


def heights(t):
    """Rows looked at for the crest, m: 1.36 to .48 of a crest of 25 m."""
    return np.linspace(34, 12, STEPS)[:, None] * t.crest / 25


def crest(t, js):
    out, before = [], None
    H = heights(t)
    for j in js:
        s = t.front(j, A)
        x, y = t.pixel(j, A, (t.eye(j) - H) / s)
        c = cv2.remap(t.frame(j), x.astype("f4"), y.astype("f4"), cv2.INTER_CUBIC, borderMode=cv2.BORDER_REPLICATE).astype("f4")
        w = cv2.GaussianBlur(c[..., 2] - 0.3 * c[..., 0], (0, 0), 2)
        g, n, cs = np.zeros_like(w), 10, np.cumsum(w, 0)
        g[n:-n] = (cs[n:-n] - cs[: -2 * n]) / n - (cs[2 * n :] - cs[n:-n]) / n
        g = np.clip(g / (np.percentile(g, 99) + 1e-3), 0, 0.8)
        row = np.arange(STEPS)
        g -= 0.006 * np.clip(120 - row, 0, 200)[:, None] + 0.02 * np.clip(row - 120, 0, 99)[:, None]
        if before is not None:
            g -= 0.0006 * np.abs(row[:, None] - before) ** 1.2
        best, back = g[:, 0].copy(), []
        for i in range(1, g.shape[1]):
            p = np.stack([np.roll(best, d) - 0.06 * abs(d) for d in (-2, -1, 0, 1, 2)])
            back.append(p.argmax(0))
            best = p.max(0) + g[:, i]
        q = [best.argmax()]
        for b in back[::-1]:
            q.append((q[-1] - (b[q[-1]] - 2)) % STEPS)
        before = cv2.GaussianBlur(np.array(q[::-1], float)[None], (0, 0), 4)[0]
        out.append(np.interp(before, row, H[:, 0]))
    return np.array(out)


def laid(t, j):
    a = np.arange(np.radians(20), np.radians(66), 1 / (t.f * ZOOM))
    v = np.arange(-14, 110, 1 / ZOOM) / t.f
    x, y = t.pixel(j, a, v[:, None])
    g = cv2.remap(t.frame(j), x.astype("f4"), y.astype("f4"), cv2.INTER_CUBIC, borderValue=(118, 118, 118)).astype("f4") @ np.array([0.25, 0.45, 0.3], "f4")
    m = cv2.GaussianBlur(g, (0, 0), 30)
    return cv2.GaussianBlur((g - m) / (np.sqrt(cv2.GaussianBlur((g - m) ** 2, (0, 0), 30)) + 2), (0, 0), 1.3)


class Follow:
    HX, HY, R = 24, 13, 11

    def __init__(self, views):
        self.views = views

    def cut(self, j, x, y):
        return cv2.getRectSubPix(self.views[j], (2 * self.HX + 1, 2 * self.HY + 1), (float(x), float(y)))

    def step(self, piece, j, x, y):
        hx, hy, r = self.HX, self.HY, self.R
        x0, y0 = int(x) - hx - r, int(y) - hy - r
        w = self.views[j][max(y0, 0) : y0 + 2 * (hy + r) + 1, max(x0, 0) : x0 + 2 * (hx + r) + 1]
        if w.shape != (2 * (hy + r) + 1, 2 * (hx + r) + 1):
            return None
        m = cv2.matchTemplate(w, piece, cv2.TM_CCOEFF_NORMED)
        k = np.unravel_index(m.argmax(), m.shape)
        p = [0, 0]
        for q in (0, 1):
            if 0 < k[q] < m.shape[q] - 1:
                d = [0, 0]
                d[q] = 1
                a, b, c = m[k[0] - d[0], k[1] - d[1]], m[k], m[k[0] + d[0], k[1] + d[1]]
                p[q] = 0.5 * (a - c) / (a - 2 * b + c - 1e-9)
        return x0 + hx + k[1] + p[1], y0 + hy + k[0] + p[0], float(m.max())

    def go(self, j, x, y, d):
        piece, out = self.cut(j, x, y), []
        while j + d in self.views:
            r = self.step(piece, j + d, x, y)
            if r is None or r[2] < 0.62:
                break
            b = self.step(self.cut(j + d, *r[:2]), j, *r[:2])
            if b is None or np.hypot(b[0] - x, b[1] - y) > 3:
                break
            j += d
            x, y = r[:2]
            out.append((j, x, y))
            piece = 0.5 * piece + 0.5 * self.cut(j, x, y)
        return out


def paths(t, js, line):
    """Rows: frame, m over the crest, azimuth, x, y."""
    follow, unit = Follow({j: laid(t, j) for j in js}), t.crest / 25
    first = {j: i for i, j in enumerate(js)}
    long, short = round(t.fps / 3), round(t.fps / 4)

    def place(j, x, y):
        a, v = np.radians(20) + x / (t.f * ZOOM), (-14 + y / ZOOM) / t.f
        h = t.eye(j) - v * np.interp(a, A, t.front(j, A))
        return h - np.interp(a, A, line[first[j]]), a

    out = []
    for j0 in range(js[0] + 2, js[-1] - 1, max(round(t.fps / 24), 1)):
        view = follow.views[j0]
        for a in np.radians(np.arange(28, 62, 0.55)):
            s, h = np.interp(a, A, t.front(j0, A)), np.interp(a, A, line[first[j0]])
            for e in (-8.5, -6, -3.8, -1.5, 1.0, 3.0):
                x, y = (a - np.radians(20)) * t.f * ZOOM, ((t.eye(j0) - h - e * unit) / s * t.f + 14) * ZOOM
                if not 30 < y < view.shape[0] - 30 or not 40 < x < view.shape[1] - 40:
                    continue
                if view[int(y) - 13 : int(y) + 14, int(x) - 24 : int(x) + 25].std() < (0.6 if e > -2 else 0.35):
                    continue
                w = follow.go(j0, x, y, -1)[::-1] + [(j0, x, y)] + follow.go(j0, x, y, 1)
                if len(w) >= (long if e > -2 else short):
                    out.append(np.array([(j, *place(j, x, y), x, y) for j, x, y in w]))
    return out


def speed(t, o, i, w):
    p, q = o[max(i - w, 0)], o[min(i + w, len(o) - 1)]
    s, dt = np.interp(o[i, 2], A, t.front(o[i, 0], A)), (q[0] - p[0]) / t.fps
    return (q[2] - p[2]) / dt * s / np.sin(o[i, 2]), -(q[4] - p[4]) / dt / ZOOM / t.f * s + (t.eye(q[0]) - t.eye(p[0])) / dt


def measure(folder):
    t = Take(folder)
    js = list(t.frames(14, 4.4))
    line = crest(t, js)
    smooth = cv2.GaussianBlur(line.astype("f4"), (0, 0), sigmaX=12, sigmaY=0.8)
    say = [f"{folder}: crest {np.median(line[:, 200:1400]):.1f} m (frames {js[0]}-{js[-1]}), a crest is {t.crest:.1f} m, a throw {t.throw:.2f} s"]
    form, light = [], []
    for k, j in enumerate(js):
        s = t.front(j, A)
        y = s * np.sin(A)
        g = np.arange(np.interp(np.radians(25), A, y), np.interp(np.radians(60), A, y), 0.5)
        h = cv2.GaussianBlur(np.interp(g, y, line[k])[None], (0, 0), 3)[0]
        p, d = find_peaks(h, prominence=t.crest / 25)
        form.append((h.std(), len(p) / (g[-1] - g[0]) * 100, np.median(d["prominences"]) if len(p) else 0))

        def seen(e):
            x, y = t.pixel(j, A, (t.eye(j) - line[k] - e * t.crest / 25) / s)
            return cv2.remap(t.frame(j), x[None].astype("f4"), y[None].astype("f4"), 1)[0].astype(float)

        m = (np.degrees(A) > 25) & (np.degrees(A) < 58)
        face, top = np.mean([seen(-e)[m] for e in (2, 4, 6)], 0), np.mean([seen(e)[m] for e in (1, 2, 3)], 0)
        light.append([*np.median(face, 0), *np.median(top, 0)])
    f, q = np.mean(form, 0), np.mean(light, 0)
    say.append(f"  crest line uneven by {f[0]:.1f} m, {f[1]:.1f} humps in 100 m, each {f[2]:.1f} m | face BGR {q[:3].round()}, behind the crest {q[3:].round()}, {q[3:].mean() / q[:3].mean():.2f} times as bright")
    way = paths(t, js, smooth)
    over = [o for o in way if o[0, 1] < -1 and o[-1, 1] > 1]
    say.append(f"  {len(way)} paths, {len(over)} over the crest from below, {sum(o[0, 1] > 1 and o[-1, 1] < -1 for o in way)} the other way")
    bins = {}
    for o in over:
        if np.degrees(np.median(o[:, 2])) <= 35:
            continue
        k = np.where(o[:, 1] > 0)[0][0]
        at = np.interp(0, o[k - 1 : k + 1, 1], o[k - 1 : k + 1, 0])
        for i in range(1, len(o) - 1):
            bins.setdefault(int(round((o[i, 0] - at) / t.fps * 10)), []).append(speed(t, o, i, max(round(t.fps / 24), 1)))
    for k in sorted(bins):
        if len(bins[k]) > 8:
            v = np.array(bins[k])
            e = np.std([np.median(v[np.random.randint(0, len(v), len(v))], 0) for _ in range(300)], 0)
            m = np.median(v, 0)
            say.append(f"  {k / 10:+.1f} s from the crest: ahead {m[0]:6.1f} +-{e[0]:.1f}, up {m[1]:6.1f} +-{e[1]:.1f} m/s, {len(v)}")
    return "\n".join(say)


if __name__ == "__main__":
    with Pool(min(4, len(sys.argv) - 1)) as pool:
        for text in pool.imap(measure, sys.argv[1:]):
            print(text, flush=True)
