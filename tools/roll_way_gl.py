# /// script
# dependencies = ["pyopengl", "numpy", "glfw"]
# ///
"""How far a ray may go free before the bank of a nuclear wave (the matter engine's rolling.glsl) on Mesa llvmpipe: no game, display or card.

    uv run tools/roll_way_gl.py [checkout]          without libEGL: xvfb-run -a before it

Where the drawn bank has no dust, rolled() says how far off it is, and march.csh goes GAPS of that at once. The eye is 2 km off. From places ahead of the face and beside its foot, by crests of 10 to 90 m and on
flat land as on a slope of a third, rays go off toward the burst; none may step over more thick dust than a twentieth of the crest (with room for a low one: .3 m). Told by its top alone, a ray at a megaton's foot
went forty metres through dust, half of the crest, and black bars lay before the slopes. Exit 1 on a failed check."""
import re
import sys
from pathlib import Path

import numpy as np

from llvmpipe import FAILED, ROOT, check, compileProgram, compileShader, context, filters, g

SHADERS = (Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT) / "mod/matter/src/main/resources/assets/matter/shaders"
N, TILE = 256, int(re.search(r"\bNOISE = (\d+)", (SHADERS.parents[3] / "java/ua/zentix/matter/MatterPicture.java").read_text())[1])
GAPS = float(re.search(r"\bGAPS ([\d.]+)", (SHADERS / "march.csh").read_text())[1])


def whole(text):
    """The source with the engine's includes put in, theirs too."""
    return re.sub(r"^#include (\w+)[^\n]*$", lambda m: whole((SHADERS / f"{m[1]}.glsl").read_text()), text, flags=re.M)


def program(text):
    return compileProgram(compileShader(whole(text), g.GL_COMPUTE_SHADER), validate=False)


context("4.3")
noise = g.glGenTextures(1)
g.glActiveTexture(g.GL_TEXTURE0 + 7)
g.glBindTexture(g.GL_TEXTURE_3D, noise)
g.glTexStorage3D(g.GL_TEXTURE_3D, 1, g.GL_RGBA8, TILE, TILE, TILE)
filters(g.GL_TEXTURE_3D, g.GL_LINEAR, wrap=g.GL_REPEAT)
g.glUseProgram(program((SHADERS / "noise.csh").read_text()))
g.glBindImageTexture(0, noise, 0, True, 0, g.GL_WRITE_ONLY, g.GL_RGBA8)
g.glDispatchCompute(*[(TILE + 7) // 8] * 3)
g.glMemoryBarrier(g.GL_ALL_BARRIER_BITS)

# the front runs along +x from the burst at 0, 0; the land is a plane that rises by RISE a metre, the level is the burst's
LAW = """#version 430 core
layout(local_size_x = 8, local_size_y = 8) in; layout(rgba32f, binding = 0) uniform writeonly image2D O; layout(binding = 7) uniform sampler3D NOISE;
#define VAST
#define FIELDS
#define READ(n)
uniform vec3 EYE, SUN; uniform float RISE, DEEP;
#include bank
#include rolling
float r1(uint n) { n = (n ^ 61u) ^ (n >> 16u); n *= 9u; n ^= n >> 4u; n *= 0x27d4eb2du; return float((n ^ (n >> 15u)) & 0xffffffu) / 16777216.; }
void at(vec3 x) { land_ = 0.; soil_ = max(RISE * (ROLL.z - x.x) + DEEP, -1e3); }
void main() {
    uint k = gl_GlobalInvocationID.x * 7919u + gl_GlobalInvocationID.y * 104729u; float crest = CREST.x;
    float back = mix(-.4, .8, r1(k)) * crest; vec3 p; p.x = ROLL.z - back; p.z = (r1(k + 1u) - .5) * .8 * ROLL.z; at(p); p.y = soil_ + r1(k + 2u) * .5 * crest;
    p.x = sqrt(max(p.x * p.x - p.z * p.z, 0.)); at(p);
    vec3 d = normalize(vec3(-1., (r1(k + 3u) - .5) * .5, (r1(k + 4u) - .5) * .5)); vec3 r = rolled(p); float way = -GAPS * r.x, all = 0.;
    if (r.x <= 0. && r.y > 0.) for (int i = 0; i < 64; i++) { vec3 q = p + d * way * (float(i) + .5) / 64.; at(q); if (q.y < soil_) break; if (length(q.xz) > ROLL.z) continue; vec3 v = rolled(q); if (v.y > .5) all += max(v.x, 0.) * way / 64.; }
    imageStore(O, ivec2(gl_GlobalInvocationID.xy), vec4(all, r.x, way, r.y));
}
""".replace("GAPS", str(GAPS))
law, out = program(LAW), g.glGenTextures(1)
g.glBindTexture(g.GL_TEXTURE_2D, out)
g.glTexStorage2D(g.GL_TEXTURE_2D, 1, g.GL_RGBA32F, N, N)
land = g.glGenTextures(1)
g.glActiveTexture(g.GL_TEXTURE0 + 14)
g.glBindTexture(g.GL_TEXTURE_2D_ARRAY, land)
g.glTexImage3D(g.GL_TEXTURE_2D_ARRAY, 0, g.GL_RG32F, 1, 1, 1, 0, g.GL_RG, g.GL_FLOAT, np.zeros(2, np.float32))
g.glUseProgram(law)
g.glBindImageTexture(0, out, 0, False, 0, g.GL_WRITE_ONLY, g.GL_RGBA32F)


def tell(**values):
    for name, v in values.items():
        v = np.atleast_1d(np.asarray(v, np.float32))
        {1: g.glUniform1fv, 2: g.glUniform2fv, 3: g.glUniform3fv, 4: g.glUniform4fv}[len(v)](g.glGetUniformLocation(law, name), 1, v)


for crest, runs in ((10, 200), (25, 300), (60, 450), (90, 600)):
    for rise in (0, .33):
        k, great, eye = crest / 25, max(crest / 19, 1), 5000
        root = crest ** .5
        tell(EYE=(eye, 60, 0), RISE=rise, DEEP=0, ROLL=(0, 0, 3000, runs), FIELD=(1500, crest), CREST=(crest, 0), SCALE=(k, 1 / k), DRAWS=1, TROD=0, FARTHER=0,
             GREATER_=(root, great, 1 / (root * great ** .25), root * great ** .5), FROM_=(1, 0, eye, 1 / runs))
        g.glDispatchCompute(N // 8, N // 8, 1)
        g.glMemoryBarrier(g.GL_ALL_BARRIER_BITS)
        g.glActiveTexture(g.GL_TEXTURE0 + 9)
        g.glBindTexture(g.GL_TEXTURE_2D, out)
        a = np.frombuffer(g.glGetTexImage(g.GL_TEXTURE_2D, 0, g.GL_RGBA, g.GL_FLOAT), np.float32).reshape(-1, 4)
        free = a[(a[:, 1] <= 0) & (a[:, 3] > 0)]
        worst = free[:, 0].max()
        check(len(free) > 2000 and worst < crest / 20 + .3, f"crest {crest} m, land rising {rise}: of {len(free)} free ways the worst goes through {worst:.1f} m of dust, "
                                                      f"{100 * np.mean(free[:, 0] > .5):.1f} % through over half a metre; mean way {free[:, 2].mean():.1f} m")
sys.exit(bool(FAILED))
