package ua.zentix.destruction.law;

import java.util.*;

/**
 * What a steady wind does to the air at a building, as shares of its own pressure (half the density times speed squared): every cell of air beside it has one pressure, and a face has that of the cell it looks into. Three sentences for
 * the open: what stands before a wall is piled up; what lies close behind anything is sucked; what runs along a face is sucked, most where it has just come round an edge. One for a room: as much comes in as goes out by its openings (orifices in
 * a row, as CONTAM and the building codes have it); a shut one breathes by its seams.
 */
final class Gusts {
    /** Of EN 1991-1-4, 7.2.2 and 7.2.3, large faces: front, back, along a wall or a roof, and its first strip, a fifth as wide as the building is high or wide: two blocks here (est.). */
    static final double FRONT = .8, BACK = -.5, ALONG = -.7, EDGE = -1.2;
    private static final int STRIP = 2;
    /** Of each square metre of wall this much is seam (est.): it decides only where nothing else is open. */
    private static final double SEAM = .001;

    /** For each face of each block, by 6 i + k: the share there; NaN where it looks into no air. */
    final double[] face;
    /** What is left on both sides together: N for each Pa, by block. */
    final double[] fx, fy, fz;
    private final Stand s;
    private final double[] at;
    private final int[] room;

    /** The way the wind goes, a unit in the plane. */
    Gusts(Stand s, double wx, double wz) {
        this.s = s;
        int w = s.w, h = s.h, d = s.d, all = w * h * d;
        boolean[] solid = new boolean[all], body = new boolean[all];
        for (int y = 0; y < h; y++) for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            int c = x + w * z + s.dy * y, i = s.grid[c];
            if (i >= 0) { solid[c] = s.here[i] && s.stuff[i].solid(); body[c] = s.here[i] && s.stuff[i].form() != Stuff.Form.LOOSE && !s.ground[i]; }
            else solid[c] = s.outside(c, x, y, z);
        }
        int[] on = {1, -1, s.dy, -s.dy, s.dz, -s.dz};
        // whether anything stands that way: 0 to 3 the sides, 4 above
        boolean[][] shut = new boolean[5][all];
        for (int k = 0; k < 5; k++) {
            int o = k == 0 ? 1 : k == 1 ? -1 : k == 2 ? s.dz : k == 3 ? -s.dz : s.dy;
            for (int q = 0; q < all; q++) { int c = o > 0 ? all - 1 - q : q; if (edge(c, k)) continue; shut[k][c] = solid[c + o] || body[c + o] || shut[k][c + o]; }
        }
        room = new int[all];
        for (int c = 0; c < all; c++) room[c] = !solid[c] && shut[4][c] && (shut[0][c] ? 1 : 0) + (shut[1][c] ? 1 : 0) + (shut[2][c] ? 1 : 0) + (shut[3][c] ? 1 : 0) >= 2 ? -1 : 0;
        at = new double[all];
        double ax = wx * wx, az = wz * wz;
        for (int c = 0; c < all; c++) if (!solid[c] && room[c] == 0) at[c] = (ax > 1e-9 ? ax * open(c, wx > 0 ? 0 : 1, solid, body, shut) : 0) + (az > 1e-9 ? az * open(c, wz > 0 ? 2 : 3, solid, body, shut) : 0);
        int[] q = new int[all];
        int rooms = 0;
        for (int r = 0; r < all; r++) if (room[r] == -1) {
            int t = 1;
            q[0] = r;
            room[r] = ++rooms;
            // how much is open to what share: added up by share, so that no order of cells matters
            TreeMap<Double, int[]> by = new TreeMap<>();
            for (int k = 0; k < t; k++) for (int o = 0; o < 6; o++) {
                if (edge(q[k], SIDE[o])) continue;
                int c = q[k] + on[o];
                if (!solid[c]) { if (room[c] == -1) { room[c] = rooms; q[t++] = c; } else if (room[c] == 0) by.computeIfAbsent(at[c], g -> new int[2])[0]++; continue; }
                for (int deep = 1; deep < Plates.DEEP && solid[c] && !edge(c, SIDE[o]); deep++) c += on[o];
                if (!solid[c] && room[c] == 0) by.computeIfAbsent(at[c], g -> new int[2])[1]++;
            }
            double lo = -3, hi = 3;
            for (int k = 0; k < 40 && !by.isEmpty(); k++) {
                double m = (lo + hi) / 2, in = 0;
                for (var e : by.entrySet()) { double p = e.getKey() - m; in += Math.signum(p) * Math.sqrt(Math.abs(p)) * (e.getValue()[0] + SEAM * e.getValue()[1]); }
                if (in > 0) lo = m; else hi = m;
            }
            double p = by.isEmpty() ? 0 : Math.rint((lo + hi) / 2 * 1e6) / 1e6;
            for (int k = 0; k < t; k++) at[q[k]] = p;
        }
        face = new double[6 * s.n];
        fx = new double[s.n]; fy = new double[s.n]; fz = new double[s.n];
        for (int i = 0; i < s.n; i++) for (int k = 0; k < 6; k++) {
            int c = s.cell[i] + on[k];
            face[6 * i + k] = !s.here[i] || solid[c] ? Double.NaN : at[c];
            if (s.here[i] && !solid[c] && s.stuff[i].form() != Stuff.Form.LOOSE) { double f = (k & 1) == 0 ? -at[c] : at[c]; if (k < 2) fx[i] += f; else if (k < 4) fy[i] += f; else fz[i] += f; }
        }
    }

    private boolean edge(int c, int k) {
        int x = c % s.w, z = c / s.w % s.d, y = c / s.dy;
        return k == 0 ? x == s.w - 1 : k == 1 ? x == 0 : k == 2 ? z == s.d - 1 : k == 3 ? z == 0 : k == 4 ? y == s.h - 1 : y == 0;
    }
    /** The six faces as sides of {@link #edge}. */
    private static final int[] SIDE = {0, 1, 4, 5, 2, 3};

    /** {@code to}: the side the wind goes to. */
    private double open(int c, int to, boolean[] solid, boolean[] body, boolean[][] shut) {
        int o = to < 2 ? to == 0 ? 1 : -1 : to == 2 ? s.dz : -s.dz, across = to < 2 ? s.dz : 1;
        if (shut[to ^ 1][c] && lee(c, to, o, across, solid, body)) return BACK;
        if (!edge(c, to) && (solid[c + o] || body[c + o])) return FRONT;
        int k = 0;
        for (int a = c; k < STRIP && !edge(a, to ^ 1); a -= o, k++) if (!beside(a, across, body)) return k == 0 ? 0 : EDGE;
        return k < STRIP ? EDGE : ALONG;
    }

    /** What stands upwind shelters as far as three times its own height or width, whichever is less (the wake behind a block closes after two to five of them; est.). */
    private boolean lee(int c, int to, int o, int across, boolean[] solid, boolean[] body) {
        int far = 1, a = c - o;
        while (!solid[a] && !body[a]) { a -= o; far++; }
        if (far <= WAKE) return true;
        int wide = 1, high = 1, most = (far + WAKE - 1) / WAKE, l = across == 1 ? 1 : 3, r = across == 1 ? 0 : 2;
        for (int b = a; wide < most && !edge(b, l) && (solid[b - across] || body[b - across]); b -= across) wide++;
        for (int b = a; wide < most && !edge(b, r) && (solid[b + across] || body[b + across]); b += across) wide++;
        for (int b = a; high < most && !edge(b, 5) && (solid[b - s.dy] || body[b - s.dy]); b -= s.dy) high++;
        for (int b = a; high < most && !edge(b, 4) && (solid[b + s.dy] || body[b + s.dy]); b += s.dy) high++;
        return Math.min(wide, high) >= most;
    }
    private static final int WAKE = 3;

    private boolean beside(int c, int across, boolean[] body) {
        int all = body.length;
        return c + across < all && body[c + across] || c - across >= 0 && body[c - across] || c + s.dy < all && body[c + s.dy] || c - s.dy >= 0 && body[c - s.dy];
    }

    /** The share this block is pushed with from its side {@code k}, that on the far side of what stands behind it taken off; NaN: no air on one of the two, or nobody knows. */
    double net(int i, int k) {
        double near = face[6 * i + k];
        if (Double.isNaN(near)) return near;
        int o = k == 0 ? -1 : k == 1 ? 1 : k == 2 ? -s.dy : k == 3 ? s.dy : k == 4 ? -s.dz : s.dz, c = s.cell[i];
        for (int deep = 1; deep <= Plates.DEEP; deep++) {
            int j = s.grid[c];
            if (j < 0) return Double.NaN;
            if (!Double.isNaN(face[6 * j + (k ^ 1)])) return near - face[6 * j + (k ^ 1)];
            c += o;
            if (c < 0 || c >= s.grid.length || s.grid[c] < 0 || !s.here[s.grid[c]]) return Double.NaN;
        }
        return Double.NaN;
    }
}
