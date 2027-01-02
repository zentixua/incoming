# /// script
# dependencies = ["pyopengl", "numpy", "glfw", "scipy", "pillow"]
# ///
"""The law of thin smoke's tubes as shipped (shaders/include/tube.glsl) on Mesa llvmpipe, no game, display or card:

    uv run tools/tube_gl.py                      the checks
    uv run tools/tube_gl.py picture <file.png>   a trail 0-6 s old, 45 m off, with the sun above, low beside, behind and before the eye: a look in 3 s

Against the same smoke summed point by point along each ray: its depth from the side, along itself, at a slant, with the eye in it and with a
wall in it; a trail whole against the same trail cut into pieces; how much matter the clumps hold on the mean; how wide and
opaque a trail comes out against the law's Gaussian (TrailModel). Exit 1 on a failed check."""
import math
import re
import sys

import numpy as np
from scipy.special import ndtr as PHI

from llvmpipe import CORE, FAILED, INCLUDE, check, compiled, compileProgram, compileShader, context, filters, g

context()
N = 96
HEAD = "#version 150\n" + (INCLUDE / "tube.glsl").read_text()
VERT = "#version 150\nin vec2 p;out vec2 uv;void main(){uv=p;gl_Position=vec4(p,0.,1.);}"


def run(body, uniforms="", textures=None, **values):
    program = compiled(VERT, HEAD + uniforms + "\nin vec2 uv;out vec4 o;void main(){" + body + "}")
    target, fbo, vao, vbo = g.glGenTextures(1), g.glGenFramebuffers(1), g.glGenVertexArrays(1), g.glGenBuffers(1)
    g.glActiveTexture(g.GL_TEXTURE0 + 5)
    g.glBindTexture(g.GL_TEXTURE_2D, target)
    g.glTexImage2D(g.GL_TEXTURE_2D, 0, g.GL_RGBA32F, N, N, 0, g.GL_RGBA, g.GL_FLOAT, None)
    g.glBindFramebuffer(g.GL_FRAMEBUFFER, fbo)
    g.glFramebufferTexture2D(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0, g.GL_TEXTURE_2D, target, 0)
    g.glViewport(0, 0, N, N)
    g.glUseProgram(program)
    for k, v in values.items():
        at = g.glGetUniformLocation(program, k)
        v = np.atleast_1d(np.asarray(v, dtype=np.float32))
        {1: g.glUniform1fv, 3: g.glUniform3fv, 4: g.glUniform4fv}[len(v)](at, 1, v)
    g.glBindVertexArray(vao)
    g.glBindBuffer(g.GL_ARRAY_BUFFER, vbo)
    corners = np.array([-1, -1, 3, -1, -1, 3], np.float32)
    g.glBufferData(g.GL_ARRAY_BUFFER, corners.nbytes, corners, g.GL_STATIC_DRAW)
    at = g.glGetAttribLocation(program, "p")
    g.glEnableVertexAttribArray(at)
    g.glVertexAttribPointer(at, 2, g.GL_FLOAT, False, 0, None)
    g.glDrawArrays(g.GL_TRIANGLES, 0, 3)
    return np.frombuffer(g.glReadPixels(0, 0, N, N, g.GL_RGBA, g.GL_FLOAT), np.float32).reshape(N, N, 4).astype(float)


def rays(span):
    c = (np.arange(N) + 0.5) / N * 2 - 1
    x, y = np.meshgrid(c, c)
    d = np.stack([x * span, y * span, np.ones_like(x)], -1)
    return d / np.linalg.norm(d, axis=-1, keepdims=True)


