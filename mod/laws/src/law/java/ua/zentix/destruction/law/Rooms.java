package ua.zentix.destruction.law;

import java.util.*;

/**
 * The air of {@link Air} once its waves have crossed: the same equations, heat, mass, motion and the same rim, on cells of some {@link #WIDE} blocks each way in place of one. A large cell is cut in two wherever a passage in it is narrower than half of
 * what it opens into, so a door, a window, a hole in a wall stays what it is, and a wall is never inside a cell. Long halls keep their swing end to end; nothing is taken for even.
 * <p>What a room is hangs on the blocks of its own large cell and no others: where a block goes, that one cell is made anew.
 */
@SuppressWarnings("lossy-conversions")
final class Rooms {
    static final int WIDE = Integer.getInteger("wide", 4);
    private static final double G = Air.G, G1 = Air.G1, E0 = Air.P0 / .4, RHO0 = Gas.RHO0, GRAV = 9.81, SOUND = Air.SOUND;
    /** Grains of a millionth of a joule, of a gram, of a metre a second: what is added up in whole grains comes to the same in any order, so a house turned or mirrored is the same to the last digit. */
    private static final double JOULE = 1 << 20, KILO = 1 << 30, PACE = 1 << 30;
    private static double grain(double v, double of) { return Math.rint(v * of) / of; }
    private final Air air;
    private final int[] by, size, many = new int[3];
    /** Which large cell a row, a layer, a column is in, and where each begins. */
    private final int[][] in = new int[3][], from = new int[3][];
    /** Which room a block's air is in; 0, the open beyond the rim: none of these. */
    private final int[] of;
    private final int[] root, area;
    /** For each way: the opening a face belongs to, or -1; and what the air beyond the rim answers there. */
    private final int[][] at;
    private final float[][] answer;
    /** What the blocks of a large cell have while it is made anew: J, kg, J gone out; speed by ways. */
    private final float[] ce, cm, cs;
    private final float[][] v;
    /** So many numbers have been given out; those given back are in the lists. */
    private int rooms = 1, links, spareRooms, spareLinks;
    private int[] emptyRoom = new int[64], emptyLink = new int[64];
    /** Of a room: blocks, 0 if there is none by that number; J over the open air's; kg; J that went out in the last step; J and kg that go out in this. */
    private double[] vol, one, e, mass, sum, now, dm;
    /** Worked from these at each step: what presses, J a block, kg a block, the speed of sound and its square. */
    private double[] press, heat, dense, sound, quick, rate, wind;
    private double[][] mid, across, flow;
    /** Of an opening: the rooms before and behind it along its way; that way; faces, 0 if there is none by that number; what a jet fills of them, length of what moves, what is lost one way and the other, height between the middles; m/s; J of motion; how much of that is the one's and the other's. */
    private int[] la, lb, lk;
    private double[] face, fill, len, loss, back, rise, u, old, move, far, cos, moved, flux, of1, of2, g1, g2, g3, g4, g5, g6;
    private double[][] where;
    private final double[][] middle;
    private double before, gone;
    private final BitSet dirty = new BitSet();
    long steps;

