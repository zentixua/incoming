# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "scipy", "pillow", "opencv-python-headless"]
# ///
"""The digital fingerprint of a take: its look and motion in numbers over the whole picture and the whole clip, so that
nothing out of place is missed. One command, whatever there is to compare with (when to take it: skill `look`):

  uv run tools/fingerprint.py OUR --life S,S,... --ref CLIP --ref-at S --out DIR   first: the whole life side by side
  uv run tools/fingerprint.py OUR --window=A,B --out DIR                      the take by itself
  ... --ref CLIP --ref-at S                                                   against a reference
  ... --before CLIP [--before-at S]                                           against our take before the change
      [--at S] [--crop x0,y0,x1,y1] [--ref-crop ...] [--before-crop ...] [--empty S] [--fps 24] [--width 960]
      [--body x0,y0,x1,y1] [--ref-body ...] [--before-body ...]             the outline of the effect as well
      [--ref-pace K]                                                         with --life: the reference runs K times slower than life

A take is a video or a directory of PNG frames evenly apart (their seconds are those in the names, `_<second>s.png`). --at, --ref-at and --before-at are the second of the same event in each
clip, --window the seconds about it. Crops (fractions of the frame) bring the takes to one framing; they are
not for looking at the fault alone. The quick loop is a short window of the whole frame with --before.

  life         life.jpg: the reference, the take before and ours at the same seconds of the event, one under another. With --body each
               effect is cut out and brought to one height, its outline drawn (green), and the outlines laid over each other; printed: its width
               at ten heights and its height in shares of its own at the last moment all clips have. Grey: the clip has no such second. "cut": the effect
               leaves the picture or its box (widen it); with its top cut off the outline is left out. Look here before any number; without --window nothing else is done.
  numbers      light, colour, texture, edge, motion, change and flicker as means over the picture, for each take.
  by itself    faults that need no reference: flicker (light goes there and back between frames), jump (light changes in one
               frame), vanish (goes or appears on the spot), all with motion taken out (vanish: up to
               about 200 px/s; faster matter is listed though it only moved). With --empty S, a second before the effect
               seen by the same still camera, also in the effect alone: line (a long straight border), repeat (copied
               pieces), hole (background through it). A flash or a spark that belongs there is listed too: the eye says which is a fault.
  form         with --body, a frame of its own round the effect alone in each take: background on its left, right and above, the
               bottom edge through its foot, above low dust. The effect is cut out (GrabCut) and its width at ten heights, in
               shares of its widest, and height by width are compared, so scale and place do not matter. Look at form.jpg first: where the
               green line does not follow the effect the numbers are void; fire inside its own glow and a thin veil of dust are cut
               badly. Two real bursts differ in form too: a difference is a question to the eye, not yet a fault.
  differences  the map against --ref or --before by group: what ours has too much and what it lacks, in tolerances.
               --ref: both must show the same scene (distance, lens, second). Tolerances are the spread of the same footage
               looked at 0.08 s early and late, 4 % larger and smaller, with gamma 0.87 and 1.15; ours is first brought to
               its exposure and tint, which is printed. Lumps of two events never match one to one, so a cell takes
               its nearest likeness among its neighbours. Texture against --ref tells soft from sharp, not real from false:
               two real bursts differ in it as much as ours does (so do the learned measures, LPIPS and DISTS). Take sharp footage: a soft one calls our detail a fault.
               --before: the same camera and seconds; tolerances are the least the eye tells.

DIR gets found.json (every region, heaviest first) and sheets of 8 moments, red where out. The aim is not an empty list:
nothing may stand out. The numbers see only what they were taught and never say that it is beautiful.
Footage and its frames never go into the repository.
"""

from __future__ import annotations

import argparse
import json
import sys
from concurrent.futures import ThreadPoolExecutor
from dataclasses import dataclass
from pathlib import Path

import cv2
import numpy as np
from scipy import ndimage

sys.path.insert(0, str(Path(__file__).resolve().parent))
from clip_metrics import AGE, frame_files, fractions  # noqa: E402

CELL = 32  # px of the common scale
GROUPS = ("light", "colour", "texture", "edge", "motion", "change")
# below these neither the eye nor a codec tells (est.): Lab units, log ratios, px/s, log light per second
FLOOR = np.array([4.0, 4.0, 0.25, 0.35, 6.0, 0.6])
FLICKER = 0.02  # log light there and back between frames, mean over half a second (est.: our steady dust shows 0.005-0.01)
JUMP = 0.25  # log light in one frame, and 4 times what the frames about it change
VANISH = 0.25  # log light left over a quarter of a second once motion is taken out
LINE = 0.12  # of the picture's width: a straight border this long is not smoke's own (est.)
HEIGHTS = 10  # of the body, from its top
FORM = 0.12  # of the body's widest, and log of height by width: less is no other form (est.)
REPEAT = 0.5  # autocorrelation of the fine detail: a visible repeat


@dataclass
class Take:
    frames: list[np.ndarray]  # BGR on the common scale
    shown: np.ndarray  # the second of each frame in its own clip


LINEAR = (np.arange(256, dtype=np.float32) / 255) ** 2.2


def light(frame: np.ndarray) -> np.ndarray:
    """Natural logarithm of linear luminance: exposure is a shift."""
    return np.log(LINEAR[frame] @ np.array([0.0722, 0.7152, 0.2126], np.float32) + 0.003)


