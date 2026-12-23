#!/usr/bin/env python3
# /// script
# requires-python = ">=3.10"
# dependencies = ["pillow"]
# ///
"""Play the hard smoke scenes (scenes.json) in the running sandbox and lay their frames out as sheets.

  uv run tools/matter_scenes/run.py <label> [--core] [--only pit,street/along] [--clip <from> <to> <fps>]
  uv run tools/matter_scenes/run.py --compare <label> <label> …     one sheet per view, a row per label
  uv run tools/matter_scenes/run.py --list

The sandbox must already run in the tree under test (tools/sandbox.sh start). Frames, capture.json and sheet.jpg go to
mod/run/matter_scenes/<label>/<scene>-<view>/, a line per view to run.jsonl. Nuclear scenes (`heavy`) run only by
name, one view per sandbox start. --clip films the chosen views to <scene>-<view>-clip/clip.mp4 (needs ffmpeg).
Exit code 1 when any view failed.
"""

from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import sys
import time
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
SANDBOX = ROOT / "tools" / "sandbox.sh"
FX_OUT = ROOT / "mod" / "run" / "sandbox" / "fx" / "out"
OUT = ROOT / "mod" / "run" / "matter_scenes"
LOST_TICKS = 40
# every view starts from the same state, whatever ran before it
RESET = ["clear", "turn 0", "walk 0", "zoom 1", "track off", "later off", "rejoin off", "weather clear", "air standard", "scenery grass"]


def views(spec: dict, only: str | None, core: bool, heavy: bool) -> list:
    want = set(only.split(",")) if only else set()
    known, out = set(), []
    for name, scene in spec["scenes"].items():
        for vname, view in scene["views"].items():
            known |= {name, f"{name}/{vname}"}
            named = name in want or f"{name}/{vname}" in want
            if want and not named or core and not view.get("core") or scene.get("heavy") and not (heavy or named):
                continue
            out.append((name, vname, scene, view))
    if want - known:
        sys.exit(f"no such scene: {', '.join(sorted(want - known))}")
    return out


def frames(folder: Path) -> list[tuple[float, Path]]:
    """Frames of a take with their real effect second (capture.json)."""
    take = folder / "capture.json"
    return [(f["age"], folder / f["file"]) for f in json.loads(take.read_text())["frames"]] if take.exists() else []


def strip(folder: Path, title: str, width: int = 480) -> Image.Image:
    tiles = []
    for t, p in frames(folder):
        im = Image.open(p).convert("RGB")
        im = im.resize((width, round(im.height * width / im.width)), Image.LANCZOS)
        ImageDraw.Draw(im).text((6, 4), f"{title}  {t:.1f} s", fill="yellow", stroke_width=1, stroke_fill="black", font_size=16)
        tiles.append(im)
    if not tiles:
        raise RuntimeError(f"no frames in {folder}")
    row = Image.new("RGB", (sum(t.width + 2 for t in tiles), tiles[0].height))
    x = 0
    for t in tiles:
        row.paste(t, (x, 0))
        x += t.width + 2
    return row


def stack(rows: list[Image.Image], to: Path) -> None:
    sheet = Image.new("RGB", (max(r.width for r in rows), sum(r.height + 2 for r in rows)))
    y = 0
    for r in rows:
        sheet.paste(r, (0, y))
        y += r.height + 2
    sheet.save(to, quality=88)


