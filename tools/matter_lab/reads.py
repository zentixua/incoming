#!/usr/bin/env python3
"""Shaders of the matter engine that count their texture reads, for `run.sh ahead`: tools/matter_lab/reads.py <folder>
Put the folder before the lab's class path (LAB_FIRST=<folder> run.sh ahead ...). Every texelFetch, textureLod and imageLoad of a call counts one; a pass is a file."""
import pathlib
import sys

src = pathlib.Path(__file__).resolve().parents[2] / "mod/matter/src/main/resources/assets/matter/shaders"
to = pathlib.Path(sys.argv[1]) / "assets/matter/shaders"
to.mkdir(parents=True, exist_ok=True)
HEAD = """
uint reads_ = 0u;
layout(std430, binding = 13) buffer Reads_ { uint count_[]; };
#define texelFetch(a, b, c) (reads_++, texelFetch(a, b, c))
#define textureLod(a, b, c) (reads_++, textureLod(a, b, c))
#define imageLoad(a, b) (reads_++, imageLoad(a, b))
"""
# two words a pass: the high one counts how often the low one began again
TAIL = """
void main() { counted_(); uint was = atomicAdd(count_[2 * PASS_], reads_); if (was + reads_ < was) atomicAdd(count_[2 * PASS_ + 1], 1u); }
"""
names = sorted(p.stem for p in src.glob("*.csh"))
for p in src.iterdir():
    t = p.read_text()
    if p.suffix == ".csh":
        lines = t.split("\n")
        if "#version" not in t:
            assert "#include common" in t, p
            lines = [l for l in lines if l.strip() != "#include common"]
            lines = [*(src / "common.glsl").read_text().rstrip("\n").split("\n"), *lines]
        i = next(k for k, l in enumerate(lines) if l.startswith("#version"))
        lines.insert(i + 1, HEAD + f"#ifdef FRONT\nconst int PASS_ = {len(names)};\n#else\nconst int PASS_ = {names.index(p.stem)};\n#endif")
        t = "\n".join(lines).replace("void main()", "void counted_()") + TAIL
    (to / p.name).write_text(t)
(to / "reads.txt").write_text("\n".join([*names, "front"]) + "\n")
