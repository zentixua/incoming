package ua.zentix.destruction.law;

import java.util.Arrays;

/** The door to {@link Stand} as it is: a building as it was found, what has gone from it since, what presses on it now; what goes. Nothing is kept. */
public final class Whole {
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    /** What pushes on a face of a block: 0 to 5 as {@link Break} has its ways, Pa and N·s. */
    public record Push(int block, int face, double peak, double blow) {}
    /** By block: 0 stands, 1 broken by a push, 2 has lost its hold. Speed in m/s of what is broken. */
    public record Answer(byte[] goes, double[] vx, double[] vy, double[] vz) {}

    private Whole() {}

    /**
     * @param found the world with the building as it was found; what is solid there and not among its blocks is ground
     * @param gone  what has gone since, by block
     * @param taken what goes now by another law
     */
    public static Answer ask(Cells found, int[] x, int[] y, int[] z, boolean[] gone, boolean[] taken, Iterable<Push> pushes) {
        int n = x.length;
        Stand s = new Stand(found, x, y, z);
        for (int i = 0; i < n; i++) if (gone[i]) s.here[i] = false;
        Cells now = (a, b, c) -> { int i = s.at(a, b, c); return i >= 0 && !s.here[i] ? Stuff.AIR : found.at(a, b, c); };
        boolean[] broken = new boolean[n];
        double[][] v = new double[3][n];
        Stand.Push px = new Stand.Push(n, true, true), pz = new Stand.Push(n, false, true);
        for (Push p : pushes) {
            int i = p.block, way = p.face ^ 1;
            if (gone[i]) continue;
            long a = Break.press(now, x[i], y[i], z[i], p.peak, p.blow, way);
            double bears = 1;
            if (Break.breaks(a)) { broken[i] = true; bears = Blast.bore(now, x[i], y[i], z[i], p.peak, p.blow, way); for (int k = 0; k < 3; k++) v[k][i] += D[way][k] * Break.speed(a); }
            if (way / 2 == 1) continue;
            Stand.Push to = way < 2 ? px : pz;
            int sign = (way & 1) == 0 ? 1 : -1;
            to.force[i] += sign * Math.round(p.peak * bears);
            to.blow[i] += sign * Math.round(p.blow * bears);
        }
        boolean any = false;
        for (int i = 0; i < n; i++) if (taken[i]) { s.here[i] = false; any = true; }
        if (any) s.settle();
        boolean[] was = s.here.clone();
        for (int i = 0; i < n; i++) broken[i] &= was[i];
        s.blow(broken, px, pz);
        byte[] goes = new byte[n];
        for (int i = 0; i < n; i++) goes[i] = (byte) (s.here[i] || gone[i] || taken[i] ? 0 : broken[i] ? 1 : 2);
        for (int k = 0; k < 3; k++) for (int i = 0; i < n; i++) if (goes[i] != 1) v[k][i] = 0;
        return new Answer(goes, v[0], v[1], v[2]);
    }
}