def lab(frame: np.ndarray) -> np.ndarray:
    return cv2.cvtColor(frame.astype(np.float32) / 255, cv2.COLOR_BGR2LAB)


def blur(a: np.ndarray, sigma: float) -> np.ndarray:
    return cv2.GaussianBlur(a, (0, 0), sigma)


class Clip:
    """A video or a directory of frames, cropped and brought to one size."""

    def __init__(self, path: str, at: float, crop):
        self.path, self.at, self.files = path, at, None
        self.start = 0.0  # the second of the first frame: a directory's names may start elsewhere
        if Path(path).is_dir():
            self.files, self.fps = frame_files(Path(path), 30.0, None, Path())
            if not self.files:
                raise SystemExit(f"no PNG frames in {path}")
            ages = [AGE.search(f.name) for f in self.files]
            self.start = float(ages[0].group(1)) if all(ages) else 0.0
            if all(ages) and len(ages) > 2:
                steps = np.diff([float(m.group(1)) for m in ages])
                if steps.max() > 1.5 * np.median(steps) + 0.002:
                    raise SystemExit(f"{path}: frames unevenly apart (up to {steps.max():.2f} s); take a clip")
            h, w = cv2.imread(str(self.files[0])).shape[:2]
        else:
            c = cv2.VideoCapture(path)
            self.fps = c.get(cv2.CAP_PROP_FPS)
            w, h = c.get(cv2.CAP_PROP_FRAME_WIDTH), c.get(cv2.CAP_PROP_FRAME_HEIGHT)
            if not w or not self.fps:
                raise SystemExit(f"cannot read {path}")
        x0, y0, x1, y1 = crop
        self.box = np.s_[round(y0 * h) : round(y1 * h), round(x0 * w) : round(x1 * w)]
        self.aspect = (x1 - x0) * w / ((y1 - y0) * h)

    def read(self, start: float, end: float, size, room: float = 0.0, short: bool = False) -> Take:
        """Every frame shown in start..end seconds about the event, and in `room` seconds more on each side where there are;
        a clip that ends sooner is refused unless `short`."""
        a, b = self.at + start - self.start, self.at + end - self.start
        first = max(0, int(np.floor((a - room) * self.fps + 1e-3)))
        last = int(np.floor((b + room) * self.fps + 1e-3))
        frames = []
        if last < 0:
            raise SystemExit(f"{self.path} does not cover {a + self.start:.2f}..{b + self.start:.2f} s")
        if self.files is not None:
            source = (cv2.imread(str(f)) for f in self.files[first : last + 1])
        else:
            source = self._decode(first, last)
        for f in source:
            frames.append(cv2.resize(f[self.box], size, interpolation=cv2.INTER_AREA))
        if not frames or not short and (a < -0.05 or first + len(frames) < b * self.fps - 1):
            raise SystemExit(f"{self.path} does not cover {a + self.start:.2f}..{b + self.start:.2f} s")
        return Take(frames, self.start + (first + np.arange(len(frames))) / self.fps)

    def _decode(self, first: int, last: int):
        c = cv2.VideoCapture(self.path)
        for k in range(last + 1):  # counted from the start: seeking is not exact in every container
            if not c.grab():
                return
            if k >= first:
                yield c.retrieve()[1]

    def sample(self, take: Take, times: np.ndarray, shift: float = 0.0) -> Take:
        """The frame on screen at each time."""
        i = np.searchsorted(take.shown, self.at + times + shift + 1e-3, "right") - 1
        i = np.clip(i, 0, len(take.frames) - 1)
        return Take([take.frames[k] for k in i], take.shown[i])


# ---- cells: the look and motion of a take on a grid of CELL px


def balance(ref: Take, our: Take) -> np.ndarray:
    """One exposure and tint for the whole clip: scale and shift of L, shifts of a and b that take ours to the reference."""
    a, b = (np.concatenate([lab(f).reshape(-1, 3)[::97] for f in t.frames[::4]]) for t in (ref, our))
    spread = [max(np.subtract(*np.percentile(x[:, 0], [90, 10])), 1) for x in (a, b)]
    k = float(np.clip(spread[0] / spread[1], 0.5, 2))
    ma, mb = np.median(a, 0), np.median(b, 0)
    return np.array([k, ma[0] - k * mb[0], ma[1] - mb[1], ma[2] - mb[2]])


