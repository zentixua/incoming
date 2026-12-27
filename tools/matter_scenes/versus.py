#!/usr/bin/env python3
# /// script
# requires-python = ">=3.10"
# dependencies = ["pillow"]
# ///
"""Film the clips of clips.json in two versions of the mod and join each pair side by side.

  uv run tools/matter_scenes/versus.py                     all clips: 3.15.2 | this tree, 1920x1080 a side, 30 frames/s
  uv run tools/matter_scenes/versus.py --only street,raid [--again]
  uv run tools/matter_scenes/versus.py --cpu --size 640x360 --fps 6 --only water       a trial without a GPU
  uv run tools/matter_scenes/versus.py --list

Both sides play the same strike in the same world, air, light and sky, from the same camera. A frame is taken at its exact effect second
however long it takes to draw (sandbox `film`), so a slow machine loses none. Output: mod/run/versus/<clip>.mp4, one side alone in
mod/run/versus/<side>/<clip>.mp4 (`-shaders` for the shader pack), a trial's in a folder of its own beside them; what exists is not filmed again without --again, so a run that was cut
short goes on. The old version is built in a worktree of its own (mod/run/versus/tree-<version>) with this tree's sandbox laid over it.
Clips under shaders need the instance with Photon (INCOMING_SHADERPACK names another pack) and are left out with --no-shaders.
Exit code 1 when a clip failed.
"""

from __future__ import annotations

import argparse
import json
import os
import shutil
import subprocess
import sys
import time
from pathlib import Path

from PIL import Image, ImageDraw

from run import RESET, ROOT

OUT = ROOT / "mod" / "run" / "versus"
SCENARIO = "mod/src/devtest/java/ua/zentix/incoming/scenario"
# the sandbox laid over the old version: the last one that was part of Incoming itself (now it is a mod of its own on the libraries, which the old
# version does not have), what it is made of, and the classes it names that the old version lacks
SANDBOX_FROM = "86ae749d"
SANDBOX = ["tools/sandbox.sh", "tools/gpu_lease.sh", f"{SCENARIO}/Sandbox.java", f"{SCENARIO}/SandboxCommand.java", f"{SCENARIO}/SandboxStrikes.java",
           f"{SCENARIO}/VistaFeeds.java", f"{SCENARIO}/trailer/FrameClock.java"]
STUBS = {
    "mod/src/main/java/ua/zentix/incoming/client/matter/MatterGame.java":
        "package ua.zentix.incoming.client.matter;\npublic final class MatterGame { private MatterGame() {} public static boolean exact() { return false; } }\n",
    "mod/src/main/java/ua/zentix/matter/GpuWatch.java":
        "package ua.zentix.matter;\npublic final class GpuWatch { private GpuWatch() {}\n"
        "    public static boolean software(String renderer) { return renderer != null && renderer.contains(\"llvmpipe\"); } }\n",
    f"{SCENARIO}/PallSteps.java":
        "package ua.zentix.incoming.scenario;\nfinal class PallSteps { private PallSteps() {}\n"
        "    static void apply(String step) { throw new IllegalArgumentException(\"no diagnostics in this version\"); } }\n",
}


def old_tree(version: str) -> Path:
    tree = OUT / f"tree-{version}"
    if not tree.exists():
        subprocess.run(["git", "-C", ROOT, "worktree", "prune"], check=True)
        subprocess.run(["git", "-C", ROOT, "worktree", "add", "--detach", tree, version], check=True)
    for f in SANDBOX:
        text = subprocess.run(["git", "-C", ROOT, "show", f"{SANDBOX_FROM}:{f}"], capture_output=True, check=True).stdout
        # lossless: a coder's key frames read as jumps in jumps.py
        (tree / f).write_bytes(text.replace(b'"-crf", "14", "-pix_fmt", "yuv420p"', b'"-crf", "0", "-pix_fmt", "yuv444p"'))
    has = subprocess.run(["git", "-C", tree, "ls-files", *STUBS], capture_output=True, text=True, check=True).stdout.split()
    for f, text in STUBS.items():
        if f in has:
            continue
        (tree / f).parent.mkdir(parents=True, exist_ok=True)
        (tree / f).write_text(text)
    return tree


