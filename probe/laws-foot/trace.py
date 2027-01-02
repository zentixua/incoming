#!/usr/bin/env python3
"""./trace.py <in Stand.java> <out>: the same law that prints each foot that fails (-Dtrace=true): its height, its blocks, by what, and what goes."""
import sys
s = open(sys.argv[1]).read()
a = '                    bad = mark(bad, ++c, i);\n'
assert s.count(a) == 1
s = s.replace(a, '''                    if (Boolean.getBoolean("trace")) System.out.printf(java.util.Locale.ROOT, "    foot at %d of %d posts (x %d..%d z %d..%d), %.0f kg: lean %.2f (as found %.2f; x %.0f z %.0f kNm) tight %.3f side %.2f push %s%n", l + y0, many[i], lx[i] + x0, hx[i] + x0, lz[i] + z0, hz[i] + z0, (double) m[i], lean, was[i], leansX / 1e3, leansZ / 1e3, tight, side, push == null ? "none" : (push.alongX ? "x " : "z ") + Math.round(f[i] * scale / 1e3) + " kN of " + Math.round(rack[i] / 1e3) + (b == null ? "" : ", " + Math.round(b[i] / 1e3) + " kNs"));
''' + a)
a = '                if (note) {\n                    for (int e = from;'
assert s.count(a) == 1
s = s.replace(a, '''                if (Boolean.getBoolean("trace") && b != null && f[i] != 0) System.out.printf(java.util.Locale.ROOT, "      %s height %d, %d posts, %.0f kg: %.0f kN, %.0f kNs; folds at %.0f kN, side %.3f%n", push.alongX ? "x" : "z", l + y0, many[i], (double) m[i], f[i] * scale / 1e3, b[i] * scale / 1e3, rack[i] / 1e3, side);
''' + a)
a = '        pick = q;\n        return t;\n'
assert s.count(a) == 1
s = s.replace(a, '        if (Boolean.getBoolean("trace")) System.out.println("    takes " + t);\n' + a)
a = '            if (!foot || joints() == 0'
s = s.replace(a, '            if (Boolean.getBoolean("trace")) System.out.println("    left " + (n - lost()));\n' + a)
open(sys.argv[2], 'w').write(s)
