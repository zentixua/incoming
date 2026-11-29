# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""Every shipped shader program's samplers against GL's guaranteed texture-unit limits:

    uv run tools/shader_samplers_gl.py [checkout]

GL 3.2 guarantees 16 texture units for the fragment stage (MAX_TEXTURE_IMAGE_UNITS), 16 for the vertex stage and 48 for
both together; macOS reports exactly 16 per stage on every GPU. A program whose stage uses more active samplers than the
implementation's limit fails to link there, and Minecraft's shader loader then stops resource loading. The limits are
per stage: a program may use more samplers than 16 in all when its stages split them.

Links every core program (shaders/core/*.json) and every post program (shaders/program/*.json) on Mesa llvmpipe
through see_through_gl.py's harness, then each stage beside a stub of the other that keeps all its inputs live, and
counts the active sampler uniforms the linker keeps in each stage (an array counts its active elements; `both` counts a
sampler used in both stages once, as one unit). A 17-sampler control checks the counter itself. Exit 1 when a stage
exceeds 16, both together exceed 48, or a program fails to link."""
from pathlib import Path
import json
import re
import sys

LIMIT = 16      # GL 3.2's guaranteed fragment and vertex units; macOS reports exactly 16
COMBINED = 48   # GL 3.2's guaranteed MAX_COMBINED_TEXTURE_IMAGE_UNITS (units in both stages together)

root = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path(__file__).resolve().parents[1]
harness = root / "tools/see_through_gl.py"
if not harness.exists():
    harness = Path(__file__).resolve().parent / "see_through_gl.py"
namespace = {"__file__": str(root / "tools/see_through_gl.py")}
source = harness.read_text().split("\ncontext()\n", 1)[0]
source = source.replace('"3.3"', '"3.2"').replace("0x30FB, 3", "0x30FB, 2")
exec(compile(source, str(harness), "exec"), namespace)
g = namespace["g"]
namespace["context"]()
expand = namespace["expand"]
shaders = root / "mod/src/main/resources/assets/incoming/shaders"
VANILLA_POST_VERTEX = """#version 150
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


def compile_stage(text, kind):
    shader = g.glCreateShader(kind)
    g.glShaderSource(shader, text)
    g.glCompileShader(shader)
    if not g.glGetShaderiv(shader, g.GL_COMPILE_STATUS):
        raise RuntimeError(g.glGetShaderInfoLog(shader).decode(errors="replace"))
    return shader


VARYING = re.compile(r"^\s*((?:flat|smooth|noperspective)\s+)?(in|out)\s+(\w+)\s+(\w+)\s*;", re.M)


def scalar(kind, name):
    """One float out of a varying of any type, so the stub keeps every input alive."""
    if kind.startswith("mat"):
        return f"{name}[0][0]"
    if kind[:-1] in ("vec", "ivec", "uvec", "bvec"):
        return f"float({name}.x)"
    return f"float({name})"


def stub_vertex(fragment):
    """A vertex stage writing every input the fragment stage reads from a non-constant attribute (a constant would let the
compiler fold the fragment stage's samplers away), so the fragment stage links alone."""
    lines, body = ["#version 150", "in vec4 Position;"], []
    for qualifier, way, kind, name in VARYING.findall(fragment):
        if way == "in":
            lines.append(f"{qualifier or ''}out {kind} {name};")
            body.append(f"    {name} = {kind}({'Position.x' if not kind.startswith('i') and not kind.startswith('u') else 'int(Position.x)'});")
    return "\n".join(lines + ["void main() {", "    gl_Position = Position;", *body, "}"]) + "\n"


def stub_fragment(vertex):
    """A fragment stage reading every output of the vertex stage, so the vertex stage keeps all its work."""
    lines, used = ["#version 150", "out vec4 fragColor;"], []
    for qualifier, way, kind, name in VARYING.findall(vertex):
        if way == "out":
            lines.append(f"{qualifier or ''}in {kind} {name};")
            used.append(scalar(kind, name))
    return "\n".join(lines + ["void main() {", f"    fragColor = vec4({' + '.join(used) or '0.0'});", "}"]) + "\n"


def link(vertex, fragment):
    program = g.glCreateProgram()
    for text, kind in ((vertex, g.GL_VERTEX_SHADER), (fragment, g.GL_FRAGMENT_SHADER)):
        g.glAttachShader(program, compile_stage(text, kind))
    g.glLinkProgram(program)
    if not g.glGetProgramiv(program, g.GL_LINK_STATUS):
        raise RuntimeError(g.glGetProgramInfoLog(program).decode(errors="replace"))
    return program


def stages_of(folder, name):
    """(vertex, fragment) sources of a program, includes expanded."""
    setup = json.loads((folder / (name + ".json")).read_text())
    vfile = folder / (setup["vertex"].split(":")[-1] + ".vsh")
    vertex = vfile.read_text() if vfile.exists() else VANILLA_POST_VERTEX   # post programs use vanilla's vertex stage
    fragment = (folder / (setup["fragment"].split(":")[-1] + ".fsh")).read_text()
    def vanilla(text):
        def include(match):
            if match[1] not in VANILLA_INCLUDES:
                raise RuntimeError(f"vanilla include {match[1]} has no stand-in in shader_samplers_gl.py")
            return VANILLA_INCLUDES[match[1]]
        return re.sub(r"^\s*#moj_import\s+<([\w./]+)>", include, expand(text), flags=re.M)

    return vanilla(vertex), vanilla(fragment)


def samplers(program):
    out = []
    for i in range(g.glGetProgramiv(program, g.GL_ACTIVE_UNIFORMS)):
        name, size, kind = g.glGetActiveUniform(program, i)
        if kind in SAMPLERS:
            out.append((name.decode() if isinstance(name, bytes) else name, int(size)))
    return out


def per_stage(vertex, fragment):
    """Active samplers of each stage: the whole program must link, then each stage beside a stub of the other."""
    link(vertex, fragment)
    return samplers(link(vertex, stub_fragment(vertex))), samplers(link(stub_vertex(fragment), fragment))


def control():
    """The counter itself: a fragment stage reading 17 samplers through stub inputs must count 17, or the check is blind."""
    names = [f"S{i}" for i in range(LIMIT + 1)]
    fragment = ("#version 150\nin vec2 uv;\nout vec4 fragColor;\n" + "".join(f"uniform sampler2D {n};\n" for n in names)
                + "void main() {\n    fragColor = " + " + ".join(f"texture({n}, uv)" for n in names) + ";\n}\n")
    _, fs = per_stage(stub_vertex(fragment), fragment)
    if sum(size for _, size in fs) != LIMIT + 1:
        raise SystemExit(f"control: {len(fs)} of {LIMIT + 1} samplers counted, the check cannot see an excess")


def main():
    limit = g.glGetIntegerv(g.GL_MAX_TEXTURE_IMAGE_UNITS)
    print(f"{g.glGetString(g.GL_RENDERER).decode()}: MAX_TEXTURE_IMAGE_UNITS {limit}, judged against {LIMIT} per stage, "
          f"{COMBINED} combined")
    control()
    bad = []
    for folder in (shaders / "core", shaders / "program"):
        for setup in sorted(folder.glob("*.json")):
            name = f"{folder.name}/{setup.stem}"
            try:
                vs, fs = per_stage(*stages_of(folder, setup.stem))
            except RuntimeError as err:
                print(f"FAIL {name}: does not link: {str(err).strip().splitlines()[0]}")
                bad.append(name)
                continue
            counts = [sum(size for _, size in found) for found in (vs, fs)]
            both = sum(size for _, size in dict(vs + fs).items())
            over = max(counts) > LIMIT or both > COMBINED
            print(f"{'FAIL' if over else 'ok  '} {name}: fragment {counts[1]}, vertex {counts[0]}, both {both}: "
                  + ", ".join(f"{n}[{s}]" if s > 1 else n for n, s in sorted(fs)))
            if over:
                bad.append(name)
    if bad:
        print(f"over {LIMIT} samplers or not linking: {', '.join(bad)}")
    return 1 if bad else 0


sys.exit(main())