    /** {@code house}: its lowest and past its highest corner, in the numbers of the box; the large cells begin at its walls. */
    Rooms(Air a, double[][] middle, double before, int[] house) {
        air = a; by = new int[]{a.nz, a.n, 1}; size = new int[]{a.nx, a.ny, a.nz};
        this.middle = middle; this.before = before;
        for (int k = 0; k < 3; k++) cuts(k, size[k] - 2, Math.clamp(house[k], 1, size[k] - 1), Math.clamp(house[k + 3], 1, size[k] - 1));
        of = new int[a.all]; root = new int[a.all]; area = new int[a.all]; seen = new boolean[a.all]; hole = new byte[a.all]; found = new byte[a.all]; at = new int[3][a.all]; answer = new float[3][a.all];
        for (int[] l : at) Arrays.fill(l, -1);
        air.answers(answer);
        room(256); link(1024);
        ce = air.e; cm = air.mass; cs = air.sum; v = air.u;
        float[] k = air.motion;
        for (int i = 0; i < a.all; i++) ce[i] += k[i];
        dirty.set(0, many[0] * many[1] * many[2]);
        makes();
    }
    private void room(int m) {
        if (vol == null) { vol = new double[0]; one = vol; e = vol; mass = vol; sum = vol; now = vol; dm = vol; press = vol; heat = vol; dense = vol; sound = vol; quick = vol; rate = vol; wind = vol; mid = new double[3][0]; across = new double[3][0]; flow = new double[3][0]; }
        vol = Arrays.copyOf(vol, m); one = Arrays.copyOf(one, m); e = Arrays.copyOf(e, m); mass = Arrays.copyOf(mass, m); sum = Arrays.copyOf(sum, m); now = Arrays.copyOf(now, m); dm = Arrays.copyOf(dm, m);
        press = Arrays.copyOf(press, m); heat = Arrays.copyOf(heat, m); dense = Arrays.copyOf(dense, m); sound = Arrays.copyOf(sound, m); quick = Arrays.copyOf(quick, m); rate = Arrays.copyOf(rate, m); wind = Arrays.copyOf(wind, m);
        for (int k = 0; k < 3; k++) { mid[k] = Arrays.copyOf(mid[k], m); across[k] = Arrays.copyOf(across[k], m); flow[k] = Arrays.copyOf(flow[k], m); }
    }
    private void link(int m) {
        if (la == null) { la = new int[0]; lb = la; lk = la; double[] z = {}; face = z; fill = z; len = z; loss = z; back = z; rise = z; u = z; old = z; move = z; far = z; cos = z; moved = z; flux = z; of1 = z; of2 = z; g1 = z; g2 = z; g3 = z; g4 = z; g5 = z; g6 = z; where = new double[3][0]; }
        la = Arrays.copyOf(la, m); lb = Arrays.copyOf(lb, m); lk = Arrays.copyOf(lk, m); face = Arrays.copyOf(face, m); fill = Arrays.copyOf(fill, m); len = Arrays.copyOf(len, m); loss = Arrays.copyOf(loss, m); back = Arrays.copyOf(back, m); rise = Arrays.copyOf(rise, m);
        u = Arrays.copyOf(u, m); old = Arrays.copyOf(old, m); move = Arrays.copyOf(move, m); far = Arrays.copyOf(far, m); cos = Arrays.copyOf(cos, m); moved = Arrays.copyOf(moved, m); flux = Arrays.copyOf(flux, m);
        of1 = Arrays.copyOf(of1, m); of2 = Arrays.copyOf(of2, m); g1 = new double[m]; g2 = new double[m]; g3 = new double[m]; g4 = new double[m]; g5 = new double[m]; g6 = new double[m];
        for (int k = 0; k < 3; k++) where[k] = Arrays.copyOf(where[k], m);
    }
    /** The house, and what is before it and behind it, each by itself and each the same from both its ends, for a house turned about. */
    private void cuts(int k, int n, int a, int b) {
        int[] w = new int[n];
        int m = 0;
        for (int[] q : new int[][]{{1, a}, {a, b}, {b, n + 1}}) {
            int long1 = q[1] - q[0];
            if (long1 <= 0) continue;
            int c = Math.max(1, (int) Math.rint(long1 / (double) WIDE));
            if (long1 % 2 == 1 && c % 2 == 0) c--;
            Arrays.fill(w, m, m + c, long1 / c);
            int rest = long1 % c;
            if (rest % 2 == 1) { w[m + c / 2]++; rest--; }
            for (int i = 0; rest > 0; i++, rest -= 2) { w[m + i]++; w[m + c - 1 - i]++; }
            m += c;
        }
        many[k] = m; in[k] = new int[n + 2]; from[k] = new int[m + 1];
        for (int i = 0, c = 1; i < m; i++) { from[k][i] = c; for (int j = 0; j < w[i]; j++) in[k][c++] = i; from[k][i + 1] = c; }
    }
    private int i(int x, int y, int z) { return air.i(x, y, z); }

    double over(int i) { int r = of[i]; return r == 0 ? 0 : G1 * e[r] * one[r]; }
    void over(int n, int[] at, double[] to) { for (int q = 0; q < n; q++) { int i = at[q], r = i < 0 ? 0 : of[i]; to[q] = G1 * e[r] * one[r]; } }
    double has(int i) { int r = of[i]; return r == 0 ? 0 : e[r] * one[r] + E0; }
    void pays(int i, double j) { int r = of[i]; j = grain(j, JOULE); if (r > 0) e[r] -= j; else gone -= j; }
    void gives(int i, double j, double kg) { int r = of[i]; j = grain(j, JOULE); kg = grain(kg, KILO); if (r > 0) { e[r] += j; mass[r] += kg; } else gone += j; }
    double energy() { double s = gone; for (int r = 1; r < rooms; r++) if (vol[r] > 0) s += e[r]; for (int l = 0; l < links; l++) if (face[l] > 0) s += move[l]; return s; }
    void opens(int x, int y, int z) { dirty.set((in[1][y] * many[0] + in[0][x]) * many[2] + in[2][z]); }
    String says() { return rooms - 1 - spareRooms + " rooms, " + (links - spareLinks) + " openings"; }

