package ua.zentix.destruction.law;

import java.util.*;

/**
 * The front among several lands. It goes in the axes of the land the charge lies in, from the middle of the charge's block; every block there is that of whoever owns its middle, and is asked in its own land's axes whether it breaks.
 * A face asks for the front at its own place, between the front's cells.
 */
final class Meets {
    final Space s;
    final Stance axes;
    final OneFront.Wave wave;
    final OneFront front;
    final double[] charge;
    private final double q;
    private final double[] w = new double[3], o = new double[3];
    private final Stuff[] what;
    private final int[] from = new int[3], n = new int[3], tops;
    int passed;

    /** @param q cells a block, for a judge that is finer; then nothing breaks */
    Meets(Space s, Stance axes, double[] charge, double kg, int q, double reach) {
        this.s = s; this.charge = charge; this.q = q;
        // the axes, with the charge in the middle of a cell
        this.axes = new Stance(new double[]{0, 0, 0}, charge.clone());
        System.arraycopy(axes.r, 0, this.axes.r, 0, 9);
        wave = OneFront.Wave.tnt(kg * q * q * q);
        double[] lo = {1e9, 1e9, 1e9}, hi = {-1e9, -1e9, -1e9};
        for (Land a : s.of) for (int i = 0; i < 8; i++) {
            a.pose.world(a.x0 + (i & 1) * a.nx, a.y0 + (i >> 1 & 1) * a.ny, a.z0 + (i >> 2) * a.nz, w);
            this.axes.own(w[0], w[1], w[2], o);
            for (int k = 0; k < 3; k++) { lo[k] = Math.min(lo[k], o[k]); hi[k] = Math.max(hi[k], o[k]); }
        }
        for (int k = 0; k < 3; k++) { from[k] = (int) Math.floor(Math.max(lo[k], -reach) * q) - 1; n[k] = (int) Math.ceil(Math.min(hi[k], reach) * q) + 2 - from[k]; }
        what = new Stuff[n[0] * n[1] * n[2]];
        tops = new int[n[0] * n[2]];
        Arrays.fill(tops, from[1] - 1);
        for (int x = 0; x < n[0]; x++) for (int z = 0; z < n[2]; z++) for (int y = 0; y < n[1]; y++) {
            Stuff b = is(x + from[0], y + from[1], z + from[2]);
            what[(x * n[2] + z) * n[1] + y] = b;
            if (b != Stuff.AIR) tops[x * n[2] + z] = y + from[1];
        }
        front = new OneFront(new OneFront.Land() {
            public Stuff at(int x, int y, int z) { x -= from[0]; y -= from[1]; z -= from[2]; return x < 0 || y < 0 || z < 0 || x >= n[0] || y >= n[1] || z >= n[2] ? Stuff.AIR : what[(x * n[2] + z) * n[1] + y]; }
            public int top(int x, int z) { x -= from[0]; z -= from[2]; return x < 0 || z < 0 || x >= n[0] || z >= n[2] ? from[1] - 1 : tops[x * n[2] + z]; }
            public int low() { return from[1]; }
            public int high() { return from[1] + n[1]; }
            public long ask(int x, int y, int z, double p, double i, double wx, double wy, double wz) {
                int c = own(x, y, z);
                if (q != 1 || c < 0) return 0;
                int l = s.land(c);
                Land a = s.of[l];
                double[] v = Meets.this.axes.out(wx, wy, wz), u = a.pose.in(v[0], v[1], v[2]);
                c -= s.base[l];
                return Break.ask(a::now, a.x(c), a.y(c), a.z(c), p, i, u[0], u[1], u[2]);
            }
        }, 0, 0, 0, wave, (int) Math.ceil(reach * q));
        front.field((x, y, z, r) -> passed++);
    }
    private int own(int x, int y, int z) { axes.world(x / q, y / q, z / q, w); return s.whose(w[0], w[1], w[2], o); }
    private Stuff is(int x, int y, int z) {
        int c = own(x, y, z);
        if (c < 0) return Stuff.AIR;
        int l = s.land(c);
        Land a = s.of[l];
        return a.now(a.x(c - s.base[l]), a.y(c - s.base[l]), a.z(c - s.base[l]));
    }
    /** At a place of the world: share of the open wave's peak or impulse. */
    double share(double x, double y, double z, boolean impulse) { axes.own(x, y, z, o); return front.at(o[0] * q, o[1] * q, o[2] * q, impulse); }
    double peak(double r) { return wave.peak(r * q); }
    /** Pa s of the wave at its own size. */
    double impulse(double r) { return wave.impulse(r * q) / q; }
}
