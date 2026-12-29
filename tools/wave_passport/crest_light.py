"""The light of the crest and the height of the dark face over the first two seconds of the approach. `uv run tools/wave_passport/crest_light.py <take> ...`

At marked columns the crest is the strongest step from light to dark near the mark; the foot of the face is marked by eye, for a wood or a haze hides it: marks.json of the take, {"frame": [[top, foot] or null, ...]} for columns 200, 500, 800,
1100, 1350 of 1920.
"""
# /// script
# dependencies = ["numpy", "opencv-python-headless"]
# ///
import json
import sys

import cv2
import numpy as np

from source import Take

COLUMNS = (200, 500, 800, 1100, 1350)


def measure(folder):
    t = Take(folder)
    marks = json.loads((t.path / "marks.json").read_text())
    say, tops, tall = [folder], {}, []
    for j, row in marks.items():
        g = cv2.GaussianBlur(t.frame(int(j)).astype("f4").mean(2), (0, 0), 1.2)
        top, face = [], []
        for x, m in zip(COLUMNS, row):
            if m is None:
                face.append(0)
                continue
            p = g[:, x - 20 : x + 20].mean(1)
            y = min(range(m[0] - 7, m[0] + 8), key=lambda y: p[y + 3] - p[y - 3])
            top.append((x, y))
            face.append(m[1] - y)
        tops[int(j)] = top
        tall.append(np.mean(face) / t.height * 100)
    say.append("  dark face, % of the frame's height, at " + "/".join(f"{int(j) / t.fps:.1f}" for j in marks) + " s: " + "/".join(f"{x:.1f}" for x in tall))
    for a, b in ((150, 700), (700, 1300)):
        rows, off = [], np.arange(-30, 16)
        for j, top in tops.items():
            y = t.frame(j).astype("f4") @ np.float32([0.114, 0.587, 0.299])
            xs = np.arange(a, min(b, top[-1][0] + 1))
            g, around = cv2.GaussianBlur(y, (0, 0), 1), np.arange(-12, 13)
            r = np.clip((np.interp(xs, *zip(*top))[:, None] + around).round().astype(int), 5, t.height - 8)
            d = g[r + 2, xs[:, None]] - g[r - 2, xs[:, None]]
            back = np.zeros(d.shape, int)
            for i in range(1, len(xs)):
                w = np.stack([np.roll(d[i - 1], s) + 2 * abs(s) + 1e9 * ((np.arange(25) - s < 0) | (np.arange(25) - s > 24)) for s in (-1, 0, 1)])
                back[i] = w.argmin(0) - 1
                d[i] += w.min(0)
            k = [d[-1].argmin()]
            for i in range(len(xs) - 1, 0, -1):
                k.append(k[-1] - back[i, k[-1]])
            at = r[np.arange(len(xs)), k[::-1]]
            rows.append(y[at[:, None] + off, xs[:, None]])
        rows = np.vstack(rows)
        part = lambda u, v: rows[:, (off >= u) & (off <= v)].mean(1)
        edge, sea, face = rows[:, (off >= -8) & (off < 0)].max(1), part(-28, -12), part(4, 12)
        middle = np.median(rows, 0)
        say.append(f"  columns {a}-{b}: edge to face {np.median(edge / face):.2f}, edge to mass {np.median(edge / sea):.2f}, mass to face {np.median(sea / face):.2f}; across the crest, pixels behind it to under it: " + " ".join(f"{i}:{middle[off == i][0]:.0f}" for i in (-28, -20, -14, -8, -4, 0, 4, 12)))
    return "\n".join(say)


if __name__ == "__main__":
    for name in sys.argv[1:]:
        print(measure(name))