def truth(a, b, ea, eb, way, wall):
    """Depth of the spread line a-b (x y z sigma) before the wall, point by point."""
    a, b, out = np.array(a, float), np.array(b, float), np.zeros(way.shape[:2])
    n = 1500
    long = np.linalg.norm(b[:3] - a[:3])
    for i in range(n):
        q = (i + 0.5) / n
        p, s, e = a[:3] + q * (b[:3] - a[:3]), a[3] + q * (b[3] - a[3]), ea + q * (eb - ea)
        z = way @ p
        r2 = p @ p - z * z
        out += e * long / n * np.exp(-0.5 * r2 / s ** 2) / (2 * math.pi * s * s) * (PHI((wall - z) / s) - PHI(-z / s))
    return out


SHOW = "vec3 way=normalize(vec3(uv*SPAN,1.));vec4 r=tubeRay(A,B,way,WALL);o=vec4(r.x*mix(E.x,E.y,r.y),r.yzw);"
DECL = "uniform vec4 A,B;uniform vec3 E;uniform float SPAN,WALL;"


def drawn(a, b, ea, eb, span, wall=1e7):
    return run(SHOW, DECL, A=a, B=b, E=(ea, eb, 0), SPAN=span, WALL=wall)[..., 0]


CASES = {
    "from the side": ((-20, 0, 60, 1.5), (20, 3, 60, 2.5), 4, 3, .5, 1e7),
    "along itself": ((0, 0, 40, 1.5), (0.4, 0.2, 90, 1.6), 1, 1, .1, 1e7),
    "at a slant": ((-6, -2, 30, 1.2), (8, 4, 90, 1.5), 2, 2, .3, 1e7),
    "a short one": ((-1, 0, 30, 3), (1, 0, 31, 3), 5, 5, .4, 1e7),
    "a wall across it": ((-10, -3, 25, 1.5), (10, 3, 45, 1.5), 3, 3, .5, 34),
    "the eye in it, across": ((-8, .5, .5, 2), (8, .5, .5, 2), 2, 2, 1.2, 1e7),
    "the eye in it, along": ((.3, 0, -4, 2), (.3, 0, 4, 2), 2, 2, 1.2, 1e7),
    "the eye in a long one, along": ((.5, .3, -10, 1), (1.5, -.5, 90, 1), 1, 1, 1.2, 1e7),
    "the eye in a long one, a wall": ((.5, .3, -10, 1), (1.5, -.5, 90, 1), 1, 1, 1.2, 4),
    "a wall far along it": ((2, -2, 10, 1), (3, -3, 120, 1.05), 1, 1, .5, 60),
    "the eye in it, a wall near": ((-3, .5, -2, 2), (3, .5, 4, 2), 2, 2, 1.2, 3),
}
for name, (a, b, ea, eb, span, wall) in CASES.items():
    want, have = truth(a, b, ea, eb, rays(span), wall), drawn(a, b, ea, eb, span, wall)
    off = np.abs(np.exp(-want) - np.exp(-have)).max()
    check(off < 0.04, f"{name}: depth up to {want.max():.2f}, light let through differs by at most {off:.4f}")

# a trail cut anywhere is the same trail
a, b = np.array((-20, -4, 30, 1.0)), np.array((25, 6, 80, 3.0))
whole = truth(a, b, 3, 2, rays(.8), 1e7)
for cuts in (1, 2, 5, 9):
    parts = sum(drawn(a + (b - a) * i / cuts, a + (b - a) * (i + 1) / cuts, 3 - i / cuts, 3 - (i + 1) / cuts, .8) for i in range(cuts))
    off = np.abs(np.exp(-whole) - np.exp(-parts)).max()
    check(off < (0.08 if cuts == 1 else 0.03), f"cut into {cuts}, wider threefold along: differs by at most {off:.4f}")



