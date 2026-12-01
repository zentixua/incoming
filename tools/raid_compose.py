#!/usr/bin/env python3
"""Three-way comparison clip of one effect group: the same deterministic raid (and close-up) from three variants, side by
side and in sync, each panel labelled with its variant and the live fps of its take.

  tools/raid_compose.py --title "G3 fire smoke" --out G3.mp4 \
      --panel "fullvol|<root>/fullvol" --panel "flipbook|<root>/flipbook" --panel "native|<root>/native" \
      [--raid day-angle-2.mp4] [--close <root of the close-up takes>]...
      [--raid-name "150-strike raid"] [--close-name "one strike, close"] [--fps-text "{p50} fps, 1% low {low}"]

A panel is "label|variant output dir" (raid_rig.py run --root R <name>: R/<name>/). Part 1 is that dir's raid clip
(--raid, default the day side view); each --close (repeatable, in order) adds a part: the same variant's close-up clip
from that close-up takes' root (<close>/<dir name>/close.mp4). Part names and the fps line are templates, so the clip
can be labelled in the viewer's language. Layout 1920x1080: three 960x540 panels and a fourth cell with the title and the
part. Every panel starts at the same replay tick (the rig's shots start at a fixed time after the first launch), so the
panels are in sync without trimming. The fps line comes from the summary.json of the take the part shows (its live take,
not the export).
Video x264 CRF 16; the panels' sound is left out.
"""
import argparse
import json
import os
import subprocess
import tempfile

FONT = "/usr/share/fonts/TTF/DejaVuSans-Bold.ttf"
W, H = 960, 540


def fps_line(d, fmt):
    try:
        f = json.load(open(os.path.join(d, "summary.json")))["frames"]
        return fmt.format(p50=f"{f['fps_p50']:.0f}", low=f"{f['fps_low1']:.0f}")
    except (OSError, KeyError, TypeError, ValueError):
        return "fps n/a"


def esc(t):
    return t.replace("\\", "\\\\").replace(":", "\\:").replace("'", "’")


def title_size(title):
    """Title font size that keeps the title inside the 960 px cell (DejaVu Sans Bold: about 0.68 em per character)."""
    return min(44, int((W - 40) / (0.68 * max(1, len(title)))))


def part(panels, take_of, clip, title, part_name, fmt, out):
    """One part: the three panels and the title cell, as long as the shortest panel."""
    inputs, filters = [], []
    for i, (label, d) in enumerate(panels):
        take = take_of(d)
        inputs += ["-i", os.path.join(take, clip)]
        text = esc(f"{label}   {fps_line(take, fmt)}")
        filters.append(f"[{i}:v]scale={W}:{H},setsar=1,fps=30,drawtext=fontfile={FONT}:expansion=none:text='{text}':x=14:y=12:fontsize=26:"
                       f"fontcolor=white:box=1:boxcolor=black@0.55:boxborderw=8[p{i}]")
    filters.append(f"color=c=0x101418:s={W}x{H}:r=30,drawtext=fontfile={FONT}:expansion=none:text='{esc(title)}':x=(w-text_w)/2:y=h/2-60:"
                   f"fontsize={title_size(title)}:fontcolor=white,drawtext=fontfile={FONT}:expansion=none:text='{esc(part_name)}':x=(w-text_w)/2:y=h/2+10:"
                   f"fontsize=30:fontcolor=0xc8d0d8[t]")
    filters.append("[p0][p1][p2][t]xstack=inputs=4:layout=0_0|w0_0|0_h0|w0_h0:shortest=1[v]")
    subprocess.run(["ffmpeg", "-v", "error", "-y", *inputs, "-filter_complex", ";".join(filters), "-map", "[v]", "-an",
                    "-c:v", "libx264", "-preset", "slow", "-crf", "16", "-pix_fmt", "yuv420p", "-r", "30", out], check=True)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--title", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--panel", action="append", required=True, help="label|variant output dir; exactly three")
    ap.add_argument("--raid", default="day-angle-2.mp4", help="the raid clip in each variant dir")
    ap.add_argument("--close", action="append", default=[], help="root of close-up takes (<close>/<variant dir name>/close.mp4), optionally 'root|part name'; repeat for more parts")
    ap.add_argument("--raid-name", default="150-strike raid")
    ap.add_argument("--close-name", default="one strike, close")
    ap.add_argument("--fps-text", default="{p50} fps, 1% low {low}", help="fps line template with {p50} and {low}")
    a = ap.parse_args()
    panels = [tuple(p.split("|", 1)) for p in a.panel]
    if len(panels) != 3:
        ap.error("exactly three --panel")
    with tempfile.TemporaryDirectory(dir=os.path.dirname(os.path.abspath(a.out))) as tmp:
        parts = [os.path.join(tmp, "1.mp4")]
        part(panels, lambda d: d, a.raid, a.title, a.raid_name, a.fps_text, parts[0])
        for spec in a.close:
            root, _, name = spec.partition("|")
            parts.append(os.path.join(tmp, f"{len(parts) + 1}.mp4"))
            part(panels, lambda d, r=root: os.path.join(r, os.path.basename(os.path.normpath(d))), "close.mp4", a.title,
                 name or a.close_name, a.fps_text, parts[-1])
        lst = os.path.join(tmp, "list.txt")
        open(lst, "w").write("".join(f"file '{p}'\n" for p in parts))
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "concat", "-safe", "0", "-i", lst, "-c", "copy", "-movflags",
                        "+faststart", a.out], check=True)


if __name__ == "__main__":
    main()
