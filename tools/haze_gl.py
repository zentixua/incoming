# /// script
# dependencies = ["numpy", "pyopengl"]
# ///
"""Closed-form smooth haze prototype (HazeFrame, HazeRay, fx_pall hazeSetup): the shipped pall ray on Mesa llvmpipe.

    (cd mod && ./gradlew test --tests '*HazeFrameTest.dumpForTheShader')   # writes mod/build/reports/haze-gl
    uv run tools/haze_gl.py [--repeat N]

1. Mirror: the ray program draws the dumped 100-strike frame (640 x 400, rays at half resolution, world 5000 m behind every
   pixel, the program's default sun and sky, no other matter); each ray pixel's transmittance and displayed light against the
   Java mirror's (HazeRay.shade through the same tile lists, shown by pallShown). Exit 1 past 1e-3 in transmittance or 2/255 on
   screen.
2. Cost A/B: the same draw with the haze off (HazeInfo.x = 0) and on, glFinish-timed medians over --repeat draws (llvmpipe:
   CPU time, relative only)."""
import argparse
import json
import sys
import time
from pathlib import Path

import numpy as np

import dust_wall_contract_gl as h
from nuclear_volume_warmup_gl import defaults, volume

g = h.g
ROOT = Path(__file__).resolve().parents[1]
DUMP = ROOT / "mod/build/reports/haze-gl"
LUMA = np.array([0.2126, 0.7152, 0.0722])
CROSS = 0.15


def shown(light, cover):
    """pall.glsl pallShown (no air haze, no ball light)."""
    out = np.zeros_like(light)
    for i in np.ndindex(cover.shape):
        c = cover[i]
        if c <= 0:
            continue
        sc = c
        medium = light[i] / max(c, 1e-4)
        lum = medium @ LUMA
        if lum > 1 and c > 1e-4:
            sc = min(c * lum, 1.0)
            medium = medium * c / sc
        medium = medium + CROSS * max(medium @ LUMA - 1, 0)
        d = np.power(np.maximum(medium, 0), 0.4545455)
        m = d.max()
        if m > 0.6:
            d = d * ((0.6 + 0.4 * (1 - np.exp(-(m - 0.6) / 0.4))) / m)
        out[i] = d * sc
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--repeat", type=int, default=7)
    args = ap.parse_args()
    meta = json.loads((DUMP / "meta.json").read_text())
    w, hgt, f = meta["w"], meta["h"], meta["factor"]
    rw, rh = w // f, hgt // f
    texels = np.fromfile(DUMP / "texels.f32", dtype="<f4").reshape(meta["rows"], 1024, 4)
    expected = np.fromfile(DUMP / "expected.f32", dtype="<f4").reshape(rh, rw, 4)
    h.context()
    program = h.link("fx_pall")
    g.glUseProgram(program)
    defaults(program, "fx_pall")
    empty = h.texture(*h.rgba, 64, 64, np.zeros((64, 64, 4), np.float32))
    for unit in range(12):
        h.bind(program, unit, empty)
    for unit, sampler in enumerate(("PallNoise", "PallOpen", "SmokeGrid", "PallBall"), 12):
        volume(program, unit, sampler, 1)
    scene = h.texture(*h.rgba, w, hgt, np.full((hgt, w, 4), float(meta["scene"]), np.float32))
    h.bind(program, 0, scene)
    # the haze table on the smoke grid's unit, read through its sampler (HazePass)
    g.glActiveTexture(g.GL_TEXTURE0 + 14)
    table = g.glGenTextures(1)
    g.glBindTexture(g.GL_TEXTURE_3D, table)
    g.glTexParameteri(g.GL_TEXTURE_3D, g.GL_TEXTURE_MIN_FILTER, g.GL_NEAREST)
    g.glTexParameteri(g.GL_TEXTURE_3D, g.GL_TEXTURE_MAG_FILTER, g.GL_NEAREST)
    g.glTexImage3D(g.GL_TEXTURE_3D, 0, g.GL_RGBA32F, 1024, meta["rows"], 1, 0, g.GL_RGBA, g.GL_FLOAT, texels)
    g.glUniform1i(h.loc(program, "SmokeGrid"), 14)
    inverse = np.array(meta["inverse"], np.float32).reshape(4, 4)
    g.glUniformMatrix4fv(h.loc(program, "InvViewProj"), 1, False, inverse)
    g.glUniform3f(h.loc(program, "PallForward"), *meta["forward"])
    g.glUniform4f(h.loc(program, "PallFrame"), 0, 48, f, 0)
    h.target(rw, rh, [h.rgba])

    def draw(on):
        g.glUseProgram(program)
        g.glUniform4f(h.loc(program, "HazeInfo"), meta["count"] if on else 0, meta["tilesX"], meta["tileSize"], meta["tileRow"])
        h.quad(program)
        g.glFinish()

    draw(True)
    got = h.read(rw, rh)
    t_err = np.abs(got[..., 3] - expected[..., 3])
    want = shown(expected[..., :3].astype(np.float64), 1 - expected[..., 3].astype(np.float64))
    c_err = np.abs(got[..., :3] - want).max(axis=-1)
    covered = expected[..., 3] < 0.999
    print(f"mirror: {rw}x{rh} rays, {covered.mean() * 100:.1f} % with haze (T < 0.999); transmittance |GLSL - Java| max {t_err.max():.2e}, "
          f"p99 {np.percentile(t_err, 99):.2e}; screen colour max {c_err.max() * 255:.2f}/255, p99 {np.percentile(c_err, 99) * 255:.2f}/255")
    print(f"  median T {np.median(expected[..., 3]):.3f}, min T {expected[..., 3].min():.3f}; mean screen colour GLSL "
          f"{np.round(got[..., :3].reshape(-1, 3).mean(0) * 255, 1)}, Java {np.round(want.reshape(-1, 3).mean(0) * 255, 1)}")
    assert want.max() > 0.05, "the mirror's light is empty: nothing compared"
    times = {}
    for on in (False, True, False, True):
        spent = []
        for _ in range(args.repeat):
            start = time.perf_counter()
            draw(on)
            spent.append(time.perf_counter() - start)
        times.setdefault(on, []).extend(spent)
    off, on = np.median(times[False]) * 1e3, np.median(times[True]) * 1e3
    print(f"cost A/B (llvmpipe, {rw}x{rh} rays, glFinish): haze off {off:.1f} ms, on {on:.1f} ms, x{on / off:.2f}")
    assert g.glGetError() == g.GL_NO_ERROR
    ok = t_err.max() <= 1e-3 and c_err.max() * 255 <= 2
    print("PASS" if ok else "FAIL")
    sys.exit(0 if ok else 1)


main()