def cells(take: Take, pool) -> np.ndarray:
    """(time, row, column, channel): L, a, b, texture in 4 octaves of size, sharpest edge, motion x and y in px/s, change
    on the spot per second once that motion is taken out."""
    h, w = take.frames[0].shape[:2]
    rows, cols = h // CELL, w // CELL
    x, y = np.meshgrid(np.arange(w, dtype=np.float32), np.arange(h, dtype=np.float32))

    def mean(a):
        return cv2.resize(a[: rows * CELL, : cols * CELL], (cols, rows), interpolation=cv2.INTER_AREA)

    def one(i):
        f = take.frames[i]
        q, l = lab(f), light(f)
        out = [mean(q[..., k]) for k in range(3)]
        for s in (1, 2, 4, 8):
            band = blur(l, s) - blur(l, 2 * s)
            out.append(np.sqrt(np.maximum(mean(band * band) - mean(band) ** 2, 0)))
        slope = blur(np.hypot(cv2.Sobel(l, 5, 1, 0), cv2.Sobel(l, 5, 0, 1)) / 8, 1)[: rows * CELL, : cols * CELL]
        out.append(slope.reshape(rows, CELL, cols, CELL).max((1, 3)))
        dt = take.shown[i] - take.shown[i - 1] if i else 0
        if dt > 0:
            old = take.frames[i - 1]
            grey = [np.uint8(np.clip(lab(g)[..., 0] * 2.55, 0, 255)) for g in (old, f)]
            v = cv2.calcOpticalFlowFarneback(*grey, None, 0.5, 4, 25, 3, 7, 1.5, 0)
            back = cv2.remap(light(old), x - v[..., 0], y - v[..., 1], cv2.INTER_LINEAR, borderMode=cv2.BORDER_REPLICATE)
            out += [mean(v[..., 0]) / dt, mean(v[..., 1]) / dt, mean(blur(l - back, 3)) / dt]
        else:  # the first frame, or the same one still on screen: filled below
            out += [np.full((rows, cols), np.nan)] * 3
        return np.stack(out, -1)

    o = np.stack(list(pool.map(one, range(len(take.frames)))))
    known = [i for i in range(len(o)) if not np.isnan(o[i, 0, 0, 8])]
    for i in range(len(o)):
        if i not in known:
            o[i, ..., 8:] = o[min(known, key=lambda k: abs(k - i)), ..., 8:] if known else 0
    return o


def tinted(grid: np.ndarray, tint: np.ndarray) -> np.ndarray:
    """Cells of the take brought to another's exposure and tint (`balance`)."""
    out = grid.copy()
    out[..., :3] = out[..., :3] * (tint[0], 1, 1) + tint[1:]
    return out


def scaled(a: np.ndarray) -> np.ndarray:
    """Cells with texture and edge as logarithms: their ratios become differences."""
    out = np.array(a, np.float32)
    out[..., 3:7] = np.log(out[..., 3:7] + 0.01)
    out[..., 7] = np.log(out[..., 7] + 0.02)
    return out


def parts(a: np.ndarray, b: np.ndarray) -> np.ndarray:
    """The difference of two cells (`scaled`) in each of GROUPS."""
    d = a - b
    s = d * d
    return np.stack([abs(d[..., 0]), np.sqrt(s[..., 1] + s[..., 2]), np.sqrt(s[..., 3:7].mean(-1)), abs(d[..., 7]), np.sqrt(s[..., 8] + s[..., 9]), abs(d[..., 10])], -1)


def differ(a: np.ndarray, b: np.ndarray, late: int = 2) -> np.ndarray:
    """By cell and group, both ways: what one has too much and what it lacks. Each cell against its nearest likeness within
    one cell and `late` frames of the other."""
    n, rows, cols = a.shape[:3]
    a, b = scaled(a), scaled(b)

    def least(of, among):
        best = np.full((n, rows, cols, len(GROUPS)), np.inf, np.float32)
        for t in range(-late, late + 1):
            for y in (-1, 0, 1):
                for x in (-1, 0, 1):
                    i, j, k = (np.clip(np.arange(m) + s, 0, m - 1) for m, s in ((n, t), (rows, y), (cols, x)))
                    best = np.minimum(best, parts(among[i][:, j][:, :, k], of))
        return best

    return np.maximum(least(a, b), least(b, a))


def repeats(clip: Clip, whole: Take, ref: Take, times: np.ndarray) -> list[Take]:
    """The same footage looked at a little otherwise: the spread no difference may be told under."""
    h, w = ref.frames[0].shape[:2]
    out = [clip.sample(whole, times, s) for s in (-0.083, 0.083)]
    for k in (0.96, 1.04):
        m = np.array([[k, 0, w / 2 * (1 - k)], [0, k, h / 2 * (1 - k)]])
        out.append(Take([cv2.warpAffine(f, m, (w, h), borderMode=cv2.BORDER_REPLICATE) for f in ref.frames], ref.shown))
    for e in (0.87, 1.15):
        curve = np.uint8((np.arange(256) / 255.0) ** e * 255 + 0.5)
        out.append(Take([curve[f] for f in ref.frames], ref.shown))
    return out


# ---- faults that need no reference


def carried(a: np.ndarray, b: np.ndarray) -> np.ndarray:
    """b less a, both log light, once a is carried onto b by a flow smoothed over 10 px: a free flow would explain a fade as
    motion. Zero where the flow reaches over the picture's border."""
    h, w = a.shape
    x, y = np.meshgrid(np.arange(w, dtype=np.float32), np.arange(h, dtype=np.float32))
    grey = [np.uint8(np.clip((q + 5.9) / 5.9 * 255, 0, 255)) for q in (b, a)]
    v = blur(cv2.DISOpticalFlow_create(2).calc(*grey, None), 10)
    x, y = x + v[..., 0], y + v[..., 1]
    moved = cv2.remap(a, x, y, cv2.INTER_LINEAR, borderMode=cv2.BORDER_REPLICATE)
    rest = blur(b, 1.5) - blur(moved, 1.5)
    rest[(x < 3) | (y < 3) | (x > w - 4) | (y > h - 4)] = 0
    return rest


