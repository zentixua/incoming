# /// script
# dependencies = ["numpy", "Pillow", "opencv-python-headless", "scipy"]
# ///
"""Whole-cloud flipbook (alternative "flipbook" of the strike-smoke review): six-way frames of a whole simulated
explosion cloud → atlas tiles, one quad per cloud in the mod.

  uv run tools/bake_fx/pack_plume.py <bake folder>/<kind> <texture folder> <prefix> [--pixel N]

Input: sixway_np.py (or bake.py clubs-vdb --view side) frames <side>_<frame>.npy. Unlike pack.py's puff (a round billow
cropped to a circle), a whole cloud stands on the ground: the tile is a square whose bottom edge is the simulation floor,
centred on the matter's horizontal middle, as wide/high as the larger of the matter's width and height plus 4 %. No
circular vignette: the edge is the matter's own density edge (opacity 0.05), the bottom is the ground.
<prefix>6a/b/v_00…15.png as the smoke billow (same layout, same light measure: normalised to puff6.json "diffuse"), and
<prefix>6.json: "box" per frame (matter edge in tile fractions: left, right, top, bottom from the tile's top-left),
"rise" per frame (matter top over the last frame's top: the mod picks the frame by its cloud's rise), "solid" (mean
opacity inside the silhouette, opacity above 0.05), source frames.
--pixel N: the vanilla-pixel variant: every frame box-filtered to N×N texels, opacity binary at 0.35 (vanilla smoke
sprites: alpha 0 or 1), light maps in 4 screen levels, then nearest-upsampled to the tile; motion vectors zero (frames step,
as vanilla particles do).
"""
import json
import os
import sys

import cv2
import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import pack  # noqa: E402

TILE, FRAMES, FLOW = pack.TILE, pack.FRAMES, pack.FLOW
SIDES_A, SIDES_B = ("right", "top", "back"), ("left", "bottom", "front")
EDGE = 0.05


def main():
    src, dest, prefix = sys.argv[1:4]
    pixel = int(sys.argv[sys.argv.index("--pixel") + 1]) if "--pixel" in sys.argv else 0
    meta = json.load(open(os.path.join(src, "meta.json")))
    picks = meta["picks"][-FRAMES:]
    maps = []
    for i in picks:
        m = {s: pack.load(os.path.join(src, f"{s}_{i:03d}.npy")) for s in SIDES_A + SIDES_B}
        alpha = m["front"][..., 3]
        light = {s: m[s][..., :3].mean(-1) / np.maximum(m[s][..., 3], 1e-4) for s in m}
        maps.append((alpha, light))
    lit = np.concatenate([l[x][a > 0.05].ravel() for a, l in maps for x in SIDES_A + SIDES_B])
    norm = 1 / max(np.percentile(lit, 99.5), 1e-6)
    num_f = sum(float(np.sum(l["front"] * a)) for a, l in maps)
    num_d = sum(float(np.sum(np.mean([l[x] for x in SIDES_A + SIDES_B], 0) * a)) for a, l in maps)
    den = sum(float(np.sum(a * a)) for a, l in maps)
    front, diffuse = num_f / den * norm, num_d / den * norm
    like = json.load(open(os.path.join(dest, "puff6.json")))
    norm *= like["diffuse"] / diffuse
    front, own, diffuse = front * like["diffuse"] / diffuse, diffuse, like["diffuse"]
    tiles, boxes, tops, solid = [], [], [], []
    for alpha, light in maps:
        h, w = alpha.shape
        ys, xs = np.nonzero(alpha > EDGE)
        x0, x1, y0 = xs.min(), xs.max() + 1, ys.min()
        floor = h  # the simulation floor is the image's bottom row
        size = 1.04 * max(x1 - x0, floor - y0)
        cx = 0.5 * (x0 + x1)
        half = size / 2
        a = pack.crop(alpha, cx, floor - half, half)
        rgb = {name: pack.crop(np.stack([np.clip(light[s] * norm, 0, 1) for s in sides], -1), cx, floor - half, half)
               for name, sides in (("a", SIDES_A), ("b", SIDES_B))}
        a = np.clip(a, 0, 1)
        if pixel:
            a, rgb = pixelate(a, rgb, pixel)
        ys, xs = np.nonzero(a > EDGE)
        boxes.append([round(float(xs.min()) / TILE, 4), round(float(xs.max() + 1) / TILE, 4), round(float(ys.min()) / TILE, 4),
                      round(float(ys.max() + 1) / TILE, 4)])
        tops.append(float(floor - y0))
        solid.append(round(float(a[a > EDGE].mean()), 4))
        tiles.append((a, rgb))
    for k, (a, rgb) in enumerate(tiles):
        for name in ("a", "b"):
            pack.save_rgba(np.clip(rgb[name], 0, 1) ** (1 / 2.2), a, os.path.join(dest, f"{prefix}6{name}_{k:02d}.png"))
        if k + 1 < len(tiles) and not pixel:
            prev = np.clip(a * 255, 0, 255).astype(np.uint8)
            nxt = np.clip(tiles[k + 1][0] * 255, 0, 255).astype(np.uint8)
            flow = cv2.calcOpticalFlowFarneback(prev, nxt, None, 0.5, 3, 15, 3, 5, 1.2, 0)
        else:
            flow = np.zeros((TILE, TILE, 2), np.float32)
        flow = np.clip(flow, -FLOW, FLOW)
        enc = np.stack([0.5 + flow[..., 0] / (2 * FLOW), 0.5 + flow[..., 1] / (2 * FLOW), np.full((TILE, TILE), 0.5)], -1)
        pack.save_rgba(enc, np.ones((TILE, TILE)), os.path.join(dest, f"{prefix}6v_{k:02d}.png"))
    span = max(picks[-1] - picks[0], 1)
    data = {"tile": TILE, "frames": FRAMES, "maps": "abv", "flow": FLOW, "front": round(front, 4), "diffuse": round(diffuse, 4),
            "own": round(own, 4), "growth": [1.0] * FRAMES, "detail": pack.detail(tiles), "life": [round((i - picks[0]) / span, 4) for i in picks],
            "rise": [round(t / tops[-1], 4) for t in tops], "box": boxes, "solid": solid, "source_frames": picks, "view": meta.get("view", "side"),
            "pixel": pixel, "renderer": meta.get("renderer", "cycles")}
    with open(os.path.join(dest, f"{prefix}6.json"), "w", encoding="utf-8") as f:
        json.dump(data, f)
    print(prefix, "frames", picks, "norm", round(norm, 3), "rise", data["rise"])


def pixelate(a, rgb, n):
    """Vanilla-pixel frame: n×n texels (area mean), binary opacity, light in 4 levels, nearest back to the tile."""
    small = cv2.resize(a.astype(np.float32), (n, n), interpolation=cv2.INTER_AREA)
    keep = (small > 0.35).astype(np.float32)
    up = lambda x: cv2.resize(x, (TILE, TILE), interpolation=cv2.INTER_NEAREST)
    out = {}
    for name, m in rgb.items():
        s = cv2.resize(m.astype(np.float32), (n, n), interpolation=cv2.INTER_AREA)
        # four levels as seen on screen (the atlas stores light^(1/2.2)): linear levels round shadows to black
        s = (np.round(np.clip(s, 0, 1) ** (1 / 2.2) * 4) / 4) ** 2.2
        out[name] = up(s * keep[..., None])
    return up(keep), out


if __name__ == "__main__":
    main()
