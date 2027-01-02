package ua.zentix.destruction.law;

import ua.zentix.base.api.Shock;

import java.util.Arrays;

/**
 * A wave that comes to a building from a charge far off, of milliseconds or of seconds: what {@link Blown} takes in place of a charge in its air. The wave is laid beyond the rim of the worked air, and the air itself does the rest: it is thrown back by
 * a wall and runs off round its edges, goes in by doors, panes and broken walls, comes round to the far side, and blows on past what still stands. So none of these has a rule of its own, and a short push and a long one are the same law.
 * <p>What is said here is only what the air does not know: the front's first instant, sharper than a grid of a metre has it; what a push of two parts, a blow and a long wind after it, does to a wall and to a building; and when nothing new can come
 * of a push that only dies away.
 */
final class Wash implements Air.Wave {
    /** Blocks of air worked round the building. At 2, 3 and 5 the same houses go by the same shares; its price goes with the box. */
    static final int EDGE = 2;
    /** s: a front on this grid is some three blocks wide. So long a face has the front's own peak, and what it had too early it has less of in the next. */
    static final double FIRST = 3 / 343.;
    /** A push on the building that has fallen to this share of its greatest is a second one: it goes on, but not with the force of the blow. */
    static final double REST = 1 / 3.;

    /** In the open, by the distance, m: its peak, Pa, and its push, Pa s. */
    interface Curve { double peak(double r); double push(double r); }
    /** Pa on a face, s from that to nought, s from the burst to it, and how much of the open's push has come there, 0 to 1. */
    record Brings(double peak, double lasts, double after, double share) {}
    /** What of the wave comes to each face of a block as the building was found; null: nothing. */
    interface Came { Brings at(int block, int face); }
    /** Whether a charge lies so near that it is in the air worked here. */
    static boolean beside(int[] x, int[] y, int[] z, int cx, int cy, int cz) {
        for (int i = 0; i < x.length; i++) if (Math.max(Math.abs(x[i] - cx), Math.max(Math.abs(y[i] - cy), Math.abs(z[i] - cz))) <= EDGE + 1) return true;
        return false;
    }

    final int[] charge;
    private final Curve curve;
    private final Came came;
    /** s from the burst to the rim. */
    double begins;
    private Blown b;

    /**
     * Whether the blow on a face is given whole, as it was measured on walls and eased round their edges ({@link Blown#round}): then it presses until it is over, for the grid keeps a fifth less of it. Else its first instant alone is the front's and the
     * air has the rest: a wave of seconds.
     */
    final boolean measured;
    Wash(int[] charge, Curve curve, Came came) { this(charge, curve, came, false); }
    Wash(int[] charge, Curve curve, Came came, boolean measured) { this.charge = charge; this.curve = curve; this.came = came; this.measured = measured; }

    // ---- the wave at the rim
    private double rNear, tNear, quick;
    private double[] to, across, up;
    private int a0, b0, na, nb;
    private float[] share;