def baked():
    """The noise volume as TubeNoise bakes it."""
    cells, side, mask = 8, 64, 0xffffffff
    c = (np.arange(side) + 0.5) * cells / side
    z, y, x = np.meshgrid(c, c, c, indexing="ij")
    p = np.stack([x, y, z], -1)
    i = np.floor(p).astype(np.int64)
    f, slope, value = p - i, np.zeros(p.shape), np.zeros(p.shape[:-1])
    for k in range(8):
        o = np.array([k & 1, k >> 1 & 1, k >> 2])
        q, d = (i + o) % cells, f - o
        h = ((q[..., 0] * 0x8da6b343) & mask) ^ ((q[..., 1] * 0xd8163841) & mask) ^ ((q[..., 2] * 0xcb1ab31f) & mask)
        for shift, times in ((16, 0x7feb352d), (15, 0x846ca68b), (16, 1)):
            h = ((h ^ h >> shift) * times) & mask
        u, w = 2 * ((h & 0xffff) + 0.5) / 65536 - 1, 2 * math.pi * (h >> 16) / 65536
        way = np.stack([np.sqrt(1 - u * u) * np.cos(w), np.sqrt(1 - u * u) * np.sin(w), u], -1)
        t = np.where(o == 0, 1 - f, f)
        weight, rise, dot = t ** 3 * (t * (6 * t - 15) + 10), 30 * f * f * (f * (f - 2) + 1) * np.where(o == 0, -1, 1), (way * d).sum(-1)
        value += weight.prod(-1) * dot
        for n in range(3):
            slope[..., n] += weight.prod(-1) * way[..., n] + rise[..., n] * weight[..., (n + 1) % 3] * weight[..., (n + 2) % 3] * dot
    slope = np.sign(value)[..., None] * slope / 0.10712 / 17.5
    value = (np.abs(value) - 0.15395) / 0.10712 / 4.3
    return np.round(np.clip(0.5 + 0.5 * np.concatenate([slope, value[..., None]], -1), 0, 1) * 255).astype(np.uint8)


texture = g.glGenTextures(1)
g.glActiveTexture(g.GL_TEXTURE0)
g.glBindTexture(g.GL_TEXTURE_3D, texture)
filters(g.GL_TEXTURE_3D, g.GL_LINEAR)
g.glTexParameteri(g.GL_TEXTURE_3D, g.GL_TEXTURE_MAX_LEVEL, 0)
g.glTexImage3D(g.GL_TEXTURE_3D, 0, g.GL_RGBA8, 64, 64, 64, 0, g.GL_RGBA, g.GL_UNSIGNED_BYTE, baked())
FIELD = ("ivec2 g=ivec2(gl_FragCoord.xy);uint h=uint(g.x)*0x8da6b343u^uint(g.y)*0xd8163841u;vec3 at;"
         "for(int k=0;k<3;k+=1){h^=h>>16;h*=0x7feb352du;h^=h>>15;h*=0x846ca68bu;h^=h>>16;at[k]=float(h>>8)/16777216.*512.;}")
MORE = "uniform sampler3D NOISE;uniform float W,FOOT,T,R;"
for width in (1.1, 3, 5.7, 40):
    n = run(FIELD + "o=vec4(tubeNoise(NOISE,at,W,FOOT,0.,vec3(1.,0.,0.)),0.);", MORE, W=width, FOOT=0)
    check(abs(n[..., 0].mean()) < .06 and abs(n[..., 0].std() - 1) < .1, f"noise of a trail {width} m wide: mean {n[..., 0].mean():.3f}, spread {n[..., 0].std():.3f}")
    # the slope it gives is that of its value
    step = width * .01
    m = run(FIELD + f"o=vec4(tubeNoise(NOISE,at+vec3({step},0.,0.),W,FOOT,0.,vec3(1.,0.,0.)).x-tubeNoise(NOISE,at-vec3({step},0.,0.),W,FOOT,0.,vec3(1.,0.,0.)).x);", MORE, W=width, FOOT=0)[..., 0] / (2 * step)
    alike = np.corrcoef(m.ravel(), n[..., 1].ravel())[0, 1]
    check(alike > .9, f"  and its slope goes with its value: {alike:.3f}")
