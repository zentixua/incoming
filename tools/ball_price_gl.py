# /// script
# dependencies = ["pyopengl", "numpy", "glfw", "pillow"]
# ///
"""The nuclear ball's light on the world as shipped (fx_nuke_half, _sort, _even, fx_nuke) against every pixel worked out for itself, on Mesa llvmpipe: no game, display or GPU.

    uv run tools/ball_price_gl.py [<commit>] [--size 1280x800] [--shots <folder>] [--time]
    WINDOW=1 xvfb-run -a uv run tools/ball_price_gl.py …     # a machine without libEGL (the cloud)

A made-up town, trees with holes in their crowns, poles and plants, drawn with a real 24-bit depth buffer, then lit by the shipped passes in the order of NukePass. A line a view: how far
the picture is from fx_nuke alone, or from the fx_nuke of <commit> (steps of 255), which share of the pixels is worked out in full, and the texture reads a pixel of the frame in all passes of
the light against one pass that does it all. The pixels off are nearly all of plants,
whose crossed leaves stand between two of the game's face shades: worked out alone each takes one or the other by chance. Reads and pixels are counts, the same on every machine;
milliseconds are measured in the game; --time adds those of this processor, a rough sum of all arithmetic and reads. Exit 1 when a count passes its limit or the
picture is off."""
import importlib.util
import os
import re
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve()
spec = importlib.util.spec_from_file_location("ball_shadow_gl", HERE.with_name("ball_shadow_gl.py"))
base = importlib.util.module_from_spec(spec)
spec.loader.exec_module(base)
import numpy as np  # noqa: E402
from OpenGL import GL as g  # noqa: E402
from OpenGL.GL.shaders import compileShader  # noqa: E402

ROOT = HERE.parents[1]
SHADERS = "mod/src/main/resources/assets/incoming/shaders/"
# of the light's passes together: reads a pixel against the one pass for all, pixels worked out in full, pixels more than 3 steps off, mean difference
MOST_READS, MOST_FULL, MOST_OFF, MOST_MEAN = .85, .12, .03, .4
args = sys.argv[1:]


def option(name, other):
    if name not in args:
        return other
    i = args.index(name)
    value = args[i + 1]
    del args[i:i + 2]
    return value


W, H = map(int, option("--size", "1280x800").split("x"))
SHOTS = option("--shots", None)
TIME = "--time" in args
args = [a for a in args if a != "--time"]
COMMIT = args[0] if args else None


def text(name, commit=None):
    if commit:
        return subprocess.check_output(["git", "show", f"{commit}:{SHADERS}{name}"], cwd=ROOT, text=True)
    return (ROOT / SHADERS / name).read_text()


def expand(source, commit=None, seen=None):
    seen = set() if seen is None else seen

    def put(m):
        if m[1] in seen:
            return ""
        seen.add(m[1])
        return expand(text("include/" + m[1], commit), commit, seen)
    return re.sub(r"^#moj_import <incoming:([\w.]+)>", put, source, flags=re.M)


COUNT = """
float reads = 0.0;
vec4 countFetch(sampler2D s, ivec2 p, int l) { reads += 1.0; return texelFetch(s, p, l); }
vec4 countFetch(sampler3D s, ivec3 p, int l) { reads += 1.0; return texelFetch(s, p, l); }
vec4 countLod(sampler2D s, vec2 p, float l) { reads += 1.0; return textureLod(s, p, l); }
vec4 countLod(sampler3D s, vec3 p, float l) { reads += 1.0; return textureLod(s, p, l); }
"""
VERTEX = "#version 150\nin vec3 Position; void main() { gl_Position = vec4(Position.xy, 0.0, 1.0); }"


def link(vertex, fragment):
    p = g.glCreateProgram()
    for kind, code in ((g.GL_VERTEX_SHADER, vertex), (g.GL_FRAGMENT_SHADER, fragment)):
        g.glAttachShader(p, compileShader(code, kind))
    g.glLinkProgram(p)
    assert g.glGetProgramiv(p, g.GL_LINK_STATUS), g.glGetProgramInfoLog(p)
    return p


