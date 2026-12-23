#!/usr/bin/env python3
"""Vector registers of the matter engine's programs by AMD's offline compiler (tools/amd_shader_check.py), without a card.

    python3 tools/matter_lab/registers.py march march:NIGHT march:FRONT     a program, then its switches (NAME, NAME_1)
    python3 tools/matter_lab/registers.py --who march                       who is live at the fullest place, by definition and use
    python3 tools/matter_lab/registers.py --tree <checkout> march           of another checkout

A card holds a fixed number of registers: the more a ray keeps, the fewer rays it works on while others wait for textures. The compiler takes registers in blocks,
so `live`, about the most values alive at once in its code (by its text: a write under a mask counts as whole), says how far the next block is."""
import argparse
import re
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))
import amd_shader_check  # noqa: E402


def source(folder, name, switches):
    def expand(text):
        return re.sub(r"^#include (\w+)[^\n]*$", lambda m: expand((folder / f"{m[1]}.glsl").read_text()), text, flags=re.M)
    text = expand((folder / f"{name}.csh").read_text())
    at = text.index("\n", text.index("#version")) + 1
    return text[:at] + "".join(f"#define {s.replace('_', ' ')}\n" for s in switches) + text[at:]


def registers(text):
    found = set()
    for low, high, one in re.findall(r"\bv(?:\[(\d+):(\d+)\]|(\d+))\b", text):
        found |= {int(one)} if one else set(range(int(low), int(high) + 1))
    return found


def alive(isa):
    """Of each instruction: text, registers it writes and reads, those alive before it."""
    code, labels = [], {}
    for line in isa.split("\n"):
        line = line.split("//")[0].split(";")[0].strip()
        if m := re.match(r"^(\w+):$", line):
            labels[m[1]] = len(code)
        elif m := re.match(r"^((?:v|s|image|buffer|tbuffer|ds|flat|global|scratch)_[a-z_0-9]+)\s*(.*)$", line):
            op, args = m[1], m[2]
            first, *rest = re.split(r",\s*(?![^\[]*\])", args)
            reads_all = "store" in op or "atomic" in op or op.startswith(("v_cmp", "s_", "v_readfirst", "v_readlane"))
            writes, reads = (set(), registers(args)) if reads_all else (registers(first), registers(",".join(rest)))
            code.append((line, writes, reads | writes if "mac" in op else reads, op, args.strip()))
    live, changed = [set() for _ in range(len(code) + 1)], True
    while changed:
        changed = False
        for k in range(len(code) - 1, -1, -1):
            _, writes, reads, op, args = code[k]
            after = set() if op in ("s_endpgm", "s_branch") else set(live[k + 1])
            if op.startswith(("s_branch", "s_cbranch")) and args in labels:
                after |= live[labels[args]]
            now = (after - writes) | reads
            changed, live[k] = changed or now != live[k], now
    return code, live


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("programs", nargs="+")
    ap.add_argument("--tree", type=Path, default=ROOT)
    ap.add_argument("--who", action="store_true")
    a = ap.parse_args()
    glc, folder = amd_shader_check.glc(), a.tree / "mod/matter/src/main/resources/assets/matter/shaders"
    for program in a.programs:
        name, *switches = program.split(":")
        with tempfile.TemporaryDirectory(prefix="matter-registers-") as tmp:
            d = Path(tmp)
            (d / "s.comp").write_text(source(folder, name, switches))
            run = subprocess.run([str(glc), "-gfxip", amd_shader_check.ASIC.removeprefix("gfx"), "-set", f"in.comp.glsl={d / 's.comp'}", f"out.glslLog={d / 'log'}",
                                  f"out.comp.isaInfo={d / 'info'}", f"out.comp.isaText={d / 'isa'}"], cwd=d, capture_output=True, text=True)
            if not (d / "isa").exists():
                sys.exit(f"{program}: " + ((d / "log").read_text() if (d / "log").exists() else run.stdout + run.stderr)[-2000:])
            info = amd_shader_check.stats((d / "info").read_text())
            code, live = alive((d / "isa").read_text())
        at = max(range(len(code)), key=lambda k: len(live[k]))
        print(f"{program}: {info['vgpr']} registers, live {len(live[at])}, {info['code']} bytes, scratch {info['scratch']}")
        if a.who:
            print(f"  fullest at {at}: {code[at][0]}")
            for r in sorted(live[at]):
                made = [c[0][:70] for c in code[:at] if r in c[1]][-1:]
                used = [c[0][:70] for c in code[at:] if r in c[2]][:1]
                print(f"  v{r}: {(made or ['before a loop'])[0]}  ->  {(used or ['in the next round'])[0]}")


if __name__ == "__main__":
    main()
