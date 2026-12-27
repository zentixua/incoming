"""Map of every difference between a reference and ours, over the whole picture and the whole clip (fingerprint.py runs it).

Input: two lists of frames already on ONE scale, place and clock, and a mask of what both show. A picture is cut into cells;
a cell has light (L), colour (a, b), texture (contrast by octave), edge (sharpest step), motion (px a second) and change
(what changed on the spot once motion is taken out: fading, flicker). Lumps of two real events never match one to one, so
a cell of ours takes the LEAST difference to the reference's cells within +-near cells and +-late frames. A difference is
told in tolerances, which come from real events by tolerances(), before ours is looked at.
"""

import cv2
import numpy as np
from scipy import ndimage as nd

from measures import logl

G = ("light", "colour", "texture", "edge", "motion", "change")
FLOOR = dict(
    light=4.0, colour=4.0, texture=0.25, edge=0.35, motion=6.0, change=0.02
)  # below these no eye and no codec tells (est.)


def lab(f):
    return cv2.cvtColor(f.astype(np.float32) / 255, cv2.COLOR_BGR2LAB)


def bal(ref, our, mask):
    """One exposure and tint for the whole clip: (scale of L, shift of L, a, b) that takes ours to the reference. Report it: it hides nothing by itself."""
    A = np.concatenate([lab(f)[mask][::97] for f in ref[::4]])
    B = np.concatenate([lab(f)[mask][::97] for f in our[::4]])
    sp = lambda x: np.subtract(*np.percentile(x, [90, 10]))
    k = float(np.clip(sp(A[:, 0]) / max(sp(B[:, 0]), 1), 0.5, 2))
    return np.array(
        [k, np.median(A[:, 0]) - k * np.median(B[:, 0]), *(np.median(A[:, 1:], 0) - np.median(B[:, 1:], 0))]
    )


def cells(F, fps, mask, cell=32, b=(1, 0, 0, 0), grain=0.0):
    """(time, rows, cols, channel): L,a,b, 4 octaves, edge, motion x, y, change; and the share of each cell that is valid."""
    h, w = F[0].shape[:2]
    H, W = h // cell, w // cell
    m = mask.astype(np.float32)
    av = lambda x: cv2.resize((x * m)[: H * cell, : W * cell], (W, H), interpolation=cv2.INTER_AREA)
    ok = av(np.ones_like(m))
    d = np.maximum(ok, 1e-6)
    o = []
    p = None
    for f in F:
        q = lab(f)
        c = [av(q[..., 0]) / d * b[0] + b[1], av(q[..., 1]) / d + b[2], av(q[..., 2]) / d + b[3]]
        L = logl(f)
        for s in (1, 2, 4, 8):
            B = cv2.GaussianBlur(L, (0, 0), s) - cv2.GaussianBlur(L, (0, 0), 2 * s)
            c.append(np.sqrt(np.maximum(av(B * B) / d - (av(B) / d) ** 2 - (grain / s) ** 2, 0)))
        g = np.hypot(cv2.Sobel(L, 5, 1, 0), cv2.Sobel(L, 5, 0, 1)) / 8 * m
        c.append(
            nd.maximum_filter(cv2.GaussianBlur(g, (0, 0), 1), cell)[
                cell // 2 : H * cell : cell, cell // 2 : W * cell : cell
            ]
        )
        y = np.uint8(np.clip(q[..., 0] * 2.55, 0, 255))
        if p is None:
            c += [c[0] * 0] * 3
        else:
            v = cv2.calcOpticalFlowFarneback(p[0], y, None, 0.5, 4, 25, 3, 7, 1.5, 0)
            X, Y = np.meshgrid(np.arange(w, dtype=np.float32), np.arange(h, dtype=np.float32))
            back = cv2.remap(p[1], X - v[..., 0], Y - v[..., 1], cv2.INTER_LINEAR, borderMode=cv2.BORDER_REPLICATE)
            r = cv2.GaussianBlur(L - back, (0, 0), 3)
            c += [av(v[..., 0]) / d * fps, av(v[..., 1]) / d * fps, av(r) / d * fps]
        p = (y, L)
        o.append(np.stack(c, -1))
    if len(o) > 1:
        o[0][..., 8:] = o[1][..., 8:]
    return np.stack(o), ok