    /** What comes to the faces, and by that what comes to the rim: along the way of the wave the first face it meets has had what the neighbours have left of it. */
    boolean comes(Blown b, int[] lo, int[] hi) {
        this.b = b;
        int n = b.s.n;
        speed = new double[6 * n]; way = new double[6 * n]; asleep = new byte[n];
        double cx = (lo[0] + hi[0]) / 2. - charge[0], cy = hi[1] / 2. - charge[1], cz = (lo[2] + hi[2]) / 2. - charge[2], flat = Math.sqrt(cx * cx + cz * cz), l = Math.sqrt(cx * cx + cz * cz + cy * cy);
        // a burst near the ground comes along it
        to = new double[]{cx / l, cy / l, cz / l};
        across = flat < 1e-6 ? new double[]{1, 0, 0} : new double[]{-cz / flat, 0, cx / flat};
        up = new double[]{to[1] * across[2] - to[2] * across[1], to[2] * across[0] - to[0] * across[2], to[0] * across[1] - to[1] * across[0]};
        double al = 1e9, ah = -1e9, bl = 1e9, bh = -1e9;
        for (int k = 0; k < 8; k++) {
            double x = ((k & 1) == 0 ? b.box[0] : b.box[3]) - charge[0], y = ((k & 2) == 0 ? b.box[1] : b.box[4]) - charge[1], z = ((k & 4) == 0 ? b.box[2] : b.box[5]) - charge[2], p = dot(across, x, y, z), q = dot(up, x, y, z);
            al = Math.min(al, p); ah = Math.max(ah, p); bl = Math.min(bl, q); bh = Math.max(bh, q);
        }
        a0 = (int) Math.floor(al) - 1; b0 = (int) Math.floor(bl) - 1; na = (int) Math.ceil(ah) - a0 + 2; nb = (int) Math.ceil(bh) - b0 + 2;
        share = new float[na * nb];
        rNear = Double.MAX_VALUE;
        for (int i = 0; i < n; i++) if (!b.s.ground[i]) for (int k = 0; k < 6; k++) {
            int o = 6 * i + k, x = b.s.x[i] + D[k][0], y = b.s.y[i] + D[k][1], z = b.s.z[i] + D[k][2];
            if (y < 0 || b.t.at(x, y, z).solid()) continue;
            var g = came.at(i, k);
            if (g == null) continue;
            double dx = x - charge[0], dy = y - charge[1], dz = z - charge[2], r = Math.max(.5, Math.sqrt(dx * dx + dy * dy + dz * dz));
            int at = bin(dx, dy, dz);
            share[at] = (float) Math.max(share[at], Math.min(1, g.share()));
            if (g.peak() <= 0) continue;
            b.peak[o] = g.peak(); b.lasts[o] = g.lasts(); b.comes[o] = g.after();
            b.last = Math.max(b.last, g.after() + FIRST);
            if (r < rNear) { rNear = r; tNear = g.after(); }
        }
        if (rNear == Double.MAX_VALUE) return false;
        spread();
        quick = Shock.front(curve.peak(rNear));
        double nearest = Double.MAX_VALUE;
        for (int x = b.box[0] - 1; x <= b.box[3]; x += b.box[3] + 1 - b.box[0]) for (int z = b.box[2] - 1; z <= b.box[5]; z++) nearest = Math.min(nearest, far(x, z));
        for (int z = b.box[2] - 1; z <= b.box[5]; z += b.box[5] + 1 - b.box[2]) for (int x = b.box[0] - 1; x <= b.box[3]; x++) nearest = Math.min(nearest, far(x, z));
        begins = tNear + (nearest - rNear) / quick;
        // along it, and the blow on its face runs off round the nearest of its edges, there and back
        double deep = Math.abs(to[0]) * (hi[0] - lo[0] + 1) + Math.abs(to[2]) * (hi[2] - lo[2] + 1), wide = Math.abs(to[2]) * (hi[0] - lo[0] + 1) + Math.abs(to[0]) * (hi[2] - lo[2] + 1);
        crossing = (deep + Math.min(wide, 2 * (hi[1] + 1))) / Shock.SOUND;
        return true;
    }
    private double far(int x, int z) { double dx = x - charge[0], dz = z - charge[2], dy = Math.max(0, charge[1] - b.box[4]); return Math.sqrt(dx * dx + dy * dy + dz * dz); }
    /** The two level ways first, here as everywhere: a house turned or mirrored has the same sums to the last bit. */
    private static double dot(double[] v, double x, double y, double z) { return v[0] * x + v[2] * z + v[1] * y; }
    private int bin(double x, double y, double z) { return Math.clamp((int) Math.rint(dot(across, x, y, z)) - a0, 0, na - 1) * nb + Math.clamp((int) Math.rint(dot(up, x, y, z)) - b0, 0, nb - 1); }
    /** Beside and over the building it is as at the nearest place that had it. */
    private void spread() {
        float[] was = share.clone();
        int[] at = new int[was.length];
        int many = 0;
        for (int i = 0; i < was.length; i++) if (was[i] > 0) at[many++] = i;
        for (int i = 0; i < share.length; i++) if (was[i] == 0) {
            int best = Integer.MAX_VALUE;
            for (int j = 0; j < many; j++) {
                int da = at[j] / nb - i / nb, db = at[j] % nb - i % nb, d = da * da + db * db;
                if (d < best || d == best && was[at[j]] > share[i]) { best = d; share[i] = was[at[j]]; }
            }
        }
    }

