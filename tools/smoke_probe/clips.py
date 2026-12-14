# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "pillow"]
# ///
"""Side-by-side comparison clips (3.15.2 / P2 / P1 …; Russian labels with --labels) from takes of the same scene and camera (run.py dense takes).

  uv run tools/smoke_probe/clips.py <take_dir> <take_dir> [<take_dir> …] <out.mp4> [--labels a,b,c] [--title "…"] [--fps 10] [--crf 14]
  uv run tools/smoke_probe/clips.py <take_dir> <take_dir> [<take_dir> …] <out.jpg> --sheet 2,5,10,20,60,120 [--scale 0.5]

--sheet: a still sheet instead of a clip, one row per listed second, at --scale of the frame size.

Frames are matched by effect second (file suffix `_<age>s.png`, ±0.03 s); a second missing in any take is skipped.
Each pane carries its label at the top left, the last one the effect second at the bottom right; the title line goes
under the row. Encoding: H.264 yuv420p, CRF 14 (near-source); panes at the frame size for two takes, half for more. Before cutting, check jitter by frame
measure (metrics.py flicker on each take): a clip must not show an old defect that could pass for the technique.
"""

from __future__ import annotations

import argparse
import re
import subprocess
import sys
import tempfile
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

AGE = re.compile(r"_([-+]?\d+(?:\.\d+)?)s\.png$")


def frames(d: Path) -> dict[float, Path]:
    out = {}
    for p in d.glob("*.png"):
        m = AGE.search(p.name)
        if m:
            out[round(float(m.group(1)), 2)] = p
    return out


def font(size: int):
    for f in ("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"):
        if Path(f).exists():
            return ImageFont.truetype(f, size)
    return ImageFont.load_default()


def label(img: Image.Image, text: str, corner: str, f) -> None:
    d = ImageDraw.Draw(img)
    x0, y0, x1, y1 = d.textbbox((0, 0), text, font=f)
    w, h = x1 - x0, y1 - y0
    x = 12 if corner.endswith("l") else img.width - w - 12
    y = 10 if corner.startswith("t") else img.height - h - 16
    d.rectangle((x - 6, y - 4, x + w + 6, y + h + 8), fill=(0, 0, 0))
    d.text((x, y - y0), text, fill=(255, 255, 255), font=f)


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("paths", nargs="+", help="two or more take directories, then the output file")
    ap.add_argument("--labels", help="comma-separated pane labels (default: 3.15.2,probe for two panes, else the directory names)")
    ap.add_argument("--title", default="")
    ap.add_argument("--sheet", help="seconds for a still sheet (out .jpg) instead of a clip")
    ap.add_argument("--scale", type=float, default=None, help="pane size against the frame (default: sheet 0.5, clip 1 for two panes, 0.5 for more)")
    ap.add_argument("--seconds-unit", default="s", help="unit after the effect second in the corner (Russian clips: с)")
    ap.add_argument("--from", dest="start", type=float, default=None, help="first second of a clip (cut a defective opening frame)")
    ap.add_argument("--fps", type=float, default=10)
    ap.add_argument("--crf", type=int, default=14)
    a = ap.parse_args(argv)
    if len(a.paths) < 3:
        raise SystemExit("need at least two take directories and the output file")
    dirs, a.out = [Path(p) for p in a.paths[:-1]], a.paths[-1]
    labels = a.labels.split(",") if a.labels else (["3.15.2", "probe"] if len(dirs) == 2 else [d.parent.parent.parent.name for d in dirs])
    if len(labels) != len(dirs):
        raise SystemExit("one label per take directory")
    takes = [frames(d) for d in dirs]
    if a.scale is None:
        a.scale = 0.5 if a.sheet or len(dirs) > 2 else 1.0
    if a.sheet:
        return sheet(a, takes, labels)
    seconds = sorted(s for s in takes[0] if all(any(abs(s - r) <= 0.03 for r in t) for t in takes[1:])
                     and (a.start is None or s >= a.start - 1e-6))
    if not seconds:
        raise SystemExit("no common seconds")
    report = check(takes, labels, seconds)
    with tempfile.TemporaryDirectory() as tmp:
        for i, s in enumerate(seconds):
            row = panes(a, takes, labels, s)
            w, h = row[0].size
            bar = 44 if a.title else 0
            pair = Image.new("RGB", (len(row) * (w + 8) - 8, h + bar), (0, 0, 0))
            for k, im in enumerate(row):
                pair.paste(im, (k * (w + 8), 0))
            if a.title:
                ImageDraw.Draw(pair).text((12, h + 10), a.title, fill=(255, 255, 255), font=font(22))
            if pair.width % 2 or pair.height % 2:
                pair = pair.crop((0, 0, pair.width - pair.width % 2, pair.height - pair.height % 2))
            pair.save(Path(tmp) / f"f{i:05d}.png")
        cmd = ["ffmpeg", "-y", "-loglevel", "error", "-framerate", str(a.fps), "-i", str(Path(tmp) / "f%05d.png"), "-c:v", "libx264",
               "-preset", "slow", "-crf", str(a.crf), "-pix_fmt", "yuv420p", "-movflags", "+faststart", a.out]
        subprocess.run(cmd, check=True)
    print(f"{a.out}: {len(seconds)} frames, {seconds[0]}-{seconds[-1]} s at {a.fps} fps")
    print(report)
    return 0