    // ---- what the rooms are
    private int find(int i) { while (root[i] != i) i = root[i] = root[root[i]]; return i; }
    private void join(int a, int b) { a = find(a); b = find(b); if (a < b) root[b] = a; else root[a] = b; }
    private int[] had = new int[256], rimmed = new int[256];
    /** Openings of the rim. */
    private int rims;
    private int fresh;
    /** The blocks of the large cells that are made anew: number and place, one after the other. */
    private int[] hot = new int[256], hx = hot, hy = hot, hz = hot;
    private int lit;
    private void lights() {
        lit = 0;
        for (int c = dirty.nextSetBit(0); c >= 0; c = dirty.nextSetBit(c + 1)) {
            int z = c % many[2], x = c / many[2] % many[0], y = c / many[2] / many[0];
            int room = lit + (from[1][y + 1] - from[1][y]) * (from[0][x + 1] - from[0][x]) * (from[2][z + 1] - from[2][z]);
            if (room > hot.length) { int m = Math.max(room, 2 * hot.length); hot = Arrays.copyOf(hot, m); hx = Arrays.copyOf(hx, m); hy = Arrays.copyOf(hy, m); hz = Arrays.copyOf(hz, m); }
            if (hx == hot) { hx = new int[hot.length]; hy = new int[hot.length]; hz = new int[hot.length]; }
            for (int q = from[1][y]; q < from[1][y + 1]; q++) for (int p = from[0][x]; p < from[0][x + 1]; p++) for (int o = from[2][z]; o < from[2][z + 1]; o++) { hot[lit] = i(p, q, o); hx[lit] = p; hy[lit] = q; hz[lit++] = o; }
        }
    }

