# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""The strike smoke's screen grid (fx_hero_froxel, fx_pall.glsl PALL_HERO_GRID) when the camera turns back to a cloud: the
shipped shader on Mesa llvmpipe, no game or GPU.

    uv run tools/hero_grid_gl.py [--frames] [checkout]   (a checkout: its shaders, numbers only, no gates)

Each grid cell takes points jittered across the cell and blends them into its previous value reprojected in world space. The
only change to the shipped program: the cell's volumes (hero.glsl heroGridCell) are a synthetic cloud, a blob 60 blocks
ahead whose density has billows finer than a cell (so one point is far from the cell's mean, as a strike cloud's billows
are), instead of the volume table. The camera looks at the cloud until the grid settles, turns away (the cloud leaves the
frame), holds, turns back and holds. Per frame after the turn back: the error of the cloud's cells against their true mean
(the time average of a long still run) against the converged grid's error.

Gates (exit 1), every slice a frame and the floor rungs' one slice in four (PallFroxel.w 4), at 30 fps:
  - from the third frame after the cloud is back in view the error stays within 1.5 × the converged grid's (Artem 10.12:
    grain and a grid in the smoke right after a turn that smooth out only after seconds of looking);
  - the converged grid is the one the fixed share gives (same error within 5 %: CONVERGED, main's shader);
  - the still grid settles back to the same error.
--frames prints the per-frame numbers."""
import sys
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[1]
harness = ROOT / "tools/see_through_gl.py"
gl = {"__file__": str(harness)}
exec(compile(harness.read_text().split("\ncontext()\n", 1)[0], str(harness), "exec"), gl)
g = gl["g"]
context, texture, bind, quad, loc, check, expand = (gl[n] for n in ("context", "texture", "bind", "quad", "loc", "check", "expand"))
from OpenGL.GL.shaders import compileProgram, compileShader  # noqa: E402

# the frame the grid covers and its cells (PallPass: Quality.tile, the near volume's atlas of 8 × 8 slice tiles)
W, H, TILE, COLUMNS, SLICES = 192, 128, 16, 8, 64
NEAR, FAR = 1.0, 256.0
FOV_Y = np.radians(70.0)
CURRENT = 0.1
SETTLE, TURN, AWAY, BACK, REFERENCE = 90, 10, 60, 60, 300
AWAY_YAW = 120.0
# the still grid's grain and error with the fixed share alone (this script on main's shaders): every → (grain, error)
CONVERGED = {1: (0.0163, 0.0131), 4: (0.0161, 0.0147)}
# the synthetic cell: a blob 60 blocks ahead, 25 across, billows 2–3 blocks (a cell here is ~6 blocks wide at the cloud),
# integrated over the slice's depth along the point's ray as heroGridCell does: the cell's spread is across the screen
CELL = """
float gridTestDensity(vec3 p) {
    vec3 c = p - vec3(0.0, 4.0, -60.0);
    float blob = exp(-dot(c, c) / (2.0 * 12.0 * 12.0));
    return blob * (1.0 + 0.9 * sin(p.x * 2.3 + 1.0) * sin(p.y * 1.7 + 2.0) * sin(p.z * 2.9 + 0.5));
}
vec4 gridTestCell(vec3 dir, float t0, float t1, float jitter) {
    // the span integrated along the ray (heroGridCell integrates its slice's depth, no hit or miss in depth)
    float d = 0.0;
    for (int i = 0; i < 16; i++) d += gridTestDensity(dir * mix(t0, t1, (float(i) + 0.5) / 16.0));
    d /= 16.0;
    return vec4(vec3(0.5, 0.48, 0.45) * d, d);
}
"""
HEADER = "vec4 heroGridCell(vec3 dir, float t0, float t1, float jitter, vec2 ndc, int k) {"


def link():
    setup = gl["json"].loads((gl["CORE"] / "fx_hero_froxel.json").read_text())
    vertex = (gl["CORE"] / (setup["vertex"].split(":")[-1] + ".vsh")).read_text()
    fragment = expand((gl["CORE"] / "fx_hero_froxel.fsh").read_text())
    if HEADER not in fragment:
        sys.exit("heroGridCell not found")
    fragment = fragment.replace(HEADER, CELL + HEADER + "\n    return gridTestCell(dir, t0, t1, jitter);", 1)
    program = compileProgram(compileShader(expand(vertex), g.GL_VERTEX_SHADER),
                             compileShader(fragment, g.GL_FRAGMENT_SHADER), validate=False)
    return program, setup, "fragAge" in fragment


def defaults(program, setup):
    for uniform in setup["uniforms"]:
        at = loc(program, uniform["name"])
        if at < 0:
            continue
        values = uniform["values"]
        if uniform["type"] == "matrix4x4":
            g.glUniformMatrix4fv(at, 1, False, np.array(values, np.float32))
        elif uniform["type"] == "int":
            g.glUniform1i(at, values[0])
        else:
            getattr(g, f"glUniform{len(values)}f")(at, *values)


def projection():
    f = 1 / np.tan(FOV_Y / 2)
    near, far = 0.05, 4096.0
    return np.array([[f / (W / H), 0, 0, 0], [0, f, 0, 0],
                     [0, 0, (far + near) / (near - far), 2 * far * near / (near - far)], [0, 0, -1, 0]])


def view(yaw):
    a = np.radians(yaw)
    c, s = np.cos(a), np.sin(a)
    return np.array([[c, 0, -s, 0], [0, 1, 0, 0], [s, 0, c, 0], [0, 0, 0, 1]])


def run(program, setup, age, every, yaws):
    cells_x, cells_y = -(-W // TILE), -(-H // TILE)
    aw, ah = cells_x * COLUMNS, cells_y * (SLICES // COLUMNS)
    volumes, fbos = [], []
    for _ in range(2):
        fbo = g.glGenFramebuffers(1)
        g.glBindFramebuffer(g.GL_FRAMEBUFFER, fbo)
        tex = texture(g.GL_RGBA16F, g.GL_RGBA, aw, ah)
        ages = texture(g.GL_R8, g.GL_RED, aw, ah) if age else None
        for t in (tex, ages):
            if t is not None:
                g.glBindTexture(g.GL_TEXTURE_2D, t)
                g.glTexParameteri(g.GL_TEXTURE_2D, g.GL_TEXTURE_MIN_FILTER, g.GL_LINEAR)
                g.glTexParameteri(g.GL_TEXTURE_2D, g.GL_TEXTURE_MAG_FILTER, g.GL_LINEAR)
        g.glFramebufferTexture2D(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0, g.GL_TEXTURE_2D, tex, 0)
        buffers = [g.GL_COLOR_ATTACHMENT0]
        if age:
            g.glFramebufferTexture2D(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT1, g.GL_TEXTURE_2D, ages, 0)
            # each output to its target by the location the link gave it (GLSL 150), as PallPass.drawBuffers
            buffers = [g.GL_NONE, g.GL_NONE]
            for o, name in enumerate(("fragColor", "fragAge")):
                at = g.glGetFragDataLocation(program, name)
                if 0 <= at < 2:
                    buffers[at] = g.GL_COLOR_ATTACHMENT0 + o
        g.glDrawBuffers(len(buffers), buffers)
        if g.glCheckFramebufferStatus(g.GL_FRAMEBUFFER) != g.GL_FRAMEBUFFER_COMPLETE:
            sys.exit("grid framebuffer incomplete")
        volumes.append((tex, ages))
        fbos.append(fbo)
    g.glUseProgram(program)
    defaults(program, setup)
    empty = texture(g.GL_RGBA16F, g.GL_RGBA, 4, 4, np.zeros((4, 4, 4), np.float32))
    rng = np.random.default_rng(11)
    blue = texture(g.GL_RGBA16F, g.GL_RGBA, 64, 64, rng.random((64, 64, 4)).astype(np.float32))
    # the 3D maps on their own units (PallPass: noise 12, OpenAir 13, ball surface 15) and the light cache (18)
    for unit, name in ((12, "PallNoise"), (13, "PallOpen"), (15, "PallBall")):
        t = g.glGenTextures(1)
        g.glActiveTexture(g.GL_TEXTURE0 + unit)
        g.glBindTexture(g.GL_TEXTURE_3D, t)
        g.glTexImage3D(g.GL_TEXTURE_3D, 0, g.GL_R8, 1, 1, 1, 0, g.GL_RED, g.GL_FLOAT, np.ones(1, np.float32))
        g.glUniform1i(loc(program, name), unit)
    g.glActiveTexture(g.GL_TEXTURE0 + 18)
    g.glBindTexture(g.GL_TEXTURE_2D, empty)
    g.glUniform1i(loc(program, "HeroLight"), 18)
    proj = projection()
    latest, prev_vp, out = 0, None, []
    for f, yaw in enumerate(yaws):
        vp = proj @ view(yaw)
        nxt = 1 - latest
        g.glBindFramebuffer(g.GL_FRAMEBUFFER, fbos[nxt])
        g.glViewport(0, 0, aw, ah)
        g.glUseProgram(program)
        for unit in range(12):
            bind(program, unit, empty)
        bind(program, 0, volumes[latest][0])
        bind(program, 2, blue)
        if age:
            bind(program, 4, volumes[latest][1])
        g.glUniformMatrix4fv(loc(program, "InvViewProj"), 1, True, np.linalg.inv(vp).astype(np.float32))
        g.glUniformMatrix4fv(loc(program, "PrevViewProj"), 1, True, (prev_vp if prev_vp is not None else vp).astype(np.float32))
        fwd = np.linalg.inv(view(yaw))[:3, :3] @ np.array([0, 0, -1.0])
        g.glUniform3f(loc(program, "PallForward"), *fwd)
        g.glUniform4f(loc(program, "PallFrame"), f % 4096, 28, 2, 0)
        g.glUniform4f(loc(program, "PallFroxel"), TILE, NEAR, FAR, every)
        share = 1 - (1 - CURRENT) ** every
        g.glUniform4f(loc(program, "PallFroxelFrame"), W, H, share, 0.0 if f == 0 else 1.0)
        g.glUniform4f(loc(program, "PallReproject"), 0, 0, 0, TILE)
        g.glUniform4f(loc(program, "HeroGridPrev"), FAR, 0, 1, 0)
        quad(program)
        g.glReadBuffer(g.GL_COLOR_ATTACHMENT0)
        raw = g.glReadPixels(0, 0, aw, ah, g.GL_RGBA, g.GL_FLOAT)
        out.append(np.frombuffer(raw, dtype=np.float32).reshape((ah, aw, 4)).copy())
        latest, prev_vp = nxt, vp
    return out


def slices(v):
    """The atlas as (slice, cell y, cell x, channel)."""
    cy, cx = -(-H // TILE), -(-W // TILE)
    return v.reshape(SLICES // COLUMNS, cy, COLUMNS, cx, 4).transpose(0, 2, 1, 3, 4).reshape(SLICES, cy, cx, 4)


def grain(v, mask):
    """High-pass RMS over the cloud's cells: each cell against the mean of its 3 × 3 in its slice."""
    a = slices(v).astype(np.float64)
    pad = np.pad(a, ((0, 0), (1, 1), (1, 1), (0, 0)), mode="edge")
    cy, cx = a.shape[1], a.shape[2]
    mean = sum(pad[:, 1 + j:1 + j + cy, 1 + i:1 + i + cx] for j in (-1, 0, 1) for i in (-1, 0, 1)) / 9
    return float(np.sqrt(np.mean((a - mean)[slices(mask[..., None].repeat(4, -1).astype(np.float32))[..., 0] > 0.5] ** 2)))


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    if args:
        shaders = Path(args[0]).resolve() / "mod/src/main/resources/assets/incoming/shaders"
        gl["CORE"], gl["INCLUDE"] = shaders / "core", shaders / "include"
    context()
    program, setup, age = link()
    verbose = "--frames" in sys.argv
    gate = not args
    for every in (1, 4):
        # the true cell means: the time average of a long still look
        still = run(program, setup, age, every, [0.0] * REFERENCE)
        truth = np.mean(still[100:], axis=0)
        mask = truth[..., 3] > 0.02
        conv = float(np.mean([grain(s, mask) for s in still[100:]]))
        conv_error = float(np.mean([np.sqrt(np.mean((s - truth)[mask] ** 2)) for s in still[100:]]))
        for back_turn in (10, 1):
            case = f"every {every} slice{'s' if every > 1 else ''}, turn back in {back_turn} frame{'s' if back_turn > 1 else ''}"
            yaws = ([0.0] * SETTLE + list(np.linspace(0, AWAY_YAW, TURN + 1)[1:]) + [AWAY_YAW] * AWAY
                    + list(np.linspace(AWAY_YAW, 0, back_turn + 1)[1:]) + [0.0] * BACK)
            back = SETTLE + TURN + AWAY + back_turn
            frames = run(program, setup, age, every, yaws)
            noise = [grain(v, mask) / conv for v in frames]
            errors = [float(np.sqrt(np.mean((v - truth)[mask] ** 2))) / conv_error for v in frames]
            after = [(i - back + 1, noise[i], errors[i]) for i in range(len(frames)) if i - back + 1 >= 1]
            if verbose:
                for k, r, e in after[:30]:
                    print(f"  {case}: frame {k:3d}: grain {r:5.2f}×, error {e:5.2f}× the converged")
            worst3 = max(r for k, r, e in after if k >= 3)
            smooth = next((k for k, r, e in after if all(q <= 1.5 for kk, q, ee in after if kk >= k)), None)
            tail = np.mean(noise[-20:])
            tail_error = np.mean(errors[-20:])
            print(f"{case}: converged grain {conv:.4f}, error {conv_error:.4f}; after the turn back grain frame 1 "
                  f"{after[0][1]:.2f}×, frame 3 {after[2][1]:.2f}×, worst from frame 3 {worst3:.2f}×, within 1.5× from frame "
                  f"{smooth}; error frame 1 {after[0][2]:.2f}×, frame 3 {after[2][2]:.2f}×, from frame 10 worst "
                  f"{max(e for k, r, e in after if k >= 10):.2f}×; settled again grain {tail:.2f}×, error {tail_error:.2f}×")
            if not gate:
                continue
            check(worst3 <= 1.5, f"{case}: grain within 1.5× of the converged grid from the third frame back in view")
            check(abs(tail - 1) < 0.05 and abs(tail_error - 1) < 0.05, f"{case}: the still grid settles back to the same grain and error")
        if gate:
            check(abs(conv - CONVERGED[every][0]) / CONVERGED[every][0] < 0.05
                  and abs(conv_error - CONVERGED[every][1]) / CONVERGED[every][1] < 0.05,
                  f"every {every}: the still grid is the fixed share's {CONVERGED[every]}, measured ({conv:.4f}, {conv_error:.4f})")
    if gl["FAILED"]:
        sys.exit(1)


main()