def compare(labels: list[str]) -> int:
    dest = OUT / ("compare-" + "-".join(labels))
    dest.mkdir(parents=True, exist_ok=True)
    names = sorted({p.name for l in labels for p in (OUT / l).iterdir() if p.is_dir() and not p.name.endswith("-clip")})
    for n in names:
        rows = [strip(OUT / l / n, l) for l in labels if frames(OUT / l / n)]
        if rows:
            stack(rows, dest / f"{n}.jpg")
            print(dest / f"{n}.jpg")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("label", nargs="?")
    ap.add_argument("--core", action="store_true")
    ap.add_argument("--only")
    ap.add_argument("--clip", nargs=3, type=float, metavar=("FROM", "TO", "FPS"))
    ap.add_argument("--compare", nargs="+", metavar="LABEL")
    ap.add_argument("--list", action="store_true")
    a = ap.parse_args()
    if a.compare:
        return compare(a.compare)
    spec = json.loads((Path(__file__).parent / "scenes.json").read_text())
    if a.list:
        for n, v, scene, view in views(spec, a.only, a.core, True):
            print(f"{n}/{v}{' (heavy)' if scene.get('heavy') else ''}{' *' if view.get('core') else ''}: {scene['asks']}")
        return 0
    if not a.label:
        ap.error("a label for the run (the branch or commit under test)")
    if a.clip and not shutil.which("ffmpeg"):
        ap.error("--clip needs ffmpeg")
    chosen = views(spec, a.only, a.core, False)
    if sum(bool(scene.get("heavy")) for _, _, scene, _ in chosen) > 1:
        ap.error("nuclear scenes: one view per sandbox start")
    base = OUT / a.label
    base.mkdir(parents=True, exist_ok=True)
    failed = 0
    for name, vname, scene, view in chosen:
        at = view["at"]
        if a.clip:
            start, end, fps = a.clip
            at = [round(start + i / fps, 3) for i in range(int((end - start) * fps) + 1)]
        setup = [*RESET, *scene["setup"], *view.get("more", []), f"zoom {view.get('zoom', 1)}"]
        shot = f"ms_{name}_{vname}".replace("-", "_")
        t0 = time.time()
        dest = base / f"{name}-{vname}{'-clip' if a.clip else ''}"
        shutil.rmtree(dest, ignore_errors=True)
        # the client gets the point's ground and the changed blocks before the first frame, wherever the last camera stood
        r = subprocess.run([SANDBOX, "fx", *setup, "cam 40 6 0 0", "wait 80"], capture_output=True, text=True)
        if r.returncode == 0:
            r = subprocess.run([SANDBOX, "shot", shot, scene["effect"], "--at", ",".join(f"{s:g}" for s in at), "--wav", "0",
                                "--cam", view["cam"], "--time", scene.get("day", "day"), "--no-swap"], capture_output=True, text=True)
        ok = r.returncode == 0
        if ok:
            shutil.copytree(FX_OUT / shot, dest)
            got = frames(dest)
            # clouds age by the world's clock, as the frames' seconds do; particles age by client ticks and lack the lost ones
            lost = max((abs(f["lost"]) for f in json.loads((dest / "capture.json").read_text())["frames"]), default=0)
            ok = len(got) == len(at) and lost <= LOST_TICKS
            if a.clip:
                listing = dest / "frames.txt"
                listing.write_text("".join(f"file '{p}'\nduration {1 / fps}\n" for _, p in got))
                ok = ok and subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "concat", "-safe", "0", "-i", listing, "-crf", "16",
                                            "-pix_fmt", "yuv420p", dest / "clip.mp4"]).returncode == 0
            elif got:
                stack([strip(dest, f"{name}/{vname}")], dest / "sheet.jpg")
        failed += not ok
        rec = {"scene": name, "view": vname, "ok": ok, "seconds": round(time.time() - t0, 1), "setup": setup, "effect": scene["effect"],
               "cam": view["cam"], "at": at}
        if not ok:
            rec["tail"] = (f"client lost {lost} ticks; " if r.returncode == 0 else "") + (r.stdout + r.stderr)[-600:]
        with open(base / "run.jsonl", "a") as f:
            f.write(json.dumps(rec) + "\n")
        print(f"{name}/{vname}: {'ok' if ok else 'FAILED ' + rec['tail']} ({rec['seconds']} s)", flush=True)
    subprocess.run([SANDBOX, "fx", *RESET], capture_output=True)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