def program(name, commit=None, counts=False):
    code = expand(text(f"core/{name}.fsh", commit), commit)
    if counts:
        code = code.replace("texelFetch(", "countFetch(").replace("textureLod(", "countLod(").replace("#version 150", "#version 150" + COUNT, 1)
        out = "fragData[0]" if "fragData[" in code else "fragColor"
        # x: reads, y: this pixel is this program's
        code = code.replace("discard;", f"{{ {out} = vec4(reads, 0.0, 0.0, 0.0); gone = true; return; }}").replace("void main() {", "bool gone = false;\nvoid told() {")
        code += f"\nvoid main() {{ told(); if (!gone) {out} = vec4(reads, 1.0, 0.0, 0.0); }}\n"
    return link(VERTEX, code)


def picture(w, h, kind, like, data=None, how=g.GL_NEAREST, part=g.GL_FLOAT):
    t = g.glGenTextures(1)
    g.glActiveTexture(g.GL_TEXTURE0 + 31)
    g.glBindTexture(g.GL_TEXTURE_2D, t)
    g.glPixelStorei(g.GL_UNPACK_ALIGNMENT, 1)
    g.glTexImage2D(g.GL_TEXTURE_2D, 0, kind, w, h, 0, like, part, data)
    for p, v in ((g.GL_TEXTURE_MIN_FILTER, how), (g.GL_TEXTURE_MAG_FILTER, how), (g.GL_TEXTURE_WRAP_S, g.GL_CLAMP_TO_EDGE), (g.GL_TEXTURE_WRAP_T, g.GL_CLAMP_TO_EDGE)):
        g.glTexParameteri(g.GL_TEXTURE_2D, p, v)
    return t


def solid(data):
    t = g.glGenTextures(1)
    g.glActiveTexture(g.GL_TEXTURE0 + 31)
    g.glBindTexture(g.GL_TEXTURE_3D, t)
    g.glPixelStorei(g.GL_UNPACK_ALIGNMENT, 1)
    z, y, x = data.shape[:3]
    four = data.ndim == 4
    g.glTexImage3D(g.GL_TEXTURE_3D, 0, g.GL_RGBA8 if four else g.GL_R8, x, y, z, 0, g.GL_RGBA if four else g.GL_RED, g.GL_UNSIGNED_BYTE, data)
    for p in (g.GL_TEXTURE_MIN_FILTER, g.GL_TEXTURE_MAG_FILTER):
        g.glTexParameteri(g.GL_TEXTURE_3D, p, g.GL_NEAREST)
    return t


def target(textures, depth=None):
    f = g.glGenFramebuffers(1)
    g.glBindFramebuffer(g.GL_FRAMEBUFFER, f)
    for i, t in enumerate(textures):
        g.glFramebufferTexture2D(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0 + i, g.GL_TEXTURE_2D, t, 0)
    if depth:
        g.glFramebufferTexture2D(g.GL_FRAMEBUFFER, g.GL_DEPTH_ATTACHMENT, g.GL_TEXTURE_2D, depth, 0)
    g.glDrawBuffers(len(textures), [g.GL_COLOR_ATTACHMENT0 + i for i in range(len(textures))])
    assert g.glCheckFramebufferStatus(g.GL_FRAMEBUFFER) == g.GL_FRAMEBUFFER_COMPLETE
    return f


def read(textures, w, h, at=0):
    g.glBindFramebuffer(g.GL_FRAMEBUFFER, target(textures))
    g.glReadBuffer(g.GL_COLOR_ATTACHMENT0 + at)
    return np.frombuffer(g.glReadPixels(0, 0, w, h, g.GL_RGBA, g.GL_FLOAT), np.float32).reshape(h, w, 4).copy()


