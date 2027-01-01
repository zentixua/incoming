package ua.zentix.destruction.law;

import java.util.*;

/** The one question: whose is this point? The smallest land that holds it has it; the world, last, holds all. */
final class Space {
    final Land[] of;
    /** Where a land's cells begin in one count of all. */
    final int[] base;
    final int cells;
    Stance[] at;
    private double[] reach;

    Space(Land... lands) {
        of = lands.clone();
        Arrays.sort(of, Comparator.<Land>comparingInt(l -> l.craft ? 0 : 1).thenComparingInt(Land::size));
        base = new int[of.length + 1];
        for (int i = 0; i < of.length; i++) base[i + 1] = base[i] + of[i].holds.length;
        cells = base[of.length];
        at = new Stance[of.length];
        for (int i = 0; i < of.length; i++) at[i] = of[i].pose;
        reach = new double[of.length];
    }

    Space as(double t) { Space s = new Space(of); for (int i = 0; i < of.length; i++) s.at[i] = of[i].pose.later(t); return s; }

    /** The cell (in one count of all) whose the point is, or -1. A wall is there whoever else holds the place; what is open is the smallest land's that holds it. */
    int whose(double x, double y, double z, double[] o) {
        int open = -1;
        for (int l = 0; l < of.length; l++) {
            int c = cell(l, x, y, z, o);
            if (c < 0) continue;
            if (of[l].wall(c)) return base[l] + c;
            if (open < 0) open = base[l] + c;
        }
        return open;
    }
    private int cell(int l, double x, double y, double z, double[] o) {
        Land a = of[l];
        at[l].own(x, y, z, o);
        // to a ten-millionth of a block, or a turned scene asks its neighbour
        int c = a.cell((int) Math.floor(o[0] + 1e-7), (int) Math.floor(o[1] + 1e-7), (int) Math.floor(o[2] + 1e-7));
        return c >= 0 && a.holds[c] ? c : -1;
    }
    /** Whether a place in a land's open block is its own: no wall of another stands there and no smaller one holds it. */
    boolean mine(double x, double y, double z, int l, double[] o) {
        for (int k = 0; k < of.length; k++) if (k != l) { int c = cell(k, x, y, z, o); if (c >= 0 && (k < l || of[k].wall(c))) return false; }
        return true;
    }
    int land(int cell) { int l = 0; while (cell >= base[l + 1]) l++; return l; }
    boolean wall(int cell) { int l = land(cell); return of[l].wall(cell - base[l]); }

    /** Whether another land has a say near a cell of l: a smaller one's box, or a wall of a larger one. */
    boolean near(int l, double wx, double wy, double wz, double[] o) {
        for (int k = 0; k < of.length; k++) {
            if (k == l) continue;
            Land a = of[k];
            at[k].own(wx, wy, wz, o);
            if (o[0] < a.x0 - .9 || o[1] < a.y0 - .9 || o[2] < a.z0 - .9 || o[0] > a.x0 + a.nx + .9 || o[1] > a.y0 + a.ny + .9 || o[2] > a.z0 + a.nz + .9) continue;
            if (k < l) return true;
            int x = (int) Math.floor(o[0]), y = (int) Math.floor(o[1]), z = (int) Math.floor(o[2]);
            for (int i = 0; i < 27; i++) { int c = a.cell(x + i % 3 - 1, y + i / 3 % 3 - 1, z + i / 9 - 1); if (c >= 0 && a.wall(c)) return true; }
        }
        return false;
    }
}
