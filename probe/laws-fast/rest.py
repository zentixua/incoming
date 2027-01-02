"""Copies laws-one's Solid and Quick with one door more: a rest state found before."""
import sys
src, out = sys.argv[1:]

def change(name, *pairs):
    s = open(f"{src}/{name}.java").read()
    for a, b in pairs:
        assert s.count(a) == 1, (name, a)
        s = s.replace(a, b)
    open(f"{out}/{name}.java", "w").write(s)

change("Solid",
       ("        } else work.deepen(2, true);", "        } else if (!BARE.get()) work.deepen(2, true);"),
       ("    static double strength = 1;", """    static double strength = 1;
    /** Nothing will be asked at rest: the coarser levels are not made. */
    static final ThreadLocal<Boolean> BARE = ThreadLocal.withInitial(() -> false);
    double[][] rest() {
        double[][] r = {q.clone(), new double[3 * m0()]};
        for (int k = 0; k < 3; k++) for (int e = 0; e < m0(); e++) r[1][k * m0() + e] = proven[k][e];
        return r;
    }
    void rest(double[][] r) {
        System.arraycopy(r[0], 0, q, 0, q.length);
        for (int k = 0; k < 3; k++) for (int e = 0; e < m0(); e++) proven[k][e] = (float) r[1][k * m0() + e];
    }
    private int m0() { return proven[0].length; }"""))
change("Quick",
       ("    Quick(Town t, List<int[]> at, double fine) {", "    Quick(Town t, List<int[]> at, double fine) { this(t, at, fine, null); }\n\n    Quick(Town t, List<int[]> at, double fine, double[][] rest) {"),
       ("        s = new Solid(t, sorted(at), 1);\n        s.solve(1e-7);\n        s.prove(MARGIN);", "        Solid.BARE.set(rest != null);\n        s = new Solid(t, sorted(at), 1);\n        Solid.BARE.set(false);\n        if (rest != null) s.rest(rest); else {\n        s.solve(1e-7);\n        s.prove(MARGIN); }"))