    @Override public void at(double x, double y, double z, double[] a) {
        double dx = x - charge[0], dy = y - charge[1], dz = z - charge[2], r = Math.max(.5, Math.sqrt(dx * dx + dy * dy + dz * dz)), p = curve.peak(r);
        a[0] = tNear + (r - rNear) / quick;
        a[1] = p * share[bin(dx, dy, dz)];
        a[2] = Math.E * curve.push(r) / p;
        a[3] = dx / r; a[4] = dy / r; a[5] = dz / r;
    }

    // ---- a face
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    /** What presses on a face: the air, and in the front's first instant the front; what it had of that too early it has less of after it. */
    double first(int o, double g, double since, double h) {
        double p = !measured ? since < FIRST ? b.peak[o] * (1 - since / FIRST) : 0 : since < b.lasts[o] ? b.peak[o] * Blown.pushed(since / b.lasts[o]) : 0;
        if (p > 0) { p = Math.max(g, Math.rint(p)); b.owed[o] += (p - g) * h; return p; }
        if (b.owed[o] <= 0 || g <= 0) return g;
        double back = Math.min(Math.min(g, 2 * b.owed[o] / FIRST), b.owed[o] / h);
        b.owed[o] -= back * h;
        return Math.rint(g - back);
    }

    // ---- a wall: how quick its middle goes that way, m/s, and how far it has gone. The law of Break, followed in time: pushed on by what presses, held back by what it bears, and lost when it has gone as far as it can. Of one triangle of a push
    // that is Break's own sum; and a blow with a long wind after it, a push that turns, a neighbour that goes meanwhile need no other
    private double[] speed, way;
    /** 1: no push of this wave can move it on any side; 2: one may. */
    private byte[] asleep;
    /** The greatest that has pressed on any face is under this, Pa. */
    private double bound;

    private boolean sleeps(int i) {
        if (asleep[i] != 0) return asleep[i] == 1;
        asleep[i] = 1;
        for (int o = 6 * i; o < 6 * i + 6; o++) if (b.node[o] != -2 && plate(o).least <= bound) asleep[i] = 2;
        return asleep[i] == 1;
    }
    private Break.Plate plate(int o) { Break.Plate p = b.plates[o]; if (p == null) { int i = o / 6; p = b.plates[o] = Break.plate(b.t, b.s.x[i], b.s.y[i], b.s.z[i], o % 6 ^ 1); } return p; }

    void moves(double h) {
        if (on == null) { on = new double[2][b.s.n]; all = new double[2][b.s.n]; peakOn = new double[2][b.s.n]; blowOn = new double[2][b.s.n]; allOn = new double[2][b.s.n]; mean = new double[2][b.s.n]; late = new double[2][b.s.n]; lately = new double[6 * b.s.n]; }
        double most = 0;
        for (int q = 0; q < b.looks; q++) most = Math.max(most, b.net[q]);
        if (most > bound) { bound = 1.25 * most; for (int i = 0; i < asleep.length; i++) if (asleep[i] == 1) asleep[i] = 0; }
        for (int w = 0; w < b.walls; w++) {
            int from = b.wall[w], i = b.list[from] / 6;
            if (sleeps(i) && !b.struck(i) || b.gone(i)) continue;
            int to = b.wall[w + 1];
            for (int q = from; q < to; q++) {
                int o = b.list[q];
                double p = b.net[q], thrown = b.thrown(o);
                lately[o] = Math.max(lately[o], p);
                Break.Plate m = plate(o);
                if (speed[o] == 0 && thrown == 0 && p <= m.least) continue;
                double holds = m.holds(Math.max(1, b.top[q]), b.got[q]), v = Math.max(0, speed[o] + ((p - holds) * h + thrown) / m.moving());
                way[o] += .5 * (speed[o] + v) * h;
                speed[o] = v;
                if (v > 0 && way[o] >= m.lost()) { b.gives(i, o % 6, Break.Plate.leaves(v)); listed = false; }
            }
        }
        loads(h);
    }

