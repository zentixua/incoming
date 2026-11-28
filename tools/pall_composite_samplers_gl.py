# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""The pall composite's fragment samplers against GL's guaranteed per-stage limit (independent review of #824, round 1):

    uv run tools/pall_composite_samplers_gl.py [checkout]

GL 3.2 guarantees MAX_TEXTURE_IMAGE_UNITS >= 16 for the fragment stage (macOS reports exactly 16 on every GPU). A program
whose fragment stage uses more active samplers than the implementation's limit fails to link or validate there, and the
composite draws nothing. Exit 1 when fx_pall_composite's active samplers exceed 16; prints each sampler and the units the
Java side binds it to (PallPass, OpenAir, SmokePass, SceneDepth, NukeBallSurface)."""
from pathlib import Path
import sys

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
program = namespace["link"]("fx_pall_composite")
SAMPLER_TYPES = {g.GL_SAMPLER_2D: "sampler2D", g.GL_SAMPLER_3D: "sampler3D", g.GL_SAMPLER_2D_ARRAY: "sampler2DArray"}
count = g.glGetProgramiv(program, g.GL_ACTIVE_UNIFORMS)
samplers = []
for i in range(count):
    name, size, kind = g.glGetActiveUniform(program, i)
    if kind in SAMPLER_TYPES:
        samplers.append((name.decode() if isinstance(name, bytes) else name, SAMPLER_TYPES[kind]))
limit = g.glGetIntegerv(g.GL_MAX_TEXTURE_IMAGE_UNITS)
print(f"{g.glGetString(g.GL_RENDERER).decode()}: MAX_TEXTURE_IMAGE_UNITS {limit}")
for name, kind in sorted(samplers):
    print(f"  {kind:10s} {name}")
print(f"fx_pall_composite: {len(samplers)} active fragment samplers (GL 3.2 guarantee: 16)")
sys.exit(1 if len(samplers) > 16 else 0)
