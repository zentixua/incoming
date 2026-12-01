# /// script
# dependencies = ["numpy", "Pillow", "opencv-python-headless", "scipy"]
# ///
"""Whole-cloud flipbook (alternative "flipbook" of the strike-smoke review): six-way frames of a whole simulated
explosion cloud → atlas tiles, one quad per cloud in the mod.

  uv run tools/bake_fx/pack_plume.py <bake folder>/<kind> <texture folder> <prefix> [--pixel N]
  uv run tools/bake_fx/pack_plume.py <bake folder>/<kind> <texture folder> <prefix> --tile

--tile packs sixway_tile.py frames (a strip periodic along v, a haze periodic along u and v): the whole frame is the tile,
one period, never cropped to the matter; resizing and motion vectors wrap along periodic axes so the tile's edges meet.
<prefix>6.json then has "solid" (mean opacity where above 0.05) per frame and "tile_v" (and "tile_uv" for haze); a strip
also has "width": per frame, the half-width of the opacity-0.05 silhouette averaged along v, in tile widths.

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
    if "--tile" in sys.argv:
        return tile(src, dest, prefix, meta)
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


def measure(maps, dest):
    """Light normalisation of all frames (the brightest 0.5 % at 1) moved to puff6.json's "diffuse": norm, front, own, diffuse."""
    lit = np.concatenate([l[x][a > 0.05].ravel() for a, l in maps for x in SIDES_A + SIDES_B])
    norm = 1 / max(np.percentile(lit, 99.5), 1e-6)
    num_f = sum(float(np.sum(l["front"] * a)) for a, l in maps)
    num_d = sum(float(np.sum(np.mean([l[x] for x in SIDES_A + SIDES_B], 0) * a)) for a, l in maps)
    den = sum(float(np.sum(a * a)) for a, l in maps)
    front, diffuse = num_f / den * norm, num_d / den * norm
    like = json.load(open(os.path.join(dest, "puff6.json")))
    return norm * like["diffuse"] / diffuse, front * like["diffuse"] / diffuse, diffuse, like["diffuse"]


def resize_wrap(img, wrap_u, wrap_v):
    """A frame → TILE×TILE; along a periodic axis three periods are resized and the middle one kept."""
    h, w = img.shape[:2]
    ru, rv = (3 if wrap_u else 1), (3 if wrap_v else 1)
    big = np.tile(img, (rv, ru) + (1,) * (img.ndim - 2)).astype(np.float32)
    up = TILE > max(h, w)
    big = cv2.resize(big, (TILE * ru, TILE * rv), interpolation=cv2.INTER_CUBIC if up else cv2.INTER_AREA)
    return big[TILE * (rv // 2):TILE * (rv // 2 + 1), TILE * (ru // 2):TILE * (ru // 2 + 1)]


def tile(src, dest, prefix, meta):
    """sixway_tile.py frames → whole-tile atlas frames (module docstring, --tile)."""
    wrap_u, wrap_v = bool(meta.get("tile_u")), bool(meta.get("tile_v", True))
    picks = meta["picks"][-FRAMES:]
    maps = []
    for i in picks:
        m = {s: pack.load(os.path.join(src, f"{s}_{i:03d}.npy")) for s in SIDES_A + SIDES_B}
        alpha = m["front"][..., 3]
        maps.append((alpha, {s: m[s][..., :3].mean(-1) / np.maximum(m[s][..., 3], 1e-4) for s in m}))
    norm, front, own, diffuse = measure(maps, dest)
    tiles, solid, width = [], [], []
    for alpha, light in maps:
        a = np.clip(resize_wrap(alpha, wrap_u, wrap_v), 0, 1)
        rgb = {name: np.clip(resize_wrap(np.stack([np.clip(light[s] * norm, 0, 1) for s in sides], -1), wrap_u, wrap_v), 0, 1)
               for name, sides in (("a", SIDES_A), ("b", SIDES_B))}
        solid.append(round(float(a[a > EDGE].mean()), 4))
        inside = a > EDGE
        rows = [(np.nonzero(r)[0].max() + 1 - np.nonzero(r)[0].min()) / 2 for r in inside if r.any()]
        width.append(round(float(np.sum(rows)) / TILE / TILE, 4))  # rows without matter count as zero width
        tiles.append((a, rgb))
    pad = TILE // 4
    for k, (a, rgb) in enumerate(tiles):
        for name in ("a", "b"):
            pack.save_rgba(rgb[name] ** (1 / 2.2), a, os.path.join(dest, f"{prefix}6{name}_{k:02d}.png"))
        if k + 1 < len(tiles):
            # periodic axes padded by wrapping, so motion across the tile's edge is found and the vectors meet at the seam
            pw = ((pad, pad) if wrap_v else (0, 0), (pad, pad) if wrap_u else (0, 0))
            prev = np.pad(np.clip(a * 255, 0, 255).astype(np.uint8), pw, mode="wrap")
            nxt = np.pad(np.clip(tiles[k + 1][0] * 255, 0, 255).astype(np.uint8), pw, mode="wrap")
            flow = cv2.calcOpticalFlowFarneback(prev, nxt, None, 0.5, 3, 15, 3, 5, 1.2, 0)
            flow = flow[pw[0][0]:pw[0][0] + TILE, pw[1][0]:pw[1][0] + TILE]
        else:
            flow = np.zeros((TILE, TILE, 2), np.float32)
        flow = np.clip(flow, -FLOW, FLOW)
        enc = np.stack([0.5 + flow[..., 0] / (2 * FLOW), 0.5 + flow[..., 1] / (2 * FLOW), np.full((TILE, TILE), 0.5)], -1)
        pack.save_rgba(enc, np.ones((TILE, TILE)), os.path.join(dest, f"{prefix}6v_{k:02d}.png"))
    span = max(picks[-1] - picks[0], 1)
    data = {"tile": TILE, "frames": FRAMES, "maps": "abv", "flow": FLOW, "front": round(front, 4), "diffuse": round(diffuse, 4),
            "own": round(own, 4), "detail": pack.detail(tiles), "life": [round((i - picks[0]) / span, 4) for i in picks],
            "solid": solid, "source_frames": picks, "view": meta.get("view", "side"), "tile_v": wrap_v,
            "renderer": meta.get("renderer", "sixway_tile")}
    if wrap_u:
        data["tile_uv"] = True
    else:
        data["width"] = width
    with open(os.path.join(dest, f"{prefix}6.json"), "w", encoding="utf-8") as f:
        json.dump(data, f)
    print(prefix, "frames", picks, "norm", round(norm, 3), "solid", solid, "width", width if not wrap_u else "-")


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
