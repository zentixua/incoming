package ua.zentix.destruction.law;

import java.util.Arrays;

/**
 * The air of several lands at once: each has the lead's quick air ({@link Air}) in a box of its own, on its own grid, and here is worked only what they have in common. A point belongs to the smallest land that holds it ({@link Space}). So what a craft
 * holds is taken out of the cells of the larger lands: a cell it cuts is a piece here, as large as what is left of it, its faces as wide as what is left of them; less than {@link #LEAST} goes to the neighbour it has most of a face with. Where a
 * craft's open block looks out of it there is an opening to whoever owns the places before it. Speeds, flows and steps are the quick air's own, so a land with no craft near is worked to the last bit as if this were not there.
 * <p>Once a tick {@link #make}: only the look at the pose of the tick's end is new, rooms go evenly from one look to the next, and the hull's work on them is named.
 */
final class Airs {
    static final double LEAST = Double.parseDouble(System.getProperty("least", ".3"));
    /** Looks a side at a cell and at a face; and at a door. Each look is a small cube that may lie in a craft in part, so rooms change evenly as it moves: of looks that say yes or no a cell's room jumped, and beat on the air. */
    static final int Q = Integer.getInteger("looks", 2), DOORS = 4;
    private static final double G = 1.4, G1 = .4, P0 = Air.P0, RHO0 = Air.RHO0, E0 = P0 / G1, WIDE = .25;
    final Space s;
    final Air[] box;
    private final Look[] look;
    /** By land and place of its box: what of it a smaller land has, of the cell and of its three upper faces, at the last look and at the tick's end; its piece here. */
    private final float[][][] had, will;
    private final int[][] piece;
    private final int[][] touched, touchedWill;
    private final int[] many, manyWill;
    /** Pieces. */
    int n;
    private int[] land = new int[256], main = new int[256];
    private double[] room = new double[256], then = new double[256], e = new double[256], mass = new double[256], smoke = new double[256], sum = new double[256], rate = new double[256], out = new double[256];
    private double[][] jet = new double[3][256];
    /** The cells of the pieces: whose, where, how much of the room is theirs now and at the tick's end. */
    private int cells;
    private int[] of = new int[256], at = new int[256], in = new int[256];
    private double[] now = new double[256], end = new double[256];
    /** Openings: from and to (a piece, or ~place in the box; {@link #SKY}), the boxes of both, the face whose speed the boxes see, m², the jet's part of them. */
    int k;
    static final int SKY = Integer.MIN_VALUE;
    private int[] a = new int[512], b = new int[512], la = new int[512], lb = new int[512], face = new int[512], way = new int[512];
    private double[] area = new double[512], wide = new double[512], u = new double[512], kin = new double[512], up = new double[512], goes = new double[512], ra = new double[512], total = new double[512];
    /** Of openings between two lands: the way through in the axes of the one it leads to. */
    private double[][] wb = new double[3][512];
    int doors;
    double work, lost, left, lostMass;
    private final double[] o = new double[3], w = new double[3];

    /** @param boxes by land of the space, what of it is worked: x0 y0 z0 x1 y1 z1, the last outside, as Air has it */
    Airs(Space s, int[][] boxes, double[] source, double dt) {
        this.s = s;
        int m = s.of.length;
        sky = new boolean[m][]; before = new float[m][][]; none = new boolean[m][]; moving = new float[m][][]; box = new Air[m]; look = new Look[m]; had = new float[m][][]; will = new float[m][][]; piece = new int[m][]; touched = new int[m][256]; touchedWill = new int[m][256]; many = new int[m]; manyWill = new int[m];
        for (int l = 0; l < m; l++) {
            Land a = s.of[l];
            // a craft's box is one wider: what it does not hold is shut, so nothing of it is the sky's
            box[l] = a.craft ? new Air((x, y, z) -> shut(a, x, y, z), a.x0 - 1, a.y0 - 1, a.z0 - 1, a.x0 + a.nx + 1, a.y0 + a.ny + 1, a.z0 + a.nz + 1) : new Air((x, y, z) -> shut(a, x, y, z), boxes[l][0], boxes[l][1], boxes[l][2], boxes[l][3], boxes[l][4], boxes[l][5]);
            if (!a.craft) box[l].from(source[0], source[1], source[2]);
            look[l] = a.craft ? new Look(a) : null;
            int all = box[l].all;
            had[l] = new float[4][all]; sky[l] = new boolean[all]; for (int i = 0; i < all; i++) { int r = i % box[l].n, h = i / box[l].n - 1; sky[l][i] = h < 0 || h >= box[l].ny || box[l].sky(r / box[l].nz, h, r % box[l].nz); }
            before[l] = new float[3][all]; for (float[] f : before[l]) Arrays.fill(f, -1); none[l] = new boolean[all]; moving[l] = new float[3][all]; will[l] = new float[4][all]; piece[l] = new int[all];
            Arrays.fill(piece[l], -1);
        }
        seen(s.at, had, touched, many);
        make(dt);
    }
    private boolean shut(Land a, int x, int y, int z) { int c = a.cell(x, y, z); return c < 0 ? a.craft || a.cells.at(x, y, z).solid() : !a.holds[c] || a.wall(c); }

    // ---- looks

    /** What a craft holds with an edge of two round it, and which of its cells are so deep in it, or so far off, that no look at a cell of another land whose middle is there can differ. */
    private static final class Look {
        final Land a;
        final int ny, nz;
        final boolean[] holds;
        final byte[] deep;
        /** 1 where a craft has the place, by places a {@link #Q}th of a block apart: between them a look's share goes evenly, which is the share of a cube that wide lying along the craft's blocks. */
        final float[] fine;
        final int fy, fz;
        int[] door = new int[0];
        Look(Land a) {
            this.a = a;
            ny = a.ny + 4; nz = a.nz + 4;
            holds = new boolean[(a.nx + 4) * ny * nz];
            deep = new byte[holds.length];
            for (int c = 0; c < a.holds.length; c++) holds[((c % a.nx + 2) * ny + c / a.nx % a.ny + 2) * nz + c / a.nx / a.ny + 2] = a.holds[c];
            for (int x = 1; x < a.nx + 3; x++) for (int y = 1; y < ny - 1; y++) for (int z = 1; z < nz - 1; z++) {
                int is = 0;
                for (int i = 0; i < 27; i++) if (holds[((x + i % 3 - 1) * ny + y + i / 3 % 3 - 1) * nz + z + i / 9 - 1]) is++;
                deep[(x * ny + y) * nz + z] = (byte) (is == 27 ? 2 : is > 0 ? 1 : 0);
            }
            fy = ny * Q; fz = nz * Q;
            fine = new float[(a.nx + 4) * Q * fy * fz];
            for (int i = 0; i < fine.length; i++) fine[i] = holds[(i / fz / fy / Q * ny + i / fz % fy / Q) * nz + i % fz / Q] ? 1 : 0;
            doors();
        }
        /** Faces of its open blocks that look out of it: cell, way. */
        void doors() {
            int[] d = new int[64];
            int m = 0;
            for (int c = 0; c < a.holds.length; c++) if (a.holds[c] && !a.wall(c)) for (int k = 0; k < 6; k++) {
                int t = a.cell(a.x(c) + Land.D[k][0], a.y(c) + Land.D[k][1], a.z(c) + Land.D[k][2]);
                if (t >= 0 && a.holds[t]) continue;
                if (m + 2 > d.length) d = Arrays.copyOf(d, 2 * m);
                d[m++] = c; d[m++] = k;
            }
            door = Arrays.copyOf(d, m);
        }
    }