    /** The large cells in which a block went: what their rooms have goes back to the blocks, and from the blocks to what the rooms are now. What moves between blocks of one room is heat. */
    private void makes() {
        float[] is = air.air;
        float[][] open = air.open;
        lights();
        // the openings round them go: their motion is heat of the rooms beside them until they are made again
        if (links > 0) for (int h = 0; h < lit; h++) for (int k = 0; k < 3; k++) { ends(k, hot[h]); ends(k, hot[h] - by[k]); }
        for (int h = 0; h < lit; h++) {
            int i = hot[h], r = of[i];
            if (r == 0) continue;
            ce[i] = (float) (e[r] * one[r]); cm[i] = (float) (mass[r] * one[r]); cs[i] = (float) (sum[r] * one[r]);
            // within a room the air goes as it goes through the room
            for (int k = 0; k < 3; k++) if (of[i + by[k]] == r) v[k][i] = (float) (flow[k][r] / across[k][r]);
        }
        // what went through the rooms that stay was asked for nothing
        for (double[] f : flow) Arrays.fill(f, 0, rooms, 0);
        for (int h = 0; h < lit; h++) {
            int i = hot[h], r = of[i];
            if (r > 0 && vol[r] > 0) { vol[r] = one[r] = e[r] = mass[r] = sum[r] = 0; for (int k = 0; k < 3; k++) flow[k][r] = 0; if (spareRooms == emptyRoom.length) emptyRoom = Arrays.copyOf(emptyRoom, 2 * spareRooms); emptyRoom[spareRooms++] = r; }
            root[i] = i; of[i] = 0;
        }
        for (int c = dirty.nextSetBit(0); c >= 0; c = dirty.nextSetBit(c + 1)) { int z = c % many[2], x = c / many[2] % many[0], y = c / many[2] / many[0]; parts(from[0][x], from[1][y], from[2][z], from[0][x + 1], from[1][y + 1], from[2][z + 1], is, open); }
        for (int h = 0; h < lit; h++) {
            int i = hot[h], x = hx[h], y = hy[h], z = hz[h], q, r;
            if (is[i] == 0) continue;
            q = find(i);
            if (q == i) { if (spareRooms > 0) r = emptyRoom[--spareRooms]; else { r = rooms++; if (rooms > vol.length) room(2 * rooms); } for (int k = 0; k < 3; k++) { mid[k][r] = 0; across[k][r] = 0; } } else r = of[q];
            of[i] = r;
            vol[r]++; e[r] += grain(ce[i], JOULE); mass[r] += grain(cm[i], KILO); sum[r] += grain(cs[i], JOULE);
            mid[0][r] += x + .5; mid[1][r] += y + .5; mid[2][r] += z + .5;
            // as wide across a way as it has blocks for each layer it has along it
            across[0][r] = (double) ((long) across[0][r] | 1L << x - from[0][in[0][x]]); across[1][r] = (double) ((long) across[1][r] | 1L << y - from[1][in[1][y]]); across[2][r] = (double) ((long) across[2][r] | 1L << z - from[2][in[2][z]]);
        }
        for (int h = 0; h < lit; h++) { int r = of[hot[h]]; if (r > 0 && one[r] == 0) { one[r] = 1 / vol[r]; for (int k = 0; k < 3; k++) { mid[k][r] *= one[r]; across[k][r] = vol[r] / Long.bitCount((long) across[k][r]); } } }
        fresh = 0;
        for (int h = 0; h < lit; h++) {
            int i = hot[h], x = hx[h], y = hy[h], z = hz[h];
            if (of[i] == 0) continue;
            begins(0, i, x, y, z); begins(0, i - by[0], x - 1, y, z); begins(1, i, x, y, z); begins(1, i - by[1], x, y - 1, z); begins(2, i, x, y, z); begins(2, i - by[2], x, y, z - 1);
        }
        for (int q = 0; q < fresh; q++) { int l = had[q]; table[(la[l] * 31 + lb[l]) * 7 + lk[l] & 1023] = 0; shapes(l); }
        rims = 0;
        for (int l = 0; l < links; l++) if (face[l] > 0 && (la[l] == 0 || lb[l] == 0)) { if (rims == rimmed.length) rimmed = Arrays.copyOf(rimmed, 2 * rims); rimmed[rims++] = l; }
        dirty.clear();
    }
    double before() { return before; }
    /** All that the rooms have goes back to their blocks; {@code to}: what the air beyond the rim answers, by faces. @return J that went out meanwhile */
    double back(float[][] to) {
        if (!dirty.isEmpty()) makes();
        for (int k = 0; k < 3; k++) for (int i = 0; i < at[k].length; i++) { ends(k, i); to[k][i] = answer[k][i]; }
        for (int i = 0; i < of.length; i++) {
            int r = of[i];
            if (r == 0) continue;
            ce[i] = (float) (e[r] * one[r]); cm[i] = (float) (mass[r] * one[r]); cs[i] = (float) (sum[r] * one[r]);
            for (int k = 0; k < 3; k++) if (of[i + by[k]] == r) v[k][i] = (float) (flow[k][r] / across[k][r]);
        }
        return gone;
    }
    private void ends(int k, int i) {
        int l = at[k][i];
        if (l < 0) return;
        at[k][i] = -1;
        v[k][i] = (float) u[l];
        int a = la[l], b = lb[l];
        if (a == 0 || b == 0) answer[k][i] = (float) moved[l];
        if (face[l] == 0) return;
        double f = grain(.5 * u[l] * face[l], PACE);
        e[a] += of1[l] * move[l]; e[b] += of2[l] * move[l];
        flow[k][a] += f; flow[k][b] += f;
        // what is no opening any more is counted along and comes to nothing
        la[l] = lb[l] = 0; len[l] = 1; face[l] = fill[l] = move[l] = rise[l] = 0;
        if (spareLinks == emptyLink.length) emptyLink = Arrays.copyOf(emptyLink, 2 * spareLinks);
        emptyLink[spareLinks++] = l;
    }
    /** Of what was made just now, the opening between two rooms that way: by lists under what the two come to together. */
    private final int[] table = new int[1024];
    private int[] chain = new int[1024];
    private void begins(int k, int i, int x, int y, int z) {
        int a = of[i], b = of[i + by[k]];
        if (a == b || at[k][i] >= 0 || air.open[k][i] == 0) return;
        int h = (a * 31 + b) * 7 + k & 1023, l = table[h] - 1;
        while (l >= 0 && !(la[l] == a && lb[l] == b && lk[l] == k)) l = chain[l] - 1;
        if (l < 0) {
            if (spareLinks > 0) l = emptyLink[--spareLinks]; else { l = links++; if (links > la.length) link(2 * links); }
            if (chain.length < la.length) chain = Arrays.copyOf(chain, la.length);
            la[l] = a; lb[l] = b; lk[l] = k; face[l] = fill[l] = u[l] = moved[l] = where[0][l] = where[1][l] = where[2][l] = 0;
            if (fresh == had.length) had = Arrays.copyOf(had, 2 * fresh);
            had[fresh++] = l;
            chain[l] = table[h]; table[h] = l + 1;
        }
        at[k][i] = l;
        face[l]++; fill[l] += air.wide[k][i]; u[l] += grain(v[k][i], PACE); moved[l] += grain(answer[k][i], PACE);
        where[0][l] += x + (k == 0 ? 1 : .5); where[1][l] += y + (k == 1 ? 1 : .5); where[2][l] += z + (k == 2 ? 1 : .5);
    }
    private void shapes(int l) {
        int k = lk[l], a = la[l], b = lb[l];
        double n = face[l], sa = 1, sb = 1, d = 0;
        u[l] /= n; moved[l] /= n;
        for (int q = 0; q < 3; q++) where[q][l] /= n;
        // what moves in an opening: the way to the middle of each room, as wide as the room is, and what draws together before the opening (0.48 of the root of its face in a wide wall; a third of a block more on a grid of blocks)
        if (a > 0) { sa = Math.min(1, n / across[k][a]); d += Math.max(.5, where[k][l] - mid[k][a]) * sa + (.48 * Math.sqrt(n) + .33) * (1 - Math.sqrt(sa)); } else d += .5;
        if (b > 0) { sb = Math.min(1, n / across[k][b]); d += Math.max(.5, mid[k][b] - where[k][l]) * sb + (.48 * Math.sqrt(n) + .33) * (1 - Math.sqrt(sb)); } else d += .5;
        len[l] = d;
        // drawn together before it without loss, and behind it as much of the jet is lost as Borda and Carnot have it
        loss[l] = Math.max(0, 1 - sa * sa - 2 * sb * (1 - sb));
        back[l] = Math.max(0, 1 - sb * sb - 2 * sa * (1 - sa));
        rise[l] = k == 1 && a > 0 && b > 0 ? mid[1][b] - mid[1][a] : 0;
        of1[l] = a == 0 ? 0 : b == 0 ? 1 : .5; of2[l] = b == 0 ? 0 : a == 0 ? 1 : .5;
        if (a == 0 || b == 0) { double[] q = Air.beyond(middle, where[0][l], where[1][l], where[2][l], k); far[l] = q[0]; cos[l] = q[1]; }
        double m = move[l] = grain(.5 * (.5 * ((a == 0 ? RHO0 : mass[a] * one[a]) + (b == 0 ? RHO0 : mass[b] * one[b]))) * len[l] * face[l] * u[l] * u[l], JOULE / 2);
        e[a] = Math.max(e[a] - of1[l] * m, -.95 * E0 * vol[a]); e[b] = Math.max(e[b] - of2[l] * m, -.95 * E0 * vol[b]);
    }

