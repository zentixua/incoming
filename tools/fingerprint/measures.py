"""Numbers of a picture in motion, the same for real footage and for ours: texture, light, stripes, outline, flow, flicker.

Used by the map (fingerprint.py) and, one at a time, for the fault at hand. Light: 8 bit to linear by the power 2.2, luminance
.2126 .7152 .0722; texture and flicker are taken on its natural logarithm, so exposure does not count. Sizes in px of the
scale both takes were brought to, or in metres (texture's px). A region is a pair of slices or a boolean mask of the
picture (flicker and jump: slices). Frames are BGR lists with their times.
"""

import cv2
import numpy as np

W = np.array([0.0722, 0.7152, 0.2126], "f4")


def lin(im):
    return (im.astype("f4") / 255) ** 2.2


def logl(im):
    return np.log(lin(im) @ W + 0.003)


def clip(path, t0, t1, fps=None, size=None, crop=None):
    """Frames shown at t0..t1 s; at a lower fps the frame that would stand on the screen, never a mean.
    crop: slices of the source frame, taken before the resize to size."""
    c = cv2.VideoCapture(path)
    r = c.get(5)
    fo = fps or r
    out = []
    k = 0
    last = -1
    T = []
    while True:
        ok = c.grab()
        if not ok or k / r > t1:
            break
        n = int(k * fo / r + 1e-6)
        if k / r >= t0 and n != last:
            f = c.retrieve()[1]
            if crop:
                f = f[crop]
            out.append(cv2.resize(f, size, interpolation=cv2.INTER_AREA) if size else f)
            T.append(k / r)
        last = n
        k += 1
    return out, np.array(T), fo


def g(a, s):
    return cv2.GaussianBlur(a, (0, 0), s)


OCT = ((1, 2), (2, 4), (4, 8), (8, 16), (16, 32), (32, 64))


def texture(im, box, px=1.0, sharp=0, grain=None):
    """Contrast (std of log light) by size of lumps. box: slices or a boolean mask. px: units (metres) a pixel; bands are octaves of the
    unit, lumps about 4a wide for a blur of a: 4-8, 8-16 .. 128-256 units. sharp: 10-90 % width in px of the source's finest edges: a band whose
    lumps are under 2 such widths is nan (not measurable). grain: std by band on clear sky (same call there), taken off in squares."""
    L = logl(im)
    o = []
    for k, (a, b) in enumerate(OCT):
        if 4 * a / px < max(4 if px != 1 else 0, 2 * sharp):
            o.append(float("nan"))
            continue
        v = float((g(L, a / px) - g(L, b / px))[box].std())
        o.append(float(np.sqrt(max(0, v * v - grain[k] ** 2))) if grain is not None else v)
    return o


def soften(im, own, to):
    """Blur a sharper picture to the reference's sharpness (10-90 % widths, px), in linear light. Do it to ours before any texture or edge."""
    if to <= own:
        return im
    return np.uint8(np.clip(g(lin(im), np.sqrt(to * to - own * own) / 2.563) ** (1 / 2.2) * 255 + 0.5, 0, 255))


def finest(im, box=np.s_[:, :]):
    """(10-90 % width of the finest strong edges, px; overshoot beside them in parts of the step: over ~.08 = artificially sharpened)."""
    l = np.sqrt(lin(im) @ W)
    o = []
    for a in (l, l.T):
        d = abs(a[2:] - a[:-2])
        m = np.zeros(a.shape, bool)
        m[1:-1] = d > max(0.06, np.percentile(d, 99.5))
        k = np.zeros((l if a is l else l.T).shape, bool)
        if a is l:
            k[box] = True
        else:
            t = np.zeros(l.shape, bool)
            t[box] = True
            k = t.T
        ys, xs = np.nonzero(m & k)
        j = np.random.default_rng(0).permutation(len(ys))[:4000]
        for y, x in zip(ys[j], xs[j]):
            if not 14 <= y < a.shape[0] - 14:
                continue
            s = a[y - 14 : y + 15, x]
            p, q = np.median(s[:7]), np.median(s[-7:])
            if abs(p - q) < 0.06:
                continue
            u = (s - p) / (q - p)
            h = np.interp(np.arange(0, 28.01, 0.1), np.arange(29), u)
            i = int(np.argmax(h > 0.9))
            lo = np.flatnonzero(h[: i + 1] < 0.1)
            if i and len(lo):
                o.append(((i - lo[-1]) * 0.1, max(u[14:].max() - 1, -u[:15].min())))
    if len(o) < 40:
        return float("nan"), float("nan")
    o = np.array(o)
    w = np.percentile(o[:, 0], 10)
    return float(w), float(np.median(o[o[:, 0] <= np.percentile(o[:, 0], 30), 1]))


