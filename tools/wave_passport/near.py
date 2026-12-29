"""The mass that comes over the eye: how a puff flies from the moment the front takes it, how the mass churns, how long a lump is known again. `uv run tools/wave_passport/near.py <take> ...`

The flow between frames is dense optical flow, checked forth and back; a pixel is laid on the dust's surface, taken to stand .92 of a crest high .12 s after the front. A puff's way is chained from frame to frame and seen
across the line of sight, less what the camera itself moved.
"""
# /// script
# dependencies = ["numpy", "opencv-python-headless"]
# ///
import multiprocessing as mp
import sys
import warnings

import cv2
import numpy as np

from source import Take

warnings.filterwarnings("ignore", category=RuntimeWarning)
UP = np.array([0, 1.0, 0])
AHEAD = np.array([-1.0, 0, 0])
SIDE = np.cross(AHEAD, UP)
HIGH, RISES = 0.92, 0.12
AGES = np.array([0.05, 0.08, 0.12, 0.17, 0.25, 0.35, 0.5, 0.7, 0.9])
T = None
FLOW = {}


def even(g):
    return cv2.createCLAHE(4, (10, 10)).apply(cv2.GaussianBlur(g, (0, 0), 1.0))


def flow(j):
    dis = cv2.DISOpticalFlow_create(2)
    dis.setFinestScale(1)
    a, b = even(T.grey(j)), even(T.grey(j + 1))
    f, back = dis.calc(a, b, None), dis.calc(b, a, None)
    h, w = a.shape
    yy, xx = np.mgrid[0:h, 0:w].astype("f4")
    off = f + cv2.remap(back, xx + f[..., 0], yy + f[..., 1], 1)
    f[np.hypot(off[..., 0], off[..., 1]) > 3] = np.nan
    return f


def surface(j, xy, most):
    """Where pixels meet the dust: place, age, distance, whether they do."""
    v, s = T.ray(j, xy), np.geomspace(13, most, 420)
    x = T.at[j] * [1, 0, 1] + [0, T.eye(j), 0] + v[:, None] * s[None, :, None]
    age = T.age(j, x)
    hit = (x[..., 1] <= HIGH * T.crest * np.clip(age / RISES, 0, 1)) | (x[..., 1] <= 0)
    k, i = hit.argmax(1), np.arange(len(xy))
    return x[i, k], age[i, k], s[k], hit.any(1)


def across(j, xy, c):
    """Where a pixel meets the upright plane along the wave's way through a place: m ahead, up."""
    v, o = T.ray(j, xy), T.at[j]
    g = o + v * (((c - o) @ SIDE) / (v @ SIDE))[:, None] - c
    return np.c_[g @ AHEAD, g @ UP]


def moved(j, p, r):
    """The median flow of a patch of half width r at each place."""
    out, f = np.full_like(p, np.nan), FLOW[j]
    h, w = f.shape[:2]
    for i, (q, x) in enumerate(zip(r, p)):
        if np.isfinite(x[0]) and q < x[0] < w - 1 - q and 372 < x[1] < h - 2 - q:
            a, b = x.astype(int)
            s = f[b - q : b + q + 1, a - q : a + q + 1].reshape(-1, 2)
            m = np.isfinite(s[:, 0])
            if m.mean() > 0.4:
                out[i] = np.median(s[m], 0)
    return out


def puffs(j):
    """Ways of puffs first seen in frame j, just raised: age, m ahead, m high, by age."""
    p = np.array([(x, y) for y in range(385, 780, 10) for x in range(80, 1850, 16)], float)
    c, age, s, ok = surface(j, p, 330)
    k = ok & (age > 0.02) & (age < 0.1) & (s < 297) & (np.abs(T.ray(j, p) @ SIDE) > 0.35)
    p, c, age, s = p[k], c[k], age[k], s[k]
    many = round(T.fps * 1.08)
    way = np.full((len(p), many, 3), np.nan)
    if len(p) < 5:
        return way
    zero, r = across(j, p, c), np.clip(0.07 * T.f * 33 / s, 5, 26).astype(int)
    for n in range(many):
        if j + n not in FLOW:
            break
        z = across(j + n, p, c)
        way[:, n] = np.c_[age + n / T.fps, z[:, 0] - zero[:, 0], z[:, 1] - zero[:, 1] + c[:, 1]]
        p = p + moved(j + n, p, r)
    return way


