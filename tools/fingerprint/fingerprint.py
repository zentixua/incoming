# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "scipy", "opencv-python-headless"]
# ///
"""The full fingerprint: a map of every difference between real footage and our take, over the whole picture and the
whole clip. When to take it: skill `look`.

  uv run tools/fingerprint/fingerprint.py REF OUR --ref-at S --our-at S --window A,B --out DIR
      [--ref-crop x0,y0,x1,y1] [--our-crop x0,y0,x1,y1] [--second CLIP --second-at S [--second-crop ...]]
      [--fps 24] [--width 960]

Both takes must show the same scene: same distance, lens and moment. --ref-at and --our-at are the second of the same
event in each clip, --window the seconds about it; crops (fractions of the frame) bring both to one framing.
Tolerances come from the reference alone: from --second, another real event of the kind, or, without one, from repeats
of the same footage (0.08 s early and late, lens +-4 %, gamma 0.87 and 1.15). Ours is brought to the reference's
exposure and tint once for the whole clip; that shift is printed, so judge it too. Take sharp footage only: a soft
reference calls our detail a fault.

Prints the share of the picture out of tolerance by group (light, colour, texture, edge, motion, change) and the
heaviest regions with their seconds and place in px. DIR gets worst.json and sheets map_<second>.jpg: reference, ours,
then the six groups over ours, red where out. The aim is not zero: nothing may stand out beside the real thing.
The map sees only what its groups measure, so the eye still judges last. One number for one fault, in the quick
loop: the functions of measures.py, or tools/clip_metrics.py. Footage and its frames never go into the repository.
"""

from __future__ import annotations

import argparse
import json
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import cv2
import numpy as np

import differences
import measures


def numbers(count: int):
    def parse(text: str) -> tuple[float, ...]:
        values = tuple(float(v) for v in text.split(","))
        if len(values) != count:
            raise argparse.ArgumentTypeError(f"{count} numbers expected: {text}")
        return values

    return parse


def take(path: str, at: float, times: np.ndarray, crop, size, shift: float = 0.0) -> list[np.ndarray]:
    """The frame on screen at each of `times` seconds about `at`, cropped and scaled to `size`."""
    c = cv2.VideoCapture(path)
    w, h = c.get(cv2.CAP_PROP_FRAME_WIDTH), c.get(cv2.CAP_PROP_FRAME_HEIGHT)
    x0, y0, x1, y1 = crop
    box = np.s_[round(y0 * h) : round(y1 * h), round(x0 * w) : round(x1 * w)]
    want = at + times + shift
    lead = 0.5  # so that the frame already on screen at the first time is among those read
    frames, shown, _ = measures.clip(path, want[0] - lead, want[-1] + 1e-3, size=size, crop=box)
    if not frames or shown[0] > want[0] + 0.05 or shown[-1] < want[-1] - 0.1:
        raise SystemExit(f"{path} does not cover {want[0]:.2f}..{want[-1]:.2f} s")
    index = np.clip(np.searchsorted(shown, want + 1e-3, "right") - 1, 0, None)
    return [frames[i] for i in index]


def shape(path: str, crop) -> float:
    c = cv2.VideoCapture(path)
    w, h = c.get(cv2.CAP_PROP_FRAME_WIDTH), c.get(cv2.CAP_PROP_FRAME_HEIGHT)
    if not w or not h:
        raise SystemExit(f"cannot read {path}")
    return (crop[2] - crop[0]) * w / ((crop[3] - crop[1]) * h)


def zoom(frames, k: float):
    h, w = frames[0].shape[:2]
    m = np.array([[k, 0, w / 2 * (1 - k)], [0, k, h / 2 * (1 - k)]])
    return [cv2.warpAffine(f, m, (w, h), borderMode=cv2.BORDER_REPLICATE) for f in frames]


def gamma(frames, e: float):
    curve = np.uint8((np.arange(256) / 255.0) ** e * 255 + 0.5)
    return [curve[f] for f in frames]


def main(argv: list[str] | None = None) -> int:
    p = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    p.add_argument("ref")
    p.add_argument("our")
    p.add_argument("--second")
    for name in ("ref", "our", "second"):
        p.add_argument(f"--{name}-at", type=float, required=name != "second")
        p.add_argument(f"--{name}-crop", type=numbers(4), default=(0.0, 0.0, 1.0, 1.0))
    p.add_argument("--window", type=numbers(2), required=True)
    p.add_argument("--fps", type=float, default=24.0)
    p.add_argument("--width", type=int, default=960)
    p.add_argument("--out", type=Path, required=True)
    a = p.parse_args(argv)
    if a.second and a.second_at is None:
        p.error("--second needs --second-at")

    times = np.arange(a.window[0], a.window[1] + 1e-6, 1 / a.fps)
    aspect = shape(a.ref, a.ref_crop)
    size = (a.width, round(a.width / aspect))
    clips = [("our", a.our, a.our_crop)] + ([("second", a.second, a.second_crop)] if a.second else [])
    for name, path, crop in clips:
        if abs(shape(path, crop) / aspect - 1) > 0.02:
            raise SystemExit(f"--{name}-crop: the picture's shape differs from the reference's {aspect:.3f}")

    ref = take(a.ref, a.ref_at, times, a.ref_crop, size)
    our = take(a.our, a.our_at, times, a.our_crop, size)
    if a.second:
        others = [take(a.second, a.second_at, times, a.second_crop, size)]
    else:
        others = [take(a.ref, a.ref_at, times, a.ref_crop, size, s) for s in (-0.083, 0.083)]
        others += [zoom(ref, 0.96), zoom(ref, 1.04), gamma(ref, 0.87), gamma(ref, 1.15)]
    mask = np.ones((size[1], size[0]), bool)

    def cells(frames):
        balance = (1, 0, 0, 0) if frames is ref else differences.bal(ref, frames, mask)
        return *differences.cells(frames, a.fps, mask, b=balance), balance

    with ThreadPoolExecutor() as pool:  # OpenCV works outside Python's lock
        (r, ok, _), (o, _, balance), *rest = pool.map(cells, [ref, our, *others])
    tol = differences.tolerances(r, [c[0] for c in rest], ok)
    d = differences.differ(r, o)
    worst = differences.worst(d, tol, ok, times)

    a.out.mkdir(parents=True, exist_ok=True)
    (a.out / "worst.json").write_text(json.dumps(worst, indent=1))
    for i in np.unique(np.linspace(0, len(times) - 1, 8).round().astype(int)):
        differences.sheet(ref, our, d, tol, ok, i, str(a.out / f"map_{times[i]:+.2f}.jpg"))
    print("tolerances:", {k: round(v, 3) for k, v in tol.items()})
    print("ours to the reference's exposure and tint (L scale, L shift, a, b):", np.round(balance, 2).tolist())
    print("share out of tolerance:", differences.share(d, tol, ok))
    for w in worst[:20]:
        print(f"{w['weight']:8.1f}  {w['group']:8} {w['t'][0]:+.2f}..{w['t'][1]:+.2f} s  px {w['box']}  "
              f"mean {w['mean']}, top {w['top']} tolerances")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