def draw(p, to, w, h, textures, solids, values):
    """A pass over the whole target; textures and solids: sampler name to texture."""
    g.glBindFramebuffer(g.GL_FRAMEBUFFER, to)
    g.glViewport(0, 0, w, h)
    g.glUseProgram(p)
    for unit, (name, t) in enumerate(textures.items()):
        g.glActiveTexture(g.GL_TEXTURE0 + unit)
        g.glBindTexture(g.GL_TEXTURE_2D, t)
        g.glUniform1i(g.glGetUniformLocation(p, name), unit)
    for unit, (name, t) in enumerate(solids.items(), 20):
        g.glActiveTexture(g.GL_TEXTURE0 + unit)
        g.glBindTexture(g.GL_TEXTURE_3D, t)
        g.glUniform1i(g.glGetUniformLocation(p, name), unit)
    for name, v in values.items():
        at = g.glGetUniformLocation(p, name)
        if at < 0:
            continue
        v = np.atleast_1d(np.asarray(v, np.float32))
        if v.shape == (4, 4):
            g.glUniformMatrix4fv(at, 1, True, v)
        else:
            (g.glUniform1fv, g.glUniform2fv, g.glUniform3fv, g.glUniform4fv)[len(v) - 1](at, 1, v)
    g.glDrawArrays(g.GL_TRIANGLES, 0, 3)


def columns(*rows):
    """A matrix of up to four columns, as mat4 X; X[i] reads them."""
    m = np.zeros((4, 4))
    for i, r in enumerate(rows):
        m[:, i] = r
    return m


# ---------------------------------------------------------------- the town

def town():
    b = base.land()
    rng = np.random.default_rng(3)
    for _ in range(120):       # poles
        x, z = rng.integers(200, 480, 2)
        y = base.GROUND
        if not b[x, y:y + 9, z].any():
            b[x, y:y + 6, z] = 1
    return b


def faces(b):
    """Every face between a block and air: place, side and kind (1 block, 2 leaves), and plants as crossed quads (kind 3)."""
    out = []
    full = np.pad(b, 1)
    leaf = np.zeros_like(b, bool)
    # crowns: blocks with air below that are over the ground and not a roof: five by five by three (land)
    for x, y, z in np.argwhere(b[:, base.GROUND + 4:, :]):
        y += base.GROUND + 4
        leaf[x, y, z] = b[max(x - 5, 0):x + 6, y, z].sum() <= 5 and b[x, y, max(z - 5, 0):z + 6].sum() <= 5
    for axis in range(3):
        for way in (0, 1):
            air = np.roll(full, 1 if way == 0 else -1, axis)[1:-1, 1:-1, 1:-1] == 0
            at = np.argwhere((b > 0) & air)
            at = at[at[:, 1] > 0]
            out.append(np.column_stack([at, np.full(len(at), 2 * axis + way), np.where(leaf[tuple(at.T)], 2, 1)]))
    rng = np.random.default_rng(5)
    x, z = rng.integers(8, base.SIDE - 8, (2, 26000))
    top = (base.tops(b)[x, z] - base.BASE).astype(int)
    grass = np.column_stack([x, top, z])[top <= base.GROUND + 9]
    for side in (6, 7):
        out.append(np.column_stack([grass, np.full(len(grass), side), np.full(len(grass), 3)]))
    return np.concatenate(out).astype(np.float32)