# the clumps move matter and make none, seen close or as fine as a pixel
CLUMP = "vec3 n=tubeNoise(NOISE,at,W,FOOT,0.,vec3(1.,0.,0.));o=vec4(tubeClump(T,tubeRough(R)*n.z,n.x,n.z));"
for torn, out2, foot in [(t, r, 0) for t in (0, .1, .3, .6, 1) for r in (0, 1, 2, 5)] + [(t, 2, f) for t in (0, .3, 1) for f in (.4, .8, 1.6, 4)]:
    c = run(FIELD + CLUMP, MORE, W=4, FOOT=foot, T=torn, R=out2)[..., 0]
    check(abs(c.mean() - 1) < .08, f"torn {torn}, {out2} from the axis, a pixel of {foot} m: clumps hold {c.mean():.3f} of the matter, {c.min():.2f} to {c.max():.1f}")


class Smoke:
    """fx.fsh's tubeSmoke as shipped, over a picture of w x h."""

    def __init__(self, w, h):
        shader = (CORE / "fx.fsh").read_text()
        body = (CORE.parent / "include/fx_balls.glsl").read_text() + shader[shader.index("flat in vec4 tubeA;"):shader.index("void main()")].replace("flat in", "uniform")
        main = ("in vec2 uv;out vec4 o;uniform vec2 T;"
                "void main(){float at;o=tubeSmoke(normalize(vec3(uv*T,1.)),1e7,FxPixel,false,at);}")
        self.w, self.h = w, h
        self.program = compileProgram(compileShader(VERT, g.GL_VERTEX_SHADER), compileShader(HEAD + body + main, g.GL_FRAGMENT_SHADER), validate=False)
        g.glUseProgram(self.program)
        target, fbo, vbo = g.glGenTextures(1), g.glGenFramebuffers(1), g.glGenBuffers(1)
        g.glActiveTexture(g.GL_TEXTURE0 + 5)
        g.glBindTexture(g.GL_TEXTURE_2D, target)
        g.glTexImage2D(g.GL_TEXTURE_2D, 0, g.GL_RGBA32F, w, h, 0, g.GL_RGBA, g.GL_FLOAT, None)
        g.glBindFramebuffer(g.GL_FRAMEBUFFER, fbo)
        g.glFramebufferTexture2D(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0, g.GL_TEXTURE_2D, target, 0)
        g.glViewport(0, 0, w, h)
        g.glBindVertexArray(g.glGenVertexArrays(1))
        corners = np.array([-1, -1, 3, -1, -1, 3], np.float32)
        g.glBindBuffer(g.GL_ARRAY_BUFFER, vbo)
        g.glBufferData(g.GL_ARRAY_BUFFER, corners.nbytes, corners, g.GL_STATIC_DRAW)
        at = g.glGetAttribLocation(self.program, "p")
        g.glEnableVertexAttribArray(at)
        g.glVertexAttribPointer(at, 2, g.GL_FLOAT, False, 0, None)
        # a clear noon as TubePass works it out
        self.set(TubeSunC=(1.2845, 1.2364, 1.1314), TubeSkyC=(.163, .193, .2587), tubeVeil=(0, 0, 0, 1), tubeGlow=(0, 0, 0), tubeSky=1, TubeWhite=(1, 1, 1), TubeOpen=(1, 1, 1), tubeAlbedo=(.93, .93, .93))

    def set(self, **values):
        for k, v in values.items():
            v = np.atleast_1d(np.asarray(v, np.float32))
            {1: g.glUniform1fv, 2: g.glUniform2fv, 3: g.glUniform3fv, 4: g.glUniform4fv}[len(v)](g.glGetUniformLocation(self.program, k), 1, v)

    def draw(self, points, sigma, depth, age, view, sun=(0, 1, 0), back=(0, 0, 0), shift=(300, 70, 500)):
        """A trail through points from the eye, which looks along +z over a field of `view` degrees up; sigma, depth across and age at each."""
        up = math.tan(math.radians(view / 2))
        self.set(T=(up * self.w / self.h, up), FxPixel=2 * up / self.h, TubeSun=np.array(sun) / np.linalg.norm(sun))
        g.glDisable(g.GL_BLEND)
        g.glClearColor(*back, 0)
        g.glClear(g.GL_COLOR_BUFFER_BIT)
        g.glEnable(g.GL_BLEND)
        g.glBlendFunc(g.GL_ONE, g.GL_ONE_MINUS_SRC_ALPHA)
        torn = [min(max(1 - math.log(max(t, .02) / .02) / math.log(5), 0), 1) for t in depth]
        for i in sorted(range(len(points) - 1), key=lambda i: -np.linalg.norm(np.add(points[i], points[i + 1]))):
            a, b, e = np.array(points[i], float), np.array(points[i + 1], float), [math.sqrt(2 * math.pi) * depth[k] * sigma[k] for k in (i, i + 1)]
            self.set(tubeA=(*a, sigma[i]), tubeB=(*b, sigma[i + 1]), tubeAt=(*(a + shift), e[0]), tubeOn=(*(b - a), e[1]),
                     tubeLook=(torn[i], torn[i + 1], (age[i] + age[i + 1]) / 2, 1))
            g.glDrawArrays(g.GL_TRIANGLES, 0, 3)
        return np.frombuffer(g.glReadPixels(0, 0, self.w, self.h, g.GL_RGBA, g.GL_FLOAT), np.float32).reshape(self.h, self.w, 4)[::-1].copy()