def check(takes: list[dict[float, Path]], labels: list[str], seconds: list[float]) -> str:
    """Old defects before a clip is cut: frame holes (a second missing in one take, so the clip skips it), and jumps
    (a step whose mean |difference| per pane is over 3 times the median of its 8 neighbours and over 4 levels: jitter, a held or
    stalled frame, a pop). Returned as one line per finding; review the frames it names before uploading."""
    import numpy as np
    lines = []
    allsec = sorted(set().union(*[set(t) for t in takes]))
    for t, lab in zip(takes, labels):
        miss = [x for x in allsec if not any(abs(x - k) <= 0.03 for k in t)]
        if miss:
            lines.append(f"{lab}: {len(miss)} seconds missing ({', '.join(f'{x:g}' for x in miss[:8])}{'…' if len(miss) > 8 else ''})")
    for t, lab in zip(takes, labels):
        steps, prev = [], None
        for x in seconds:
            k = min(t, key=lambda y: abs(y - x))
            im = np.asarray(Image.open(t[k]).convert("L").resize((160, 90)), dtype=np.float32)
            if prev is not None:
                steps.append((x, float(np.abs(im - prev).mean())))
            prev = im
        if len(steps) >= 5:
            med = float(np.median([v for _, v in steps]))
            jumps = []
            for i, (x, v) in enumerate(steps):
                near = [w for j, (_, w) in enumerate(steps[max(0, i - 4):i + 5], max(0, i - 4)) if j != i]
                if v > 4 and v > 3 * max(float(np.median(near)), 0.3):
                    jumps.append((x, v))
            lines.append(f"{lab}: median step {med:.2f}, jumps " + (", ".join(f"{x:g} s {v:.1f}" for x, v in jumps[:8]) or "none"))
    return "\n".join(lines) or "no holes"


def panes(a, takes: list[dict[float, Path]], labels: list[str], s: float, tol: float = 0.03) -> list[Image.Image] | None:
    """One labelled pane per take at second s (the last pane carries the second), or None if a take lacks it."""
    keys = [min(t, key=lambda x: abs(x - s), default=None) for t in takes]
    if any(k is None or abs(k - s) > tol for k in keys):
        return None
    first = Image.open(takes[0][keys[0]])
    size = (int(first.width * a.scale), int(first.height * a.scale))
    f = font(max(12, int(26 * (a.scale if a.sheet else max(a.scale, 0.7)) * (1.4 if a.sheet else 1))))
    out = []
    for t, k, lab in zip(takes, keys, labels):
        im = Image.open(t[k]).convert("RGB").resize(size)
        label(im, lab, "tl", f)
        out.append(im)
    label(out[-1], f"{s:g} {a.seconds_unit}", "br", f)
    return out


def sheet(a, takes: list[dict[float, Path]], labels: list[str]) -> int:
    rows = [r for r in (panes(a, takes, labels, float(x), 0.06) for x in a.sheet.split(",")) if r]
    if not rows:
        print("no rows for the sheet", file=sys.stderr)
        return 1
    w, h = rows[0][0].size
    n = len(rows[0])
    bar = 36 if a.title else 0
    out = Image.new("RGB", (n * (w + 6) - 6, len(rows) * (h + 6) + bar), (0, 0, 0))
    for i, row in enumerate(rows):
        for k, im in enumerate(row):
            out.paste(im, (k * (w + 6), bar + i * (h + 6)))
    if a.title:
        ImageDraw.Draw(out).text((10, 8), a.title, fill=(255, 255, 255), font=font(20))
    out.save(a.out, quality=88)
    print(f"{a.out}: {len(rows)} rows")
    return 0


if __name__ == "__main__":
    sys.exit(main())
