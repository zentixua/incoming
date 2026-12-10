# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""The pall's temporal accumulation (fx_pall_resolve) when the camera turns back to a cloud: the shipped shader on Mesa
llvmpipe, no game or GPU.

    uv run tools/pall_resolve_gl.py [--frames] [checkout]   (a checkout: its shaders, numbers only, no gates)

A cloud against the sky (light and transmittance a smooth field of world direction, as the hero volumes draw a strike cloud)
is marched by jittered rays: each frame every ray takes the true value plus its own independent error (RAY_NOISE of the value,
est.: the step jitter's spread on a converged cloud's edge, a model, not a measured ray). The camera looks at the cloud until
the history settles, turns away (the cloud leaves the frame), holds, turns back and holds. Per frame after the turn back:
the noise on the cloud (high-pass: a pixel against the mean of its 3 × 3, RMS over the cloud) against the converged image's,
and the error against the true field (blur and lag count there, noise too).

Gates (exit 1), for interleave 1 and 2 (the rungs below LOW) at 30 fps:
  - from the third frame after the cloud is back in view the noise stays within 1.5 × the converged image's (Artem 10.12:
    grain right after a turn that smooths out only after seconds of looking);
  - the converged image is the one the fixed 0.9 history weight gives (same noise within 5 %, same mean error within 5 %);
  - the error against the true field from the tenth frame is within 1.5 × the converged one (no lasting blur or lag).