if sys.argv[1:2] == ["picture"]:
    from PIL import Image
    smoke, x, age = Smoke(960, 400), np.linspace(-45, 60, 8), np.linspace(6, .3, 8)
    sigma = [1.2 * (1 + .64 * t) ** .9 for t in age]
    seen = [smoke.draw([(v, .1 * v, 45 + .2 * v) for v in x], sigma, [8.6 / s for s in sigma], age, 45, sun, (.47, .66, 1)) for sun in ((0, 1, 0), (-1, .5, .2), (.3, .35, 1), (-.2, .3, -1))]
    sheet = np.vstack([np.hstack(seen[:2]), np.hstack(seen[2:])])[..., :3]
    Image.fromarray((np.clip(sheet, 0, 1) * 255 + .5).astype(np.uint8)).save(sys.argv[2])
    raise SystemExit

# a wide trail beside a nuclear ball that lights it a hundred times over white: one side lit, the other in its shade, lumps on both. By a light held under white after its shade it was one even orange patch
smoke = Smoke(320, 180)
smoke.set(TubeSunC=(.05, .04, .03), TubeSkyC=(.03, .035, .05), TubeOpen=(.06, .06, .08))
for name, column in (("FxBalls", (1500, 0, 2000, 218)), ("FxBallLight", (170, 80, 23, 1))):
    whole = np.zeros((4, 4), np.float32)
    whole[0] = column
    g.glUniformMatrix4fv(g.glGetUniformLocation(smoke.program, name), 1, False, whole)
y = np.linspace(-700, 700, 12)
seen = smoke.draw([(0, v, 900) for v in y], [60] * 12, [4] * 12, [60] * 12, 50, (0, .1, 1))
bright = (seen[..., :3] @ (.2126, .7152, .0722) / np.maximum(seen[..., 3], 1e-3)).mean(0)
lit, shaded = bright[168:184].mean(), bright[136:152].mean()      # as far from its middle on both sides, where it hides what is behind it
check(shaded < .88 * lit, f"a wide trail beside a nuclear ball: its shaded side {shaded:.2f} on the screen, the lit one {lit:.2f}")
# and in the light the matter engine gives its smoke at that place (light.csh, beyond): the two are one column
smoke.set(TubeSunC=(0, 0, 0), TubeSkyC=(0, 0, 0), TubeOpen=(0, 0, 0))
bare = smoke.draw([(0, v, 900) for v in y], [60] * 12, [4] * 12, [60] * 12, 50, (0, .1, 1))
engine = (CORE.parents[6] / "matter/src/main/resources/assets/matter/shaders/light.csh")
hold = float(re.search(r"BALLLIT = ([.\d]+)", engine.read_text())[1])
falls = np.array((170, 80, 23)) * 218 ** 2 / (1500 ** 2 + 1100 ** 2)
within = float(re.search(r"WITHIN = ([.\d]+)", engine.with_name("march.csh").read_text())[1])
want = falls * (max(falls) * .93 / hold) ** -.6 * within * .93 / (1.25 - .25 * .93)
got = (bare[60:120, 174:184, :3] / bare[60:120, 174:184, 3:]).max((0, 1)) ** 2.2
check(all(abs(got / want - 1) < .3), f"its brightest is {np.round(got, 2)}, the engine's smoke there {np.round(want, 2)}")