def photon() -> str | None:
    if os.environ.get("INCOMING_SHADERPACK"):
        return os.environ["INCOMING_SHADERPACK"]
    mc = subprocess.run([sys.executable, ROOT / "tools" / "paths.py", "MC"], capture_output=True, text=True).stdout.strip()
    packs = sorted(p.name for p in Path(mc, "shaderpacks").glob("*") if p.name.lower().startswith("photon") and not p.name.endswith(".txt"))
    return packs[-1] if packs else None


class Side:
    """One version's sandbox: started for the first clip that needs it, again for another kind of client."""

    def __init__(self, name: str, tree: Path, a: argparse.Namespace):
        self.name, self.tree, self.a, self.kind = name, tree, a, None

    def sandbox(self, *args: str, **env: str) -> subprocess.CompletedProcess:
        return subprocess.run([self.tree / "tools" / "sandbox.sh", *args], capture_output=True, text=True,
                              env={**os.environ, "INCOMING_SANDBOX_IDLE": "0", "FX_LIMIT": "36000", **self.a.env, **env})

    def start(self, kind: str) -> None:
        if self.kind == kind and kind != "heavy":
            return
        self.stop()
        t0 = time.time()
        args = ["start", *(["shaders"] if kind == "shaders" else ["gpu"] if not self.a.cpu else []), *([] if self.a.cpu else ["--wait"]),
                "--size", self.a.size, "--exact"]
        r = self.sandbox(*args, INCOMING_SANDBOX_START="1200")
        if r.returncode:
            raise RuntimeError(f"{self.name}: the sandbox did not start\n{(r.stdout + r.stderr)[-1500:]}")
        self.kind = kind
        print(f"{self.name}: a client for {kind} clips after {time.time() - t0:.0f} s", flush=True)

    def stop(self) -> None:
        if self.kind:
            self.sandbox("stop")
            self.kind = None

    def film(self, name: str, clip: dict, kind: str, to: Path) -> None:
        self.start(kind)
        take = "vs_" + name.replace("-", "_")
        start, end = clip["film"]
        r = self.sandbox("fx", *RESET, *clip["setup"], f"zoom {clip.get('zoom', 1)}", "cam 40 6 0 0", "wait 80", f"cam {clip['cam']}",
                         f"time {clip.get('day', 'day')}", "wait 40", f"film {take} {self.a.fps} {start} {end}", clip["effect"])
        out = self.tree / "mod" / "run" / "sandbox" / "fx" / "out" / take
        if r.returncode:
            raise RuntimeError(f"{self.name}: {(r.stdout + r.stderr)[-900:]}")
        got = json.loads((out / "capture.json").read_text())["frames"]
        # the effect may be two ticks old when the client first draws it: the frames of its first two ticks are not counted
        off = max((abs(f["age"] - f["t"]) for f in got if f["t"] >= start + .1 - 1e-6), default=0)
        # half a tick: the clock is set frame by frame, so more means the game ran on without the film
        if len(got) != int((end - start) * self.a.fps + 1e-6) + 1 or off > .025:
            raise RuntimeError(f"{self.name}: {len(got)} frames, up to {off:.3f} s from their second")
        to.parent.mkdir(parents=True, exist_ok=True)
        shutil.move(out / "clip.mp4", to)
        shutil.rmtree(out)