def halves(take: Take, pool) -> list[np.ndarray]:
    """Log light of every frame at half the size: what the faults in time are told from."""
    return list(pool.map(lambda f: cv2.resize(light(f), None, fx=0.5, fy=0.5, interpolation=cv2.INTER_AREA), take.frames))


def small(a: np.ndarray) -> np.ndarray:
    """From half the size to cells of 8 px of the common scale."""
    return cv2.resize(a, None, fx=1 / 4, fy=1 / 4, interpolation=cv2.INTER_AREA)


def flicker_and_jump(half: list[np.ndarray], fps: float, pool) -> tuple[np.ndarray, np.ndarray]:
    """By frame and cell of 8 px, motion taken out. Flicker: a frame lighter, or darker, than both its neighbours, mean over
    half a second. Jump: light that changed in one frame far more than in the frames about it, or one frame far off both."""
    n = len(half)
    before = np.stack([small(half[0] * 0), *pool.map(lambda i: small(carried(half[i - 1], half[i])), range(1, n))])
    after = np.stack([*pool.map(lambda i: small(carried(half[i + 1], half[i])), range(n - 1)), small(half[0] * 0)])
    back = np.where(before * after > 0, np.minimum(abs(before), abs(after)), 0)
    a = abs(before)
    step = np.zeros_like(a)
    step[2:-1] = np.where(a[2:-1] > 4 * np.maximum(a[1:-2], a[3:]), a[2:-1], 0)
    jump = np.maximum(step, back)
    back = np.minimum(back, 3 * FLICKER)  # one flash or a spark passing is not a flicker, a repeat is
    return ndimage.uniform_filter1d(back, max(3, round(fps / 2)), axis=0), jump


def vanish(half: list[np.ndarray], fps: float, pool) -> tuple[np.ndarray, np.ndarray]:
    """Light left over between frames a quarter of a second apart, motion taken out, by cell of 8 px; and the index of the
    later frame of each pair."""
    step = max(1, round(fps / 4))
    at = np.arange(step, len(half), step)
    return np.stack(list(pool.map(lambda i: small(abs(carried(half[i - step], half[i]))), at))), at


# ---- the outline of the effect