def stripes(im, box, s=3, S=14):
    """Structure tensor: (strength 0..1 of a common direction, its angle in degrees, 0 = level, + = rising to the right)."""
    L = g(logl(im), s)
    x, y = cv2.Sobel(L, 5, 1, 0), cv2.Sobel(L, 5, 0, 1)
    a, b, c = [(q[box]).mean() for q in (x * x, y * y, x * y)]
    t = -(np.degrees(0.5 * np.arctan2(2 * c, a - b)) + 90)
    return float(np.hypot(a - b, 2 * c) / (a + b)), float((t + 90) % 180 - 90)


def light(im, box, sky=None):
    """Light and shade of a region: luminance p5, p50, p95, their hue and saturation; against the median of the sky if given."""
    p = lin(im)[box].reshape(-1, 3)
    l = p @ W
    o = {}
    for n, q0, q1 in (("shade", 0, 15), ("mid", 40, 60), ("lit", 85, 100)):
        m = p[(l >= np.percentile(l, q0)) & (l <= np.percentile(l, q1))].mean(0)
        v = np.uint8([[np.clip(m ** (1 / 2.2) * 255, 0, 255)]])
        h = cv2.cvtColor(v, cv2.COLOR_BGR2HSV)[0, 0]
        o[n + "_hue"] = float(h[0]) * 2
        o[n + "_sat"] = float(h[1]) / 255
        o[n] = float(m @ W)
    o["shade/lit"] = float(np.percentile(l, 5) / np.percentile(l, 95))
    if sky:
        o["mid/sky"] = float(np.median(l) / np.median(lin(im)[sky] @ W))
    return o


def outline(mask_up, x0, x1):
    """Upper edge of a boolean mask by column: rows (nan where none)."""
    r = np.where(mask_up.any(0), mask_up.argmax(0), np.nan).astype(float)
    return r[x0:x1]


def rough(rows, win=121):
    """Unevenness of an outline: std of rows about their running mean of win px."""
    r = np.interp(np.arange(len(rows)), np.flatnonzero(~np.isnan(rows)), rows[~np.isnan(rows)])
    k = np.ones(win) / win
    p = win // 2
    return float((r - np.convolve(np.pad(r, p, mode="edge"), k, "valid")).std())


def edge(im, rows, x0, reach=24):
    """Width in px of the 10..90 % step of light across an outline: median over columns with a clear step."""
    l = lin(im) @ W
    o = []
    for i, y in enumerate(rows):
        if np.isnan(y) or not reach <= y < l.shape[0] - reach:
            continue
        s = l[int(y) - reach : int(y) + reach + 1, max(0, x0 + i - 1) : x0 + i + 2].mean(1)
        a, b = np.median(s[:6]), np.median(s[-6:])
        if abs(a - b) < 0.15 * max(a, b):
            continue
        q = (s - b) / (a - b)
        hi = np.flatnonzero(q > 0.9)
        lo = np.flatnonzero(q < 0.1)
        if len(hi) and len(lo):
            e = lo[lo > hi[0]] if len(lo[lo > hi[0]]) else lo
            h = hi[hi < e[0]]
            if len(h):
                o.append(e[0] - h[-1])
    return float(np.median(o)) if len(o) > 20 else float("nan")


def flow(a, b, box):
    """Motion of the texture between two frames, px: median and p90 of the length, medians of x and y (dense flow, patches with texture only)."""
    f = cv2.DISOpticalFlow_create(2)
    u = [np.uint8(np.clip((logl(q) + 5.9) / 5.9 * 255, 0, 255)) for q in (a, b)]
    v = f.calc(u[0], u[1], None)[box]
    t = cv2.GaussianBlur(cv2.absdiff(u[0], cv2.GaussianBlur(u[0], (0, 0), 6)), (0, 0), 6)[box]
    m = t >= np.percentile(t, 40)
    v = v[m]
    n = np.hypot(*v.T)
    return float(np.median(n)), float(np.percentile(n, 90)), float(np.median(v[:, 0])), float(np.median(v[:, 1]))


def cellsl(F, box):
    return np.stack([cv2.resize(logl(f)[box], None, fx=1 / 8, fy=1 / 4, interpolation=cv2.INTER_AREA) for f in F])


