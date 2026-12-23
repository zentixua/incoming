# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""Every shipped shader program's samplers against GL's guaranteed texture-unit limits:

    uv run tools/shader_samplers_gl.py [checkout]

GL 3.2 guarantees 16 texture units for the vertex stage (MAX_VERTEX_TEXTURE_IMAGE_UNITS), 16 for the fragment stage
(MAX_TEXTURE_IMAGE_UNITS) and 48 for all stages together (MAX_COMBINED_TEXTURE_IMAGE_UNITS, where a sampler used by
both stages counts twice); macOS reports exactly 16 per stage on every GPU. A program whose stage uses more samplers
than the implementation allows fails to link there, and Minecraft's shader loader then stops resource loading. The
limits are per stage: a program may use more than 16 samplers in all when its stages split them.

Links every core program (shaders/core/*.json) and every post program (shaders/program/*.json) as shipped on Mesa
llvmpipe (GL 4.3 core, through see_through_gl.py's harness) and reads each active sampler's stages from the linked
program itself (GL_REFERENCED_BY_VERTEX_SHADER / FRAGMENT_SHADER, an array counting its active size). A compiler that
removes less unused code than Mesa may keep every declared sampler, so each stage's declared samplers (includes
expanded; the preprocessor is not run, so a declaration in a branch not compiled also counts) are held to the
same limit. Three 17-sampler controls (active per stage, declared) check the counter itself. Exit 1 when
a stage's active or declared samplers exceed 16, the combined count exceeds 48, or a program fails to link."""
from pathlib import Path
import json
import re
import sys

import numpy as np

STAGE = 16      # GL 3.2's guaranteed units per stage; macOS reports exactly 16
COMBINED = 48   # GL 3.2's guaranteed MAX_COMBINED_TEXTURE_IMAGE_UNITS

root = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path(__file__).resolve().parents[1]
harness = root / "tools/see_through_gl.py"
if not harness.exists():
    harness = Path(__file__).resolve().parent / "see_through_gl.py"
namespace = {"__file__": str(root / "tools/see_through_gl.py")}
source = harness.read_text().split("\ncontext()\n", 1)[0]
# program interface queries (per-stage references) need GL 4.3; llvmpipe offers it
if '"3.3"' not in source or "0x30FB, 3" not in source:
    raise SystemExit("see_through_gl.py's GL version setup moved: shader_samplers_gl.py cannot raise it to 4.3")
source = source.replace('"3.3"', '"4.3"').replace("0x3098, 3, 0x30FB, 3", "0x3098, 4, 0x30FB, 3")
exec(compile(source, str(harness), "exec"), namespace)
g = namespace["g"]
namespace["context"]()
expand = namespace["expand"]
shaders = root / "mod/src/main/resources/assets/incoming/shaders"
scene = root / "mod/effects/src/scene/resources/assets/zentix_effects/shaders"
POST_VERTEX = """#version 150
in vec4 Position;
uniform mat4 ProjMat;
uniform vec2 InSize;
uniform vec2 OutSize;
out vec2 texCoord;
out vec2 oneTexel;
void main() {
    gl_Position = vec4((ProjMat * vec4(Position.xy * OutSize, 0.0, 1.0)).xy, 0.2, 1.0);
    oneTexel = 1.0 / InSize;
    texCoord = Position.xy / OutSize;
}
"""
# Vanilla includes our programs import, as stand-ins with the same signatures (they declare no samplers)
VANILLA_INCLUDES = {
    "light.glsl": "vec4 minecraft_mix_light(vec3 lightDir0, vec3 lightDir1, vec3 normal, vec4 color) {\n"
                  "    return color * min(1.0, max(0.0, dot(lightDir0, normal)) + max(0.0, dot(lightDir1, normal)));\n}\n",
}
SAMPLERS = {g.GL_SAMPLER_2D, g.GL_SAMPLER_3D, g.GL_SAMPLER_2D_ARRAY, g.GL_SAMPLER_CUBE, g.GL_SAMPLER_2D_SHADOW,
            g.GL_INT_SAMPLER_2D, g.GL_UNSIGNED_INT_SAMPLER_2D, g.GL_SAMPLER_BUFFER}
DECLARED = re.compile(r"^\s*(?:layout\s*\([^)]*\)\s*)?uniform\s+(?:\w+\s+)*[iu]?sampler\w*\s+([^;]+);", re.M)


def compile_stage(text, kind):
    shader = g.glCreateShader(kind)
    g.glShaderSource(shader, text)
    g.glCompileShader(shader)
    if not g.glGetShaderiv(shader, g.GL_COMPILE_STATUS):
        raise RuntimeError(g.glGetShaderInfoLog(shader).decode(errors="replace"))
    return shader


def link(vertex, fragment):
    program = g.glCreateProgram()
    for text, kind in ((vertex, g.GL_VERTEX_SHADER), (fragment, g.GL_FRAGMENT_SHADER)):
        g.glAttachShader(program, compile_stage(text, kind))
    g.glLinkProgram(program)
    if not g.glGetProgramiv(program, g.GL_LINK_STATUS):
        raise RuntimeError(g.glGetProgramInfoLog(program).decode(errors="replace"))
    return program


def stages_of(folder, name):
    """(vertex, fragment) sources of a program, includes expanded; post programs use vanilla's vertex stage."""
    setup = json.loads((folder / (name + ".json")).read_text())
    vfile = folder / (setup["vertex"].split(":")[-1] + ".vsh")
    if vfile.exists():
        vertex = vfile.read_text()
    elif folder.name == "program":
        vertex = POST_VERTEX
    else:
        raise RuntimeError(f"no vertex stage {vfile.name}")
    fragment = (folder / (setup["fragment"].split(":")[-1] + ".fsh")).read_text()

    def vanilla(text):
        def include(match):
            if match[1] not in VANILLA_INCLUDES:
                raise RuntimeError(f"vanilla include {match[1]} has no stand-in in shader_samplers_gl.py")
            return VANILLA_INCLUDES[match[1]]
        return re.sub(r"^\s*#moj_import\s+<([\w./]+)>", include, expand(text), flags=re.M)

    return vanilla(vertex), vanilla(fragment)


def declared(text):
    """Units the stage's sampler declarations take (an array its size), whether or not the compiler keeps them."""
    n = 0
    for names in DECLARED.findall(text):
        for name in names.split(","):
            size = re.search(r"\[\s*(\w*)\s*\]", name)
            if size and not size[1].isdigit():
                raise RuntimeError(f"sampler array {name.strip()}: size is not a number, cannot be counted")
            n += int(size[1]) if size else 1
    return n


def referenced(program):
    """Active samplers by stage from the linked program: ({name: units} vertex, {name: units} fragment)."""
    out = ({}, {})
    props = np.array([g.GL_TYPE, g.GL_ARRAY_SIZE, g.GL_REFERENCED_BY_VERTEX_SHADER, g.GL_REFERENCED_BY_FRAGMENT_SHADER],
                     dtype=np.int32)
    for i in range(g.glGetProgramInterfaceiv(program, g.GL_UNIFORM, g.GL_ACTIVE_RESOURCES)):
        vals, length = np.zeros(4, dtype=np.int32), np.zeros(1, dtype=np.int32)
        g.glGetProgramResourceiv(program, g.GL_UNIFORM, i, 4, props, 4, length, vals)
        if vals[0] not in SAMPLERS:
            continue
        buf, ln = (g.GLchar * 256)(), g.GLsizei(0)
        g.glGetProgramResourceName(program, g.GL_UNIFORM, i, 256, ln, buf)
        name = bytes(bytearray(buf)[:ln.value]).decode()
        for stage, flag in enumerate(vals[2:]):
            if flag:
                out[stage][name] = int(vals[1])
    return out


def judge(vertex, fragment):
    """→ (vertex units, fragment units, combined, declared vertex, declared fragment, fragment names)."""
    vs, fs = referenced(link(vertex, fragment))
    v, f = sum(vs.values()), sum(fs.values())
    return v, f, v + f, declared(vertex), declared(fragment), sorted(fs)


def control():
    """The counter itself: 17 samplers read in one stage must count 17 in that stage, or the check is blind."""
    names = [f"S{i}" for i in range(STAGE + 1)]
    uniforms = "".join(f"uniform sampler2D {n};\n" for n in names)
    reads = " + ".join(f"texture({n}, uv)" for n in names)
    vertex = f"#version 150\nin vec4 Position;\nout vec4 c;\n{uniforms}void main() {{\n    vec2 uv = Position.xy;\n" \
             f"    c = {reads};\n    gl_Position = Position;\n}}\n"
    fragment = "#version 150\nin vec4 c;\nout vec4 o;\nvoid main() { o = c; }\n"
    if judge(vertex, fragment)[0] != STAGE + 1:
        raise SystemExit("control: a 17-sampler vertex stage did not count 17: the check is blind")
    vertex = "#version 150\nin vec4 Position;\nout vec2 uv;\nvoid main() { uv = Position.xy; gl_Position = Position; }\n"
    fragment = f"#version 150\nin vec2 uv;\nout vec4 o;\n{uniforms}void main() {{\n    o = {reads};\n}}\n"
    if judge(vertex, fragment)[1] != STAGE + 1:
        raise SystemExit("control: a 17-sampler fragment stage did not count 17: the check is blind")
    fragment = f"#version 150\nin vec2 uv;\nout vec4 o;\n{uniforms}void main() {{\n    o = texture(S0, uv);\n}}\n"
    if judge(vertex, fragment)[4] != STAGE + 1:
        raise SystemExit("control: 17 declared fragment samplers did not count 17 declared: the check is blind")


def main():
    print(f"{g.glGetString(g.GL_RENDERER).decode()}: MAX_TEXTURE_IMAGE_UNITS {g.glGetIntegerv(g.GL_MAX_TEXTURE_IMAGE_UNITS)}, "
          f"judged against {STAGE} per stage (active and declared), {COMBINED} combined")
    control()
    bad = []
    for folder in (shaders / "core", scene / "core", shaders / "program"):
        for setup in sorted(folder.glob("*.json")):
            name = f"{folder.name}/{setup.stem}"
            try:
                v, f, both, dv, df, names = judge(*stages_of(folder, setup.stem))
            except RuntimeError as err:
                print(f"FAIL {name}: does not link: {str(err).strip().splitlines()[0]}")
                bad.append(name)
                continue
            over = max(v, f, dv, df) > STAGE or both > COMBINED
            print(f"{'FAIL' if over else 'ok  '} {name}: fragment {f} (declared {df}), vertex {v} (declared {dv}), "
                  f"combined {both}: {', '.join(names)}")
            if over:
                bad.append(name)
    if bad:
        print(f"over the limits or not linking: {', '.join(bad)}")
    return 1 if bad else 0


sys.exit(main())
