"""Shaders run on Mesa llvmpipe without a game, display or card: what the checks `*_gl.py` have in common.

The context is Mesa's own through EGL; on a machine without libEGL (the cloud) a hidden window, so start the check there as
`xvfb-run -a uv run tools/<check>.py`. A check lists pyopengl, numpy and glfw as its dependencies."""
import ctypes
import ctypes.util
import json
import os
import re
import sys
from pathlib import Path

MESA = "/usr/share/glvnd/egl_vendor.d/50_mesa.json"
EGL = bool(ctypes.util.find_library("EGL"))
# before OpenGL is imported: the software driver whatever card the machine has
os.environ.update(LIBGL_ALWAYS_SOFTWARE="1", GALLIUM_DRIVER="llvmpipe")
if EGL:
    os.environ.update(__EGL_VENDOR_LIBRARY_FILENAMES=MESA, EGL_PLATFORM="surfaceless", PYOPENGL_PLATFORM="egl")

import numpy as np  # noqa: E402
from OpenGL import GL as g  # noqa: E402
from OpenGL.GL.shaders import compileProgram, compileShader  # noqa: E402

ROOT = Path(__file__).resolve().parents[1]
SHADERS = "mod/src/main/resources/assets/incoming/shaders"
SCENE = "mod/effects/src/scene/resources/assets/zentix_effects/shaders"     # the surfaces and the distance are the scene library's
CORE, INCLUDE = ROOT / SHADERS / "core", ROOT / SHADERS / "include"
VERTEX = "#version 150\nin vec3 Position;\nvoid main() { gl_Position = vec4(Position.xy, 0.0, 1.0); }\n"     # for quad()
FAILED = []


def check(ok, what):
    print(("  ok      " if ok else "  FAILED  ") + what)
    if not ok:
        FAILED.append(what)


def context(version="3.3"):
    """A core context of this version; the game's own is 3.3."""
    os.environ["MESA_GL_VERSION_OVERRIDE"] = version
    major, minor = map(int, version.split("."))
    (_egl if EGL else _window)(major, minor)
    renderer = g.glGetString(g.GL_RENDERER).decode()
    if "llvmpipe" not in renderer:
        sys.exit(f"not Mesa llvmpipe: {renderer}")
    print(g.glGetString(g.GL_VERSION).decode(), renderer)


def _egl(major, minor):
    from OpenGL import EGL as e

    def attrs(*values):
        return (e.EGLint * len(values))(*values)
    d = e.eglGetDisplay(e.EGL_DEFAULT_DISPLAY)
    e.eglInitialize(d, e.EGLint(), e.EGLint())
    e.eglBindAPI(e.EGL_OPENGL_API)
    cfg, n = e.EGLConfig(), e.EGLint()
    e.eglChooseConfig(d, attrs(e.EGL_SURFACE_TYPE, e.EGL_PBUFFER_BIT, e.EGL_RENDERABLE_TYPE, e.EGL_OPENGL_BIT, e.EGL_NONE), ctypes.byref(cfg), 1, n)
    surface = e.eglCreatePbufferSurface(d, cfg, attrs(e.EGL_WIDTH, 8, e.EGL_HEIGHT, 8, e.EGL_NONE))
    # EGL_CONTEXT_MAJOR_VERSION, EGL_CONTEXT_MINOR_VERSION, EGL_CONTEXT_OPENGL_PROFILE_MASK: core
    e.eglMakeCurrent(d, surface, surface, e.eglCreateContext(d, cfg, e.EGL_NO_CONTEXT, attrs(0x3098, major, 0x30FB, minor, 0x30FD, 1, e.EGL_NONE)))


def _window(major, minor):
    import glfw
    if not glfw.init():
        sys.exit("neither libEGL nor a display: start it under `xvfb-run -a`")
    for hint, value in ((glfw.VISIBLE, 0), (glfw.CONTEXT_VERSION_MAJOR, major), (glfw.CONTEXT_VERSION_MINOR, minor), (glfw.OPENGL_PROFILE, glfw.OPENGL_CORE_PROFILE)):
        glfw.window_hint(hint, value)
    glfw.make_context_current(glfw.create_window(8, 8, "shaders", None, None))


def expand(source, include=INCLUDE, seen=None):
    """The source with our includes put in, each once, as the game does; include: their folder, or what gives the text of a name."""
    seen = set() if seen is None else seen

    def put(match):
        if match[1] in seen:
            return ""
        seen.add(match[1])
        return expand(include(match[1]) if callable(include) else (include / match[1]).read_text(), include, seen)
    return re.sub(r"^\s*#moj_import\s+<incoming:([\w./]+)>", put, source, flags=re.M)