def blink(F, box):
    """Flicker: light that goes there and BACK between neighbouring frames, % of itself. Busiest 5 % of 8x4 px cells, the median cell,
    and the strongest repeat (autocorrelation at 2..8 frames that stands above its neighbours)."""
    L = cellsl(F, box)
    d = np.diff(L, axis=0)
    a, b = d[:-1], d[1:]
    B = np.where(a * b < 0, np.minimum(abs(a), abs(b)), 0)
    e = B.mean(0)
    k = np.sort(e.ravel())
    n = max(1, len(k) // 20)
    m = B[:, e >= k[-n]].mean(1)
    m = m - m.mean()
    c = (
        np.array([1] + [(m[:-j] * m[j:]).mean() / ((m * m).mean() + 1e-12) for j in range(1, 10)])
        if len(m) >= 24
        else np.zeros(10)
    )
    return (
        100 * float(k[-n:].mean()),
        100 * float(np.median(e)),
        float(max(c[j] - max(c[j - 1], c[j + 1]) for j in range(2, 9))),
    )


def strip(F, T, x, rows, speeds=(0,), heights=(4,)):
    """Worst flicker of a level strip that may travel down the picture: mean light of columns x (slice),
    there-and-back between neighbouring frames, % ; returns (%, row at the start, px/s, height, strongest repeat in frames 2..8 as in blink)."""
    R = np.stack([(lin(f)[:, x] @ W).mean(1) for f in F])
    t = np.asarray(T) - T[0]
    r = np.arange(len(F))[:, None]
    best = (0,)
    for v in speeds:
        for h in heights:
            for y in range(*rows, 2):
                I = np.arange(h)[None] + (y + v * t)[:, None]
                if I.max() + 1 >= R.shape[1]:
                    continue
                a = np.floor(I).astype(int)
                f = I - a
                q = np.log(((1 - f) * R[r, a] + f * R[r, a + 1]).mean(1) + 1e-4)
                d = np.diff(q)
                b = np.where(d[:-1] * d[1:] < 0, np.minimum(abs(d[:-1]), abs(d[1:])), 0)
                if 100 * b.mean() > best[0]:
                    m = b - b.mean()
                    c = (
                        [1] + [float((m[:-j] * m[j:]).mean() / ((m * m).mean() + 1e-12)) for j in range(1, 10)]
                        if len(m) >= 24
                        else [0] * 10
                    )
                    best = (
                        100 * float(b.mean()),
                        y,
                        float(v),
                        h,
                        max(c[j] - max(c[j - 1], c[j + 1]) for j in range(2, 9)),
                    )
    return best


def vanish(F, box, scale=0.5, masks=None, gap=1, smooth=10):
    """What changes on the spot after its motion is taken out: every frame is carried onto the frame `gap` later by a flow smoothed over `smooth` px (a flow
    left free explains a fade away as motion), the rest is |ln light| left over. Returns, by frame pair, the share (%) of the box (or of masks[i]) that changed by over 25 %. A thing that fades or pops shows."""
    L = [cv2.resize(logl(f), None, fx=scale, fy=scale, interpolation=cv2.INTER_AREA) for f in F]
    U = [np.uint8(np.clip((l + 5.9) / 5.9 * 255, 0, 255)) for l in L]
    d = cv2.DISOpticalFlow_create(2)
    h, w = U[0].shape
    gx, gy = np.meshgrid(np.arange(w, dtype="f4"), np.arange(h, dtype="f4"))
    o = []
    for i in range(len(F) - gap):
        v = d.calc(U[i + gap], U[i], None)
        v = np.dstack([g(v[..., 0], smooth), g(v[..., 1], smooth)])
        a = cv2.remap(L[i], gx + v[..., 0], gy + v[..., 1], 1, borderMode=1)
        r = abs(g(a, 1.5) - g(L[i + gap], 1.5)) > 0.25
        m = np.zeros(F[0].shape[:2], "u1")
        if masks is not None:
            m[masks[i + gap]] = 1
        else:
            m[box] = 1
        o.append(100 * float(r[cv2.resize(m, (w, h), interpolation=0) > 0].mean()))
    return np.array(o)


def jump(F, box):
    """Largest sudden change: share of cells whose light changes in one frame by over 25 % and by over 4 times its change in the frames about it."""
    d = abs(np.diff(cellsl(F, box), axis=0))
    o = 0
    for i in range(1, len(d) - 1):
        o = max(o, float(((d[i] > 0.25) & (d[i] > 4 * np.maximum(d[i - 1], d[i + 1]))).mean()))
    return 100 * o


def table(ref, our, bars, names=None):
    """rows (key, reference, ours, difference, low, high, verdict). bars: {key:[low,high]} or {key:"why it cannot be measured"}."""
    R = []
    for k, b in bars.items():
        r, o = ref.get(k), our.get(k)
        if isinstance(b, str):
            R.append((k, r, o, None, None, None, "not measurable: " + b))
            continue
        bad = o is None or o != o
        R.append(
            (
                k,
                r,
                o,
                None if bad or r is None else o - r,
                b[0],
                b[1],
                "no number" if bad else "yes" if b[0] <= o <= b[1] else "NO",
            )
        )
    return R
