package ua.zentix.destruction.law;

import java.util.*;

/** One frame: everything drawn into one even grid of cells h wide, each air or wall by what its middle lies in. The same {@link Air}. */
final class Fine {
    final Air air;
    final int nx, ny, nz;
    final double h, x0, y0, z0;
    final int[] piece;
    /** Cell of all lands that a cell's middle lies in, -1 past them. */
    final int[] who;

    /** The grid's own axes: the world's, or those of the hull, and then it is the hangar that is drawn in steps. */
    final Stance axes;

    Fine(Space s, double h, double p0, double rho0, double[] source) { this(s, h, p0, rho0, source, Stance.still()); }
    Fine(Space s, double h, double p0, double rho0, double[] source, Stance axes) {
        Land w = s.of[s.of.length - 1];
        this.h = h;
        this.axes = axes;
        double[] lo = {1e9, 1e9, 1e9}, hi = {-1e9, -1e9, -1e9}, t = new double[3];
        for (int i = 0; i < 8; i++) { axes.own(w.x0 + (i & 1) * w.nx, w.y0 + (i >> 1 & 1) * w.ny, w.z0 + (i >> 2) * w.nz, t); for (int k = 0; k < 3; k++) { lo[k] = Math.min(lo[k], Math.floor(t[k] + 1e-6)); hi[k] = Math.max(hi[k], Math.ceil(t[k] - 1e-6)); } }
        x0 = lo[0]; y0 = lo[1]; z0 = lo[2];
        nx = (int) Math.round((hi[0] - lo[0]) / h); ny = (int) Math.round((hi[1] - lo[1]) / h); nz = (int) Math.round((hi[2] - lo[2]) / h);
        piece = new int[nx * ny * nz]; who = new int[piece.length];
        air = new Air(p0, rho0);
        air.side = h;
        double[] o = new double[3];
        int p = 0;
        for (int c = 0; c < piece.length; c++) { who[c] = s.whose(x(c), y(c), z(c), o); piece[c] = who[c] < 0 || s.wall(who[c]) ? -1 : p++; }
        int[] a = new int[6 * p], b = new int[a.length];
        byte[] k = new byte[a.length];
        double[] away = new double[a.length], cos = new double[a.length];
        int m = 0;
        int[] go = {1, nx, nx * ny}, n = {nx, ny, nz};
        for (int c = 0; c < piece.length; c++) if (piece[c] >= 0) for (int d = 0; d < 6; d++) {
            int i = c / go[d / 2] % n[d / 2], j = i + (d % 2 == 0 ? 1 : -1);
            int far = j < 0 || j >= n[d / 2] ? -1 : c + (j - i) * go[d / 2];
            if (far < 0 || who[far] < 0) {
                a[m] = d % 2 == 0 ? piece[c] : -1; b[m] = d % 2 == 0 ? -1 : piece[c];
                double[] q = axes.in(x(c) - source[0], y(c) - source[1], z(c) - source[2]);
                q[d / 2] += d % 2 == 0 ? h / 2 : -h / 2;
                away[m] = Math.max(1, Math.sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2]));
                cos[m] = Math.max(.2, Math.abs(q[d / 2]) / away[m]);
            } else { int e = piece[far]; if (d % 2 == 1 || e < 0) continue; a[m] = piece[c]; b[m] = e; }
            k[m++] = (byte) (d / 2);
        }
        air.shape(p, m);
        air.a = Arrays.copyOf(a, m); air.b = Arrays.copyOf(b, m);
        air.room = new double[p]; Arrays.fill(air.room, h * h * h); air.will = air.room.clone();
        air.mass = new double[p]; air.energy = new double[p]; air.smoke = new double[p];
        for (int i = 0; i < p; i++) { air.mass[i] = rho0 * air.room[i]; air.energy[i] = air.E0 * air.room[i]; }
        air.area = new double[m]; air.len = new double[m]; Arrays.fill(air.area, h * h); Arrays.fill(air.len, h);
        air.u = new double[m]; air.motion = new double[m]; air.moved = new double[m]; air.away = Arrays.copyOf(away, m); air.cos = Arrays.copyOf(cos, m); air.da = new double[m]; air.db = new double[m]; air.up = new double[m];
        for (int c = 0; c < 3; c++) { air.wa[c] = new double[m]; for (int l = 0; l < m; l++) air.wa[c][l] = k[l] == c ? 1 : 0; air.wb[c] = air.wa[c]; }
        for (int l = 0; l < m; l++) air.up[l] = axes.r[3 + k[l]];
    }
    /** The whole grid goes through still air at this speed: one frame for a hull that moves. What is not the hull's own air streams past. */
    void wind(Space s, Land hull, double vx, double vy, double vz) {
        double[] v = {vx, vy, vz};
        boolean[] own = new boolean[air.n];
        for (int c = 0; c < piece.length; c++) if (piece[c] >= 0) own[piece[c]] = s.of[s.land(who[c])] == hull;
        for (int l = 0; l < air.k; l++) {
            int k = air.wa[0][l] == 1 ? 0 : air.wa[1][l] == 1 ? 1 : 2, a = air.a[l], b = air.b[l];
            if (a < 0) air.da[l] = v[k];
            if (b < 0) air.db[l] = v[k];
            if ((a < 0 || !own[a]) && (b < 0 || !own[b])) { air.u[l] = -v[k]; double m = .5 * ((a < 0 ? air.RHO0 : air.mass[a] / air.room[a]) + (b < 0 ? air.RHO0 : air.mass[b] / air.room[b])); air.motion[l] = .5 * m * air.area[l] * air.len[l] * v[k] * v[k]; }
        }
    }
    private final double[] tmp = new double[3];
    private double at(int c, int k) { axes.world(x0 + (c % nx + .5) * h, y0 + (c / nx % ny + .5) * h, z0 + (c / nx / ny + .5) * h, tmp); return tmp[k]; }
    double x(int c) { return at(c, 0); }
    double y(int c) { return at(c, 1); }
    double z(int c) { return at(c, 2); }
    int cell(double x, double y, double z) { axes.own(x, y, z, tmp); int i = (int) Math.floor((tmp[0] - x0) / h), j = (int) Math.floor((tmp[1] - y0) / h), k = (int) Math.floor((tmp[2] - z0) / h); return i < 0 || j < 0 || k < 0 || i >= nx || j >= ny || k >= nz ? -1 : i + nx * (j + ny * k); }
    /** Evenly into what of the land's block lies there. */
    void give(Space s, double[] at, double joules, double kg) {
        int t = s.whose(at[0], at[1], at[2], new double[3]), m = 0;
        for (int c = 0; c < who.length; c++) if (who[c] == t && piece[c] >= 0) m++;
        for (int c = 0; c < who.length; c++) if (who[c] == t && piece[c] >= 0) { air.energy[piece[c]] += joules / m; air.mass[piece[c]] += kg / m; air.smoke[piece[c]] += kg / m; }
    }
}
