package ua.zentix.destruction.law;

import ua.zentix.base.api.Shock;
import ua.zentix.laws.seam.Front;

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

    /** What of the wave comes to each face of a block as the building was found; null: nothing. */
    interface Came { Front.Brings at(int block, int face); }
    /** Whether a charge lies so near that it is in the air worked here. */
    static boolean beside(int[] x, int[] y, int[] z, int cx, int cy, int cz) {
        for (int i = 0; i < x.length; i++) if (Math.max(Math.abs(x[i] - cx), Math.max(Math.abs(y[i] - cy), Math.abs(z[i] - cz))) <= EDGE + 1) return true;
        return false;
    }

    /** Blocks of air worked round a building of that size: its whole box, for a wave comes to all of it. */
    static long cells(int wide, int high, int deep) { return (wide + 2L * EDGE) * (high + EDGE) * (deep + 2L * EDGE); }
    static long cells(int[] x, int[] y, int[] z) { return cells(wide(x), Arrays.stream(y).max().orElse(0) + 1, wide(z)); }
    private static int wide(int[] v) { return v.length == 0 ? 0 : Arrays.stream(v).max().getAsInt() - Arrays.stream(v).min().getAsInt() + 1; }
    /** More is not worked: two thin walls of 150 blocks with a mast at their corner are 2 million and took 16 s, 540,000 took 2.5 s; nine storeys are 26,000 and take a quarter of one. */
    static final long MOST_CELLS = 250_000;

    /** s, at most. */
    static final double STEP = .002;
    /** The front has passed the house and what it stirred up has gone through it: from then on the air is worked by large cells. Half of it or none of them give the same houses within some per cent. */
    double crossed() { return b.last + crossing; }

    final int[] charge;
    private final Front.Curve curve;
    private final Came came;
    /** s from the burst to the rim. */
    double begins;
    private Blown b;

    Wash(int[] charge, Front.Curve curve, Came came) { this.charge = charge; this.curve = curve; this.came = came; }

    // ---- the wave at the rim
    private double rNear, tNear, quick;
    private double[] to, across, up;
    private int a0, b0, na, nb;
    private float[] share;

    /** What comes to the faces, and by that what comes to the rim: along the way of the wave the first face it meets has had what the neighbours have left of it. */
    boolean comes(Blown b, int[] lo, int[] hi) {
        this.b = b;
        int n = b.s.n;
        speed = new double[6 * n]; way = new double[6 * n]; bears = new double[6 * n];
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
        // the place of the rim it comes to first, which over a wide roof is overhead
        double near = 0;
        for (int k : new int[]{0, 2, 1}) { double d = Math.max(0, Math.max(b.box[k] - 1 - charge[k], charge[k] - b.box[k + 3])); near += d * d; }
        double nearest = Math.sqrt(near);
        begins = tNear + (nearest - rNear) / quick;
        // along it, and the blow on its face runs off round the nearest of its edges, there and back
        double deep = Math.abs(to[0]) * (hi[0] - lo[0] + 1) + Math.abs(to[2]) * (hi[2] - lo[2] + 1), wide = Math.abs(to[2]) * (hi[0] - lo[0] + 1) + Math.abs(to[0]) * (hi[2] - lo[2] + 1);
        crossing = (deep + Math.abs(to[1]) * (hi[1] + 1) + Math.min(wide, 2 * (hi[1] + 1))) / Shock.SOUND;
        return true;
    }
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
        double u = since / b.lasts[o];
        if (since < FIRST && u < 1) { double p = Math.max(g, Math.rint(b.peak[o] * (1 - u) * Math.exp(-u) * (1 - since / FIRST))); b.owed[o] += (p - g) * h; return p; }
        if (b.owed[o] <= 0 || g <= 0) return g;
        double back = Math.min(Math.min(g, 2 * b.owed[o] / FIRST), b.owed[o] / h);
        b.owed[o] -= back * h;
        return Math.rint(g - back);
    }

    // ---- a wall: how quick its middle goes that way, m/s, and how far it has gone. The law of Bends, followed in time: pushed on by what presses, held back by what it bears, and lost when it has gone as far as it can. Of one triangle of a push
    // that is Bends' own sum; and a blow with a long wind after it, a push that turns, a neighbour that goes meanwhile need no other
    private double[] speed, way;
    /** {@link Bends.Plate#least} of each face that has been asked for its plate; 0: not yet. */
    private double[] bears;
    /** In the order of the list, for plain loops: what has to press more than so much on a face to move it, nothing if it moves; how much more that is now; the most that pressed it since it was last looked at. */
    private double[] least, over, lately;
    /** Faces something was thrown at in this step. */
    private int[] struck = new int[16];
    private int many;

    private Bends.Plate plate(int o) { Bends.Plate p = b.plates[o]; if (p == null) { int i = o / 6; p = b.plates[o] = Bends.plate(b.t, b.s.x[i], b.s.y[i], b.s.z[i], o % 6 ^ 1); bears[o] = p.least; } return p; }
    /** How far that face has gone of the way it can, as {@link Bends#strain} has it. */
    double bent(int o) { return way[o] <= 0 ? 0 : way[o] / plate(o).lost(); }
    void struck(int o) { if (many == struck.length) struck = Arrays.copyOf(struck, 2 * many); struck[many++] = o; }

    void moves(double h) {
        if (on == null) { int n = b.s.n; on = new double[2][n]; all = new double[2][n]; peakOn = new double[2][n]; blowOn = new double[2][n]; allOn = new double[2][n]; mean = new double[2][n]; late = new double[2][n]; least = new double[6 * n]; over = new double[6 * n]; lately = new double[6 * n]; }
        if (!listed) lists();
        for (int k = 0; k < many; k++) {
            int o = struck[k], q = Arrays.binarySearch(b.list, 0, b.looks, o);
            double thrown = b.thrown(o);
            // what is too deep to bend is not moved by a piece either
            if (q < 0 || b.gone(o / 6) || thrown == 0 || plate(o).least == Double.MAX_VALUE) continue;
            speed[o] += thrown / plate(o).moving();
            least[q] = -Double.MAX_VALUE;
        }
        many = 0;
        overs(b.looks, b.net, least, over, lately);
        int given = -1;
        for (int q = 0; q < b.looks; q++) {
            if (!(over[q] > 0)) continue;
            int o = b.list[q], i = o / 6;
            if (b.gone(i) && i != given) continue;
            Bends.Plate m = plate(o);
            double holds = m.holds(Math.max(1, b.top[q]), b.got[q]), v = Math.max(0, speed[o] + (b.net[q] - holds) * h / m.moving());
            way[o] += .5 * (speed[o] + v) * h;
            speed[o] = v;
            least[q] = v > 0 ? -Double.MAX_VALUE : m.least;
            if (v > 0 && way[o] >= m.lost()) { b.gives(i, o % 6, Bends.Plate.leaves(v)); given = i; leaves(i); }
        }
        loads(h);
    }
    private static void overs(int n, double[] net, double[] least, double[] over, double[] lately) { for (int q = 0; q < n; q++) { over[q] = net[q] - least[q]; lately[q] = Math.max(lately[q], net[q]); } }

    /**
     * Walls have gone: a push of seconds outlasts that, so who was held by them is held from now on as he stands now, and has gone as far of his way as he had. {@link Bends} looks along the lines of a plate through the block, and as deep as a plate
     * may be.
     */
    void opened(int[] went, int many) {
        listed = false;
        this.went = b.now();
        for (int k = 0; k < 2; k++) { System.arraycopy(all[k], 0, late[k], 0, all[k].length); lateSum[k] = lateTurn[k] = 0; }
        int[] lo = b.box;
        int w = lo[3] - lo[0], t = lo[4] - lo[1], d = lo[5] - lo[2];
        // by the line along x, along y, along z
        boolean[] x = new boolean[t * d], y = new boolean[w * d], z = new boolean[w * t];
        for (int j = 0; j < many; j++) {
            int i = went[j], p = b.s.x[i] - lo[0], q = b.s.y[i] - lo[1], r = b.s.z[i] - lo[2];
            b.goes(i);
            for (int e = -Bends.DEEP - 1; e <= Bends.DEEP + 1; e++) {
                if (p + e >= 0 && p + e < w) y[(p + e) * d + r] = z[(p + e) * t + q] = true;
                if (q + e >= 0 && q + e < t) x[(q + e) * d + r] = z[p * t + q + e] = true;
                if (r + e >= 0 && r + e < d) x[q * d + r + e] = y[p * d + r + e] = true;
            }
        }
        for (int i = 0; i < b.s.n; i++) if (!b.gone(i) && !b.s.ground[i]) {
            int p = b.s.x[i] - lo[0], q = b.s.y[i] - lo[1], r = b.s.z[i] - lo[2];
            if (x[q * d + r] || y[p * d + r] || z[p * t + q]) for (int o = 6 * i; o < 6 * i + 6; o++) {
                Bends.Plate was = b.plates[o];
                b.plates[o] = null;
                bears[o] = 0;
                if (way[o] > 0) way[o] *= plate(o).lost() / was.lost();
            }
        }
    }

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
    /** Of a block: its place in these, or -1. */
    private final int[][] place = new int[2][];
    /** A block that gives way takes what presses on it along, and hands the building no more of it. */
    private void leaves(int i) { for (int k = 0; k < 2; k++) { int j = place[k][i]; if (j >= 0) { ahead[k][j] = behind[k][j] = b.looks; on[k][i] = 0; } } }
    private void lists() {
        listed = true;
        for (int q = 0; q < b.looks; q++) { int o = b.list[q]; least[q] = speed[o] > 0 ? -Double.MAX_VALUE : bears[o] > 0 ? bears[o] : plate(o).least; }
        looks();
        for (int k = 0; k < 2; k++) {
            int c = 0, up = 4 * k;
            int[] i1 = new int[b.walls], a = new int[b.walls], z = new int[b.walls];
            Arrays.fill(on[k], 0);
            if (place[k] == null) place[k] = new int[b.s.n];
            Arrays.fill(place[k], -1);
            for (int w = 0; w < b.walls; w++) {
                int i = b.list[b.wall[w]] / 6, p = b.looks, q = b.looks;
                if (b.gone(i)) continue;
                for (int j = b.wall[w]; j < b.wall[w + 1]; j++) { int f = b.list[j] - 6 * i; if (f == up) q = j; else if (f == up + 1) p = j; }
                if (p == q) continue;
                place[k][i] = c;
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
    /** The sum of what pressed on the building since it was last looked at. */
    private double[][] mean;
    private static final double LOOK = .03, MOST = 4;

    /**
     * Whether nothing new can come: the wave is past and its echoes back, and what presses each wall at most just now, for all of the push that is still to come, takes none. What is left presses on the building as it did in the mean.
     */
    boolean over(double most, double h) {
        double t = b.now();
        if (t < b.last + crossing) return false;
        for (int k = 0; k < 2; k++) for (int i = 0; i < on[k].length; i++) mean[k][i] += on[k][i] * h;
        since += h;
        if (since < LOOK) return false;
        double l = Math.E * curve.push(rNear) / curve.peak(rNear), u = (t - tNear) / l, left = u >= 1 ? 0 : l * rest(u) / Air.course(u);
        boolean goes = false;
        for (int q = 0; q < b.looks && !goes; q++) goes = !b.gone(b.list[q] / 6) && goes(b.list[q], lately[q], left);
        if (!goes || t - begins > MOST) { toCome = left; return true; }
        looks();
        return false;
    }
    private double toCome;
    /** It is over: the building has what is still to come, as it pressed in the mean. */
    void ends() {
        double left = toCome, t = b.now();
        for (int k = 0; k < 2; k++) {
            double f = 0;
            for (int i = 0; i < b.s.n; i++) if (!b.gone(i)) { double q = Math.rint(mean[k][i] / since); f += q; all[k][i] += q * left; }
            lateSum[k] += f * left; lateTurn[k] += f * left * (t - went + 2 * left / 3);
            sums[k] += f * left; turns[k] += f * left * (t - begins + 2 * left / 3);
            if (Math.abs(sums[k]) >= farthest[k]) takes(k);
        }
    }
    /** From now on anew. */
    void looks() { Arrays.fill(lately, 0); for (double[] m : mean) Arrays.fill(m, 0); since = 0; }
    /** Whether what pressed it at most lately would still take it, dying away with so much to come. */
    private boolean goes(int o, double p, double left) {
        double v = speed[o], x = way[o];
        if (v == 0 && p < 300) return false;
        Bends.Plate m = plate(o);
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
