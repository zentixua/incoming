package ua.zentix.destruction.law;

import java.util.*;

/**
 * A stand-in load for wide statistics: the front by the length of the way through the air (whole numbers, so nothing knows left from right), the gas evenly in all that lies under a roof, let out by its openings as they are now.
 * It is no air law and is not offered as one; the real front and air are in {@link Charge}. Same range of pressures, a hundred times cheaper.
 */
final class Puff {
    final Bear d;
    final int[] lo = {999, 0, 999}, hi = {-999, 0, -999};
    final int w, h, l;
    final int[] who, way;
    final double kg;
    final double[] peak, lasts, comes;
    final boolean[] under;
    final int[] c;
    static final int[][] D = Charge.D;

    Puff(Town t, List<int[]> at, int[] c, double kg, double step) {
        d = new Bear(t, at, step);
        this.kg = kg;
        this.c = c;
        for (int i = 0; i < d.n; i++) { lo[0] = Math.min(lo[0], d.x[i]); lo[2] = Math.min(lo[2], d.z[i]); hi[0] = Math.max(hi[0], d.x[i]); hi[1] = Math.max(hi[1], d.y[i]); hi[2] = Math.max(hi[2], d.z[i]); }
        for (int k = 0; k < 3; k++) { lo[k] = Math.min(lo[k], c[k]) - 1; hi[k] = Math.max(hi[k], c[k]) + 1; }
        w = hi[0] - lo[0] + 1; h = hi[1] - lo[1] + 1; l = hi[2] - lo[2] + 1;
        who = new int[w * h * l];
        Arrays.fill(who, -1);
        for (int i = 0; i < d.n; i++) if (d.stuff[i].solid()) who[cell(d.x[i], d.y[i], d.z[i])] = i;
        way = new int[who.length];
        Arrays.fill(way, Integer.MAX_VALUE);
        PriorityQueue<long[]> q = new PriorityQueue<>(Comparator.comparingLong(a -> a[0]));
        way[cell(c[0], c[1], c[2])] = 0;
        q.add(new long[]{0, cell(c[0], c[1], c[2])});
        while (!q.isEmpty()) {
            long[] o = q.poll();
            int k = (int) o[1];
            if (o[0] > way[k]) continue;
            int x = k % w, z = k / w % l, y = k / w / l;
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                int n = Math.abs(dx) + Math.abs(dy) + Math.abs(dz), a = x + dx, b = y + dy, e = z + dz;
                if (n == 0 || a < 0 || b < 1 || e < 0 || a >= w || b >= h || e >= l) continue;
                int g = (b * l + e) * w + a;
                if (who[g] >= 0) continue;
                // no slipping through between two blocks that touch along an edge
                if (n > 1 && (dx != 0 && who[(y * l + z) * w + a] >= 0 || dz != 0 && who[(y * l + e) * w + x] >= 0 || dy != 0 && who[(b * l + z) * w + x] >= 0)) continue;
                int s = way[k] + (n == 1 ? 10 : n == 2 ? 14 : 17);
                if (s < way[g]) { way[g] = s; q.add(new long[]{s, g}); }
            }
        }
        peak = new double[6 * d.n]; lasts = new double[6 * d.n]; comes = new double[6 * d.n];
        for (int i = 0; i < d.n; i++) for (int k = 0; k < 6; k++) {
            int x = d.x[i] + D[k][0], y = d.y[i] + D[k][1], z = d.z[i] + D[k][2];
            if (y < 0) continue;
            int g = cell(x, y, z);
            if (who[g] >= 0 || way[g] == Integer.MAX_VALUE) continue;
            int ax = Math.abs(x - c[0]), ay = Math.abs(y - c[1]), az = Math.abs(z - c[2]), top = Math.max(ax, Math.max(ay, az)), low = Math.min(ax, Math.min(ay, az)), mid = ax + ay + az - top - low;
            boolean sees = way[g] <= 10 * (top - mid) + 14 * (mid - low) + 17 * low;
            double r = Math.max(.5, sees ? Math.sqrt((ax * ax + az * az) + ay * ay) : way[g] / 10.), p = Strike2.pressure(r, kg), im = Strike2.impulse(r, kg);
            if (!sees) { p *= .5; im *= .6; }
            double cos = sees ? Math.max(0, -((x - c[0]) * D[k][0] + (z - c[2]) * D[k][2] + (y - c[1]) * D[k][1]) / r) : 0;
            if (p < 300) continue;
            peak[6 * i + k] = Break.onFace(p, cos); lasts[6 * i + k] = im / p; comes[6 * i + k] = r / 500;
        }
        under = new boolean[who.length];
        roof();
    }

    private int cell(int x, int y, int z) { return ((y - lo[1]) * l + z - lo[2]) * w + x - lo[0]; }

    int room, open;
    private int[] go() { return new int[]{1, -1, w * l, -w * l, w, -w}; }
    /** What lay under a roof at first and is joined to the charge by air under a roof: the gas fills it, and it stays its room when the roof has gone, with that much wider an opening. */
    private void roof() {
        boolean[] shade = new boolean[who.length];
        for (int a = 0; a < w * l; a++) { boolean s = false; for (int y = h - 1; y >= 1; y--) { int g = y * w * l + a; if (who[g] >= 0) s = true; else shade[g] = s; } }
        int from = cell(c[0], c[1], c[2]);
        if (!shade[from]) return;
        ArrayDeque<Integer> q = new ArrayDeque<>();
        q.add(from);
        under[from] = true;
        while (!q.isEmpty()) {
            int k = q.poll();
            room++;
            for (int g : go()) { int j = k + g; if (j >= w * l && j < who.length && who[j] < 0 && shade[j] && !under[j]) { under[j] = true; q.add(j); } }
        }
        doors();
    }
    private void doors() {
        for (int i = 0; i < d.n; i++) if (!d.here[i]) who[cell(d.x[i], d.y[i], d.z[i])] = -1;
        open = 0;
        for (int k = w * l; k < who.length; k++) if (under[k]) for (int g : go()) { int j = k + g; if (j >= w * l && j < who.length && who[j] < 0 && !under[j]) open++; }
    }

    Puff run(double most) {
        double gas = room > 0 ? .4 * 15e6 * kg / room : 0, t = 0, dt = d.dt;
        int known = 0;
        while (t < .6 && (gas > 300 || t < .05)) {
            d.release();
            if (d.fell.size() > known) { known = d.fell.size(); doors(); }
            double grown = Math.min(1, t / .01) * gas;
            for (int i = 0; i < d.n; i++) if (d.here[i]) for (int a = 0; a < 3; a++) {
                double s = 0;
                for (int k = 2 * a; k < 2 * a + 2; k++) {
                    int o = 6 * i + k;
                    double p = 0;
                    if (d.y[i] + D[k][1] >= 0) { int g = cell(d.x[i] + D[k][0], d.y[i] + D[k][1], d.z[i] + D[k][2]); if (who[g] < 0 && under[g]) p = grown; }
                    if (peak[o] > 0 && t + dt > comes[o]) p = Math.max(p, peak[o] * lasts[o] / dt * (Math.exp(-Math.max(0, t - comes[o]) / lasts[o]) - Math.exp(-(t + dt - comes[o]) / lasts[o])));
                    s += k % 2 == 0 ? -p : p;
                }
                d.outer[3 * i + a] = s;
            }
            d.turn();
            if (room > 0) gas *= Math.exp(-dt * .7 * 400 * open / room);
            t += dt;
        }
        Arrays.fill(d.outer, 0);
        d.run(.5, most);
        return this;
    }
}

/** Peak and impulse in the open, as in the gallery's Strike. */
final class Strike2 {
    static double pressure(double r, double kg) { double z = r / Math.cbrt(kg), a = z / 4.5, b = z / .048, c = z / .32, d = z / 1.35; return 101325 * 808 * (1 + a * a) / Math.sqrt((1 + b * b) * (1 + c * c) * (1 + d * d)); }
    static double impulse(double r, double kg) { double w = Math.cbrt(kg), z = Math.max(.05, r / w), a = z / .23, b = z / 1.55; return 100 * w * .067 * Math.sqrt(1 + a * a * a * a) / (z * z * Math.cbrt(1 + b * b * b)); }
}
