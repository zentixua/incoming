package ua.zentix.destruction.law;

import java.util.*;

/** F10: what a hull of 500 blocks asks of a tick: shares of blocks and faces it cuts, and its own openings, by the same looks as {@link Grids} but only where the hull's skin is. Args: looks a side ... */
final class Price {
    final Land a;
    final boolean[] skin, deep;
    final int q;
    /** What a tick makes: world blocks cut and their shares, faces cut, openings of the hull's own. */
    int blocks, faces, openings, looks;
    final double[] o = new double[3], w = new double[3];
    final int[] doorCell, doorWay;

    Price(Land a, int q) {
        this.a = a; this.q = q;
        int n = a.holds.length;
        skin = new boolean[n]; deep = new boolean[n];
        List<int[]> d = new ArrayList<>();
        for (int c = 0; c < n; c++) {
            boolean all = true;
            for (int i = 0; i < 27; i++) { int e = a.cell(a.x(c) + i % 3 - 1, a.y(c) + i / 3 % 3 - 1, a.z(c) + i / 9 - 1); all &= e >= 0 && a.holds[e]; }
            deep[c] = all;
            if (a.holds[c] && !a.wall(c)) for (int k = 0; k < 6; k++) { int e = a.cell(a.x(c) + Grids.D[k][0], a.y(c) + Grids.D[k][1], a.z(c) + Grids.D[k][2]); if (e < 0 || !a.holds[e]) d.add(new int[]{c, k}); }
        }
        doorCell = d.stream().mapToInt(i -> i[0]).toArray();
        doorWay = d.stream().mapToInt(i -> i[1]).toArray();
    }
    /** What the craft holds, with an edge of 3 round it, so that no look needs to ask whether it is inside; and where the looks at a block and at its three upper faces fall, turned. */
    private boolean[] wide;
    private int ny, nz;
    private float[] lx, ly, lz;
    private void turned(double[] r) {
        if (wide == null) {
            ny = a.ny + 6; nz = a.nz + 6;
            wide = new boolean[(a.nx + 6) * ny * nz];
            for (int c = 0; c < a.holds.length; c++) wide[((c % a.nx + 3) * ny + c / a.nx % a.ny + 3) * nz + c / a.nx / a.ny + 3] = a.holds[c];
            int n = q * q * q + 3 * q * q;
            lx = new float[n]; ly = new float[n]; lz = new float[n];
        }
        int m = 0;
        for (int i = 0; i < q * q * q + 3 * q * q; i++) {
            int f = i < q * q * q ? -1 : (i - q * q * q) / (q * q), g = f < 0 ? i : (i - q * q * q) % (q * q);
            double p = (g % q + .5) / q - .5, n = (g / q % q + .5) / q - .5, u = f < 0 ? p : f == 0 ? .5 : p, v = f < 0 ? n : f == 1 ? .5 : f == 0 ? p : n, t = f < 0 ? (g / q / q + .5) / q - .5 : f == 2 ? .5 : n;
            lx[m] = (float) (r[0] * u + r[3] * v + r[6] * t); ly[m] = (float) (r[1] * u + r[4] * v + r[7] * t); lz[m++] = (float) (r[2] * u + r[5] * v + r[8] * t);
        }
    }
    private int free(float x, float y, float z, int from, int to) { int in = 0; for (int i = from; i < to; i++) if (!wide[((int) (x + lx[i]) * ny + (int) (y + ly[i])) * nz + (int) (z + lz[i])]) in++; return in; }