    /**
     * Walls have gone: a push of seconds outlasts that, so who was held by them is held from now on as he stands now, and has gone as far of his way as he had. {@link Break} looks along the lines of a plate through the block, and as deep as a plate
     * may be.
     */
    void opened(int[] went, int many) {
        listed = false;
        this.went = b.now();
        for (int k = 0; k < 2; k++) { System.arraycopy(all[k], 0, late[k], 0, all[k].length); lateSum[k] = lateTurn[k] = 0; }
        java.util.Set<Long> x = new java.util.HashSet<>(), y = new java.util.HashSet<>(), z = new java.util.HashSet<>();
        for (int j = 0; j < many; j++) {
            int i = went[j], a = b.s.x[i], c = b.s.y[i], d = b.s.z[i];
            b.goes(i);
            for (int e = -Break.DEEP - 1; e <= Break.DEEP + 1; e++) { x.add(key(c + e, d)); x.add(key(c, d + e)); y.add(key(a + e, d)); y.add(key(a, d + e)); z.add(key(a + e, c)); z.add(key(a, c + e)); }
        }
        for (int i = 0; i < b.s.n; i++) if (!b.gone(i) && (x.contains(key(b.s.y[i], b.s.z[i])) || y.contains(key(b.s.x[i], b.s.z[i])) || z.contains(key(b.s.x[i], b.s.y[i])))) {
            asleep[i] = 0;
            for (int o = 6 * i; o < 6 * i + 6; o++) {
                Break.Plate was = b.plates[o];
                b.plates[o] = null;
                if (way[o] > 0) way[o] *= plate(o).lost() / was.lost();
            }
        }
    }
    private static long key(int a, int b) { return (long) a << 32 | b & 0xffffffffL; }

    // ---- the building
    private final double[] sums = new double[2], turns = new double[2], greatest = new double[2], farthest = new double[2];
    private double[][] on, all, peakOn, blowOn, allOn;
    private final boolean[] falling = new boolean[2];
    private final double[] allForce = new double[2];

    /** What presses on it in this step. */
    private void loads(double h) {
        if (!listed) lists();
        for (int k = 0; k < 2; k++) {
            int[] before = ahead[k], after = behind[k], is = of[k];
            double[] to = on[k];
            for (int j = 0; j < is.length; j++) to[is[j]] = b.press[before[j]] - b.press[after[j]];
        }
        double t = b.now() + h / 2 - begins;
        for (int k = 0; k < 2; k++) {
            double sum = 0;
            double[] of = on[k], to = all[k];
            for (int i = 0; i < of.length; i++) { sum += of[i]; to[i] += of[i] * h; }
            lateSum[k] += sum * h; lateTurn[k] += sum * h * (b.now() + h / 2 - went);
            double f = Math.abs(sum);
            sums[k] += sum * h; turns[k] += sum * h * t;
            if (f > greatest[k]) { greatest[k] = f; falling[k] = false; System.arraycopy(of, 0, peakOn[k], 0, of.length); }
            if (!falling[k]) { if (f < REST * greatest[k]) falling[k] = true; System.arraycopy(to, 0, blowOn[k], 0, to.length); }
            if (Math.abs(sums[k]) >= farthest[k]) takes(k);
        }
    }
    /** Along x and along z: the blocks that stand in the air, and by their places in the list the faces before and behind each; where there is none, the place past the last, which nothing presses on. */
    private final int[][] of = new int[2][], ahead = new int[2][], behind = new int[2][];
    private boolean listed;
    private void lists() {
        listed = true;
        int n = b.s.n;
        for (int k = 0; k < 2; k++) {
            int c = 0, up = 4 * k;
            int[] i1 = new int[b.walls], a = new int[b.walls], z = new int[b.walls];
            Arrays.fill(on[k], 0);
            for (int w = 0; w < b.walls; w++) {
                int i = b.list[b.wall[w]] / 6, p = b.looks, q = b.looks;
                if (b.gone(i)) continue;
                for (int j = b.wall[w]; j < b.wall[w + 1]; j++) { int f = b.list[j] - 6 * i; if (f == up) q = j; else if (f == up + 1) p = j; }
                if (p == q) continue;
                i1[c] = i; a[c] = p; z[c++] = q;
            }
            of[k] = Arrays.copyOf(i1, c); ahead[k] = Arrays.copyOf(a, c); behind[k] = Arrays.copyOf(z, c);
        }
    }
    /** What has pressed since the last wall went, and when that was: the building that is left has had only that by itself. */
    private double went;
    private final double[] lateSum = new double[2], lateTurn = new double[2];
    private double[][] late;
    private void takes(int k) { farthest[k] = Math.abs(sums[k]); System.arraycopy(all[k], 0, allOn[k], 0, all[k].length); allForce[k] = sums[k] == 0 ? 0 : 2 / 3. * Math.abs(sums[k] / turns[k]); }