def parts(a, b):
    e = 0.01
    return np.stack(
        [
            abs(a[..., 0] - b[..., 0]),
            np.hypot(a[..., 1] - b[..., 1], a[..., 2] - b[..., 2]),
            np.sqrt((np.log((a[..., 3:7] + e) / (b[..., 3:7] + e)) ** 2).mean(-1)),
            abs(np.log((a[..., 7] + 0.02) / (b[..., 7] + 0.02))),
            np.hypot(a[..., 8] - b[..., 8], a[..., 9] - b[..., 9]),
            abs(a[..., 10] - b[..., 10]),
        ],
        -1,
    )


def differ(ref, our, near=1, late=2):
    n, H, W = our.shape[:3]
    best = np.full((n, H, W, len(G)), np.inf)
    for t in range(-late, late + 1):
        for y in range(-near, near + 1):
            for x in range(-near, near + 1):
                T = np.arange(n) + t
                Y = np.arange(H) + y
                X = np.arange(W) + x
                r = ref[np.clip(T, 0, n - 1)][:, np.clip(Y, 0, H - 1)][:, :, np.clip(X, 0, W - 1)]
                best = np.minimum(best, parts(r, our))
    return best


def tolerances(ref, others, ok, q=95, **k):
    """The spread of REAL events, per group: the q-th percentile of their own maps, never under FLOOR. others: one cell array or a list of
    them (a second burst; or, where there is only one take, honest repeats of it: shifted, other half, lens, gamma)."""
    o = {g: FLOOR[g] for g in G}
    for b in others if isinstance(others, (list, tuple)) else [others]:
        d = np.maximum(differ(ref, b, **k), differ(b, ref, **k))[:, ok > 0.9]
        for i, g in enumerate(G):
            o[g] = float(max(o[g], np.percentile(d[..., i], q)))
    return o


def worst(D, tol, ok, T, cell=32, least=3, name=None, known=()):
    """Regions joined over place and time, heaviest first: (weight, group, from s, to s, box px, mean and greatest in tolerances).
    known: [(box px, from s, to s, groups or None, why)]: such a region stays in the list, marked with its reason, never dropped."""
    out = []
    for i, g in enumerate(G):
        r = D[..., i] / tol[g] * (ok > 0.6)
        l, n = nd.label(r > 1, np.ones((3, 3, 3)))
        for k, s in enumerate(nd.find_objects(l), 1):
            v = r[s][l[s] == k]
            if len(v) < least:
                continue
            out.append(
                dict(
                    weight=round(float((v - 1).sum()), 1),
                    group=g,
                    t=(round(float(T[s[0].start]), 2), round(float(T[s[0].stop - 1]), 2)),
                    box=tuple(
                        int(z) for z in (s[2].start * cell, s[1].start * cell, s[2].stop * cell, s[1].stop * cell)
                    ),
                    mean=round(float(v.mean()), 1),
                    top=round(float(v.max()), 1),
                    where=name(s) if name else "",
                )
            )
    for a in out:
        x = a["box"]
        for bx, t0, t1, gr, why in known:
            c = ((x[0] + x[2]) / 2, (x[1] + x[3]) / 2)
            if (
                bx[0] <= c[0] <= bx[2]
                and bx[1] <= c[1] <= bx[3]
                and a["t"][0] >= t0
                and a["t"][1] <= t1
                and (gr is None or a["group"] in gr)
            ):
                a["known"] = why
    return sorted(out, key=lambda a: -a["weight"])


def share(D, tol, ok):
    return {g: round(float((D[:, ok > 0.6][..., i] > tol[g]).mean()), 3) for i, g in enumerate(G)}


def sheet(ref, our, D, tol, ok, i, path, cell=32):
    """One moment: reference, ours, and the six maps over ours; red from 1 tolerance, full at 3."""
    pic = [ref[i], our[i]]
    for j, g in enumerate(G):
        r = np.clip(D[i, ..., j] / tol[g] - 1, 0, 2) / 2 * (ok > 0.6)
        r = cv2.resize(r.astype(np.float32), (D.shape[2] * cell, D.shape[1] * cell), interpolation=cv2.INTER_NEAREST)
        a = (our[i] * 0.45).astype(np.uint8)
        a[: r.shape[0], : r.shape[1], 2] = np.maximum(
            a[: r.shape[0], : r.shape[1], 2], (r > 0) * 70 + np.uint8(r * 185)
        )
        cv2.putText(a, g, (8, 24), 0, 0.8, (255, 255, 255), 2)
        pic.append(a)
    cv2.imwrite(path, cv2.vconcat([cv2.hconcat(pic[:4]), cv2.hconcat(pic[4:])]))