    private final double[] t = new double[12];
    private static final int IN = Q * Q * Q, F = Integer.getInteger("facelooks", 2), ALL = IN + 3 * F * F;
    private final float[] fx = new float[ALL], fy = new float[ALL], fz = new float[ALL];
    int looked;
    /** Into {@code v} what the crafts have of the cells of all larger lands. */
    private void seen(Stance[] pose, float[][][] v, int[][] list, int[] many) {
        for (int l = 0; l < box.length; l++) { for (float[] f : v[l]) for (int i = 0; i < many[l]; i++) f[list[l][i]] = 0; many[l] = 0; }
        for (int c = 0; c < box.length; c++) if (look[c] != null) for (int l = c + 1; l < box.length; l++) {
            Look k = look[c];
            Land a = k.a;
            Air x = box[l];
            turn(pose[l], pose[c], a);
            // the land's cells round the craft
            double[] lo = {1e9, 1e9, 1e9}, hi = {-1e9, -1e9, -1e9};
            for (int i = 0; i < 8; i++) {
                pose[c].world(a.x0 + (i & 1) * a.nx, a.y0 + (i >> 1 & 1) * a.ny, a.z0 + (i >> 2) * a.nz, w);
                pose[l].own(w[0], w[1], w[2], o);
                for (int j = 0; j < 3; j++) { lo[j] = Math.min(lo[j], o[j]); hi[j] = Math.max(hi[j], o[j]); }
            }
            int x0 = Math.max(1, (int) Math.floor(lo[0] - 1e-6) - x.x0), x1 = Math.min(x.nx - 2, (int) Math.floor(hi[0] + 1e-6) - x.x0), y0 = Math.max(1, (int) Math.floor(lo[1] - 1e-6) - x.y0), y1 = Math.min(x.ny - 2, (int) Math.floor(hi[1] + 1e-6) - x.y0), z0 = Math.max(1, (int) Math.floor(lo[2] - 1e-6) - x.z0), z1 = Math.min(x.nz - 2, (int) Math.floor(hi[2] + 1e-6) - x.z0);
            // one cell lower as well: of its upper faces some are cut
            for (int iy = Math.max(1, y0 - 1); iy <= y1; iy++) for (int ix = Math.max(1, x0 - 1); ix <= x1; ix++) for (int iz = Math.max(1, z0 - 1); iz <= z1; iz++) {
                double px = ix + x.x0 + .5, py = iy + x.y0 + .5, pz = iz + x.z0 + .5, cx = t[0] * px + t[1] * py + t[2] * pz + t[9], cy = t[3] * px + t[4] * py + t[5] * pz + t[10], cz = t[6] * px + t[7] * py + t[8] * pz + t[11];
                if (cx < 1.1 || cy < 1.1 || cz < 1.1 || cx > a.nx + 2.9 || cy > a.ny + 2.9 || cz > a.nz + 2.9) continue;
                byte is = k.deep[((int) cx * k.ny + (int) cy) * k.nz + (int) cz];
                if (is == 0) continue;
                float in = 1, f0 = 1, f1 = 1, f2 = 1;
                if (is == 1) {
                    in = looks(k, (float) cx, (float) cy, (float) cz, 0, IN);
                    // a cell that is all a craft's has no faces
                    if (in < 1) { f0 = looks(k, (float) cx, (float) cy, (float) cz, IN, IN + F * F); f1 = looks(k, (float) cx, (float) cy, (float) cz, IN + F * F, IN + 2 * F * F); f2 = looks(k, (float) cx, (float) cy, (float) cz, IN + 2 * F * F, ALL); }
                    if (in + f0 + f1 + f2 < 1e-4) continue;
                }
                int i = x.i(ix, iy, iz);
                float[][] t = v[l];
                if (t[0][i] == 0 && t[1][i] == 0 && t[2][i] == 0 && t[3][i] == 0) { if (many[l] == list[l].length) list[l] = Arrays.copyOf(list[l], 2 * many[l]); list[l][many[l]++] = i; }
                // two crafts share no place
                t[0][i] = Math.min(1, t[0][i] + in); t[1][i] = Math.min(1, t[1][i] + f0); t[2][i] = Math.min(1, t[2][i] + f1); t[3][i] = Math.min(1, t[3][i] + f2);
            }
        }
    }
    /** From a land's own places to a craft's, its edge of two included; and where the looks fall from a cell's middle. */
    private void turn(Stance l, Stance c, Land a) {
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) { double v = 0; for (int h = 0; h < 3; h++) v += c.r[3 * h + i] * l.r[3 * h + j]; t[3 * i + j] = v; }
        l.world(0, 0, 0, w);
        c.own(w[0], w[1], w[2], o);
        t[9] = o[0] - a.x0 + 2 + 1e-5; t[10] = o[1] - a.y0 + 2 + 1e-5; t[11] = o[2] - a.z0 + 2 + 1e-5;
        for (int i = 0; i < ALL; i++) {
            int f = i < IN ? -1 : (i - IN) / (F * F), j = i < IN ? i : (i - IN) % (F * F), Q = i < IN ? Airs.Q : F;
            double x, y, z, p = (j % Q + .5) / Q - .5, q = (j / Q % Q + .5) / Q - .5;
            if (f < 0) { x = p; y = q; z = (j / Q / Q + .5) / Q - .5; } else { x = f == 0 ? .5 : p; y = f == 1 ? .5 : f == 0 ? p : q; z = f == 2 ? .5 : q; }
            fx[i] = (float) (Airs.Q * (t[0] * x + t[1] * y + t[2] * z)); fy[i] = (float) (Airs.Q * (t[3] * x + t[4] * y + t[5] * z)); fz[i] = (float) (Airs.Q * (t[6] * x + t[7] * y + t[8] * z));
        }
    }
    /** Share of these looks that is a craft's: each a cube of 1 / {@link #Q}, taken as if it lay along the craft's own blocks. */
    private float looks(Look k, float x, float y, float z, int from, int to) {
        float m = 0;
        float[] h = k.fine;
        int nz = k.fz, n = k.fy * nz;
        looked += to - from;
        x = x * Q - .5f; y = y * Q - .5f; z = z * Q - .5f;
        for (int i = from; i < to; i++) {
            float a = x + fx[i], b = y + fy[i], c = z + fz[i];
            int ia = (int) a, ib = (int) b, ic = (int) c, at = ia * n + ib * nz + ic;
            a -= ia; b -= ib; c -= ic;
            float p = h[at] + c * (h[at + 1] - h[at]), q = h[at + nz] + c * (h[at + nz + 1] - h[at + nz]), r = h[at + n] + c * (h[at + n + 1] - h[at + n]), t = h[at + n + nz] + c * (h[at + n + nz + 1] - h[at + n + nz]);
            p += b * (q - p); r += b * (t - r);
            m += p + a * (r - p);
        }
        m /= to - from;
        // a whole one is whole whatever its rounding
        return m > .9999f ? 1 : m < 1e-4f ? 0 : m;
    }

    // ---- what belongs to whom, once a tick

    static final boolean PROBE = Boolean.getBoolean("probe");
    private static final long[] TOOK = new long[8];
    private static long last;
    private static void took(int i) { if (!PROBE) return; long t = System.nanoTime(); if (i >= 0) TOOK[i] += t - last; last = t; }
    static String probe() { StringBuilder b = new StringBuilder("  apart, looks, pieces, slivers, doors, rooms, faces, boxes: "); for (int i = 0; i < 8; i++) { b.append(String.format("%.1f ", TOOK[i] / 1e6)); TOOK[i] = 0; } return b + "ms in all"; }
    /** For the next {@code dt} s: where the lands go is in their poses. */
    void make(double dt) {
        took(-1);
        apart();
        took(0);
        Space e = s.as(0);
        for (int l = 0; l < box.length; l++) e.at[l] = s.at[l].later(dt);
        seen(e.at, will, touchedWill, manyWill);
        ending = e;
        took(1);
        join(dt);
    }
    private Space ending;
    /** That time is over: the next begins where the lands are then, by their mods' word; {@code null}: where they were to be. */
    void over(Stance[] pose) {
        if (pose == null) { System.arraycopy(ending.at, 0, s.at, 0, s.at.length); swap(); return; }
        System.arraycopy(pose, 0, s.at, 0, s.at.length);
        boolean as = true;
        for (int l = 0; l < box.length; l++) as &= look[l] == null || near(pose[l], ending.at[l], s.of[l]);
        if (as) { swap(); return; }
        seen(s.at, had, touched, many);
    }
    private void swap() { for (int l = 0; l < box.length; l++) { float[][] x = had[l]; had[l] = will[l]; will[l] = x; int[] q = touched[l]; touched[l] = touchedWill[l]; touchedWill[l] = q; int m = many[l]; many[l] = manyWill[l]; manyWill[l] = m; } }
    /** Blocks have gone in the middle of the tick, {@code dt} s after it was last looked at: what they filled is the air's. {@code gone}: land, x, y, z; they are marked in their lands already. */
    void opened(double dt, java.util.List<int[]> gone) {
        apart();
        for (int[] g : gone) box[g[0]].opens(g[1], g[2], g[3]);
        boolean moves = false;
        for (int l = 0; l < box.length; l++) { s.at[l] = s.at[l].later(dt); moves |= dt > 0 && !still(s.at[l]); }
        if (moves) seen(s.at, had, touched, many);
        for (int l = 0; l < look.length; l++) if (look[l] != null) for (int[] g : gone) if (g[0] == l) { look[l].doors(); break; }
        join(left);
    }
    /** Whether a craft is where it was foretold, to a hundredth of a block at its corners. */
    private boolean near(Stance a, Stance b, Land l) {
        for (int i = 0; i < 8; i++) {
            double x = l.x0 + (i & 1) * l.nx, y = l.y0 + (i >> 1 & 1) * l.ny, z = l.z0 + (i >> 2) * l.nz;
            a.world(x, y, z, w); b.world(x, y, z, o);
            if (Math.abs(w[0] - o[0]) + Math.abs(w[1] - o[1]) + Math.abs(w[2] - o[2]) > .01) return false;
        }
        return true;
    }
    static boolean still(Stance p) { for (int i = 0; i < 3; i++) if (p.speed[i] != 0 || p.spin[i] != 0) return false; return true; }

    /** Each cell takes its share of its piece home, motion as warmth: the next step pays for it again. */
    private void apart() {
        // what moves in a face waits there too: given back as warmth and taken again it beat on the small pieces once a tick, and their swing grew
        if (oldFace.length < k) { oldFace = new int[a.length]; oldWay = new int[a.length]; oldLand = new int[a.length]; }
        olds = k;
        doorsWere = 0;
        for (int l = 0; l < k; l++) before[la[l]][axis(l)][face[l]] = (float) total[l];
        for (int l = 0; l < k; l++) if (way[l] >= 3 && way[l] < 9) { if (doorWas.length <= doorsWere) { doorWas = Arrays.copyOf(doorWas, 2 * doorsWere + 16); doorU = Arrays.copyOf(doorU, 2 * doorsWere + 16); } doorWas[doorsWere] = name(l); doorU[doorsWere++] = u[l]; }
        for (int l = 0; l < k; l++) { int g = axis(l); moving[la[l]][g][face[l]] += (float) kin[l]; oldFace[l] = face[l]; oldWay[l] = g; oldLand[l] = la[l]; }
        // a face's speed, the mean of its openings, waits in the box for who comes after
        for (int l = 0; l < k; l++) box[la[l]].u[axis(l)][face[l]] = 0;
        for (int l = 0; l < k; l++) { int g = way[l]; box[la[l]].u[axis(l)][face[l]] += (float) ((g >= 3 && (g - 3) % 2 == 1 ? -u[l] : u[l]) * area[l] / total[l]); }
        for (int c = 0; c < cells; c++) {
            int p = in[c], i = at[c];
            Air x = box[of[c]];
            double f = now(c) / room[p];
            if (!(f > 0)) continue;
            none[of[c]][i] = false;
            x.e[i] = (float) (f * e[p]); x.mass[i] = (float) (f * mass[p]); gas(x)[i] = (float) (f * smoke[p]); x.sum[i] = (float) (f * sum[p]); x.motion[i] = 0;
        }
    }
    private long[] doorWas = new long[0];
    private double[] doorU = new double[0];
    private int doorsWere;
    /** An opening between two lands: its face and the place it leads to. */
    private long name(int l) { return ((long) la[l] << 28 | face[l]) << 32 | (long) way[l] << 28 | (b[l] == SKY ? 0xFFFFFFFL : b[l] >= 0 ? main[b[l]] : ~b[l]); }
    private float[][][] moving;
    private int[] oldFace = new int[0], oldWay = oldFace, oldLand = oldFace;
    private int olds;
    /** What moved in faces that are no more is warmth beside them. */
    private void stopped() {
        for (int q = 0; q < olds; q++) {
            int l = oldLand[q], g = oldWay[q], i = oldFace[q];
            double j = moving[l][g][i];
            if (j == 0) continue;
            moving[l][g][i] = 0;
            int j1 = i + box[l].by[g];
            if (heats(l, i, j)) continue;
            if (!heats(l, j1, j)) box[l].outEnergy += j;
        }
    }
    private boolean heats(int l, int i, double j) { int p = piece[l][i]; if (sky(l, i) || p == -2) return false; if (p == -1) { if (!air(l, i)) return false; box[l].e[i] += (float) j; } else e[mine(l, i)] += j; return true; }
    private double now(int c) { return now[c] + (end[c] - now[c]) * gone; }
    /** Share of the tick that is past, for the cells' rooms. */
    private double gone;

    private int[] rest = new int[256], changed = new int[1024];
    private int nc;
    private int[] wasAt = new int[256], wasOf = new int[256], tookAt = new int[256], tookOf = new int[256];
    /** Places of the boxes that are not theirs just now: pieces, slivers and what is all a craft's. */
    private int taken;
    private void take(int l, int i) { if (taken == wasAt.length) { wasAt = Arrays.copyOf(wasAt, 2 * taken); wasOf = Arrays.copyOf(wasOf, 2 * taken); } wasOf[taken] = l; wasAt[taken++] = i; if (box[l].air[i] != 0) change(l, i); }
    private void join(double dt) {
        int was = taken;
        nc = 0;
        // what were pieces and may be none now: back to the boxes
        for (int c = 0; c < was; c++) piece[wasOf[c]][wasAt[c]] = -1;
        int[] mine = wasOf, hers = wasAt;
        wasOf = tookOf; wasAt = tookAt; tookOf = mine; tookAt = hers;
        taken = 0;
        n = 0; cells = 0; k = 0; doors = 0; gone = 0; left = dt;
        int late = 0;
        for (int l = 0; l < box.length; l++) for (int turn = 0; turn < 2; turn++) {
            int[] list = turn == 0 ? touchedWill[l] : touched[l];
            int m = turn == 0 ? manyWill[l] : many[l];
            for (int q = 0; q < m; q++) {
                int i = list[q];
                float[][] v = will[l];
                if (turn == 1 && (v[0][i] != 0 || v[1][i] != 0 || v[2][i] != 0 || v[3][i] != 0) || !air(l, i)) continue;
                double r0 = 1 - had[l][0][i], r1 = 1 - will[l][0][i];
                take(l, i);
                if (Math.min(r0, r1) >= LEAST) piece(l, i, r0, r1);
                else { piece[l][i] = -2; if (Math.max(r0, r1) > 0 || !none[l][i]) { if (2 * late + 2 > rest.length) rest = Arrays.copyOf(rest, 2 * rest.length); rest[2 * late] = l; rest[2 * late++ + 1] = i; } else empty(l, i); }
            }
        }
        took(2);
        // what is left of a cell goes to the neighbour it has most of a face with; of two alike to the larger, then to where the charge is not asked: the place nearer the land's own middle
        for (int turn = 0; late > 0 && turn < 4; turn++) {
            int still = 0;
            int first = cells;
            for (int q = 0; q < late; q++) {
                int l = rest[2 * q], i = rest[2 * q + 1];
                any = turn == 3;
                int d = most(l, i), best = d < 0 ? -1 : i + (d % 2 == 0 ? 1 : -1) * box[l].by[d / 2];
                if (best < 0) { rest[2 * still] = l; rest[2 * still++ + 1] = i; continue; }
                int p = piece[l][best] >= 0 ? piece[l][best] : piece[l][best] == -1 ? whole(l, best) : mine(l, best);
                cell(p, l, i, 1 - had[l][0][i], 1 - will[l][0][i]);
            }
            for (int c = first; c < cells; c++) if (piece[of[c]][at[c]] == -2) piece[of[c]][at[c]] = -3 - in[c];
            if (still == late && turn < 3) turn = 2;
            late = still;
        }
        // shut in on all sides with gas in it: a named loss
        for (int q = 0; q < late; q++) { Air x = box[rest[2 * q]]; int i = rest[2 * q + 1]; lost += x.e[i]; lostMass += x.mass[i]; empty(rest[2 * q], i); }
        took(3);
        doors();
        took(4);
        for (int p = 0; p < n; p++) { room[p] = 0; then[p] = 0; e[p] = 0; mass[p] = 0; smoke[p] = 0; sum[p] = 0; }
        for (int c = 0; c < cells; c++) {
            int p = in[c], i = at[c];
            Air x = box[of[c]];
            room[p] += now[c]; then[p] += end[c];
            if (!none[of[c]][i]) { e[p] += x.e[i] + x.motion[i]; mass[p] += first ? RHO0 * now[c] : x.mass[i]; }
            smoke[p] += gas(x)[i]; sum[p] += x.sum[i];
            empty(of[c], i);
        }
        for (int p = 0; p < n; p++) { room[p] = Math.max(room[p], .02); then[p] = Math.max(then[p], .02); if (mass[p] < 1e-4) mass[p] = 1e-4; }
        took(5);
        faces();
        for (int l = 0; l < k; l++) moving[la[l]][axis(l)][face[l]] = 0;
        for (int q = 0; q < olds; q++) before[oldLand[q]][oldWay[q]][oldFace[q]] = -1;
        stopped();
        first = false;
        // what was a piece and is the box's own again
        for (int c = 0; c < was; c++) if (piece[tookOf[c]][tookAt[c]] == -1) change(tookOf[c], tookAt[c]);
        took(6);
        boxes();
        took(7);
    }
    /** In the boxes' own loops a place with no air of theirs is calm air. */
    private void empty(int l, int i) { Air x = box[l]; x.motion[i] = 0; x.e[i] = 0; x.mass[i] = (float) RHO0; gas(x)[i] = 0; x.sum[i] = 0; none[l][i] = true; }
    /** By place: no gas is there, for a smaller land had all of it. */
    private boolean[][] none;
    private boolean first = true;
    /** The way to the neighbour a cell has most of a face with that is a piece or air of the box; -1: none. */
    private int most(int l, int i) {
        int best = -1;
        double most = 0;
        for (int d = 0; d < 6; d++) {
            int j = i + (d % 2 == 0 ? 1 : -1) * box[l].by[d / 2];
            if (!air(l, j) || sky(l, j) || piece[l][j] < -1 && !(mine(l, j) >= 0)) continue;
            double f = open(l, i, d) + 1e-3 * (1 - Math.max(had[l][0][j], will[l][0][j])) + (any ? 1e-3 : 0);
            if (f > most + 1e-9 && f > (any ? 0 : 2e-3)) { most = f; best = d; }
        }
        return best;
    }
    private boolean any;
    private int mine(int l, int i) { int p = piece[l][i]; return p <= -3 ? -3 - p : p; }
    /** By place: the open sky round a box. */
    private final boolean[][] sky;
    private boolean sky(int l, int i) { return sky[l][i]; }
    /** Whether there is air, whoever holds it. */
    private boolean air(int l, int i) { return box[l].there[i] > 0; }
    private void change(int l, int i) { if (nc + 2 > changed.length) changed = Arrays.copyOf(changed, 2 * changed.length); changed[nc++] = l; changed[nc++] = i; }
    private int whole(int l, int i) { take(l, i); return piece(l, i, 1 - had[l][0][i], 1 - will[l][0][i]); }
    private int piece(int l, int i, double r0, double r1) {
        if (n == land.length) { int m = 2 * n; land = Arrays.copyOf(land, m); main = Arrays.copyOf(main, m); room = Arrays.copyOf(room, m); then = Arrays.copyOf(then, m); e = Arrays.copyOf(e, m); mass = Arrays.copyOf(mass, m); smoke = Arrays.copyOf(smoke, m); sum = Arrays.copyOf(sum, m); rate = Arrays.copyOf(rate, m); out = Arrays.copyOf(out, m); for (int c = 0; c < 3; c++) jet[c] = Arrays.copyOf(jet[c], m); }
        land[n] = l; main[n] = i; piece[l][i] = n;
        cell(n, l, i, r0, r1);
        return n++;
    }
    private void cell(int p, int l, int i, double r0, double r1) {
        if (cells == of.length) { int m = 2 * cells; of = Arrays.copyOf(of, m); at = Arrays.copyOf(at, m); in = Arrays.copyOf(in, m); now = Arrays.copyOf(now, m); end = Arrays.copyOf(end, m); }
        of[cells] = l; at[cells] = i; in[cells] = p; now[cells] = r0; end[cells++] = r1;
    }
    /** What of a face no smaller land covers: the mean of the tick's two ends. */
    private double open(int l, int i, int d) {
        int j = d % 2 == 0 ? i : i - box[l].by[d / 2], c = 1 + d / 2;
        return 1 - .5 * (had[l][c][j] + will[l][c][j]);
    }

    private void link(int from, int l, int to, int m, double f, double jet, int face, int way, double up, double part) {
        if (k == a.length) { int q = 2 * k; a = Arrays.copyOf(a, q); b = Arrays.copyOf(b, q); la = Arrays.copyOf(la, q); lb = Arrays.copyOf(lb, q); this.face = Arrays.copyOf(this.face, q); this.way = Arrays.copyOf(this.way, q); area = Arrays.copyOf(area, q); wide = Arrays.copyOf(wide, q); u = Arrays.copyOf(u, q); kin = Arrays.copyOf(kin, q); this.up = Arrays.copyOf(this.up, q); goes = Arrays.copyOf(goes, q); ra = Arrays.copyOf(ra, q); total = Arrays.copyOf(total, q); for (int c = 0; c < 3; c++) wb[c] = Arrays.copyOf(wb[c], q); }
        a[k] = from; la[k] = l; b[k] = to; lb[k] = m; area[k] = f; wide[k] = jet; this.face[k] = face; this.way[k] = way; this.up[k] = up; goes[k] = 0; kin[k] = moving[l][way][face] * part; total[k] = f;
        // what went through this face goes on
        Air x = box[l];
        double was = before[l][way][face] >= 0 ? before[l][way][face] : first ? 0 : x.open[way][face], v = x.u[way][face];
        // and what a hull had shut until now went with the hull: there the air begins as fast as it
        if (f > was + 1e-6) v = (v * was + swept(l, face, way) * (f - was)) / f;
        u[k] = v;
        k++;
    }

    private float[][][] before;
    /** How fast the craft that is nearest to a face goes through it. */
    private double swept(int l, int i, int g) {
        Air x = box[l];
        int r = i % x.n;
        s.at[l].world(r / x.nz + x.x0 + (g == 0 ? 1 : .5), i / x.n - 1 + x.y0 + (g == 1 ? 1 : .5), r % x.nz + x.z0 + (g == 2 ? 1 : .5), w);
        double wx = w[0], wy = w[1], wz = w[2];
        for (int c = 0; c < l; c++) if (look[c] != null) {
            s.at[c].own(wx, wy, wz, o);
            Land a = s.of[c];
            if (o[0] < a.x0 - 2 || o[1] < a.y0 - 2 || o[2] < a.z0 - 2 || o[0] > a.x0 + a.nx + 2 || o[1] > a.y0 + a.ny + 2 || o[2] > a.z0 + a.nz + 2) continue;
            double[] v = s.at[c].speed(wx, wy, wz), q = s.at[l].speed(wx, wy, wz), n = s.at[l].in(v[0] - q[0], v[1] - q[1], v[2] - q[2]);
            return n[g];
        }
        return 0;
    }
    /** Of a craft's open blocks that look out of it: to whoever owns the places before them. */
    private void doors() {
        int[] who = new int[DOORS * DOORS], whose = new int[DOORS * DOORS], times = new int[DOORS * DOORS];
        for (int l = 0; l < box.length; l++) if (look[l] != null) {
            Land a = s.of[l];
            Air x = box[l];
            int[] door = look[l].door;
            Stance mid = s.at[l].later(left / 2);
            for (int q = 0; q < door.length; q += 2) {
                int c = door[q], d = door[q + 1], g = d / 2, i = x.i(a.x(c) - x.x0, a.y(c) - x.y0, a.z(c) - x.z0), m = 0;
                if (piece[l][i] < -1) continue;
                for (int y = 0; y < DOORS * DOORS; y++) {
                    // a little off it, then half a block: asked at the door itself it was shut for a tick whenever it passed from block to block
                    int to = -1, in = 0;
                    boolean shut = false;
                    for (int far = 0; far < 2; far++) {
                        double f = far == 0 ? .5 / DOORS + .03 : .6, h = d % 2 == 0 ? 1 + f : -f, p = (y % DOORS + .5) / DOORS, r = (y / DOORS + .5) / DOORS;
                        mid.world(a.x(c) + (g == 0 ? h : p), a.y(c) + (g == 1 ? h : g == 0 ? p : r), a.z(c) + (g == 2 ? h : r), w);
                        int t = owner(w, mid);
                        if (t == -2) { shut = true; break; }
                        if (t < 0) { to = SKY; in = box.length - 1; break; }
                        if (ownerLand == l) { shut = true; break; }
                        if (ownerLand < l && look[ownerLand] != null) { shut = true; break; }
                        int p0 = piece[ownerLand][t];
                        if (p0 == -2) continue;
                        to = t; in = ownerLand; break;
                    }
                    if (shut || to == -1) continue;
                    if (to >= 0) { int p0 = piece[in][to]; to = p0 == -1 ? whole(in, to) : mine(in, to); }
                    int j = 0;
                    while (j < m && (who[j] != to || whose[j] != in)) j++;
                    if (j == m) { who[m] = to; whose[m] = in; times[m++] = 0; }
                    times[j]++;
                }
                if (m == 0) continue;
                // edges beside the door draw the stream together as in the quick air
                int edges = 0;
                for (int y = 0; y < 3; y++) if (y != g) for (int z = -1; z < 2; z += 2) if (!air(l, i + z * x.by[y])) edges++;
                double[] v = mid.out(Land.D[d][0], Land.D[d][1], Land.D[d][2]);
                mid.world(a.x(c) + .5 + .5 * Land.D[d][0], a.y(c) + .5 + .5 * Land.D[d][1], a.z(c) + .5 + .5 * Land.D[d][2], w);
                double[] sp = mid.speed(w[0], w[1], w[2]);
                int from = piece[l][i] >= 0 ? piece[l][i] : ~i, sign = d % 2 == 0 ? 1 : -1, f = sign > 0 ? i : i - x.by[g];
                int free = 0;
                for (int j = 0; j < m; j++) free += times[j];
                for (int j = 0; j < m; j++) {
                    link(from, l, who[j], whose[j], times[j] / (double) (DOORS * DOORS), 1 - Air_EDGE * edges, f, g, v[1], times[j] / (double) free);
                    Stance other = s.at[whose[j]];
                    double[] so = other.speed(w[0], w[1], w[2]), in = other.in(v[0], v[1], v[2]);
                    goes[k - 1] = (sp[0] - so[0]) * v[0] + (sp[1] - so[1]) * v[1] + (sp[2] - so[2]) * v[2];
                    u[k - 1] *= sign; total[k - 1] = free / (double) (DOORS * DOORS);
                    for (int y = 0; y < 3; y++) wb[y][k - 1] = in[y];
                    this.way[k - 1] = 3 + d;
                    // one of several openings of a face keeps its own speed: their mean, once a tick, was a blow to the small pieces there
                    long name = name(k - 1);
                    for (int y = 0; y < doorsWere; y++) if (doorWas[y] == name) u[k - 1] = doorU[y];
                    // the first time the hull lets a face free, its air goes with the hull
                    doors++;
                }
            }
        }
    }
    private static final double Air_EDGE = .075;
    private int ownerLand;
    /** Where a land is in the middle of what is left of the tick: whoever asks whose a place is asks by that. */
    Stance mid(int l) { return s.at[l].later(left / 2); }
    /** Place in the box of whoever has that point of the world; -1: past the boxes; -2: a wall. */
    private int owner(double[] w, Stance from) {
        int open = -1, land = -1;
        for (int l = 0; l < box.length; l++) {
            Land a = s.of[l];
            s.at[l].later(left / 2).own(w[0], w[1], w[2], o);
            int x = (int) Math.floor(o[0] + 1e-7), y = (int) Math.floor(o[1] + 1e-7), z = (int) Math.floor(o[2] + 1e-7), c = a.cell(x, y, z);
            if (a.craft && (c < 0 || !a.holds[c])) continue;
            if (c >= 0 ? a.wall(c) : a.cells.at(x, y, z).solid()) { ownerLand = l; return -2; }
            if (open >= 0) continue;
            int i = box[l].at(x, y, z);
            if (i >= 0) { open = i; land = l; }
        }
        ownerLand = land;
        return open;
    }

    /** A cell that is to be a neighbour's soon has its other faces shut little by little: shut at once, what went through them stopped like water before a tap. */
    private double narrow(int p, int d) { return d == keeps[p] ? 1 : shuts[p]; }
    private double[] shuts = new double[256];
    private int[] keeps = new int[256];
    private static final double WIDE_FROM = Double.parseDouble(System.getProperty("ramp", "0"));
    /** The openings of the pieces within their own land. */
    private void faces() {
        if (shuts.length < n) { shuts = new double[land.length]; keeps = new int[land.length]; }
        for (int p = 0; p < n; p++) {
            int l = land[p], i = main[p];
            double r = 1 - Math.max(had[l][0][i], will[l][0][i]);
            shuts[p] = WIDE_FROM <= 0 ? 1 : Math.min(1, (r - LEAST) / WIDE_FROM);
            keeps[p] = shuts[p] < 1 ? most(l, i) : -1;
        }
        for (int p = 0; p < n; p++) {
            int l = land[p], i = main[p];
            Air x = box[l];
            for (int d = 0; d < 6; d++) {
                int g = d / 2, j = i + (d % 2 == 0 ? x.by[g] : -x.by[g]), q = piece[l][j];
                // from the lower to the higher place, once
                if (q < -1 || q >= 0 && d % 2 == 1 || !sky(l, j) && !air(l, j)) continue;
                double f = open(l, i, d) * Math.min(narrow(p, d), q >= 0 ? narrow(q, d ^ 1) : 1);
                if (f <= 1e-6) continue;
                boolean out = sky(l, j);
                int from = d % 2 == 0 ? p : ~j, to = d % 2 == 0 ? q >= 0 ? q : ~j : p, at = d % 2 == 0 ? i : j;
                if (out) { link(p, l, SKY, l, f, 1, at, g, 0, 1); if (d % 2 == 1) u[k - 1] = -u[k - 1]; way[k - 1] = 9 + d; continue; }
                link(from, l, to, l, f, 1, at, g, g == 1 ? 1 : 0, 1);
            }
        }
    }

    /** The boxes' own faces beside what has changed. */
    private void boxes() {
        for (int q = 0; q < nc; q += 2) { int l = changed[q], i = changed[q + 1]; box[l].air[i] = piece[l][i] == -1 && air(l, i) ? 1 : 0; }
        for (int q = 0; q < nc; q += 2) {
            int l = changed[q], i = changed[q + 1];
            Air x = box[l];
            x.holds(i / x.n - 1);
            for (int g = 0; g < 3; g++) { joins(x, sky[l], g, i); joins(x, sky[l], g, i - x.by[g]); }
        }
        for (int q = 0; q < nc; q += 2) {
            int l = changed[q], i = changed[q + 1];
            Air x = box[l];
            leads(x, i);
            for (int g = 0; g < 3; g++) { leads(x, i - x.by[g]); leads(x, i + x.by[g]); }
        }
        write();
    }

    /** As {@link Air} has it, by place. */
    private static void joins(Air x, boolean[] sky, int g, int i) {
        int j = i + x.by[g];
        boolean a = sky[i], b = sky[j], on = !(a && b) && (a || x.air[i] != 0) && (b || x.air[j] != 0);
        x.open[g][i] = on ? 1 : 0;
        if (on) { x.part[g][i] = a || b ? .25f : .125f; if (g == Air.Y) x.inner[i] = a || b ? 0 : 1; }
    }
    private static void leads(Air x, int i) {
        if (x.air[i] == 0) { x.ways[i] = 0; return; }
        float o = 0;
        for (int g = 0; g < 3; g++) o = Math.max(o, Math.max(x.open[g][i], x.open[g][i - x.by[g]]));
        x.ways[i] = o;
    }

    /** The boxes see at each face what goes through it here: their own wind hangs on it. */
    private void write() {
        for (int l = 0; l < k; l++) box[la[l]].u[axis(l)][face[l]] = 0;
        for (int l = 0; l < k; l++) { int g = way[l]; box[la[l]].u[axis(l)][face[l]] += (float) (g >= 3 && (g - 3) % 2 == 1 ? -u[l] * area[l] : u[l] * area[l]); }
    }
    private int axis(int l) { int g = way[l]; return g < 3 ? g : (g - 3) / 2 % 3; }

    // ---- steps

    double tau;
    boolean carries = true;
    long steps;
    /** On by {@code dt}, all lands in the same steps. */
    void on(double dt) {
        double todo = dt;
        for (Air x : box) { x.carries = carries; x.tau = tau; }
        while (todo > 1e-12) {
            double h = longest();
            for (Air x : box) h = Math.min(h, x.longest());
            int m = (int) Math.ceil(todo / h);
            h = todo / m;
            double ahead = box[box.length - 1].before > 0 ? tau / box[box.length - 1].before : 0;
            speeds(h, ahead);
            for (Air x : box) x.on(h);
            flows(h);
            todo -= h;
            left -= h;
            steps++;
        }
    }
    private double longest() {
        if (n == 0) return 1;
        for (int p = 0; p < n; p++) { rate[p] = 0; out[p] = 0; }
        for (int l = 0; l < k; l++) { double f = area[l], g = f * Math.abs(u[l]); if (a[l] >= 0) { rate[a[l]] += f; out[a[l]] += g; } if (b[l] >= 0) { rate[b[l]] += f; out[b[l]] += g; } }
        double most = 1;
        for (int p = 0; p < n; p++) { double r = Math.min(room[p], then[p]); most = Math.max(most, Math.sqrt(G * G1 * (e[p] / room[p] + E0) / (mass[p] / room[p]) * rate[p] / (2 * r)) + .5 * out[p] / r); }
        // a craft's cell at a door has one face more than its box knows
        for (int l = 0; l < k; l++) if (a[l] < 0) { Air x = box[la[l]]; int i = ~a[l]; double r = Math.sqrt(G * G1 * (x.e[i] + E0) / x.mass[i]) * 1.7320508 + Math.abs(u[l]); most = Math.max(most, r); }
        return Air.PART * (Math.sqrt(tau * tau + 1 / (most * most)) - tau);
    }
    private double p(int q, int l, double ahead) { if (q >= 0) return G1 * (e[q] - ahead * sum[q]) / room[q]; if (q == SKY) return 0; Air x = box[l]; return G1 * (x.e[~q] - ahead * x.sum[~q]); }
    private double rho(int q, int l) { return q >= 0 ? mass[q] / room[q] : q == SKY ? RHO0 : box[l].mass[~q]; }
    private double over(int q, int l) { return q >= 0 ? e[q] / room[q] : q == SKY ? 0 : box[l].e[~q]; }
    private double soot(int q, int l) { return q >= 0 ? smoke[q] / room[q] : q == SKY ? 0 : gas(box[l])[~q]; }
    /** How fast the air of a place goes along an axis of its land. */
    private double pace(int q, int l, int g) {
        if (q == SKY) return 0;
        Air x = box[l];
        int i = q >= 0 ? main[q] : ~q;
        double v = .5 * (x.u[g][i] + x.u[g][i - x.by[g]]);
        if (q < 0) return v;
        double f = Math.max(cross[g][q], WIDE);
        return v / f + jet[g][q];
    }
    private double[][] cross = new double[3][0];

    private void speeds(double dt, double ahead) {
        if (cross[0].length < n) for (int c = 0; c < 3; c++) cross[c] = new double[land.length];
        for (int c = 0; c < 3; c++) { Arrays.fill(jet[c], 0, n, 0); Arrays.fill(cross[c], 0, n, 0); }
        for (int l = 0; l < k; l++) {
            int g = way[l];
            if (g < 3) { if (a[l] >= 0) cross[g][a[l]] = Math.max(cross[g][a[l]], area[l]); if (b[l] >= 0) cross[g][b[l]] = Math.max(cross[g][b[l]], area[l]); }
            else if (g < 9) { if (b[l] >= 0) for (int c = 0; c < 3; c++) jet[c][b[l]] += .5 * area[l] * (u[l] + goes[l]) * wb[c][l]; }
            else if (a[l] >= 0) cross[axis(l)][a[l]] = Math.max(cross[axis(l)][a[l]], area[l]);
        }
        for (int l = 0; l < k; l++) {
            int g = way[l];
            double v = u[l], here, there, ri = rho(a[l], la[l]), rj = rho(b[l], lb[l]), r = .5 * (ri + rj);
            if (g < 3) { here = pace(a[l], la[l], g); there = pace(b[l], lb[l], g); }
            else {
                int c = axis(l), sign = (g - 3) % 2 == 1 ? -1 : 1;
                here = sign * pace(a[l], la[l], c);
                there = g > 8 ? 0 : b[l] == SKY ? -goes[l] : pace(b[l], lb[l], 0) * wb[0][l] + pace(b[l], lb[l], 1) * wb[1][l] + pace(b[l], lb[l], 2) * wb[2][l] - goes[l];
            }
            double x = v + dt * (v > 0 ? v * (here - v) : -v * (there - v)) - dt * (p(b[l], lb[l], ahead) - p(a[l], la[l], ahead)) / r;
            if (b[l] != SKY) x -= dt * Air.GRAV * up[l] * (r - RHO0) / r;
            double si = Math.sqrt(G * G1 * (over(a[l], la[l]) + E0) / ri), sj = Math.sqrt(G * G1 * (over(b[l], lb[l]) + E0) / rj);
            x = Math.max(Math.min(x, si), -sj);
            u[l] = Math.abs(x) < 1e-9 ? 0 : x;
            ra[l] = r;
        }
    }
    private double[] de = new double[256], dm = new double[256], ds = new double[256], was = new double[256], je = new double[512], jm = new double[512], js = new double[512];
    private void flows(double dt) {
        if (de.length < n) { de = new double[land.length]; dm = new double[land.length]; ds = new double[land.length]; was = new double[land.length]; }
        if (je.length < k) { je = new double[a.length]; jm = new double[a.length]; js = new double[a.length]; }
        // a hull works against the pressure that drives the air from it, that of the step's beginning: against that of its end it was pushed on by the air it pressed
        for (int p = 0; p < n; p++) was[p] = G1 * e[p] / room[p];
        Arrays.fill(out, 0, n, 0);
        for (int l = 0; l < k; l++) {
            double q = u[l] * area[l] * wide[l] * dt;
            int f = q > 0 ? a[l] : b[l], m = q > 0 ? la[l] : lb[l];
            je[l] = G * q * (over(f, m) + E0); jm[l] = q * rho(f, m); js[l] = carries ? q * soot(f, m) : 0;
            if (f >= 0) out[f] += Math.abs(je[l]);
        }
        // no piece gives more than it has
        for (int p = 0; p < n; p++) { double has = .8 * (e[p] + E0 * room[p]); out[p] = out[p] > has ? has / out[p] : 1; }
        Arrays.fill(de, 0, n, 0); Arrays.fill(dm, 0, n, 0); Arrays.fill(ds, 0, n, 0);
        for (int l = 0; l < k; l++) {
            int f = je[l] > 0 ? a[l] : b[l];
            double y = f >= 0 ? out[f] : 1, q = je[l] * y, m = jm[l] * y, c = js[l] * y;
            if (y < 1) u[l] *= y;
            to(a[l], la[l], q, m, c);
            to(b[l], lb[l], -q, -m, -c);
        }
        for (int p = 0; p < n; p++) {
            e[p] -= de[p]; mass[p] = Math.max(mass[p] - dm[p], 1e-4 * room[p]); smoke[p] = Math.max(0, smoke[p] - ds[p]); sum[p] = de[p];
            double v = left > 0 ? (then[p] - room[p]) * Math.min(1, dt / left) : 0;
            if (v != 0) { double j = P0 + was[p]; work -= j * v; e[p] -= (j + E0) * v; sum[p] += (j + E0) * v; room[p] += v; }
        }
        gone = left > dt ? gone + (1 - gone) * dt / left : 1;
        // what motion has gained its air has lost, half and half
        for (int l = 0; l < k; l++) {
            double j = .25 * area[l] * (rho(a[l], la[l]) + rho(b[l], lb[l])) * u[l] * u[l], h = .5 * (j - kin[l]);
            kin[l] = j;
            if (a[l] >= 0) de[a[l]] = h; 
            pays(a[l], la[l], h); pays(b[l], lb[l], h);
        }
        write();
    }
    private void to(int p, int l, double q, double m, double c) {
        if (p >= 0) { de[p] += q; dm[p] += m; ds[p] += c; return; }
        Air x = box[l];
        if (p == SKY) { x.outEnergy -= q; x.fuelled().out -= c; return; }
        int i = ~p;
        x.e[i] -= (float) q; x.sum[i] += (float) q; x.mass[i] = Math.max(x.mass[i] - (float) m, 1e-4f); gas(x)[i] -= (float) c;
    }
    private void pays(int p, int l, double j) {
        if (p >= 0) e[p] = Math.max(-.95 * E0 * room[p], e[p] - j); else if (p == SKY) box[l].outEnergy -= j; else box[l].e[~p] = Math.max((float) (-.95 * E0), box[l].e[~p] - (float) j);
    }

    // ---- what others ask

    /** Whose that point of the world is: its place in {@link #ownerLand}'s box, that stays the same while nothing moves, where its piece does not; {@link #SKY}, {@link #SHUT}. */
    int place(double x, double y, double z) { w[0] = x; w[1] = y; w[2] = z; int i = owner(w, null); return i == -2 ? SHUT : i == -1 ? SKY : i; }
    /** Who works that place now. */
    int node(int l, int i) { if (i == SKY || i == SHUT) return i; int p = piece[l][i]; return p == -1 ? ~i : p == -2 ? SHUT : mine(l, i); }
    /** A place of a land's box as others name it: its piece, or ~place; {@link #SKY} outside. */
    int node(int l, int x, int y, int z) {
        int i = box[l].at(x, y, z);
        if (i < 0) return SKY;
        int p = piece[l][i];
        return p == -1 ? ~i : p == -2 ? SHUT : mine(l, i);
    }
    static final int SHUT = Integer.MIN_VALUE + 1;
    /** Pa over the open air's. */
    double pressure(int node, int l) { return node == SHUT ? 0 : G1 * over(node, l); }
    void give(int node, int l, double joules, double kg) { if (node >= 0) { e[node] += joules; mass[node] += kg; smoke[node] += kg; box[l].fuelled().gave += kg; } else if (node == SKY || node == SHUT) box[l].outEnergy += joules; else box[l].give(~node, joules, kg); }
    double can(int node, int l) { return node == SKY || node == SHUT ? Double.MAX_VALUE : node >= 0 ? .5 * (e[node] + E0 * room[node]) : box[l].can(~node); }
    void pay(int node, int l, double joules) { if (node == SHUT) node = SKY; if (node >= 0) e[node] -= joules; else if (node == SKY) box[l].outEnergy -= joules; else box[l].pays(~node, joules); }
    /** For the eye: the piece with the strongest pressure. */
    String worst() {
        int w = 0;
        for (int p = 1; p < n; p++) if (Math.abs(e[p] / room[p]) > Math.abs(e[w] / room[w])) w = p;
        StringBuilder b = new StringBuilder(String.format("piece %d: %.0f Pa, room %.2f to %.2f; cells", w, G1 * e[w] / room[w], room[w], then[w]));
        for (int c = 0; c < cells; c++) if (in[c] == w) b.append(String.format(" %.2f>%.2f", now[c], end[c]));
        b.append("; openings");
        for (int l = 0; l < k; l++) if (a[l] == w || b(l) == w) b.append(String.format(" way %d %.2f m2 %.1f m/s", way[l], area[l], u[l]));
        return b.toString();
    }
    java.util.Map<Long, double[]> links() { var m = new java.util.HashMap<Long, double[]>(); for (int l = 0; l < k; l++) m.put(((long) la[l] << 40 | (long) way[l] << 32 | face[l]) * 16 + (way[l] > 2 && way[l] < 9 ? l % 16 : 0), new double[]{u[l], kin[l], area[l], wide[l], p(a[l], la[l], 0), p(b[l], lb[l], 0), 100 * rho(a[l], la[l]), 100 * rho(b[l], lb[l]), p(a[l], la[l], 1), p(b[l], lb[l], 1)}); return m; }
    private int b(int l) { return b[l]; }
    interface Each { void see(int land, int place, double room, double joules, double smoke); }
    /** All air there is, by cell. */
    void each(Each e) {
        for (int l = 0; l < box.length; l++) { Air x = box[l]; for (int i = 0; i < x.all; i++) if (x.air[i] > 0) e.see(l, i, 1, x.e[i], gas(x)[i]); }
        for (int c = 0; c < cells; c++) { int p = in[c]; double f = now(c) / room[p]; e.see(of[c], at[c], now(c), f * this.e[p], f * smoke[p]); }
    }
    /** What has not burnt yet, by block: one gas for all of these airs, for it is one charge. */
    private static float[] gas(Air x) { return x.fuelled().at; }
    private double gave() { double g = 0; for (Air x : box) g += x.fuelled().gave; return g; }
    /** What the gas burns with the air, where it is; what has left burns outside. */
    double burn(double joules) {
        double g = gave(), out = 0;
        if (g <= 0) return 0;
        for (Air x : box) { Air.Fuel f = x.fuelled(); out += f.out; double y = f.gave; f.gave = g; x.burn(joules, f); f.gave = y; }
        for (int p = 0; p < n; p++) e[p] += joules * smoke[p] / g;
        return joules * (1 - out / g);
    }
    double energy() { double j = lost; for (Air x : box) j += x.energy(); for (int p = 0; p < n; p++) j += e[p]; for (int l = 0; l < k; l++) j += kin[l]; return j; }
    double mass() { double m = 0; for (Air x : box) for (int i = 0; i < x.all; i++) m += x.air[i] * x.mass[i]; for (int p = 0; p < n; p++) m += mass[p]; return m; }
    /** Who owns a point now: {@link #node} of it, its land in {@link #ownerLand()}. */
    int whose(double x, double y, double z) { w[0] = x; w[1] = y; w[2] = z; int i = owner(w, null); return i == -2 ? SHUT : i == -1 ? SKY : piece[ownerLand][i] == -1 ? ~i : piece[ownerLand][i] == -2 ? SHUT : mine(ownerLand, i); }
    int ownerLand() { return ownerLand < 0 ? box.length - 1 : ownerLand; }
}
