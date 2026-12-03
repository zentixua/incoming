# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""The smoke ribbon's fragment law as shipped: fx.fsh ribbonAlpha and ribbonSunLump with the fx.vsh decode of the vertex bytes, on Mesa llvmpipe
(EGL, GL 3.3 core), no game or GPU, against tools/fixtures/ribbon_noise.tsv (written by RibbonFixtureTest from RibbonNoise,
the Java twin the unit tests hold to the trail law).

    uv run tools/ribbon_noise_gl.py [--checkout DIR]

Each sample is one pixel: the vertex bytes as FxQuads.ribbon writes them (break-up, age ticks, seed, depth code, coarse
share), the place across and along, the pixel's footprint. Exit 1 if any opacity differs from RibbonNoise's by more than
TOLERANCE (float against double: value-noise interpolation over thousands of metres along)."""
import argparse
import ctypes
import os
import re
import sys
from pathlib import Path

os.environ["__EGL_VENDOR_LIBRARY_FILENAMES"] = "/usr/share/glvnd/egl_vendor.d/50_mesa.json"
os.environ["EGL_PLATFORM"] = "surfaceless"
os.environ["PYOPENGL_PLATFORM"] = "egl"
os.environ["LIBGL_ALWAYS_SOFTWARE"] = "1"
os.environ["GALLIUM_DRIVER"] = "llvmpipe"
os.environ["MESA_GL_VERSION_OVERRIDE"] = "3.3"

import numpy as np
from OpenGL import EGL as e, GL as g
from OpenGL.GL.shaders import compileProgram, compileShader

TOLERANCE = 2e-3
# the clump factor (0…~3) toward the light: float against double over the same lattice
LUMP_TOLERANCE = 5e-3

ap = argparse.ArgumentParser()
ap.add_argument("--checkout", default=str(Path(__file__).resolve().parents[1]))
args = ap.parse_args()
ROOT = Path(args.checkout)
CORE = ROOT / "mod/src/main/resources/assets/incoming/shaders/core"


def context():
    def attrs(*values):
        return (e.EGLint * len(values))(*values)
    d = e.eglGetDisplay(e.EGL_DEFAULT_DISPLAY)
    e.eglInitialize(d, e.EGLint(), e.EGLint())
    e.eglBindAPI(e.EGL_OPENGL_API)
    cfg, n = e.EGLConfig(), e.EGLint()
    e.eglChooseConfig(d, attrs(e.EGL_SURFACE_TYPE, e.EGL_PBUFFER_BIT, e.EGL_RENDERABLE_TYPE, e.EGL_OPENGL_BIT, e.EGL_NONE),
                      ctypes.byref(cfg), 1, n)
    surface = e.eglCreatePbufferSurface(d, cfg, attrs(e.EGL_WIDTH, 8, e.EGL_HEIGHT, 8, e.EGL_NONE))
    ctx = e.eglCreateContext(d, cfg, e.EGL_NO_CONTEXT, attrs(0x3098, 3, 0x30FB, 3, 0x30FD, 1, e.EGL_NONE))
    e.eglMakeCurrent(d, surface, surface, ctx)
    renderer = g.glGetString(g.GL_RENDERER).decode()
    if "llvmpipe" not in renderer:
        sys.exit(f"not Mesa llvmpipe: {renderer}")


def ribbon_source():
    """fx.fsh's ribbon block (its constants and functions, without the `in` declarations) and fx.vsh's decode statements."""
    fsh = (CORE / "fx.fsh").read_text()
    start, end = fsh.index("// Smoke ribbon"), fsh.index("// Emission of fragment")
    block = re.sub(r"^in [^\n]*\n", "", fsh[start:end], flags=re.M)
    vsh = (CORE / "fx.vsh").read_text()
    consts = re.search(r"^const float RIBBON_TAU_MIN[^\n]*\n", vsh, re.M)[0]
    decode = re.search(r"if \(ribbon\) \{\n(.*?)\n    \}", vsh, re.S)[1]
    if "ribbonLook" not in decode or "ribbonTau" not in decode or "ribbonEdge" not in decode:
        sys.exit("fx.vsh: the ribbon decode is not where this check reads it")
    return block, consts, decode


def program(block, consts, decode):
    vertex = "#version 330 core\nin vec3 Position;\nvoid main() { gl_Position = vec4(Position, 1.0); }\n"
    fragment = f"""#version 330 core
{consts}
{block}
uniform sampler2D A;
uniform sampler2D B;
uniform sampler2D C;
out vec4 fragColor;
void main() {{
    ivec2 p = ivec2(gl_FragCoord.xy);
    vec4 Look = texelFetch(A, p, 0), b = texelFetch(B, p, 0), c = texelFetch(C, p, 0);
    float Emit = b.x;
    vec3 ribbonLook = vec3(0.0);
    float ribbonTau = 0.0;
    float ribbonEdge = 1.0;
{decode}
    fragColor = vec4(ribbonAlpha(vec2(b.z, b.w), b.y / 127.0, ribbonLook, ribbonTau, ribbonEdge, c.xy),
                     ribbonSunLump(vec2(b.z, b.w), b.y / 127.0, ribbonLook, ribbonEdge, c.zw, c.xy), 1.0);
}}
"""
    return compileProgram(compileShader(vertex, g.GL_VERTEX_SHADER), compileShader(fragment, g.GL_FRAGMENT_SHADER), validate=False)


def texture(w, h, data):
    tex = g.glGenTextures(1)
    g.glBindTexture(g.GL_TEXTURE_2D, tex)
    for p, v in ((g.GL_TEXTURE_MIN_FILTER, g.GL_NEAREST), (g.GL_TEXTURE_MAG_FILTER, g.GL_NEAREST)):
        g.glTexParameteri(g.GL_TEXTURE_2D, p, v)
    g.glTexImage2D(g.GL_TEXTURE_2D, 0, g.GL_RGBA32F, w, h, 0, g.GL_RGBA, g.GL_FLOAT, np.ascontiguousarray(data, dtype=np.float32))
    return tex


def main():
    rows = np.array([[float(v) for v in line.split()] for line in (ROOT / "tools/fixtures/ribbon_noise.tsv").read_text().splitlines()
                     if line and not line.startswith("#")])
    n = len(rows)
    w, h = 32, (n + 31) // 32
    pad = np.zeros((w * h - n, rows.shape[1]))
    full = np.vstack([rows, pad])
    a = full[:, 0:4].reshape(h, w, 4)
    b = np.stack([full[:, 4], full[:, 5], full[:, 6], full[:, 7]], -1).reshape(h, w, 4)
    c = np.stack([full[:, 8], full[:, 9], full[:, 11], full[:, 12]], -1).reshape(h, w, 4)
    context()
    prog = program(*ribbon_source())
    g.glUseProgram(prog)
    fbo = g.glGenFramebuffers(1)
    g.glBindFramebuffer(g.GL_FRAMEBUFFER, fbo)
    target = texture(w, h, np.zeros((h, w, 4)))
    g.glFramebufferTexture2D(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0, g.GL_TEXTURE_2D, target, 0)
    g.glViewport(0, 0, w, h)
    for i, (name, data) in enumerate((("A", a), ("B", b), ("C", c))):
        g.glActiveTexture(g.GL_TEXTURE0 + i)
        g.glBindTexture(g.GL_TEXTURE_2D, texture(w, h, data))
        g.glUniform1i(g.glGetUniformLocation(prog, name), i)
    vao = g.glGenVertexArrays(1)
    g.glBindVertexArray(vao)
    vbo = g.glGenBuffers(1)
    g.glBindBuffer(g.GL_ARRAY_BUFFER, vbo)
    verts = np.array([[-1, -1, 0], [1, -1, 0], [-1, 1, 0], [1, 1, 0]], dtype=np.float32)
    g.glBufferData(g.GL_ARRAY_BUFFER, verts.nbytes, verts, g.GL_STATIC_DRAW)
    pos = g.glGetAttribLocation(prog, "Position")
    g.glVertexAttribPointer(pos, 3, g.GL_FLOAT, False, 0, None)
    g.glEnableVertexAttribArray(pos)
    g.glDrawArrays(g.GL_TRIANGLE_STRIP, 0, 4)
    pixels = np.frombuffer(g.glReadPixels(0, 0, w, h, g.GL_RGBA, g.GL_FLOAT), np.float32).reshape(-1, 4)[:n]
    out = pixels[:, 0]
    diff = np.abs(out - rows[:, 10])
    lump = np.maximum(np.abs(pixels[:, 1] - rows[:, 13]), np.abs(pixels[:, 2] - rows[:, 14]))
    print(f"ribbon lumps toward the light: shader against RibbonNoise.sunLump: mean |Δ| {lump.mean():.2e}, max {lump.max():.2e}")
    if lump.max() > LUMP_TOLERANCE:
        sys.exit(f"FAILED: fx.fsh ribbonSunLump departs from RibbonNoise.sunLump by {lump.max():.4f} (> {LUMP_TOLERANCE})")
    worst = int(np.argmax(diff))
    print(f"ribbon noise: {n} samples, shader against RibbonNoise: mean |Δα| {diff.mean():.2e}, max {diff.max():.2e} "
          f"(sample {worst}: shader {out[worst]:.5f}, Java {rows[worst, 10]:.5f})")
    if diff.max() > TOLERANCE:
        sys.exit(f"FAILED: fx.fsh ribbonAlpha departs from RibbonNoise by {diff.max():.4f} (> {TOLERANCE})")


main()