# under a shader pack white smoke takes the share of its daylight that the pack's picture shows, by colour, as the engine's does beside it (march.csh, WHITE); dark smoke and the light of a fire do not
smoke = Smoke(320, 180)
share, line = np.array((.7, .5, .35)), ([(v, 0, 60) for v in np.linspace(-60, 60, 9)], [2] * 9, [6] * 9, [5] * 9, 30, (-.9, .15, .4))
def light(**told):
    smoke.set(**told)
    o = smoke.draw(*line)[80:100, 100:220]
    return (np.maximum(o[..., :3] / o[..., 3:], 1e-6) ** 2.2).mean((0, 1))
dusk = dict(TubeSunC=(.22, .14, .07), TubeSkyC=(.06, .07, .1), TubeOpen=(.3, .25, .2))      # under the shoulder of tubeShown, or its bend would be in the share
for albedo, want in ((.93, share), (.3, np.ones(3))):
    got = light(tubeAlbedo=(albedo,) * 3, TubeWhite=share, **dusk) / light(tubeAlbedo=(albedo,) * 3, TubeWhite=(1, 1, 1), **dusk)
    check(all(abs(got - want) < .03), f"smoke that gives back {albedo} under a pack's white {share}: {np.round(got, 2)} of its light")
lamp = light(tubeAlbedo=(.93,) * 3, TubeSunC=(0, 0, 0), TubeSkyC=(0, 0, 0), tubeGlow=(.3, .2, .1), TubeWhite=share) / light(TubeWhite=(1, 1, 1))
check(all(abs(lamp - 1) < .01), f"and a lamp's light on it: {np.round(lamp, 2)}")

# a trail is as wide and as opaque on the mean as the law's Gaussian: clumps hide smoke behind smoke, and that is made up for (tubeEvened)
smoke = Smoke(1440, 300)
g.glEnable(g.GL_SCISSOR_TEST)      # only the middle third is measured: away from the ends of the trail
g.glScissor(480, 0, 480, 300)
for depth in (.1, .2, .5, 1, 2, 5, 15):
    seen = np.zeros(300)
    for turn in range(24):
        x = np.linspace(-90, 90, 13)
        seen += smoke.draw([(v, 0, 80) for v in x], [2] * 13, [depth] * 13, [5] * 13, 2 * math.degrees(math.atan(10 / 80)), shift=(300 + 77.3 * turn, 70 + 31.7 * turn, 500 + 13.1 * turn))[:, 480:-480, 3].mean(1) / 24
    y = (np.arange(300) + .5) / 15 - 10
    law = 1 - np.exp(-depth * np.exp(-y * y / 8))
    width = [np.ptp(y[o > o[145:155].mean() / 2]) for o in (law, seen)]
    middle = [o[145:155].mean() for o in (law, seen)]
    check(abs(width[1] / width[0] - 1) < .1 and abs(middle[1] / middle[0] - 1) < .08,
          f"depth {depth}: opacity of the middle {middle[1]:.3f} for {middle[0]:.3f}, width at half of it {width[1]:.2f} m for {width[0]:.2f}")
raise SystemExit(1 if FAILED else 0)