    /**
     * N and N s on each block. A push is known to {@link Stand} by its peak and its sum, as if it were one triangle; this one may be a blow and a long wind, so it is asked of both: of the blow, and of all there was with the force that has the same sum
     * about the same middle (Youngdahl 1970), which of one triangle is its peak.
     */
    Stand.Push[] pushes() {
        int n = b.s.n;
        Stand.Push[] p = new Stand.Push[4];
        for (int j = 0; j < 4; j++) {
            p[j] = new Stand.Push(n, j % 2 == 0, true);
            int k = j % 2;
            if (on == null) continue;
            for (int i = 0; i < n; i++) {
                p[j].force[i] = Math.round(j < 2 ? peakOn[k][i] : allOn[k][i] * allForce[k]);
                p[j].blow[i] = Math.round(j < 2 ? blowOn[k][i] : allOn[k][i]);
            }
        }
        return p;
    }

    /** The same of what was left when the last wall had gone. */
    Stand.Push[] wind() {
        Stand.Push[] p = {new Stand.Push(b.s.n, true, true), new Stand.Push(b.s.n, false, true)};
        if (on != null) for (int k = 0; k < 2; k++) {
            double force = lateTurn[k] == 0 ? 0 : 2 / 3. * Math.abs(lateSum[k] / lateTurn[k]);
            for (int i = 0; i < b.s.n; i++) if (b.s.here[i]) { double had = all[k][i] - late[k][i]; p[k].force[i] = Math.round(had * force); p[k].blow[i] = Math.round(had); }
        }
        return p;
    }

    // ---- the end
    private double since, crossing;
    /** The most that pressed each face since it was last looked at; the sum of what pressed on the building. */
    private double[] lately;
    private double[][] mean;
    private static final double LOOK = .03, MOST = 4;

    /**
     * Whether nothing new can come: the wave is past and its echoes back, and what presses each wall at most just now, for all of the push that is still to come, takes none. What is left presses on the building as it did in the mean.
     */
    boolean over(double h) {
        double t = b.now();
        if (t < b.last + crossing) return false;
        for (int k = 0; k < 2; k++) for (int i = 0; i < on[k].length; i++) mean[k][i] += on[k][i] * h;
        since += h;
        if (since < LOOK) return false;
        double l = Math.E * curve.push(rNear) / curve.peak(rNear), u = (t - tNear) / l, left = u >= 1 ? 0 : l * rest(u) / Air.course(u);
        boolean goes = false;
        for (int i = 0; i < b.s.n && !goes; i++) if (!b.gone(i) && asleep[i] == 2) for (int o = 6 * i; o < 6 * i + 6 && !goes; o++) goes = b.node[o] != -2 && goes(o, left);
        if (!goes || t - begins > MOST) {
            for (int k = 0; k < 2; k++) {
                double f = 0;
                for (int i = 0; i < b.s.n; i++) if (!b.gone(i)) { double q = Math.rint(mean[k][i] / since); f += q; all[k][i] += q * left; }
                lateSum[k] += f * left; lateTurn[k] += f * left * (t - went + 2 * left / 3);
                sums[k] += f * left; turns[k] += f * left * (t - begins + 2 * left / 3);
                if (Math.abs(sums[k]) >= farthest[k]) takes(k);
            }
            return true;
        }
        Arrays.fill(lately, 0);
        for (double[] m : mean) Arrays.fill(m, 0);
        since = 0;
        return false;
    }
    /** Whether what pressed it at most lately would still take it, dying away with so much to come. */
    private boolean goes(int o, double left) {
        double p = lately[o], v = speed[o], x = way[o];
        if (v == 0 && p < 300) return false;
        Break.Plate m = plate(o);
        double holds = m.least, lost = m.lost(), last = 2 * left, h = Math.max(.002, last / 64);
        if (v == 0 && p <= holds) return false;
        for (double t = h / 2; v > 0 || t < last && p * (1 - t / last) > holds; t += h) {
            double was = v;
            v = Math.max(0, v + (Math.max(0, p * (1 - t / Math.max(last, 1e-9))) - holds) * h / m.moving());
            x += .5 * (was + v) * h;
            if (x >= lost) return true;
        }
        return false;
    }
    /** The sum of (1 - v) exp(-v) from u to 1. */
    private static double rest(double u) { return StrictMath.exp(-1) - u * StrictMath.exp(-u); }
}
