#!/bin/sh
# ./timers.sh <kg>: a house by its parts, ms of a thread, warm: a copy of the law with a clock round each.
H=$(cd "$(dirname "$0")" && pwd); W=${TMPDIR:-/tmp}/laws-quick-timed; rm -rf $W; mkdir -p $W; cp -r $H/../laws-lead/twenty $H/../laws-lead/joined $H/../laws-lead/laws $W/
python3 - $W/joined/Blown.java <<'P'
import sys,re
p=sys.argv[1]; s=open(p).read()
s=s.replace("    boolean on(double until) {","    static final java.util.concurrent.atomic.AtomicLongArray T = new java.util.concurrent.atomic.AtomicLongArray(16);\n    static void t(int i, long z) { T.addAndGet(i, System.nanoTime() - z); }\n    boolean on(double until) { long z = System.nanoTime(); try { return on1(until); } finally { t(1, z); } }\n    private boolean on1(double until) {")
s=s.replace("air.on(h);\n            }","long z9 = System.nanoTime(); boolean big = !air.rooms().equals(\"none\"); air.on(h); t(big ? 3 : 2, z9);\n            }")
s=s.replace("                long a = plates[o].press(","                long z9 = System.nanoTime(); long a = plates[o].press(",1).replace("under[o] = most[o];\n","under[o] = most[o];\n",1)
s=s.replace("press(top[q], got[q]);","press(top[q], got[q]); t(4, z9);",1)
s=s.replace("            strikes(now + h);","            long z8 = System.nanoTime(); strikes(now + h); t(5, z8);")
s=s.replace("            bare = roof","            bare = roof").replace("        bare = roof ? Bare.of(kg, c[1] - lift, fine) : null;","        long z7 = System.nanoTime(); bare = roof ? Bare.of(kg, c[1] - lift, fine) : null; t(6, z7);")
s=s.replace("    List<Gone> answer() {","    List<Gone> answer() { long z = System.nanoTime(); try { return answer1(); } finally { t(7, z); } }\n    private List<Gone> answer1() {")
s=s.replace("        double[] when = falls();","        long z9 = System.nanoTime(); double[] when = falls(); t(8, z9);")
s=s.replace("    static Blown begin(Cells world, List<int[]> blocks, int x, int y, int z, double kg) { return new","    static Blown begin(Cells world, List<int[]> blocks, int x, int y, int z, double kg) { long z0 = System.nanoTime(); try { return begin1(world, blocks, x, y, z, kg); } finally { t(0, z0); } }\n    static Blown begin1(Cells world, List<int[]> blocks, int x, int y, int z, double kg) { return new")
s=s.replace('if (plates[o] == null) plates[o] = Break.plate(','if (plates[o] == null) { long z3 = System.nanoTime(); plates[o] = Break.plate(').replace('o - 6 * i ^ 1);\n                long','o - 6 * i ^ 1); t(12, z3); T.addAndGet(13, 1000000); }\n                T.addAndGet(14, 1000000); long')
s=s.replace('            int gone = bears','            T.addAndGet(15, 1000000); int gone = bears')
s=s.replace('top = presses(h);','top; { long z6 = System.nanoTime(); top = presses(h); t(mid(h) ? 10 : 9, z6); }').replace('int gone = bears(h);','long z5 = System.nanoTime(); int gone = bears(h); t(11, z5);').replace('    private double presses(','    private boolean mid(double h) { return now + h / 2 >= loud; }\n    private double presses(')
open(p,'w').write(s)
P
cat > $W/joined/Timed.java <<'P'
package ua.zentix.destruction.law;
import java.util.*;
final class Timed { public static void main(String[] a) throws Exception { int n = 40; for (int r = 0; r < 2; r++) { for (int i = 0; i < 16; i++) Blown.T.set(i, 0); Houses.main(new String[]{"" + n, "3", a[0], "new", r == 0 ? "4" : "0", r == 0 ? "0" : "4"}); }
String[] w = {"begin", "on", "fine air", "large cells", "Break.press", "strikes", "bare (in begin)", "answer", "falls (in answer)", "presses early", "presses late", "bears (with Break)", "plates", "plates made", "asked", "steps"}; for (int i = 0; i < w.length; i++) System.out.printf("%s %.1f | ", w[i], Blown.T.get(i) / 1e6 / n / 4); System.out.println(); } }
P
LAW=$W OUT=$W/out OPT="$OPT" $H/run.sh Timed $1 | tail -2
