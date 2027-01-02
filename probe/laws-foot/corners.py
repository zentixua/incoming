#!/usr/bin/env python3
"""laws-wind-2's rule 9, a wall leans on its corners, laid over the law as it stands: ./corners.py <out folder> [Stand.java]. Writes Stand.java and Break.java there, for STAND= and BREAK= of run.sh. Rule as kept back in #1754 (probe/laws-wind, f7405a0), nothing changed in it."""
import subprocess, sys, pathlib, re
here = pathlib.Path(__file__).resolve().parent
out = pathlib.Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True)
laws = here.parent / 'laws-solid-c/java'
old = subprocess.run(['git', 'show', 'f7405a0a86c5ff6512d74dc9ace459686df39aa1:probe/laws-wind/java/Stand.java'], cwd=here, capture_output=True, text=True, check=True).stdout
rule = old[old.index('    /**\n     * What a plate bore until it broke what holds it'):old.index('    int lost() {')]
s = pathlib.Path(sys.argv[2] if len(sys.argv) > 2 else laws / 'Stand.java').read_text()
asked = '        for (int i = 0; i < n; i++) if (broken[i]) here[i] = fell[i] = false;\n'
assert s.count(asked) == 1 and s.count('    int lost() {') == 1
s = s.replace(asked, asked + '        leans(broken, by);\n').replace('    int lost() {', rule + '    int lost() {')
(out / 'Stand.java').write_text(s)
b = (laws / 'Break.java').read_text()
head = 'private static int reach(Cells cells, int x, int y, int z, int d, int way, int layers, Stuff s, double own) {\n'
assert b.count(head) == 1
b = b.replace(head, '''private static int reach(Cells cells, int x, int y, int z, int d, int way, int layers, Stuff s, double own) { return reach(cells, x, y, z, d, way, layers, s, own, null); }
    static int holds(Cells cells, int x, int y, int z, int d, int way, int[] bent) { Stuff s = cells.at(x, y, z); return s.plate() ? reach(cells, x, y, z, d, way, 1, s, s.bend() * s.thickness() * s.thickness(), bent) : -1; }
    private static int reach(Cells cells, int x, int y, int z, int d, int way, int layers, Stuff s, double own, int[] bent) {
''')
loop = '        for (int k = 1; k <= SPAN; k++) {\n            int cx = x + DX[d] * k + nx * up'
assert b.count(loop) == 1
b = b.replace(loop, loop.replace('{\n', '{\n            if (bent != null) bent[0] = up;\n', 1))
assert b.count('                        up += slope;\n') == 1
b = b.replace('                        up += slope;\n', '                        up += slope;\n                        if (bent != null) bent[0] = up;\n')
(out / 'Break.java').write_text(b)