--frames prints the per-frame numbers."""
import sys
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[1]
harness = ROOT / "tools/see_through_gl.py"
gl = {"__file__": str(harness)}
exec(compile(harness.read_text().split("\ncontext()\n", 1)[0], str(harness), "exec"), gl)
g = gl["g"]
context, link, texture, bind, quad, loc, check = (gl[n] for n in ("context", "link", "texture", "bind", "quad", "loc", "check"))
CORE = gl["CORE"]

# the reduced frame (PallPass: factor 2) and the full one it reads distances from
FACTOR, LOW_W, LOW_H = 2, 96, 64
FULL_W, FULL_H = LOW_W * FACTOR, LOW_H * FACTOR
FOV_Y = np.radians(70.0)
HISTORY = 0.9
REPROJECT_MAX = 600.0
# a jittered ray's error, share of the value (est.)
RAY_NOISE = 0.35
# turn sequence in frames (30 fps): settle, turn away, hold 3 s, turn back, hold 3 s
SETTLE, TURN, AWAY, BACK = 200, 10, 90, 90
AWAY_YAW = 120.0
# the still image's noise and error with the fixed history weight alone (this script on main's fx_pall_resolve, the same
# rays): interleave → (noise, error)
CONVERGED = {1: (0.0487, 0.0310), 2: (0.0434, 0.0332)}


def projection():
    f = 1 / np.tan(FOV_Y / 2)
    aspect = FULL_W / FULL_H
    near, far = 0.05, 4096.0
    return np.array([[f / aspect, 0, 0, 0], [0, f, 0, 0],
                     [0, 0, (far + near) / (near - far), 2 * far * near / (near - far)], [0, 0, -1, 0]])


def view(yaw):
    # the camera turned by yaw (degrees, positive to the left) about the vertical: world to eye
    a = np.radians(yaw)
    c, s = np.cos(a), np.sin(a)
    r = np.array([[c, 0, -s, 0], [0, 1, 0, 0], [s, 0, c, 0], [0, 0, 0, 1]])
    return r


def truth(dirs):
    """The cloud: light (rgb) and transmittance seen along world directions (…, 3)."""
    az = np.degrees(np.arctan2(-dirs[..., 0], -dirs[..., 2]))
    el = np.degrees(np.arcsin(np.clip(dirs[..., 1], -1, 1)))
    # a strike cloud about 40° wide seen from 90 m, with billows (its own structure, not noise)
    r = np.sqrt((az / 20.0) ** 2 + ((el - 2.0) / 13.0) ** 2)
    billows = 0.5 + 0.25 * np.sin(az * 0.9) * np.cos(el * 1.1) + 0.15 * np.sin(az * 0.37 + el * 0.53)
    depth = np.clip(1.0 - r, 0.0, None) ** 0.7 * 3.0 * billows
    share = np.exp(-depth)
    light = (1 - share)[..., None] * np.array([0.55, 0.52, 0.48]) * (0.8 + 0.4 * billows[..., None])
    return np.concatenate([light, share[..., None]], axis=-1).astype(np.float32)


def full_dirs(inv):
    # direction through each reduced pixel's ray (fx_pall: through the full-frame pixel floor((t + 0.5)·factor), its centre)
    xs = (np.floor((np.arange(LOW_W) + 0.5) * FACTOR) + 0.5) / FULL_W * 2 - 1
    ys = (np.floor((np.arange(LOW_H) + 0.5) * FACTOR) + 0.5) / FULL_H * 2 - 1
    ndc = np.stack(list(np.meshgrid(xs, ys)) + [np.ones((LOW_H, LOW_W)), np.ones((LOW_H, LOW_W))], axis=-1)
    p = ndc @ inv.T
    d = p[..., :3] / p[..., 3:4]
    return d / np.linalg.norm(d, axis=-1, keepdims=True)


def high_pass(img, mask):
    a = img[..., :4].astype(np.float64)
    pad = np.pad(a, ((1, 1), (1, 1), (0, 0)), mode="edge")
    mean = sum(pad[1 + j:1 + j + LOW_H, 1 + i:1 + i + LOW_W] for j in (-1, 0, 1) for i in (-1, 0, 1)) / 9
    d = (a - mean)[mask]
    return float(np.sqrt(np.mean(d ** 2)))


def run(program, n, rng, back_turn):
    age = "fragAge" in (gl["CORE"] / "fx_pall_resolve.fsh").read_text()
    proj = projection()
    cells_w, cells_h = (LOW_W + n - 1) // n, (LOW_H + n - 1) // n
    rgba16 = (g.GL_RGBA16F, g.GL_RGBA)
    histories, fbos = [], []
    for _ in range(2):
        fbo = g.glGenFramebuffers(1)
        g.glBindFramebuffer(g.GL_FRAMEBUFFER, fbo)
        tex = texture(*rgba16, 2 * LOW_W, LOW_H)
        g.glFramebufferTexture2D(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0, g.GL_TEXTURE_2D, tex, 0)
        ages = None
        if age:
            ages = texture(g.GL_R8, g.GL_RED, 2 * LOW_W, LOW_H)
            g.glFramebufferTexture2D(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT1, g.GL_TEXTURE_2D, ages, 0)
            # each output to its target by the location the link gave it (GLSL 150), as PallPass does
            buffers = [g.GL_NONE, g.GL_NONE]
            for o, name in enumerate(("fragColor", "fragAge")):
                at = g.glGetFragDataLocation(program, name)
                if 0 <= at < 2:
                    buffers[at] = g.GL_COLOR_ATTACHMENT0 + o
            g.glDrawBuffers(2, buffers)
        if g.glCheckFramebufferStatus(g.GL_FRAMEBUFFER) != g.GL_FRAMEBUFFER_COMPLETE:
            sys.exit("history framebuffer incomplete")
        histories.append((tex, ages))
        fbos.append(fbo)
    sky = texture(g.GL_R32F, g.GL_RED, FULL_W, FULL_H, np.full((FULL_H, FULL_W), 1e9, np.float32))
    table = texture(*rgba16, 4, 4, np.zeros((4, 4, 4), np.float32))
    rays = texture(*rgba16, cells_w, cells_h)
    order = [[0], [0, 3, 1, 2]][n - 1]
    yaws = ([0.0] * SETTLE + list(np.linspace(0, AWAY_YAW, TURN + 1)[1:]) + [AWAY_YAW] * AWAY
            + list(np.linspace(AWAY_YAW, 0, back_turn + 1)[1:]) + [0.0] * BACK)
    back = SETTLE + TURN + AWAY + back_turn
    latest, prev_vp, frames = 0, None, []
    for f, yaw in enumerate(yaws):
        vp = proj @ view(yaw)
        inv = np.linalg.inv(vp)
        phase = order[f % (n * n)]
        ox, oy = phase % n, phase // n
        dirs = full_dirs(inv)
        true = truth(dirs)
        # this frame's rays: one per n × n block, the true value with its error
        cell = true[oy::n, ox::n][:cells_h, :cells_w].copy()
        cell = cell * (1 + RAY_NOISE * rng.standard_normal(cell.shape).astype(np.float32))
        cell[..., 3] = np.clip(cell[..., 3], 0, 1)
        g.glBindTexture(g.GL_TEXTURE_2D, rays)
        g.glTexImage2D(g.GL_TEXTURE_2D, 0, g.GL_RGBA16F, cells_w, cells_h, 0, g.GL_RGBA, g.GL_FLOAT, cell)
        nxt = 1 - latest
        g.glBindFramebuffer(g.GL_FRAMEBUFFER, fbos[nxt])
        g.glViewport(0, 0, LOW_W, LOW_H)
        g.glUseProgram(program)
        bind(program, 0, rays)
        bind(program, 1, histories[latest][0])
        bind(program, 2, sky)
        bind(program, 3, table)
        bind(program, 4, sky)
        if age:
            bind(program, 5, histories[latest][1])
        g.glUniformMatrix4fv(loc(program, "InvViewProj"), 1, True, inv.astype(np.float32))
        g.glUniformMatrix4fv(loc(program, "PrevViewProj"), 1, True, (prev_vp if prev_vp is not None else vp).astype(np.float32))
        fwd = np.linalg.inv(view(yaw))[:3, :3] @ np.array([0, 0, -1.0])
        g.glUniform3f(loc(program, "PallForward"), *fwd)
        g.glUniform4f(loc(program, "PallReproject"), 0, 0, 0, 0.0 if f == 0 else 1.0)
        g.glUniform4f(loc(program, "PallFrame"), 0, 0, FACTOR, REPROJECT_MAX)
        g.glUniform4f(loc(program, "PallInterleave"), n, ox, oy, HISTORY)
        g.glUniform1f(loc(program, "PallClamp"), 1.0 / n)
        g.glUniform1f(loc(program, "PallPrevScene"), 0.0 if f == 0 else 1.0)
        g.glUniform2f(loc(program, "PallHalf"), 0, 2)
        quad(program)
        g.glReadBuffer(g.GL_COLOR_ATTACHMENT0)
        raw = g.glReadPixels(0, 0, LOW_W, LOW_H, g.GL_RGBA, g.GL_FLOAT)
        out = np.frombuffer(raw, dtype=np.float32).reshape((LOW_H, LOW_W, 4))
        mask = true[..., 3] < 0.9
        mask[:2] = mask[-2:] = False
        mask[:, :2] = mask[:, -2:] = False
        noise = high_pass(out, mask) if mask.any() else 0.0
        error = float(np.sqrt(np.mean((out - true)[mask].astype(np.float64) ** 2))) if mask.any() else 0.0
        frames.append((f - back + 1, yaw, noise, error))
        latest, prev_vp = nxt, vp
    return frames, back


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    if args:
        # another tree's shaders (the before numbers: a checkout of main)
        shaders = Path(args[0]).resolve() / "mod/src/main/resources/assets/incoming/shaders"
        gl["CORE"], gl["INCLUDE"] = shaders / "core", shaders / "include"
    context()
    program = link("fx_pall_resolve")
    verbose = "--frames" in sys.argv
    gate = not args
    # the turn back: a sweep over 10 frames (a third of a second at 30 fps) and a flick (one frame: F5, or a fast turn at low
    # frame rates), each at interleave 1 (HIGH, MEDIUM) and 2 (LOW and below)
    for back_turn in (10, 1):
        for n in (1, 2):
            case = f"interleave {n}, turn back in {back_turn} frame{'s' if back_turn > 1 else ''}"
            frames, back = run(program, n, np.random.default_rng(7 + n), back_turn)
            # converged: the last second of the first look and of the hold after the turn back
            settled = frames[SETTLE - 30:SETTLE]
            tail = frames[-30:]
            conv_noise = np.mean([r[2] for r in settled])
            conv_error = np.mean([r[3] for r in settled])
            tail_noise = np.mean([r[2] for r in tail])
            tail_error = np.mean([r[3] for r in tail])
            after = [r for r in frames if r[0] >= 1]
            if verbose:
                for k, yaw, noise, error in after[:40]:
                    print(f"  {case}: frame {k:3d} yaw {yaw:6.1f}: noise {noise:.4f} ({noise / conv_noise:4.2f}×), "
                          f"error {error:.4f} ({error / conv_error:4.2f}×)")
            worst3 = max(r[2] for r in after if r[0] >= 3) / conv_noise
            first = after[0][2] / conv_noise
            smooth = next((r[0] for r in after if all(q[2] <= 1.5 * conv_noise for q in after if q[0] >= r[0])), None)
            worst30 = max(r[3] for r in after if r[0] >= 30) / conv_error
            print(f"{case}: converged noise {conv_noise:.4f}, error {conv_error:.4f}; after the turn back frame 1 "
                  f"{first:.2f}×, worst from frame 3 {worst3:.2f}×, within 1.5× from frame {smooth}; error from frame 30 "
                  f"worst {worst30:.2f}×; settled again noise {tail_noise / conv_noise:.2f}×, error {tail_error / conv_error:.2f}×")
            if not gate:
                continue
            check(worst3 <= 1.5, f"{case}: noise within 1.5× of the converged image from the third frame back in view")
            check(worst30 <= 1.5, f"{case}: error against the true cloud within 1.5× of the converged one from frame 30")
            check(abs(tail_noise / conv_noise - 1) < 0.05 and abs(tail_error / conv_error - 1) < 0.05,
                  f"{case}: the still image settles back to the same noise and error")
            check(abs(conv_noise - CONVERGED[n][0]) / CONVERGED[n][0] < 0.05
                  and abs(conv_error - CONVERGED[n][1]) / CONVERGED[n][1] < 0.05,
                  f"{case}: the still image is the fixed 0.9 weight's ({CONVERGED[n][0]:.4f}, {CONVERGED[n][1]:.4f})")
    if gl["FAILED"]:
        sys.exit(1)


main()
