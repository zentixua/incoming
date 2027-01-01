package ua.zentix.destruction.law;

import java.util.*;

/** The one question: whose is this point? The smallest land that holds it has it; the world, last, holds all. */
final class Space {
    final Land[] of;
    /** Where a land's cells begin in one count of all. */
    final int[] base;
    final int cells;
    Pose[] at;
    private double[] reach;

    Space(Land... lands) {
        of = lands.clone();
        Arrays.sort(of, Comparator.<Land>comparingInt(l -> l.craft ? 0 : 1).thenComparingInt(Land::size));
        base = new int[of.length + 1];
        for (int i = 0; i < of.length; i++) base[i + 1] = base[i] + of[i].holds.length;
        cells = base[of.length];
        at = new Pose[of.length];
        for (int i = 0; i < of.length; i++) at[i] = of[i].pose;
        reach = new double[of.length];
    }

    Space as(double t) { Space s = new Space(of); for (int i = 0; i < of.length; i++) s.at[i] = of[i].pose.later(t); return s; }

    /** Of the lands before {@code upTo}: the cell (in one count of all) the point lies in, or -1. */
    int whose(double x, double y, double z, int upTo, double[] o) {
        for (int l = 0; l < upTo; l++) {
            Land a = of[l];
            at[l].own(x, y, z, o);
            // to a millionth of a block, or a turned scene asks its neighbour
            int c = a.cell((int) Math.floor(o[0] + 1e-7), (int) Math.floor(o[1] + 1e-7), (int) Math.floor(o[2] + 1e-7));
            if (c >= 0 && a.holds[c]) return base[l] + c;
        }
        return -1;
    }
    int whose(double x, double y, double z, double[] o) { return whose(x, y, z, of.length, o); }
    int land(int cell) { int l = 0; while (cell >= base[l + 1]) l++; return l; }
    boolean wall(int cell) { int l = land(cell); return of[l].wall(cell - base[l]); }

    /** Lands before l whose box comes near a cell of l. */
    boolean near(int l, double wx, double wy, double wz, double[] o) {
        for (int k = 0; k < l; k++) {
            Land a = of[k];
            at[k].own(wx, wy, wz, o);
            if (o[0] > a.x0 - .9 && o[1] > a.y0 - .9 && o[2] > a.z0 - .9 && o[0] < a.x0 + a.nx + .9 && o[1] < a.y0 + a.ny + .9 && o[2] < a.z0 + a.nz + .9) return true;
        }
        return false;
    }
}