def body(take: Take, fps: float, pool) -> list[np.ndarray]:
    """The effect cut out of every frame: GrabCut told that the borders but the lower one are background, then a vote over a
    second, for a single frame may take a piece of the sky along."""

    # an even sky has no spread of colour of its own, and a codec's faint halo would count as the effect
    grain = np.random.default_rng(0).normal(0, 0.5, take.frames[0].shape)

    def cut(f):
        h, w = f.shape[:2]
        f = np.uint8(np.clip(f + grain, 0, 255))
        m = np.full((h, w), cv2.GC_PR_FGD, np.uint8)
        m[: h // 8] = m[:, : w // 5] = m[:, -(w // 5) :] = cv2.GC_PR_BGD
        m[: w // 20] = m[:, : w // 20] = m[:, -(w // 20) :] = cv2.GC_BGD
        cv2.setRNGSeed(0)
        cv2.grabCut(f, m, None, np.zeros((1, 65)), np.zeros((1, 65)), 5, cv2.GC_INIT_WITH_MASK)
        return (m == cv2.GC_FGD) | (m == cv2.GC_PR_FGD)

    every = np.stack(list(pool.map(cut, take.frames)))
    k, out = round(fps / 2), []
    for i in range(len(every)):
        m = np.uint8(every[max(0, i - k) : i + k + 1].mean(0) > 0.5)
        n, piece, stats, _ = cv2.connectedComponentsWithStats(cv2.morphologyEx(m, cv2.MORPH_OPEN, np.ones((3, 3), np.uint8)))
        out.append(np.uint8(piece == 1 + np.argmax(stats[1:, cv2.CC_STAT_AREA])) if n > 1 else m * 0)
    return out


def form(masks: list[np.ndarray]) -> np.ndarray:
    """By time: the width at HEIGHTS heights from the top in shares of the widest, then the log of height by width."""
    out = np.full((len(masks), HEIGHTS + 1), np.nan)
    for o, m in zip(out, masks):
        rows = np.flatnonzero(m.any(1))
        if len(rows) >= HEIGHTS:
            wide = m[rows[0] : rows[-1] + 1].sum(1).astype(np.float32)
            o[:-1] = cv2.resize(wide[:, None], (1, HEIGHTS), interpolation=cv2.INTER_AREA)[:, 0] / wide.max()
            o[-1] = np.log(len(wide) / wide.max())
    return out


def form_differences(our: np.ndarray, ref: np.ndarray, times: np.ndarray) -> list[dict]:
    """Where and when the outline is wider or narrower, taller or squatter; `box` is the heights from the top in per cent."""
    out = []
    parts_ = [("wider", "narrower", *p) for p in ((0, 3), (3, 7), (7, 10))] + [("taller", "squatter", HEIGHTS, HEIGHTS + 1)]
    for more, less, i, j in parts_:
        r = np.nan_to_num((our - ref)[:, i:j].mean(1)) / FORM
        for sign, name in ((1, more), (-1, less)):
            pieces, _ = ndimage.label(sign * r > 1)
            for (s,) in ndimage.find_objects(pieces):
                v = sign * r[s]
                if len(v) >= 3:  # half a second: less is the cut's own shiver
                    t = [round(float(times[s.start]), 2), round(float(times[s.stop - 1]), 2)]
                    box = [0, 100] if i == HEIGHTS else [100 * i // HEIGHTS, 100 * j // HEIGHTS]
                    out.append(dict(what=name, weight=round(float((v - 1).sum()), 1), t=t, box=box, mean=round(float(v.mean()), 1), top=round(float(v.max()), 1)))
    for a, name in ((our, "no body"), (ref, "no body in the other")):  # nothing to compare is not the same as no difference
        pieces, _ = ndimage.label(np.isnan(a[:, 0]))
        for (s,) in ndimage.find_objects(pieces):
            t = [round(float(times[s.start]), 2), round(float(times[s.stop - 1]), 2)]
            out.append(dict(what=name, weight=float(s.stop - s.start), t=t, box=[0, 100], mean=0.0, top=0.0))
    return sorted(out, key=lambda w: (not w["what"].startswith("no body"), -w["weight"]))


def outlined(take: Take, masks: list[np.ndarray], picks: np.ndarray, times: np.ndarray, title: str) -> np.ndarray:
    pics = []
    for i in picks:
        f = cv2.resize(take.frames[i], None, fx=2, fy=2)
        m = cv2.resize(masks[i], None, fx=2, fy=2, interpolation=cv2.INTER_NEAREST)
        cv2.drawContours(f, cv2.findContours(m, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_NONE)[0], -1, (0, 255, 0), 1)
        pics.append(caption(f, f"{title} {times[i]:+.1f}"))
    return cv2.hconcat(pics)


def life(clips: dict[str, tuple[Clip, float]], moments: list[float], cut: bool, out: Path, pool) -> None:
    """The whole life of the effect in each clip (with its pace) at the same moments, writes life.jpg."""
    fps, side, colours = 6.0, 320, {"ours": (80, 255, 80), "ref": (80, 200, 255), "before": (255, 160, 80)}
    about = np.arange(-3, 4) / fps if cut else np.zeros(1)
    rows, outlines, told = {}, [np.full((side, side, 3), 30, np.uint8) for _ in moments], {}
    for name, (clip, pace) in clips.items():
        size = (side, round(side / clip.aspect))
        take = clip.read(max(0.0, moments[0] + about[0]) * pace, (moments[-1] + about[-1]) * pace, size, short=True)
        begin, end = (take.shown[0] - clip.at) / pace, (take.shown[-1] + 1 / clip.fps - clip.at) / pace
        tiles, tall = [], {}
        for k, t in enumerate(moments):
            tile = np.full((side, side, 3), 60, np.uint8)
            if not begin - 0.05 <= t <= end + 0.05:
                tiles.append(caption(tile, f"{name} {t:g}: none"))
                continue
            near = clip.sample(take, np.clip(t + about, begin, end) * pace)
            f = near.frames[len(about) // 2]
            m = body(near, fps, pool)[len(about) // 2] if cut else np.ones(f.shape[:2], np.uint8)
            ys, xs = np.nonzero(m)
            if not len(ys):
                tiles.append(caption(tile, f"{name} {t:g}: no body"))
                continue
            left, right, top, foot = xs.min(), xs.max() + 1, ys.min(), ys.max() + 1
            z = min((side - 40) / (foot - top), side / (right - left)) if cut else side / max(f.shape[:2])
            move = np.float32([[z, 0, side / 2 - z * (left + right) / 2], [0, z, side - z * foot]])
            tile = cv2.warpAffine(f, move, (side, side), borderValue=(60, 60, 60))
            title = f"{name} {t:g}"
            if cut:
                line = cv2.findContours(cv2.warpAffine(m, move, (side, side), flags=cv2.INTER_NEAREST), cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_NONE)[0]
                cv2.drawContours(tile, line, -1, (0, 255, 0), 1)
                edge = m.shape[1] // 20 + 1  # what `body` takes for background
                off = top <= edge or left <= edge or right >= m.shape[1] - edge
                title += ": cut" if off else ""
                if top > edge:
                    cv2.drawContours(outlines[k], line, -1, colours[name], 2 if name == "ours" else 1)
                    tall[t] = foot - top, form([m])[0], " cut" if off else ""
            tiles.append(caption(tile, title))
        rows[name] = tiles
        told[name] = tall
    if cut:
        rows["outlines"] = [caption(o, f"outlines {t:g}") for o, t in zip(outlines, moments)]
        # growth is measured from one moment that every clip shows whole: clips end at different seconds
        same = max(set.intersection(*(set(v) for v in told.values())), default=None)
        print(f"life: height, % of its own at {same} s | height by width | width at each tenth of the height from the top, % of the widest")
        for t in moments:
            for name, tall in told.items():
                if t in tall:
                    h, w, off = tall[t]
                    share = "   -" if same is None else f"{100 * h / tall[same][0]:4.0f}"
                    print(f"{t:7.2f} s  {name:7} {share} | {np.exp(w[-1]):5.2f} |", "".join(f"{100 * v:5.0f}" for v in w[:-1]) + off)
    sheet = []
    for k in range(0, len(moments), 6):
        for tiles in rows.values():
            row = cv2.hconcat(tiles[k : k + 6])
            sheet.append(cv2.copyMakeBorder(row, 0, 0, 0, side * min(6, len(moments)) - row.shape[1], cv2.BORDER_CONSTANT))
    cv2.imwrite(str(out / "life.jpg"), cv2.vconcat(sheet))


def compare_forms(clips: dict[str, Clip], span: tuple[float, float], out: Path, pool) -> dict[str, list[dict]]:
    """The outlines of ours and of every other take; prints them, writes form.jpg."""
    fps = 6.0
    times = np.arange(span[0], span[1] + 1e-6, 1 / fps)
    picks = np.linspace(0, len(times) - 1, 8).round().astype(int)
    shapes, rows = {}, []
    for name, clip in clips.items():
        size = (200, round(200 / clip.aspect))
        take = clip.sample(clip.read(*span, size), times)
        masks = body(take, fps, pool)
        shapes[name] = form(masks)
        rows.append(outlined(take, masks, picks, times, name))
    wide = max(r.shape[1] for r in rows)
    cv2.imwrite(str(out / "form.jpg"), cv2.vconcat([cv2.copyMakeBorder(r, 0, 0, 0, wide - r.shape[1], cv2.BORDER_CONSTANT) for r in rows]))
    print("\nform: height by width | width at each tenth of the height from the top, % of the widest")
    for i in picks:
        for name, s in shapes.items():
            print(f"{times[i]:+7.2f} s  {name:7} {np.exp(s[i, -1]):5.2f} |", "".join(f"{100 * v:5.0f}" for v in s[i, :-1]))
    found = {}
    for name in list(clips)[1:]:
        found[name] = form_differences(shapes["ours"], shapes[name], times)
    return found


def shape_faults(frame: np.ndarray, empty: np.ndarray) -> list[tuple[str, float, tuple[int, int, int, int]]]:
    """In the effect alone (what differs from the empty scene): long straight borders, copied pieces, holes."""
    h, w = frame.shape[:2]
    effect = np.uint8(blur(np.linalg.norm(lab(frame) - lab(empty), axis=2), 2) > 6)
    effect = cv2.morphologyEx(effect, cv2.MORPH_OPEN, np.ones((9, 9), np.uint8))
    found = []
    # a line counts where it is new: the empty scene has none there
    new = blur(np.hypot(*(cv2.Sobel(light(frame) - light(empty), 5, *d) for d in ((1, 0), (0, 1)))), 1)
    lines = cv2.createLineSegmentDetector().detect(np.uint8(np.clip((blur(light(frame), 1.5) + 5.9) / 5.9 * 255, 0, 255)))[0]
    near = cv2.dilate(effect, np.ones((7, 7), np.uint8))
    for x0, y0, x1, y1 in lines.reshape(-1, 4) if lines is not None else ():
        length = np.hypot(x1 - x0, y1 - y0) / w
        s = np.linspace(0, 1, 50)
        px = np.clip(np.int32(x0 + (x1 - x0) * s), 0, w - 1)
        py = np.clip(np.int32(y0 + (y1 - y0) * s), 0, h - 1)
        if length > LINE and near[py, px].mean() > 0.9 and np.median(new[py, px]) > 0.1:
            found.append(("line", float(length / LINE), (min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1))))
    l = light(frame)
    fine = l - blur(l, 6)
    size = 4 * CELL
    for y in range(0, h - size + 1, size // 2):
        for x in range(0, w - size + 1, size // 2):
            if effect[y : y + size, x : x + size].mean() < 0.98:
                continue
            t = fine[y : y + size, x : x + size]
            t = t - t.mean()
            if t.std() < 0.02:
                continue
            p = np.fft.irfft2(abs(np.fft.rfft2(t, (2 * size, 2 * size))) ** 2)
            overlap = np.outer(*[np.r_[np.arange(size, 0, -1), 1, np.arange(1, size)]] * 2)
            p = p / overlap / (p[0, 0] / size**2)
            p = np.fft.fftshift(p)[size // 2 : -size // 2, size // 2 : -size // 2]
            yy, xx = np.mgrid[-size // 2 : size // 2, -size // 2 : size // 2]
            # a peak of its own, away from the lump's own width
            top = p * (ndimage.maximum_filter(p, 9) == p) * (np.hypot(xx, yy) > 10)
            if top.max() > REPEAT:
                found.append(("repeat", float(top.max() / REPEAT), (x, y, x + size, y + size)))
    n, _, stats, _ = cv2.connectedComponentsWithStats(1 - effect)
    for i in range(1, n):
        x, y, ww, hh, area = stats[i]
        if area > 0.0003 * w * h and x > 0 and y > 0 and x + ww < w and y + hh < h:
            found.append(("hole", float(area / (0.0003 * w * h)), (int(x), int(y), int(x + ww), int(y + hh))))
    return found


# ---- what is out, as regions of place and time


def regions(ratio: np.ndarray, times: np.ndarray, cell: int, what: str, least: int) -> list[dict]:
    """Cells over 1, joined over place and time."""
    out = []
    lab_, _ = ndimage.label(ratio > 1, np.ones((3, 3, 3)))
    for k, s in enumerate(ndimage.find_objects(lab_), 1):
        v = ratio[s][lab_[s] == k]
        if len(v) >= least:
            box = [s[2].start * cell, s[1].start * cell, s[2].stop * cell, s[1].stop * cell]
            t = [round(float(times[s[0].start]), 2), round(float(times[s[0].stop - 1]), 2)]
            weight = float((v - 1).sum()) * (cell / CELL) ** 2
            out.append(dict(what=what, weight=round(weight, 1), t=t, box=box, mean=round(float(v.mean()), 1), top=round(float(v.max()), 1)))
    return out


def paint(frame: np.ndarray, ratio: np.ndarray, title: str) -> np.ndarray:
    """Red from 1, full at 3."""
    a = np.uint8(frame * 0.45)
    r = np.clip(ratio.astype(np.float32) - 1, 0, 2) / 2
    if r.any():
        r = cv2.resize(r, (a.shape[1], a.shape[0]), interpolation=cv2.INTER_NEAREST)
        a[..., 2] = np.maximum(a[..., 2], np.uint8((r > 0) * 70 + r * 185))
    return caption(a, title)


def caption(a: np.ndarray, title: str) -> np.ndarray:
    a = a.copy()
    cv2.putText(a, title, (8, 24), 0, 0.8, (0, 0, 0), 5)
    cv2.putText(a, title, (8, 24), 0, 0.8, (255, 255, 255), 2)
    return a


def numbers(c: np.ndarray, back: np.ndarray) -> dict[str, float]:
    m = c.mean((0, 1, 2))
    return {
        "light L": m[0], "colour a": m[1], "colour b": m[2],
        "texture 4 px": m[3], "texture 8 px": m[4], "texture 16 px": m[5], "texture 32 px": m[6],
        "edge": m[7], "motion px/s": np.hypot(c[..., 8], c[..., 9]).mean(), "change /s": abs(c[..., 10]).mean(),
        "flicker %": 100 * np.percentile(back.mean(0), 95),
    }  # fmt: skip


def show(found: list[dict], count: int) -> None:
    for w in found[:count]:
        print(f"{w['weight']:9.1f}  {w['what']:8} {w['t'][0]:+.2f}..{w['t'][1]:+.2f} s  px {w['box']}  mean {w['mean']}, top {w['top']}")
    print(f"  {len(found)} regions" if found else "  nothing")


def window(text: str) -> tuple[float, float]:
    a, b = (float(v) for v in text.split(","))
    if b - a < 0.3:
        raise argparse.ArgumentTypeError("a window of at least 0.3 s expected")
    return a, b


def seconds(text: str) -> list[float]:
    out = sorted(float(v) for v in text.split(","))
    if out[0] < 0:
        raise argparse.ArgumentTypeError("seconds after the event expected")
    return out


def main(argv: list[str] | None = None) -> int:
    whole = (0.0, 0.0, 1.0, 1.0)
    p = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    p.add_argument("our")
    p.add_argument("--at", type=float, default=0.0)
    p.add_argument("--crop", type=lambda t: fractions(t, 4), default=whole)
    for name in ("ref", "before"):
        p.add_argument(f"--{name}")
        p.add_argument(f"--{name}-at", type=float)
        p.add_argument(f"--{name}-crop", type=lambda t: fractions(t, 4))
        p.add_argument(f"--{name}-body", type=lambda t: fractions(t, 4))
    p.add_argument("--body", type=lambda t: fractions(t, 4))
    p.add_argument("--empty", type=float)
    p.add_argument("--life", type=seconds)
    p.add_argument("--ref-pace", type=float, default=1.0)
    p.add_argument("--window", type=window)
    p.add_argument("--fps", type=float, default=24.0)
    p.add_argument("--width", type=int, default=960)
    p.add_argument("--out", type=Path, required=True)
    a = p.parse_args(argv)
    if a.ref and a.ref_at is None:
        p.error("--ref needs --ref-at")
    if a.ref and bool(a.body) != bool(a.ref_body):
        p.error("--body and --ref-body go together")
    if not a.life and not a.window:
        p.error("--life or --window expected")
    if a.ref_pace != 1 and a.window:
        p.error("--ref-pace is for --life alone: motion and flicker are not compared at another pace")
    if a.body and a.window and a.window[1] - a.window[0] < 0.5:
        p.error("--body needs a window of at least 0.5 s")

    our = Clip(a.our, a.at, a.crop)
    against = {}
    if a.ref:
        against["ref"] = Clip(a.ref, a.ref_at, a.ref_crop or whole)
    if a.before:  # the same camera unless told otherwise
        against["before"] = Clip(a.before, a.at if a.before_at is None else a.before_at, a.before_crop or a.crop)
    if a.life:
        a.out.mkdir(parents=True, exist_ok=True)
        clips = {}
        for name, clip in against.items():
            box = {"ref": a.ref_body, "before": a.before_body or a.body}[name] if a.body else None
            clips[name] = (Clip(clip.path, clip.at, box) if box else clip, a.ref_pace if name == "ref" else 1.0)
        clips["ours"] = (Clip(a.our, a.at, a.body or a.crop), 1.0)
        with ThreadPoolExecutor() as pool:
            life(clips, a.life, bool(a.body), a.out, pool)
        if not a.window:
            return 0
    aspect = next(iter(against.values()), our).aspect
    size = (a.width, round(a.width / aspect))
    for c in (our, *against.values()):
        if abs(c.aspect / aspect - 1) > 0.02:
            raise SystemExit(f"{c.path}: the picture's shape {c.aspect:.3f} is not {aspect:.3f}; set its crop")
    times = np.arange(a.window[0], a.window[1] + 1e-6, 1 / a.fps)
    a.out.mkdir(parents=True, exist_ok=True)
    found: dict[str, list[dict]] = {}
    moments = np.unique(np.linspace(0, len(times) - 1, 8).round().astype(int))
    sheets = {i: [] for i in moments}

    with ThreadPoolExecutor() as pool:  # OpenCV works outside Python's lock
        forms = {}
        if a.body:
            clips = {"ours": Clip(a.our, a.at, a.body)}
            if a.ref:
                clips["ref"] = Clip(a.ref, a.ref_at, a.ref_body)
            if a.before:
                clips["before"] = Clip(a.before, against["before"].at, a.before_body or a.body)
            forms = compare_forms(clips, a.window, a.out, pool)
        for name, list_ in forms.items():
            print(f"\nform, ours beside {name}, in tolerances:")
            for w in list_[:8]:
                print(f"{w['weight']:9.1f}  {w['what']:8} {w['t'][0]:+.2f}..{w['t'][1]:+.2f} s  at {w['box'][0]}-{w['box'][1]} % from the top  mean {w['mean']}, top {w['top']}")
            print(f"  {len(list_)} differences" if list_ else "  nothing")
            found[f"form {name}"] = list_
        every = our.read(*a.window, size)
        mine = our.sample(every, times)
        grid = cells(mine, pool)
        half = halves(every, pool)
        back, jump = flicker_and_jump(half, our.fps, pool)
        left, at = vanish(half, our.fps, pool)
        clock = every.shown - our.at
        table = {"ours": numbers(grid, back)}
        faults = regions(back / FLICKER, clock, 8, "flicker", 12) + regions(jump / JUMP, clock, 8, "jump", 12)
        faults += regions(left / VANISH, clock[at], 8, "vanish", 12)
        if a.empty is not None:
            empty = our.read(a.empty - our.at, a.empty - our.at + 0.05, size).frames[0]
            for i, shapes in zip(moments, pool.map(lambda i: shape_faults(mine.frames[i], empty), moments)):
                t = round(float(times[i]), 2)
                for what, r, box in shapes:
                    faults.append(dict(what=what, weight=round(r, 1), t=[t, t], box=[int(v) for v in box], mean=round(r, 1), top=round(r, 1)))
        found["by itself"] = sorted(faults, key=lambda w: -w["weight"])
        for i in moments:
            k = int(np.argmin(abs(clock - times[i])))
            v = left[int(np.argmin(abs(at - k)))]
            pic = paint(mine.frames[i], v / VANISH, "vanish")
            for w in found["by itself"]:
                if w["what"] in ("line", "repeat", "hole") and w["t"][0] == round(float(times[i]), 2):
                    cv2.rectangle(pic, w["box"][:2], w["box"][2:], (0, 200, 255), 2)
            sheets[i] = [caption(mine.frames[i], "ours"), paint(mine.frames[i], back[k] / FLICKER, "flicker"),
                         paint(mine.frames[i], jump[max(0, k - 2) : k + 3].max(0) / JUMP, "jump"), pic]

        for name, clip in against.items():
            room = 0.1 if name == "ref" else 0.0
            read = clip.read(*a.window, size, room)
            ref = clip.sample(read, times)
            r = cells(ref, pool)
            tint = balance(ref, mine) if name == "ref" else np.array([1.0, 0, 0, 0])
            o = tinted(grid, tint) if name == "ref" else grid
            tolerance = FLOOR.copy()
            if name == "ref":
                print("ours to its exposure and tint (L scale, L shift, a, b):", np.round(tint, 2).tolist())
                for other in repeats(clip, read, ref, times):
                    d = differ(r, tinted(cells(other, pool), balance(ref, other)))
                    tolerance = np.maximum(tolerance, np.percentile(d, 95, axis=(0, 1, 2)))
            table[name] = numbers(r, flicker_and_jump(halves(read, pool), clip.fps, pool)[0])
            ratio = differ(r, o) / tolerance
            print(f"{name}: tolerances", {g: round(float(t), 2) for g, t in zip(GROUPS, tolerance)})
            print(f"{name}: share out", {g: round(float((ratio[..., j] > 1).mean()), 3) for j, g in enumerate(GROUPS)})
            found[name] = sorted((w for j, g in enumerate(GROUPS) for w in regions(ratio[..., j], times, CELL, g, 3)), key=lambda w: -w["weight"])
            for i in moments:
                row = [caption(ref.frames[i], name)] + [paint(mine.frames[i], ratio[i, ..., j], g) for j, g in enumerate(GROUPS)]
                sheets[i] += row + [np.zeros_like(row[0])]

    print("".join([f"{'numbers':14}", *(f"{n:>10}" for n in table)]))
    for key in table["ours"]:
        print("".join([f"{key:14}", *(f"{t[key]:10.3f}" for t in table.values())]))
    print("\nfaults of the take by itself:")
    show(found["by itself"], 12)
    for name in against:
        print(f"\ndifferences from {name}, in tolerances:")
        show(found[name], 16)
    (a.out / "found.json").write_text(json.dumps(found, indent=1))
    for i, pics in sheets.items():
        rows = [cv2.hconcat(pics[k : k + 4]) for k in range(0, len(pics), 4)]
        cv2.imwrite(str(a.out / f"at_{times[i]:+.2f}.jpg"), cv2.vconcat(rows))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