    double[] share = new double[0];
    void tick(Stance p) {
        blocks = faces = openings = looks = 0;
        double[] lo = {1e9, 1e9, 1e9}, hi = {-1e9, -1e9, -1e9};
        for (int i = 0; i < 8; i++) { p.world(a.x0 + (i & 1) * a.nx, a.y0 + (i >> 1 & 1) * a.ny, a.z0 + (i >> 2) * a.nz, w); for (int k = 0; k < 3; k++) { lo[k] = Math.min(lo[k], w[k]); hi[k] = Math.max(hi[k], w[k]); } }
        int x0 = (int) Math.floor(lo[0]), y0 = (int) Math.floor(lo[1]), z0 = (int) Math.floor(lo[2]), mx = (int) Math.ceil(hi[0]) - x0, my = (int) Math.ceil(hi[1]) - y0, mz = (int) Math.ceil(hi[2]) - z0;
        if (share.length < 4 * mx * my * mz) share = new double[4 * mx * my * mz];
        turned(p.r);
        double s = 1. / q;
        for (int x = 0; x < mx; x++) for (int y = 0; y < my; y++) for (int z = 0; z < mz; z++) {
            int at = 4 * ((x * my + y) * mz + z);
            p.own(x0 + x + .5, y0 + y + .5, z0 + z + .5, o);
            double cx = o[0], cy = o[1], cz = o[2];
            int c = a.cell((int) Math.floor(cx), (int) Math.floor(cy), (int) Math.floor(cz));
            // no block of the hull's within reach, or nothing but the hull's
            if (c >= 0 && deep[c]) { share[at] = 0; continue; }
            if (cx < a.x0 - .87 || cy < a.y0 - .87 || cz < a.z0 - .87 || cx > a.x0 + a.nx + .87 || cy > a.y0 + a.ny + .87 || cz > a.z0 + a.nz + .87) { share[at] = 1; continue; }
            float fx = (float) (cx - a.x0 + 3), fy = (float) (cy - a.y0 + 3), fz = (float) (cz - a.z0 + 3);
            int cube = q * q * q, in = free(fx, fy, fz, 0, cube);
            looks += cube;
            share[at] = in * s * s * s;
            if (in == cube) continue;
            blocks++;
            for (int f = 0; f < 3; f++) {
                in = free(fx, fy, fz, cube + f * q * q, cube + (f + 1) * q * q);
                share[at + 1 + f] = in * s * s;
                if (in > 0) faces++;
            }
            looks += 3 * q * q;
        }
        for (int i = 0; i < doorCell.length; i++) {
            long last = Long.MIN_VALUE;
            int c = doorCell[i], d = doorWay[i], k = d / 2;
            double f = d % 2 == 0 ? 1.15 : -.15;
            for (int g = 0; g < q * q; g++) { double u = (g % q + .5) * s, v = (g / q + .5) * s; p.world(a.x(c) + (k == 0 ? f : u), a.y(c) + (k == 1 ? f : k == 0 ? u : v), a.z(c) + (k == 2 ? f : v), w); long t = Town.key((int) Math.floor(w[0]), (int) Math.floor(w[1]), (int) Math.floor(w[2])); if (t != last) { openings++; last = t; } looks++; }
        }
    }

    /** 13 x 8 x 8, a deck inside, two doors: 500 blocks. */
    static Town ship() { Town t = new Town(); t.ground = Stuff.AIR; return t.box(0, 0, 0, 12, 7, 7, Stuffs.BOARDS).box(1, 1, 1, 11, 6, 6, Stuff.AIR).box(1, 4, 1, 11, 4, 6, Stuffs.BOARDS).box(0, 1, 3, 0, 2, 3, Stuff.AIR).box(12, 5, 3, 12, 6, 3, Stuff.AIR); }

    public static void main(String[] args) {
        Land a = new Land("ship", ship(), new int[]{0, 0, 0, 12, 7, 7}, Stance.still(), true);
        int solid = 0;
        for (int c = 0; c < a.holds.length; c++) if (a.wall(c)) solid++;
        for (String l : args) {
            Price p = new Price(a, Integer.parseInt(l));
            long best = Long.MAX_VALUE, all = 0;
            int n = 0;
            for (int i = 0; i < 3000; i++) {
                Stance at = new Stance(new double[]{6.5, 4, 4}, new double[]{i * .37, 3 + i * .11, -i * .23}).turn(i * 7.3, .2, 1, .4);
                long t = System.nanoTime();
                p.tick(at);
                t = System.nanoTime() - t;
                if (i >= 1000) { all += t; n++; best = Math.min(best, t); }
            }
            System.out.printf(Locale.ROOT, "%d blocks, %s looks a side: %d blocks of the world cut, %d openings of the world narrowed, %d between the two, %d looks: %.3f ms in the mean, %.3f at best%n", solid, l, p.blocks, p.faces, p.openings, p.looks, all / 1e6 / n, best / 1e6);
        }
    }
}