def label(size: str, left: str, right: str, title: str, to: Path) -> None:
    w, h = map(int, size.split("x"))
    im = Image.new("RGBA", (2 * w, h))
    d, big = ImageDraw.Draw(im), max(12, h // 27)
    for text, x, y, anchor in ((left, big, big, "la"), (right, w + big, big, "la"), (title, big, h - big, "ls")):
        d.text((x, y), text, fill="white", font_size=big, anchor=anchor, stroke_width=max(1, big // 14), stroke_fill="black")
    im.save(to)


def join(name: str, title: str, sides: list[Path], names: list[str], size: str, to: Path) -> None:
    text = to.with_suffix(".label.png")
    label(size, *names, title, text)
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", sides[0], "-i", sides[1], "-i", text, "-filter_complex",
                    "[0:v][1:v]hstack=inputs=2:shortest=1[a];[a][2:v]overlay", "-c:v", "libx264", "-preset", "medium", "-crf", "17", "-pix_fmt", "yuv420p",
                    "-movflags", "+faststart", to], check=True)
    text.unlink()


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--old", default="v3.15.2", help="tag or commit of the left side")
    ap.add_argument("--only", help="clips by name, with commas")
    ap.add_argument("--size", default="1920x1080", help="of one side")
    ap.add_argument("--fps", type=float, default=30)
    ap.add_argument("--to", type=float, help="cut every clip at this effect second (a trial), a second after its beginning at the least")
    ap.add_argument("--side", choices=["old", "now"], help="film this side alone")
    ap.add_argument("--again", action="store_true", help="film what exists too")
    ap.add_argument("--no-shaders", action="store_true")
    ap.add_argument("--cpu", action="store_true", help="software rendering: a look at the tool, minutes a clip second")
    ap.add_argument("--chunks", type=int, default=32, help="draw distance")
    ap.add_argument("--list", action="store_true")
    a = ap.parse_args()
    clips = json.loads((Path(__file__).parent / "clips.json").read_text())["clips"]
    want = a.only.split(",") if a.only else list(clips)
    if set(want) - set(clips):
        ap.error(f"no such clip: {', '.join(sorted(set(want) - set(clips)))}")
    if a.list:
        for n in clips:
            print(f"{n}: {clips[n]['title']}, {clips[n]['film'][0]} to {clips[n]['film'][1]} s{', also with shaders' if clips[n].get('shaders') else ''}")
        return 0
    if not 1 <= a.fps <= 60:
        ap.error("--fps is 1 to 60")
    if not shutil.which("ffmpeg"):
        ap.error("needs ffmpeg")
    # on the CPU the engine has few cells and every step of it is waited for
    a.env = {"INCOMING_CPU_ONLY": "1", "INCOMING_MATTER": "exact", "INCOMING_MATTER_BRICKS": os.environ.get("INCOMING_MATTER_BRICKS", "256")} if a.cpu else {}
    # the ground goes on to the far strikes: with less, sky stood under their smoke
    a.env["INCOMING_SANDBOX_CHUNKS"] = str(a.chunks)
    pack = None if a.no_shaders or a.cpu else photon()
    if pack:
        a.env["INCOMING_SHADERPACK"] = pack
    elif not a.no_shaders and any(clips[n].get("shaders") for n in want):
        print("no Photon in the instance's shaderpacks: the clips under shaders are left out", flush=True)
    jobs = [(n, "heavy" if clips[n].get("heavy") else "plain", n) for n in want] + [(n, "shaders", f"{n}-shaders") for n in want if pack and clips[n].get("shaders")]
    jobs.sort(key=lambda j: ("plain", "shaders", "heavy").index(j[1]))
    if a.to:
        for n in want:
            start, end = clips[n]["film"]
            clips[n]["film"][1] = min(max(a.to, start + 1), end)
    out = OUT if (a.size, a.fps, a.to, a.cpu) == ("1920x1080", 30, None, False) else OUT / f"trial-{a.size}-{a.fps:g}{f'-to{a.to:g}' if a.to else ''}{'-cpu' if a.cpu else ''}"
    names = [a.old.removeprefix("v"), "now"]
    failed = set()
    # one version after the other: a card holds one client, and each start costs a minute
    for i, tree in enumerate((OUT / f"tree-{a.old}", ROOT)):
        if a.side and i != ("old", "now").index(a.side):
            continue
        if i == 0:
            old_tree(a.old)
        side = Side(names[i], tree, a)
        try:
            for name, kind, file in jobs:
                to = out / names[i] / f"{file}.mp4"
                if to.exists() and not a.again:
                    continue
                t0 = time.time()
                try:
                    try:
                        side.film(name, clips[name], kind, to)
                    except (RuntimeError, OSError, ValueError) as e:
                        print(f"{names[i]} {file}: once more, {str(e)[-300:]}", flush=True)
                        side.stop()
                        side.film(name, clips[name], kind, to)
                    print(f"{names[i]} {file}: ok ({time.time() - t0:.0f} s)", flush=True)
                except (RuntimeError, OSError, ValueError) as e:
                    failed.add(file)
                    print(f"{names[i]} {file}: FAILED {e}", flush=True)
                    side.stop()
        finally:
            side.stop()
    for name, _, file in jobs:
        sides = [out / n / f"{file}.mp4" for n in names]
        if file in failed or not all(s.exists() for s in sides):
            continue
        clip = clips[name]
        join(file, clip["title"] + (", shaders" if file != name else "") + (f" ({clip['note']})" if clip.get("note") else ""), sides, names, a.size, out / f"{file}.mp4")
        print(out / f"{file}.mp4", flush=True)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