def still(j, x):
    """Where places that stand still are seen."""
    d = x - T.at[j]
    c = d @ T.turned(j).T
    return T.centre + T.f * c[:, :2] / c[:, 2:]


def churns(j):
    """Speeds aside and down of places on the mass over .17 s, by age and distance; and how far each goes up in .25 s."""
    p = np.array([(x, y) for y in range(372, 780, 12) for x in range(60, 1870, 24)], float)
    c, age, s, ok = surface(j, p, 990)
    k = ok & (np.abs(T.ray(j, p) @ SIDE) > 0.25)
    p, c, age, s = p[k], c[k], age[k], s[k]
    start, r, many, each = p.copy(), np.maximum(np.clip(0.12 * T.f * 33 / s, 9, 48) // 2, 3).astype(int), 6, max(round(T.fps / 24), 1)
    # step by step, for a lump lost on the way still tells of its beginning: only those that lived to the end were calm ones
    step, before = np.full((len(p), many, 2), np.nan), np.zeros_like(p)
    for n in range(many * each):
        if j + n not in FLOW:
            break
        p = p + moved(j + n, p, r)
        if (n + 1) % each == 0:
            off = p - start - (still(j + n + 1, c) - still(j, c))
            step[:, n // each] = (off - before) * s[:, None] / T.f * T.fps / each
            before = off
    k = np.isfinite(step[:, 0, 0])
    return np.c_[age, s, start, np.full(len(s), j), np.nanmean(step[:, :4], 1), -0.25 * np.nanmean(step[..., 1], 1)][k]


def lives():
    """Share of lumps known again after so many 24ths of a second."""
    unit, js = T.fps / 24, list(range(T.count))
    first = max(round((T.passes - 1.22) * T.fps), 0)
    g = {j: cv2.createCLAHE(3, (8, 8)).apply(cv2.GaussianBlur(T.grey(j), (0, 0), 1)) for j in js[first:]}
    lk = dict(winSize=(41, 41), maxLevel=3, criteria=(3, 30, 0.01))
    at, all_ = [round(k * unit) for k in range(17)], []
    for j0 in range(first + round(6 * unit), js[-1] - at[6], max(round(3 * unit), 1)):
        m = np.zeros_like(g[j0])
        m[372:612, 60:1860] = 255
        p = cv2.goodFeaturesToTrack(g[j0], 250, 0.01, 16, mask=m, blockSize=15)
        if p is None:
            continue
        good, begin, seen, second = np.ones(len(p), bool), p.copy(), {0: np.ones(len(p))}, None
        piece = [cv2.getRectSubPix(g[j0], (41, 41), tuple(map(float, q))) for q in p[:, 0]]
        for n in range(1, min(at[-1], js[-1] - j0) + 1):
            q, ok, _ = cv2.calcOpticalFlowPyrLK(g[j0 + n - 1], g[j0 + n], p, None, **lk)
            b, ok2, _ = cv2.calcOpticalFlowPyrLK(g[j0 + n], g[j0 + n - 1], q, None, **lk)
            good &= (ok[:, 0] > 0) & (ok2[:, 0] > 0) & (np.hypot(*(b - p)[:, 0].T) < 2)
            if n in at:
                seen[at.index(n)] = np.array([cv2.matchTemplate(cv2.getRectSubPix(g[j0 + n], (47, 47), tuple(map(float, x))), t, 5).max() if a else 0 for x, t, a in zip(q[:, 0], piece, good)])
            p = q
            if n == at[2]:
                second = np.where(good, np.hypot(*(p - begin)[:, 0].T) / 2, np.nan)
        k = second > 4
        all_.append(np.array([seen.get(i, np.full(len(good), np.nan))[k] for i in range(17)]))
    s = np.concatenate(all_, 1)
    life = (np.cumprod(np.nan_to_num(s) > 0.6, 0)).sum(0) - 1
    return s.shape[1], [100 * np.mean(life[~np.isnan(s[k])] >= k) for k in (2, 4, 6, 8, 12)]


def measure(folder):
    global T, FLOW
    T, FLOW = Take(folder), {}
    for j in range(T.count):
        T.frame(j)
    begin = max(round((T.passes - 1.63) * T.fps), 0)
    fork = mp.get_context("fork")
    with fork.Pool(4) as pool:
        FLOW = dict(zip(range(begin, T.count - 1), pool.map(flow, range(begin, T.count - 1), 2)))
    each = max(round(T.fps / 24), 1)
    with fork.Pool(4) as pool:
        lump = pool.apply_async(lives)
        way = np.concatenate(pool.map(puffs, range(begin, T.count - 4 * each, each), 1))
        mass = np.concatenate(pool.map(churns, range(max(round((T.passes - 0.97) * T.fps), 0), T.count - 3 * each, 2 * each), 1))
        lump = lump.get()
    say = [f"{folder}: {len(way)} puffs; ahead and up, m/s, by seconds since the front"]
    rows = []
    for w in way:
        k = np.isfinite(w[:, 1])
        if k.sum() < 4:
            continue
        a = w[k]
        z = np.array([np.interp(AGES, a[:, 0], a[:, i], left=np.nan, right=np.nan) for i in (1, 2)]).T
        rows.append(z)
    rows, far = np.array(rows), np.zeros(2)
    for i in range(len(AGES) - 1):
        d = rows[:, i + 1] - rows[:, i]
        d = d[np.isfinite(d[:, 0])]
        if len(d) < 20:
            continue
        m = np.median(d, 0)
        far += m
        v = m / (AGES[i + 1] - AGES[i])
        say.append(f"  {AGES[i]:.2f}-{AGES[i + 1]:.2f} s: ahead {v[0]:6.1f}, up {v[1]:6.1f} | way ahead {far[0]:5.1f} m, up {far[1]:5.1f} m, {len(d)}")
    q = mass[(mass[:, 1] > 33) & (mass[:, 1] < 462)]
    out = []
    for a, b in ((0.1, 0.2), (0.2, 0.35), (0.35, 0.6), (0.6, 1), (1, 1.6)):
        v = []
        for near, far_ in ((33, 132), (132, 462)):
            k = q[(q[:, 0] >= a) & (q[:, 0] < b) & (q[:, 1] > near) & (q[:, 1] < far_)]
            d = k[:, 5:7].copy()
            for j in np.unique(k[:, 4]):
                d[k[:, 4] == j] -= np.nanmedian(d[k[:, 4] == j], 0)
            if np.isfinite(d[:, 0]).sum() > 100:
                v.append(np.hypot(*(1.48 * np.nanmedian(np.abs(d), 0))))
        out.append(f"{np.mean(v):.0f}" if v else "-")
    say.append("  churning, m/s, at .15/.3/.5/.8/1.3 s: " + "/".join(out))
    k = q[(q[:, 0] > 0.25) & (q[:, 0] < 1.6) & np.isfinite(q[:, 7]) & (np.abs(q[:, 7]) < 20)]
    share, light = k[:, 7], []
    for j in np.unique(k[:, 4]):
        n = k[k[:, 4] == j]
        if len(n) < 40:
            continue
        lit = cv2.GaussianBlur(((T.frame(int(j)).astype("f4") / 255) ** 2.2) @ np.array([0.07, 0.72, 0.21], "f4"), (0, 0), 2)
        value = lit[n[:, 3].astype(int), n[:, 2].astype(int)]
        xy = n[:, 2:4] * n[:, 1:2] / T.f
        for i in range(len(n)):
            z = value[np.hypot(*(xy - xy[i]).T) < 20]
            if len(z) > 8:
                light.append(np.percentile(z, 90) / np.percentile(z, 10))
    say.append(f"  in .25 s {100 * np.mean(share < -1):.0f} % sank and {100 * np.mean(share > 1):.0f} % rose by over 1 m | light to dark within 20 m {np.median(light):.1f}")
    say.append(f"  of {lump[0]} lumps known again after 2/4/6/8/12 frames of 24: " + "/".join(f"{x:.0f}" for x in lump[1]) + " %")
    return "\n".join(say)


if __name__ == "__main__":
    for name in sys.argv[1:]:
        print(measure(name), flush=True)
