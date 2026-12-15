# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "pillow"]
# ///
"""Side-by-side comparison clips (3.15.2 / probe; pass Russian labels with --right-label) from two takes of the same scene and camera (run.py dense takes).

  uv run tools/smoke_probe/clips.py <left_take_dir> <right_take_dir> <out.mp4> [--title "…"] [--fps 10] [--crf 14]
  uv run tools/smoke_probe/clips.py <left_take_dir> <right_take_dir> <out.jpg> --sheet 2,5,10,20,60,120 [--scale 0.5]

--sheet: a still sheet instead of a clip, one pair per listed second (rows), at --scale of the frame size.

Frames are paired by effect second (file suffix `_<age>s.png`, ±0.03 s); a second missing on either side is skipped.
Each half carries its label at the top left and the effect second at the bottom right; the title line goes under the
pair. Encoding: H.264 yuv420p, CRF 14 (near-source), the frames' own size per half. Before cutting, check jitter by frame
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
    ap.add_argument("left")
    ap.add_argument("right")
    ap.add_argument("out")
    ap.add_argument("--left-label", default="3.15.2")
    ap.add_argument("--right-label", default="probe")
    ap.add_argument("--title", default="")
    ap.add_argument("--sheet", help="seconds for a still sheet (out .jpg) instead of a clip")
    ap.add_argument("--scale", type=float, default=0.5)
    ap.add_argument("--seconds-unit", default="s", help="unit after the effect second in the corner (Russian clips: с)")
    ap.add_argument("--fps", type=float, default=10)
    ap.add_argument("--crf", type=int, default=14)
    a = ap.parse_args(argv)
    left, right = frames(Path(a.left)), frames(Path(a.right))
    seconds = sorted(s for s in left if any(abs(s - r) <= 0.03 for r in right))
    if not seconds:
        raise SystemExit("no common seconds")
    if a.sheet:
        return sheet(a, left, right)
    f, fs = font(26), font(22)
    with tempfile.TemporaryDirectory() as tmp:
        for i, s in enumerate(seconds):
            r = min(right, key=lambda x: abs(x - s))
            li, ri = Image.open(left[s]).convert("RGB"), Image.open(right[r]).convert("RGB")
            ri = ri.resize(li.size)
            bar = 44 if a.title else 0
            pair = Image.new("RGB", (li.width * 2 + 8, li.height + bar), (0, 0, 0))
            label(li, a.left_label, "tl", f)
            label(ri, a.right_label, "tl", f)
            label(ri, f"{s:.1f} {a.seconds_unit}", "br", fs)
            pair.paste(li, (0, 0))
            pair.paste(ri, (li.width + 8, 0))
            if a.title:
                ImageDraw.Draw(pair).text((12, li.height + 10), a.title, fill=(255, 255, 255), font=fs)
            if pair.width % 2 or pair.height % 2:
                pair = pair.crop((0, 0, pair.width - pair.width % 2, pair.height - pair.height % 2))
            pair.save(Path(tmp) / f"f{i:05d}.png")
        cmd = ["ffmpeg", "-y", "-loglevel", "error", "-framerate", str(a.fps), "-i", str(Path(tmp) / "f%05d.png"), "-c:v", "libx264",
               "-preset", "slow", "-crf", str(a.crf), "-pix_fmt", "yuv420p", "-movflags", "+faststart", a.out]
        subprocess.run(cmd, check=True)
    print(f"{a.out}: {len(seconds)} frames, {seconds[0]}-{seconds[-1]} s at {a.fps} fps")
    return 0


def sheet(a, left: dict[float, Path], right: dict[float, Path]) -> int:
    want = [float(x) for x in a.sheet.split(",")]
    rows = []
    for s in want:
        lk = min(left, key=lambda x: abs(x - s), default=None)
        rk = min(right, key=lambda x: abs(x - s), default=None)
        if lk is None or rk is None or abs(lk - s) > 0.06 or abs(rk - s) > 0.06:
            continue
        li, ri = Image.open(left[lk]).convert("RGB"), Image.open(right[rk]).convert("RGB")
        size = (int(li.width * a.scale), int(li.height * a.scale))
        li, ri = li.resize(size), ri.resize(size)
        f = font(max(12, int(26 * a.scale * 1.4)))
        label(li, a.left_label, "tl", f)
        label(ri, a.right_label, "tl", f)
        label(ri, f"{s:g} {a.seconds_unit}", "br", f)
        rows.append((li, ri))
    if not rows:
        print("no pairs for the sheet", file=sys.stderr)
        return 1
    w, h = rows[0][0].size
    bar = 36 if a.title else 0
    out = Image.new("RGB", (2 * w + 6, len(rows) * (h + 6) + bar), (0, 0, 0))
    for i, (li, ri) in enumerate(rows):
        out.paste(li, (0, bar + i * (h + 6)))
        out.paste(ri, (w + 6, bar + i * (h + 6)))
    if a.title:
        ImageDraw.Draw(out).text((10, 8), a.title, fill=(255, 255, 255), font=font(20))
    out.save(a.out, quality=88)
    print(f"{a.out}: {len(rows)} pairs")
    return 0


if __name__ == "__main__":
    sys.exit(main())