    /**
     * What hangs together in one large cell. Across each way the air of a layer has a width, the blocks that hang together in it; a passage to the next layer that is narrower than half of the wider of the two is an opening, all else one room. A block in
     * a hole of a wall has little beside it and much before or behind it: through such a one no width is counted, or a window would make the room and the open one thing.
     */
    private int[] stack = new int[512], patch = new int[512];
    private final boolean[] seen;
    private final byte[] hole, found;
    private void parts(int x0, int y0, int z0, int x1, int y1, int z1, float[] is, float[][] open) {
        int[] lo = {x0, y0, z0}, hi = {x1, y1, z1}, c = new int[3];
        int most = Math.max((x1 - x0) * (y1 - y0), Math.max((x1 - x0) * (z1 - z0), (y1 - y0) * (z1 - z0)));
        // where nothing stands all is one room
        boolean bare = true;
        int first = i(x0, y0, z0);
        for (int y = y0; y < y1 && bare; y++) for (int x = x0; x < x1 && bare; x++) for (int i = i(x, y, z0), end = i + z1 - z0; i < end; i++) bare &= is[i] > 0;
        if (bare) { for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) for (int i = i(x, y, z0), end = i + z1 - z0; i < end; i++) root[i] = first; return; }
        if (most > stack.length) { stack = new int[most]; patch = new int[most]; }
        for (c[0] = x0; c[0] < x1; c[0]++) for (c[1] = y0; c[1] < y1; c[1]++) for (c[2] = z0; c[2] < z1; c[2]++) { int i = i(c[0], c[1], c[2]); hole[i] = found[i] = 0; }
        for (int k = 0; k < 3; k++) {
            widths(k, lo, hi, c, is, open, 0);
            for (c[0] = x0; c[0] < x1; c[0]++) for (c[1] = y0; c[1] < y1; c[1]++) for (c[2] = z0; c[2] < z1; c[2]++) {
                int i = i(c[0], c[1], c[2]);
                if (is[i] > 0 && 2 * area[i] < Math.max(c[k] > lo[k] && is[i - by[k]] > 0 ? area[i - by[k]] : 0, c[k] < hi[k] - 1 && is[i + by[k]] > 0 ? area[i + by[k]] : 0)) found[i] |= 1 << k;
            }
        }
        // only now, or what is found one way would have a say in what is found the next
        for (c[0] = x0; c[0] < x1; c[0]++) for (c[1] = y0; c[1] < y1; c[1]++) for (c[2] = z0; c[2] < z1; c[2]++) { int i = i(c[0], c[1], c[2]); hole[i] = found[i]; }
        for (int k = 0; k < 3; k++) { widths(k, lo, hi, c, is, open, 0); widths(k, lo, hi, c, is, open, 1); }
    }
    /** {@code step} 0: how wide the air across this way is at each block; 1: each passage from one layer to the next held against it. */
    private void widths(int k, int[] lo, int[] hi, int[] c, float[] is, float[][] open, int step) {
        int p = (k + 1) % 3, q = (k + 2) % 3, end = hi[k] - step, bk = by[k], bp = by[p], bq = by[q];
        for (c[k] = lo[k]; c[k] < end; c[k]++) for (c[p] = lo[p]; c[p] < hi[p]; c[p]++) for (c[q] = lo[q]; c[q] < hi[q]; c[q]++) {
            int i = i(c[0], c[1], c[2]);
            if (seen[i] || !(step == 0 ? is[i] > 0 : open[k][i] > 0 && is[i] > 0 && is[i + bk] > 0)) continue;
            int n = 0, t = 0;
            stack[t] = (c[p] - lo[p]) << 8 | c[q] - lo[q]; patch[t++] = i; seen[i] = true;
            while (n < t) {
                int s = stack[n], a = s >> 8, b = s & 255, j = patch[n++];
                for (int o = 0; o < 4; o++) {
                    int a1 = a + (o == 0 ? 1 : o == 1 ? -1 : 0), b1 = b + (o == 2 ? 1 : o == 3 ? -1 : 0);
                    if (a1 < 0 || b1 < 0 || a1 >= hi[p] - lo[p] || b1 >= hi[q] - lo[q]) continue;
                    int m = j + (a1 - a) * bp + (b1 - b) * bq, wall = 1 << (o < 2 ? p : q);
                    if (seen[m] || ((hole[m] ^ hole[j]) & wall) != 0 || step == 1 && ((hole[m + bk] ^ hole[j + bk]) & wall) != 0 || !(step == 0 ? is[m] > 0 : open[k][m] > 0 && is[m] > 0 && is[m + bk] > 0)) continue;
                    seen[m] = true; stack[t] = a1 << 8 | b1; patch[t++] = m;
                }
            }
            if (step == 0) for (int j = 0; j < t; j++) area[patch[j]] = t;
            else if (2 * t >= Math.max(area[i], area[i + bk])) for (int j = 0; j < t; j++) join(patch[j], patch[j] + bk);
        }
        for (c[k] = lo[k]; c[k] < hi[k]; c[k]++) for (c[p] = lo[p]; c[p] < hi[p]; c[p]++) for (c[q] = lo[q]; c[q] < hi[q]; c[q]++) seen[i(c[0], c[1], c[2])] = false;
    }

    // ---- a step
    /** Who says what is beyond the rim before a step, and hears that it is done; null: the open's calm air. */
    interface Before { void says(Rooms r, double dt); }
    private double[] outPress, outDense, outWind;
    private boolean waves;
    /** By the faces of the rim that way: the energy and the wind of a wave there. */
    void beyond(int k, int[] rim, int[] cells, float[] wind) {
        if (outPress == null || outPress.length < la.length) { outPress = new double[la.length]; outDense = new double[la.length]; outWind = new double[la.length]; }
        if (k == 0) for (int q = 0; q < rims; q++) { int l = rimmed[q]; outPress[l] = outDense[l] = outWind[l] = 0; }
        waves = true;
        for (int j = 0; j < rim.length; j++) {
            int l = at[k][rim[j]], c = cells[j];
            if (l < 0 || face[l] == 0) continue;
            outPress[l] += grain(air.e[c], JOULE); outDense[l] += grain(air.mass[c], KILO); outWind[l] += grain(wind[j], PACE);
        }
        if (k == 2) for (int q = 0; q < rims; q++) { int l = rimmed[q]; double n = 1 / face[l]; outPress[l] *= n; outDense[l] *= n; outWind[l] *= n; }
    }
    /** At the openings of the rim the wave's own number stands for the open's. */
    private void outside(double[] of, double by, double[] before, double[] behind) { if (waves) for (int q = 0; q < rims; q++) { int l = rimmed[q]; (la[l] == 0 ? before : behind)[l] = by * of[l]; } }

    void on(double dt, double tau, double part, Before wave, java.util.function.DoubleConsumer done) {
        if (!dirty.isEmpty()) makes();
        double left = dt;
        while (left > 1e-12) {
            double h = longest(tau) * part;
            int n = (int) Math.ceil(left / h);
            h = left / n;
            if (wave != null) wave.says(this, h);
            while (!step(h, tau)) h /= 2;
            done.accept(h);
            left -= h;
            steps++;
        }
    }
    private void reads() {
        states(rooms, e, mass, one, heat, dense, quick, sound);
        heat[0] = quick[0] = 0; dense[0] = RHO0; sound[0] = SOUND;
    }
    private static void states(int n, double[] e, double[] mass, double[] one, double[] heat, double[] dense, double[] quick, double[] sound) {
        for (int r = 0; r < n; r++) { heat[r] = e[r] * one[r]; dense[r] = mass[r] * one[r]; }
        for (int r = 0; r < n; r++) { quick[r] = G * G1 * (heat[r] + E0) / dense[r]; sound[r] = Math.sqrt(quick[r]); }
    }
    private double longest(double tau) {
        reads();
        for (int l = 0; l < links; l++) {
            int a = la[l], b = lb[l];
            double w = Math.rint(.5 * Math.max(quick[a], quick[b]) * face[l] / len[l]), d = grain(Math.abs(u[l]) * face[l], PACE);
            rate[a] += w; wind[a] += d;
            rate[b] += w; wind[b] += d;
        }
        double most = 0;
        for (int r = 1; r < rooms; r++) { most = Math.max(most, Math.sqrt(rate[r] * one[r]) + .5 * wind[r] * one[r]); rate[r] = wind[r] = 0; }
        rate[0] = wind[0] = 0;
        double one = 1 / most;
        return Math.sqrt(tau * tau + one * one) - tau;
    }
    /** Each room's number beside each of its openings: what is worked by openings afterwards is then plain loops, which the compiler works by eights. */
    private static void beside(int n, int[] of, double[] v, double[] to) { for (int l = 0; l < n; l++) to[l] = v[of[l]]; }
    private static void pushes(int n, double[] p, double[] q, double[] r, double[] s, double[] rise, double[] to) { for (int l = 0; l < n; l++) to[l] = p[l] - q[l] - GRAV * (.5 * (r[l] + s[l]) - RHO0) * rise[l]; }
    /** What is lost is asked at the step's end, so that it slows and never turns. */
    private static void speeds(int n, double dt, double[] push, double[] r, double[] s, double[] len, double[] loss, double[] back, double[] u) {
        for (int l = 0; l < n; l++) { double v = u[l], w = Math.abs(v); u[l] = (v + dt * push[l] / (.5 * (r[l] + s[l]) * len[l])) / (1 + dt * ((.5 * (w + v) * loss[l] + .5 * (w - v) * back[l]) * .5 / len[l])); }
    }
    /** No quicker than sound where it comes from. */
    private static void within(int n, double[] s, double[] t, double[] u) { for (int l = 0; l < n; l++) u[l] = Math.max(-t[l], Math.min(s[l], u[l])); }
    /** What goes through is of the room it comes from. */
    private static void goes(int n, double dt, double by, double add, double grains, double[] u, double[] fill, double[] h, double[] k, double[] to) { for (int l = 0; l < n; l++) { double f = dt * u[l] * fill[l], w = Math.abs(f); to[l] = Math.rint((.5 * (w + f) * by * (h[l] + add) - .5 * (w - f) * by * (k[l] + add)) * grains) / grains; } }
    private static void moves(int n, double[] r, double[] s, double[] len, double[] face, double[] u, double[] to) { for (int l = 0; l < n; l++) to[l] = Math.rint(.5 * (.5 * (r[l] + s[l])) * len[l] * face[l] * u[l] * u[l] * (JOULE / 2)) / (JOULE / 2); }
    private static void presses(int n, double ahead, double[] e, double[] sum, double[] one, double[] to) { for (int r = 0; r < n; r++) to[r] = G1 * (e[r] - ahead * sum[r]) * one[r]; }

    private boolean step(double dt, double tau) {
        double ahead = before > 0 ? tau / before : 0;
        reads();
        presses(rooms, ahead, e, sum, one, press);
        Arrays.fill(now, 0, rooms, 0); Arrays.fill(dm, 0, rooms, 0);
        System.arraycopy(u, 0, old, 0, links);
        int n = links;
        beside(n, la, press, g1); beside(n, lb, press, g2); beside(n, la, dense, g3); beside(n, lb, dense, g4);
        outside(outPress, G1, g1, g2); outside(outDense, 1, g3, g4);
        pushes(n, g1, g2, g3, g4, rise, g5);
        speeds(n, dt, g5, g3, g4, len, loss, back, u);
        for (int q = 0; q < rims; q++) { int l = rimmed[q]; double w = lb[l] == 0 ? 1 : -1, k = dt * RHO0 / (.5 * (g3[l] + g4[l]) * len[l] * (1 / SOUND + dt / far[l])), v0 = waves ? outWind[l] : 0; u[l] = v0 + (u[l] - v0 + w * k * moved[l]) / (1 + k / cos[l]); }
        beside(n, la, sound, g1); beside(n, lb, sound, g2);
        within(n, g1, g2, u);
        beside(n, la, heat, g1); beside(n, lb, heat, g2);
        outside(outPress, 1, g1, g2);
        goes(n, dt, G, E0, JOULE, u, fill, g1, g2, flux);
        goes(n, dt, 1, 0, KILO, u, fill, g3, g4, g5);
        for (int l = 0; l < n; l++) { int a = la[l], b = lb[l]; double j = flux[l], k = g5[l]; now[a] += j; dm[a] += k; now[b] -= j; dm[b] -= k; }
        for (int r = 1; r < rooms; r++) if (now[r] * one[r] > .9 * (heat[r] + E0)) { double[] t = u; u = old; old = t; return false; }
        now[0] = 0;
        for (int r = 1; r < rooms; r++) { e[r] -= now[r]; mass[r] = Math.max(mass[r] - dm[r], 1e-4 * vol[r]); dense[r] = mass[r] * one[r]; }
        for (int q = 0; q < rims; q++) { int l = rimmed[q]; double w = lb[l] == 0 ? 1 : -1, a = dt / far[l]; gone += w * flux[l]; moved[l] += a / (1 / SOUND + a) * (w * (waves ? u[l] - outWind[l] : u[l]) / cos[l] - moved[l]); }
        // what motion has gained its air has lost: of both rooms half and half, and at the rim all of the inner one's
        beside(n, la, dense, g3); beside(n, lb, dense, g4);
        moves(n, g3, g4, len, face, u, g6);
        for (int l = 0; l < n; l++) { double d = g6[l] - move[l]; e[la[l]] -= of1[l] * d; e[lb[l]] -= of2[l] * d; }
        double[] t = move; move = g6; g6 = t;
        t = sum; sum = now; now = t;
        before = dt;
        return true;
    }

    /** {@link Air#through}, of the room it leaves. */
    double[] through(int k, int f, int out) {
        int l = at[k][f];
        if (l < 0 || face[l] == 0) return new double[2];
        int r = u[l] >= 0 ? la[l] : lb[l];
        return Air.carried(r == 0 ? RHO0 : mass[r] * one[r], r == 0 ? 0 : e[r] * one[r], u[l] * fill[l] * out);
    }
}