FACE_V = """#version 330
in vec3 Place; in vec2 Kind; uniform mat4 M; uniform vec3 Eye; out vec2 uv; flat out vec2 kind; flat out vec3 place;
void main() {
    vec2 c = vec2(gl_VertexID & 1, gl_VertexID >> 1); int s = int(Kind.x); vec3 p;
    if (s < 2) p = vec3(float(s), c.y, c.x); else if (s < 4) p = vec3(c.x, float(s - 2), c.y); else if (s < 6) p = vec3(c.x, c.y, float(s - 4));
    else if (s == 6) p = vec3(c.x, c.y, c.x); else p = vec3(c.x, c.y, 1.0 - c.x);
    uv = c; kind = Kind; place = Place; gl_Position = M * vec4(Place + p - Eye, 1.0);
}"""
FACE_F = """#version 330
in vec2 uv; flat in vec2 kind; flat in vec3 place; out vec4 o;
float h(vec3 p) { p = fract(p * 0.1031); p += dot(p, p.zyx + 31.32); return fract((p.x + p.y) * p.z); }
void main() {
    vec3 t = vec3(floor(uv * 16.0), kind.x); float n = h(t + 7.0 * place), m = h(t);
    vec3 c = mix(vec3(0.62, 0.5, 0.36), vec3(0.55, 0.55, 0.56), h(floor(place / 11.0)));
    if (place.y < 21.0 && kind.y < 1.5) c = vec3(0.36, 0.55, 0.24);
    if (kind.y > 1.5) { c = vec3(0.24, 0.42, 0.15); if (m < 0.3) discard; }
    if (kind.y > 2.5) { c = vec3(0.4, 0.6, 0.26); if (h(vec3(t.x, 3.0, place.x)) < 0.6 || uv.y > 0.3 + 0.7 * h(vec3(t.x, 5.0, place.z))) discard; }
    float shade = kind.x < 2.0 ? 0.6 : kind.x < 4.0 ? (kind.x > 2.5 ? 1.0 : 0.5) : kind.x < 6.0 ? 0.8 : 1.0;
    o = vec4(c * shade * (0.75 + 0.25 * n), 1.0);
}"""
LINEAR = """#version 150
uniform sampler2D D; uniform mat4 InvProj; out vec4 o;
void main() { float d = texelFetch(D, ivec2(gl_FragCoord.xy), 0).r; vec4 v = InvProj * vec4(0.0, 0.0, d * 2.0 - 1.0, 1.0); o = vec4(vec2(d < 1.0 ? -v.z / v.w : 1e9), 0.0, 0.0); }"""


def look(yaw, pitch):
    """World to eye: yaw 0 looks to -z, pitch down is positive; degrees."""
    a, p = np.radians(yaw), np.radians(pitch)
    f = np.array([np.sin(a) * np.cos(p), -np.sin(p), -np.cos(a) * np.cos(p)])
    r = np.cross(f, [0, 1, 0])
    r /= np.linalg.norm(r)
    m = np.eye(4)
    m[0, :3], m[1, :3], m[2, :3] = r, np.cross(r, f), -f
    return m, f


def projection(near=.05, far=2048.0, fov=70.0):
    t = 1 / np.tan(np.radians(fov) / 2)
    m = np.zeros((4, 4))
    m[0, 0], m[1, 1], m[2, 2], m[2, 3], m[3, 2] = t * H / W, t, (far + near) / (near - far), 2 * far * near / (near - far), -1
    return m


# name, eye, yaw, pitch; the ball stands north (-z)
VIEWS = [("street", (262.5, 66.6, 250.7), 8, 2), ("over roofs", (300.5, 101.6, 420.7), -4, 14), ("field and trees", (120.5, 81.6, 300.7), 20, 9), ("down", (262.5, 72.6, 300.7), 40, 48)]
# age, radius, height, whites on a wall at its surface (rgb), exposure of the day, veil: a 15 kt burst 490 blocks off by day (est.)
AGES = [(.3, 95, 60, (60, 47, 33), .12, 1), (.8, 135, 90, (22, 15, 8.4), .3, 1), (2, 180, 160, (7, 3.9, 1.5), .75, 1), (5, 230, 420, (1.1, .5, .13), .98, 1), (5, 230, 420, (1.1, .5, .13), 1, 0)]


