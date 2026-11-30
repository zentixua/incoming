#!/usr/bin/env python3
# /// script
# dependencies = ["numpy"]
# ///
"""Smoke jitter in a raid clip: puffs that pop back and forth from frame to frame, against smooth motion.

  uv run tools/raid_jitter.py <clip.mp4>... [--from 30 --to 120]

Frames (gray, 320x180) over the window; per pixel the temporal second difference |f(t) - (f(t-1) + f(t+1)) / 2|, which is
near zero for smooth motion (drift, rise, a camera standing still) and large where a pixel flips and flips back (a puff
appearing, vanishing, reappearing). `flicker`: mean second difference (0-255) over the frame; `pops`: share of frames in
which more than 0.5 % of the pixels flip by over 24 levels. A clip with the old puff jitter scores several times the
no-jitter reference of the same raid and view (raid_rig.py README).
"""
import argparse
import json
import subprocess

import numpy as np

W, H = 320, 180


def frames(path, t0, t1):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-ss", str(t0), "-to", str(t1), "-i", path, "-vf", f"scale={W}:{H},format=gray",
                          "-f", "rawvideo", "-"], capture_output=True, check=True).stdout
    return np.frombuffer(raw, np.uint8).reshape(-1, H, W).astype(np.float32)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("clips", nargs="+")
    ap.add_argument("--from", dest="t0", type=float, default=30)
    ap.add_argument("--to", dest="t1", type=float, default=120)
    ap.add_argument("--rows", type=int, default=60, help="top rows of the 180 analysed (the sky above the town in angle-2)")
    a = ap.parse_args()
    for c in a.clips:
        f = frames(c, a.t0, a.t1)
        d2 = np.abs(f[1:-1] - (f[:-2] + f[2:]) / 2)[:, :a.rows]  # the sky band: smoke against sky, no static edges
        pop = (d2 > 24).mean(axis=(1, 2))
        print(json.dumps({"clip": c, "frames": len(f), "flicker": round(float(d2.mean()), 3),
                          "pops": round(float((pop > 0.005).mean()), 4), "pop_px_p95": round(float(np.percentile(pop, 95)) * 100, 3)}))


if __name__ == "__main__":
    main()