def compiled(vertex, fragment):
    """A program of two stages whose includes are already in."""
    return compileProgram(compileShader(vertex, g.GL_VERTEX_SHADER), compileShader(fragment, g.GL_FRAGMENT_SHADER), validate=False)


def link(name, root=ROOT):
    """A core program as it ships in this checkout."""
    core = root / (SCENE if name.startswith("scene_") else SHADERS) / "core"
    setup = json.loads((core / f"{name}.json").read_text())
    stages = ((core / (setup[stage].split(":")[-1] + kind)).read_text() for stage, kind in (("vertex", ".vsh"), ("fragment", ".fsh")))
    return compiled(*(expand(text, root / SHADERS / "include") for text in stages))


def loc(program, name):
    return g.glGetUniformLocation(program, name)


def quad(program):
    """The whole target covered by one draw."""
    pos = g.glGetAttribLocation(program, "Position")
    g.glBindVertexArray(g.glGenVertexArrays(1))
    g.glBindBuffer(g.GL_ARRAY_BUFFER, g.glGenBuffers(1))
    verts = np.array([[-1, -1, 0], [1, -1, 0], [-1, 1, 0], [1, 1, 0]], dtype=np.float32)
    g.glBufferData(g.GL_ARRAY_BUFFER, verts.nbytes, verts, g.GL_STATIC_DRAW)
    g.glVertexAttribPointer(pos, 3, g.GL_FLOAT, False, 0, None)
    g.glEnableVertexAttribArray(pos)
    g.glDrawArrays(g.GL_TRIANGLE_STRIP, 0, 4)


def filters(kind, near, far=None, wrap=None):
    """How the bound texture is read: its filters, and at its borders."""
    far = near if far is None else far
    for key, value in ((g.GL_TEXTURE_MIN_FILTER, near), (g.GL_TEXTURE_MAG_FILTER, far), *((k, wrap) for k in (g.GL_TEXTURE_WRAP_S, g.GL_TEXTURE_WRAP_T, g.GL_TEXTURE_WRAP_R) if wrap)):
        g.glTexParameteri(kind, key, value)


def texture(internal, fmt, w, h, data=None, how=g.GL_NEAREST):
    tex = g.glGenTextures(1)
    old = g.glGetIntegerv(g.GL_TEXTURE_BINDING_2D)
    g.glBindTexture(g.GL_TEXTURE_2D, tex)
    filters(g.GL_TEXTURE_2D, how, wrap=g.GL_CLAMP_TO_EDGE)
    g.glTexImage2D(g.GL_TEXTURE_2D, 0, internal, w, h, 0, fmt, g.GL_FLOAT, None if data is None else np.ascontiguousarray(data, dtype=np.float32))
    g.glBindTexture(g.GL_TEXTURE_2D, old)
    return tex


def target(w, h, colours, depth=False):
    """A framebuffer with new colour textures (internal format, format) and, if asked, a depth one."""
    g.glBindFramebuffer(g.GL_FRAMEBUFFER, g.glGenFramebuffers(1))
    for i, (internal, fmt) in enumerate(colours):
        g.glFramebufferTexture2D(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0 + i, g.GL_TEXTURE_2D, texture(internal, fmt, w, h), 0)
    g.glDrawBuffers(len(colours), [g.GL_COLOR_ATTACHMENT0 + i for i in range(len(colours))])
    if depth:
        g.glFramebufferTexture2D(g.GL_FRAMEBUFFER, g.GL_DEPTH_ATTACHMENT, g.GL_TEXTURE_2D, texture(g.GL_DEPTH_COMPONENT32F, g.GL_DEPTH_COMPONENT, w, h), 0)
    if g.glCheckFramebufferStatus(g.GL_FRAMEBUFFER) != g.GL_FRAMEBUFFER_COMPLETE:
        sys.exit("probe framebuffer incomplete")
    g.glViewport(0, 0, w, h)


def bind(program, i, tex):
    g.glActiveTexture(g.GL_TEXTURE0 + i)
    g.glBindTexture(g.GL_TEXTURE_2D, tex)
    g.glUniform1i(loc(program, f"Sampler{i}"), i)


def read(w, h, attachment=0, fmt=g.GL_RGBA):
    g.glReadBuffer(g.GL_COLOR_ATTACHMENT0 + attachment)
    return np.frombuffer(g.glReadPixels(0, 0, w, h, fmt, g.GL_FLOAT), dtype=np.float32).reshape((h, w, -1))