def main():
    base.context()
    vao = g.glGenVertexArrays(1)
    b = town()
    f = faces(b)
    f[:, 1] += base.BASE
    scene = link(FACE_V, FACE_F)
    drawn, vbo, instances = g.glGenVertexArrays(1), g.glGenBuffers(1), len(f)
    g.glBindVertexArray(drawn)
    g.glBindBuffer(g.GL_ARRAY_BUFFER, vbo)
    g.glBufferData(g.GL_ARRAY_BUFFER, f.nbytes, f, g.GL_STATIC_DRAW)
    for name, size, at in (("Place", 3, 0), ("Kind", 2, 12)):
        i = g.glGetAttribLocation(scene, name)
        g.glEnableVertexAttribArray(i)
        g.glVertexAttribPointer(i, size, g.GL_FLOAT, False, 20, base.ctypes.c_void_p(at))
        g.glVertexAttribDivisor(i, 1)
    quad = np.array([-1, -1, 0, 3, -1, 0, -1, 3, 0], np.float32)
    g.glBindVertexArray(vao)
    g.glBindBuffer(g.GL_ARRAY_BUFFER, g.glGenBuffers(1))
    g.glBufferData(g.GL_ARRAY_BUFFER, quad.nbytes, quad, g.GL_STATIC_DRAW)
    g.glEnableVertexAttribArray(0)
    g.glVertexAttribPointer(0, 3, g.GL_FLOAT, False, 0, None)
    linear, names = link(VERTEX, LINEAR), ("fx_nuke_shadow", "fx_nuke_soft", "fx_nuke_half", "fx_nuke_sort", "fx_nuke_even", "fx_nuke")
    P = {n: program(n) for n in names}
    C = {n: program(n, counts=True) for n in names[2:]}
    old, oldC = (program("fx_nuke", COMMIT), program("fx_nuke", COMMIT, True)) if COMMIT else (P["fx_nuke"], C["fx_nuke"])
    top = base.tops(b)
    heights = [base.texture(30, levels=m) for m in base.maps(top)]
    shapes = picture(8, 128, g.GL_RGBA32F, g.GL_RGBA, np.zeros((128, 8, 4), np.float32))
    ramp = np.zeros((16, 16, 4), np.float32)
    ramp[..., :3] = np.maximum(np.linspace(.06, 1, 16)[:, None, None] ** 1.3, np.linspace(.06, 1, 16)[None, :, None] ** 1.3 * np.array([1, .85, .65]))
    game = picture(16, 16, g.GL_RGBA8, g.GL_RGBA, ramp, g.GL_LINEAR)
    none, sees = picture(1, 1, g.GL_RGBA16F, g.GL_RGBA, np.array([0, 0, 0, 1], np.float32)), g.glGenTextures(1)
    g.glBindTexture(g.GL_TEXTURE_2D, sees)
    for i in range(4):
        g.glTexImage2D(g.GL_TEXTURE_2D, i, g.GL_RGBA8, 8 >> i, 8 >> i, 0, g.GL_RGBA, g.GL_FLOAT, np.ones((8 >> i, 8 >> i, 4), np.float32))
    g.glTexParameteri(g.GL_TEXTURE_2D, g.GL_TEXTURE_MAX_LEVEL, 3)
    g.glTexParameteri(g.GL_TEXTURE_2D, g.GL_TEXTURE_MIN_FILTER, g.GL_NEAREST_MIPMAP_NEAREST)
    # no ball stands before the world: all of it is let through
    clear = picture(W, H, g.GL_RGBA16F, g.GL_RGBA, np.broadcast_to(np.array([0, 0, 0, 1], np.float32), (H, W, 4)).copy())
    h, w = (H + 1) // 2, (W + 1) // 2
    failed = []
    print(f"{W}x{H}, against {'fx_nuke of ' + COMMIT if COMMIT else 'fx_nuke alone'}\n{'view':16} {'age':>4} | {'largest':>7} {'99.9 %':>6} {'over 3':>7} {'mean':>5} | {'in full':>7} | reads a pixel: one pass, all passes (half, sort, even, full)")
    for view, eye, yaw, pitch in VIEWS:
        eye = np.array(eye)
        V, forward = look(yaw, pitch)
        proj = projection()
        frame, depth = picture(W, H, g.GL_RGBA8, g.GL_RGBA, how=g.GL_NEAREST), picture(W, H, g.GL_DEPTH_COMPONENT24, g.GL_DEPTH_COMPONENT)
        g.glBindFramebuffer(g.GL_FRAMEBUFFER, target([frame], depth))
        g.glViewport(0, 0, W, H)
        g.glDisable(g.GL_BLEND)
        g.glEnable(g.GL_DEPTH_TEST)
        g.glClearColor(.55, .72, 1, 1)
        g.glClear(g.GL_COLOR_BUFFER_BIT | g.GL_DEPTH_BUFFER_BIT)
        g.glUseProgram(scene)
        g.glUniformMatrix4fv(g.glGetUniformLocation(scene, "M"), 1, True, (proj @ V).astype(np.float32))
        g.glUniform3f(g.glGetUniformLocation(scene, "Eye"), *eye)
        g.glBindVertexArray(drawn)
        g.glDrawArraysInstanced(g.GL_TRIANGLE_STRIP, 0, 4, instances)
        g.glBindVertexArray(vao)
        g.glDisable(g.GL_DEPTH_TEST)
        far = picture(W, H, g.GL_RG32F, g.GL_RG)
        draw(linear, target([far]), W, H, {"D": depth}, {}, {"InvProj": np.linalg.inv(proj)})
        # the blocks round the eye (Solids) and the open air (OpenAir)
        low = (np.floor(eye / 16).astype(int) - [6, 3, 6]) * 16
        window, light = np.zeros((192, 96, 192), np.uint8), np.zeros((160, 64, 160, 4), np.uint8)
        fill(window, b, low, (192, 96, 192), lambda part, at: part * 255)
        corner = ((np.floor(eye).astype(int) - np.array([80, 32, 80]) + 8) // 16) * 16
        g3 = np.meshgrid(*[np.arange(corner[a], corner[a] + s) for a, s in ((0, 160), (1, 64), (2, 160))], indexing="ij")
        roof = top[np.clip(g3[0], 0, base.SIDE - 1), np.clip(g3[2], 0, base.SIDE - 1)]
        sky = np.where(g3[1] >= roof, 15, 5)
        inside = b[np.clip(g3[0], 0, base.SIDE - 1), np.clip(g3[1] - base.BASE, 0, base.HIGH - 1), np.clip(g3[2], 0, base.SIDE - 1)] > 0
        sky = np.where(inside, 0, sky) * 17
        light[g3[2] % 160, g3[1] % 64, g3[0] % 160] = np.stack([sky, sky * 0, sky, sky * 0], -1)
        solids = {"HeatSolids": solid(window), "PallOpen": solid(light)}
        for age, radius, high, whites, day, veil in AGES:
            ball = np.array([300.5, base.BASE + base.GROUND + high, eye[2] - 490])
            at = ball - eye
            under = base.BASE + base.GROUND - eye[1]
            common = {"InvViewProj": np.linalg.inv(proj @ V), "PallForward": forward, "PallBalls": columns((*at, radius)), "PallBallLight": columns((*whites, 2e-4)), "BallUnder": (under, 0, 0, 0),
                      "BallCount": (1, 0, 0, 0), "BallRest": (0, 0), "BallBefore": np.eye(4), "BallMapAt": (eye[0] % 8192, eye[1], eye[2] % 8192, top.max() - eye[1]), "BallMapMid": (0, 0, 0, 0),
                      "HeatSolidsAt": (*(low - eye), 1), "HeatSolidsWrap": (low[0] % 192, low[1] % 96, low[2] % 192), "BallBodies": (0, 0, 0, 0), "PallOpenAt": (*(corner - eye), 1),
                      "PallOpenWrap": (corner[0] % 160, corner[1] % 64, corner[2] % 160), "Haze": (2e-4, 300, 2000, 1), "BallShade": (1, 1, 0, 0), "BallFilm": (0, 1), "PallOpenSky": (1, 1, 1),
                      "PallFaceShade": (1, .5, .8, .6), "PallFlash": (day, veil, .1, 0), "PallAmber": at / np.linalg.norm(at), "FxSee": 0, "BallDust": columns(), "BallHeld": (0, 0, 0, 0)}
            raw, soft = picture(w, h, g.GL_RGBA16, g.GL_RGBA), picture(w, h, g.GL_RGBA8, g.GL_RGBA)
            g.glDisable(g.GL_BLEND)
            draw(P["fx_nuke_shadow"], target([raw]), w, h, {"Sampler0": none, "Sampler1": far, "Sampler2": heights[0], "Sampler5": heights[1], "Sampler6": heights[2], "Sampler7": shapes}, solids, common)
            draw(P["fx_nuke_soft"], target([soft]), w, h, {"Sampler1": far, "Sampler2": raw, "Sampler5": none}, solids, common)
            half = [picture(w, h, g.GL_RGBA16F, g.GL_RGBA, how=g.GL_LINEAR), picture(w, h, g.GL_RGBA16F, g.GL_RGBA, how=g.GL_LINEAR), picture(w, h, g.GL_RGBA16, g.GL_RGBA)]
            sort = picture(w, h, g.GL_RGBA8, g.GL_RGBA)
            forHalf, forSort = {"Sampler1": far, "Sampler2": game, "Sampler5": soft}, {"Sampler1": far, "Sampler2": half[2], "FxGlass": none}
            draw(P["fx_nuke_half"], target(half), w, h, forHalf, solids, common)
            draw(P["fx_nuke_sort"], target([sort]), w, h, forSort, solids, common)
            shared = {"Sampler0": clear, "Sampler1": far, "FxGlass": none, "Sampler3": none, "Sampler4": none, "Sampler6": sees, "Sampler7": sort}
            forFull, forEven = shared | {"Sampler2": game, "Sampler5": soft, "Sampler9": frame}, shared | {"Sampler5": half[0], "Sampler2": half[1], "Sampler9": frame}

            def shown(passes):
                out = picture(W, H, g.GL_RGBA8, g.GL_RGBA)
                g.glBindFramebuffer(g.GL_READ_FRAMEBUFFER, target([frame]))
                to = target([out])
                g.glBindFramebuffer(g.GL_READ_FRAMEBUFFER, target([frame]))
                g.glBindFramebuffer(g.GL_DRAW_FRAMEBUFFER, to)
                g.glBlitFramebuffer(0, 0, W, H, 0, 0, W, H, g.GL_COLOR_BUFFER_BIT, g.GL_NEAREST)
                g.glEnable(g.GL_BLEND)
                g.glBlendFuncSeparate(g.GL_ONE, g.GL_SRC_ALPHA, g.GL_ZERO, g.GL_ONE)
                for p, t, more in passes:
                    draw(p, to, W, H, t, solids, common | more)
                g.glDisable(g.GL_BLEND)
                return np.round(read([out], W, H)[..., :3] * 255)

            def counted(p, t, wide, tall, more, outs=1):
                kept = [picture(wide, tall, g.GL_RGBA32F, g.GL_RGBA) for _ in range(outs)]
                draw(p, target(kept), wide, tall, t, solids, common | more)
                return read(kept, wide, tall)[..., :2]
            before = shown([(old, forFull, {"BallEven": 0})])
            after = shown([(P["fx_nuke_even"], forEven, {}), (P["fx_nuke"], forFull, {"BallEven": 1})])
            off = np.abs(after - before).max(-1)
            whole = counted(oldC, forFull, W, H, {"BallEven": 0})
            parts = [counted(C["fx_nuke_half"], forHalf, w, h, {}, 3), counted(C["fx_nuke_sort"], forSort, w, h, {}), counted(C["fx_nuke_even"], forEven, W, H, {}), counted(C["fx_nuke"], forFull, W, H, {"BallEven": 1})]
            each = [p[..., 0].sum() / (W * H) for p in parts]
            one, all_, full = whole[..., 0].sum() / (W * H), sum(each), parts[3][..., 1].mean()
            assert (parts[2][..., 1] + parts[3][..., 1] == 1).all(), "every pixel is written by one of the two programs"
            print(f"{view:16} {age:4} | {off.max():7.0f} {np.percentile(off, 99.9):6.0f} {100 * (off > 3).mean():6.2f}% {off.mean():5.2f} | {100 * full:6.1f}% | {one:5.1f} {all_:5.1f}  ({', '.join(f'{e:.1f}' for e in each)})")
            if TIME:
                import time

                def took(passes):
                    best = 1e9
                    for _ in range(4):
                        g.glFinish()
                        start = time.perf_counter()
                        for p, to, wide, tall, t, more in passes:
                            draw(p, to, wide, tall, t, solids, common | more)
                        g.glFinish()
                        best = min(best, time.perf_counter() - start)
                    return best * 1e3
                screen = target([picture(W, H, g.GL_RGBA8, g.GL_RGBA)])
                print(f"{'':22} ms here: one pass {took([(old, screen, W, H, forFull, {'BallEven': 0})]):.0f}, now {took([(P['fx_nuke'], screen, W, H, forFull, {'BallEven': 0})]):.0f}; half {took([(P['fx_nuke_half'], target(half), w, h, forHalf, {})]):.0f}, "
                      f"sort {took([(P['fx_nuke_sort'], target([sort]), w, h, forSort, {})]):.0f}, even {took([(P['fx_nuke_even'], screen, W, H, forEven, {})]):.0f}, full {took([(P['fx_nuke'], screen, W, H, forFull, {'BallEven': 1})]):.0f}")
            if SHOTS:
                from PIL import Image
                Path(SHOTS).mkdir(parents=True, exist_ok=True)
                for name, image in (("one", before), ("shipped", after), ("off", np.minimum(np.repeat(off[..., None], 3, -1) * 8, 255)), ("full", np.repeat(parts[3][..., 1:2] * 255, 3, -1))):
                    Image.fromarray(image[::-1].astype(np.uint8)).save(Path(SHOTS) / f"{view.replace(' ', '_')}_{age}_{'veil' if veil else 'plain'}_{name}.png")
            assert whole[..., 0].max() > 15, "the one pass lights the land"
            for ok, what in ((all_ <= MOST_READS * one, "reads"), (full <= MOST_FULL, "pixels in full"), ((off > 3).mean() <= MOST_OFF and off.mean() <= MOST_MEAN, "picture")):
                if not ok:
                    failed.append(f"{view} at {age} s: {what}")
    if failed:
        sys.exit("FAILED  " + "; ".join(failed))


def fill(window, b, low, sizes, of):
    """The part of the town in a wrapped window [z, y, x] whose low corner is low."""
    ix = [np.arange(low[a], low[a] + sizes[a]) for a in range(3)]
    ok = [(i >= o) & (i < o + s) for i, o, s in zip(ix, (0, base.BASE, 0), (base.SIDE, base.HIGH, base.SIDE))]
    part = b[np.ix_(ix[0][ok[0]], ix[1][ok[1]] - base.BASE, ix[2][ok[2]])]
    window[np.ix_(ix[2][ok[2]] % sizes[2], ix[1][ok[1]] % sizes[1], ix[0][ok[0]] % sizes[0])] = of(part, low).transpose(2, 1, 0)


if __name__ == "__main__":
    main()
