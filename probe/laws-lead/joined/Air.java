package ua.zentix.destruction.law;

import java.util.*;

/**
 * The air of {@link Gas} by steps that ask nobody: the same box of blocks, the same equations and the same borders, but speeds are worked from the pressure as it is and the air then goes by these speeds (leapfrog, as sound is
 * worked in Yee's grid and as blast codes do). {@code Gas} solves for the pressure of a step's end by rounds, which pays where a step is many times longer than sound needs over a block; beside a wall under a blow it never
 * is. No rounds, no tolerance, nothing added up over the box: turned or mirrored the same numbers come out.
 * <p>One array a layer and one plain index in every loop, a neighbour's numbers along a layer copied beside it first: only so does the compiler work sixteen at once. What goes between blocks is kept for one layer and the one under it and no longer, so it
 * never leaves the processor's nearest memory.
 */
public final class Air {
    static final float G = 1.4f, G1 = .4f, P0 = 101325, RHO0 = Gas.RHO0, GRAV = 9.81f, E0 = P0 / G1, DUST = 1e-9f, SOUND = 340.3f;
    /** Of the longest step at which a wave on such a grid stays what it is. */
    static double PART = Double.parseDouble(System.getProperty("part", ".95"));
    static final int X = 0, Y = 1, Z = 2;
    /** The two level ways first and the upright one after them: a house turned is the same to the last digit. */
    private static final int[] LEVEL = {X, Z, Y};
    final int x0, y0, z0, nx, ny, nz, n, all;
    /** Blocks of a layer; {@link #n}, by which a layer follows another in a block's number, is the next power of two, this many bits. */
    private final int flat, bits;
    /** The layers with air of ours in them: the ground under the box and the sky over it are never worked. */
    private int first, last;
    /**
     * What is not quiet, and one block round it: layers, rows, columns. Nothing outside has moved, and it is not worked before what presses has come to the border with more than {@link #LOUD}; until then nothing goes through the border, so what one side gives the other gets. On six sides alike, for a house turned.
     */
    private static final float LOUD = Float.parseFloat(System.getProperty("loud", "1"));
    private int lowY, highY, lowX, highX, lowZ, highZ;
    private boolean mirrored, below;
    /** What a way is in the arrays. */
    private final int[] by;
    /** By layers: energy over the open air's, J; mass and smoke, kg; what went out in the last step, J; of motion, J; the speed of sound; what presses; and those the next step writes into. */
    private float[][] e, mass, smoke, sum, motion, snd, press, en, massn, smoken, now;
    /** By the three ways and layers: speed through the face up the way, and the next step's. */
    private final float[][][] u = new float[3][][], un = new float[3][][];
    /** Of a block: whether it is air of ours. Of a face: whether it is open, its share of motion. By number and by layers. */
    private final float[] air;
    private final float[][] open = new float[3][], part = new float[3][];
    private final float[][] airs, way0, inners;
    private final float[][][] opens = new float[3][][], wides = new float[3][][], shares = new float[3][][];
    /**
     * What a jet fills of an opening: where the wall beside a face ends there and the room beside it is wider, the stream draws together behind the edge; an edge on one side takes {@link #EDGE}, so a hole of one block lets by 0.7 of its face, near the
     * 0.6 to 0.8 of a sharp one in any handbook (est.). A passage that is as narrow before and behind has no edge.
     */
    private final float[][] wide = new float[3][];
    private static final float EDGE = .075f;
    /** Whether air of ours has a way out of its block at all: what is shut in one block goes nowhere, however hot, and asks for no short step. */
    private final float[] ways, inner;
    /** For one layer. */
    private final float[] a, b, c, d, f, g, v, w, q, worst, least;
    /** What goes up the way from each block of a layer, and what came to it from the block before: J, kg, kg of smoke. */
    private final float[][] fx = new float[3][], fz = new float[3][], gx = new float[3][], gz = new float[3][], fy = new float[3][], gy = new float[3][];
    private double outEnergy, outSmoke, gave;
    long steps, again;
    double fine = 1;
    /** Whether the smoke goes along. Nothing presses by it: it is wanted while it burns, and by whoever wants to see it. */
    boolean carries = true;
    /** How long the air takes to answer a squeeze, s: what wears a room's swing away, a number of the law and not of the step. */
    public double tau;
    private float before;

    public Air(Gas.Land l, int x0, int y0, int z0, int x1, int y1, int z1) {
        this.x0 = x0 - 1; this.y0 = y0 - 1; this.z0 = z0 - 1;
        nx = x1 - x0 + 2; ny = y1 - y0 + 2; nz = z1 - z0 + 2;
        flat = nx * nz;
        bits = 32 - Integer.numberOfLeadingZeros(flat + nz - 1);
        n = 1 << bits;
        // a layer more below and above, so that no neighbour is outside the arrays
        all = n * (ny + 2);
        by = new int[]{nz, n, 1};
        air = f(); inner = f(); ways = f(); airs = layers(); way0 = layers(); inners = layers();
        e = layers(); mass = layers(); smoke = layers(); sum = layers(); motion = layers(); snd = layers(); press = layers(); en = layers(); massn = layers(); smoken = layers(); now = layers();
        a = new float[n]; b = new float[n]; c = new float[n]; d = new float[n]; f = new float[n]; g = new float[n]; v = new float[n]; w = new float[n]; q = new float[n]; worst = new float[n]; least = new float[n];
        for (int k = 0; k < 3; k++) { fx[k] = new float[n]; fz[k] = new float[n]; gx[k] = new float[n]; gz[k] = new float[n]; fy[k] = new float[n]; gy[k] = new float[n]; }
        for (float[] l1 : mass) Arrays.fill(l1, RHO0);
        for (float[] l1 : massn) Arrays.fill(l1, RHO0);
        first = last = 2;
        for (int y = 0; y < ny + 2; y++) sound(0, flat, e[y], mass[y], snd[y]);
        lowY = lowX = lowZ = Integer.MAX_VALUE;
        for (int k = 0; k < 3; k++) { wide[k] = f(); open[k] = f(); part[k] = f(); opens[k] = layers(); wides[k] = layers(); shares[k] = layers(); u[k] = layers(); un[k] = layers(); }
        anew(l);
        for (int k = 0; k < 3; k++) rims(k);
        int most = Math.max(rim[X].length, Math.max(rim[Y].length, rim[Z].length));
        ra = new float[most]; rb = new float[most];
    }
    private float[] f() { return new float[all]; }
    private float[][] layers() { return new float[ny + 2][flat + nz]; }
    private void wakes(int i) { int y = i >> bits, x = (i & n - 1) / nz, z = (i & n - 1) % nz; wakes(y - 1, y + 2, x - 1, x + 2, z - 1, z + 2); }
    private void wakes(int y0, int y1, int x0, int x1, int z0, int z1) {
        y0 = Math.max(Math.min(lowY, y0), 0); y1 = Math.min(Math.max(highY, y1), ny + 2); x0 = mirrored ? 0 : Math.max(Math.min(lowX, x0), 0); x1 = Math.min(Math.max(highX, x1), nx); z0 = Math.max(Math.min(lowZ, z0), 0); z1 = Math.min(Math.max(highZ, z1), nz);
        lowY = y0; highY = y1; lowX = x0; highX = x1; lowZ = z0; highZ = z1;
    }
    private int bottom() { return Math.max(lowY, first); }
    private int top() { return Math.min(highY, last); }
    /** Whether what presses has come to the border of what is worked; then the border goes a block on. Along a row all is worked, so there it is only kept how far it has come. */
    private boolean spreads() {
        int y0 = bottom(), y1 = top(), a = lowY, b = highY, c = lowX, d = highX, f = lowZ, g = highZ;
        if (y1 <= y0) return false;
        int wide = (highX - lowX) * nz;
        if (a > 0 && a >= first && loud(press[a], lowX * nz, wide, 1)) a--;
        if (b < ny + 2 && b <= last && loud(press[b - 1], lowX * nz, wide, 1)) b++;
        for (int y = y0; y < y1; y++) {
            float[] p = press[y];
            if (c == lowX && c > 0 && loud(p, lowX * nz, nz, 1)) c--;
            if (d == highX && d < nx && loud(p, (highX - 1) * nz, nz, 1)) d++;
            if (f == lowZ && f > 0 && loud(p, lowX * nz + lowZ, highX - lowX, nz)) f--;
            if (g == highZ && g < nz && loud(p, lowX * nz + highZ - 1, highX - lowX, nz)) g++;
        }
        if (a == lowY && b == highY && c == lowX && d == highX && f == lowZ && g == highZ) return false;
        wakes(a, b, c, d, f, g);
        return true;
    }
    private static boolean loud(float[] press, int from, int many, int by) { for (int i = from, j = 0; j < many; j++, i += by) if (Math.abs(press[i]) > LOUD) return true; return false; }
    /** Nothing goes through the border of what is worked. */
    private void shuts() {
        if (lowX == 0 && highX == nx && lowZ == 0 && highZ == nz && lowY <= first && highY >= last) return;
        int y0 = bottom(), y1 = top();
        if (y1 == highY && y1 < last) Arrays.fill(un[Y][y1 - 1], lowX * nz, highX * nz, 0);
        for (int y = y0; y < y1; y++) {
            if (highX < nx) Arrays.fill(un[X][y], (highX - 1) * nz, highX * nz, 0);
            float[] z = un[Z][y];
            if (lowZ > 0) for (int x = lowX, i = x * nz + lowZ - 1; x < highX; x++, i += nz) z[i] = 0;
            if (highZ < nz) for (int x = lowX, i = x * nz + highZ - 1; x < highX; x++, i += nz) z[i] = 0;
        }
    }
    /** Whether the rim that way has anything to let out yet. */
    private boolean still(int k) { return k == X ? lowX > 0 && highX < nx : k == Y ? (lowY > 1 || !below) && highY < ny + 1 : lowZ > 0 && highZ < nz; }
    int i(int x, int y, int z) { return (y + 1) * n + x * nz + z; }
    private boolean sky(int x, int y, int z) { return x == 0 || y == 0 || z == 0 || x == nx - 1 || y == ny - 1 || z == nz - 1; }

    public int at(int x, int y, int z) { x -= x0; y -= y0; z -= z0; return x <= 0 || y <= 0 || z <= 0 || x >= nx - 1 || y >= ny - 1 || z >= nz - 1 ? -1 : i(x, y, z); }

    /** Blocks have gone: their room is the open air's, and what moves goes on moving. */
    void anew(Gas.Land l) {
        for (int y = 1; y < ny - 1; y++) for (int x = 1; x < nx - 1; x++) for (int z = 1; z < nz - 1; z++) airs(i(x, y, z), l.solid(x + x0, y + y0, z + z0) ? 0 : 1);
        for (int y = 0; y < ny; y++) for (int x = 0; x < nx; x++) for (int z = 0; z < nz; z++) for (int k = 0; k < 3; k++) joins(k, x, y, z);
        // most of the air has no wall beside it, and no edge
        for (float[][] w : wides) for (float[] l1 : w) Arrays.fill(l1, 1);
        for (float[] w : wide) Arrays.fill(w, 1);
        for (int y = 0; y < ny; y++) for (int x = 0; x < nx; x++) for (int z = 0; z < nz; z++) if (!sky(x, y, z) && air[i(x, y, z)] == 0) for (int k = 0; k < 3; k++) edged(k, x, y, z);
        for (int y = 1; y < ny - 1; y++) for (int x = 1; x < nx - 1; x++) for (int z = 1; z < nz - 1; z++) leads(x, y, z);
    }
    private void airs(int i, float is) { airs[i >> bits][i & n - 1] = air[i] = is; }
    /** The faces that way that have this block at an edge: beside it, and a block before it. */
    private void edged(int k, int x, int y, int z) {
        for (int o = 0; o < 3; o++) if (o != k) for (int d = -1; d <= 1; d += 2) for (int b = -1; b <= 0; b++) {
            int a = x + (o == X ? d : 0) + (k == X ? b : 0), c = y + (o == Y ? d : 0) + (k == Y ? b : 0), e = z + (o == Z ? d : 0) + (k == Z ? b : 0);
            if (a >= 0 && c >= 0 && e >= 0 && a < nx && c < ny && e < nz && open[k][i(a, c, e)] != 0) draws(k, a, c, e);
        }
    }
    private void draws(int k, int x, int y, int z) {
        int edges = 0;
        if (open[k][i(x, y, z)] != 0) for (int o = 0; o < 3; o++) if (o != k) for (int d = -1; d <= 1; d += 2) {
            int x1 = x + (o == X ? d : 0), y1 = y + (o == Y ? d : 0), z1 = z + (o == Z ? d : 0), x2 = x1 + (k == X ? 1 : 0), y2 = y1 + (k == Y ? 1 : 0), z2 = z1 + (k == Z ? 1 : 0);
            if (x1 < 0 || y1 < 0 || z1 < 0 || x2 >= nx || y2 >= ny || z2 >= nz) continue;
            if ((sky(x1, y1, z1) || air[i(x1, y1, z1)] != 0) != (sky(x2, y2, z2) || air[i(x2, y2, z2)] != 0)) edges++;
        }
        int i = i(x, y, z);
        wides[k][i >> bits][i & n - 1] = wide[k][i] = 1 - EDGE * edges;
    }
    private void leads(int x, int y, int z) { int i = i(x, y, z); float o = 0; for (int k = 0; k < 3; k++) o = Math.max(o, Math.max(open[k][i], open[k][i - by[k]])); way0[i >> bits][i & n - 1] = ways[i] = air[i] * o; if (air[i] > 0) holds(y); }
    /** The layer and the one under it, whose upper faces are its floor. */
    private void holds(int y) { if (first == last) { first = y; last = y + 2; } first = Math.min(first, y); last = Math.max(last, y + 2); }
    /** The one block has gone. */
    void opens(int x, int y, int z) {
        x -= x0; y -= y0; z -= z0;
        if (sky(x, y, z)) return;
        airs(i(x, y, z), 1);
        if (rooms != null) rooms.opens(x, y, z);
        for (int k = 0; k < 3; k++) { joins(k, x, y, z); joins(k, x - (k == X ? 1 : 0), y - (k == Y ? 1 : 0), z - (k == Z ? 1 : 0)); }
        for (int a = Math.max(0, x - 1); a <= Math.min(nx - 1, x + 1); a++) for (int b = Math.max(0, y - 1); b <= Math.min(ny - 1, y + 1); b++) for (int c = Math.max(0, z - 1); c <= Math.min(nz - 1, z + 1); c++) for (int k = 0; k < 3; k++) draws(k, a, b, c);
        for (int q = 0; q < 7; q++) { int a = x + (q == 1 ? 1 : q == 2 ? -1 : 0), b = y + (q == 3 ? 1 : q == 4 ? -1 : 0), c = z + (q == 5 ? 1 : q == 6 ? -1 : 0); if (!sky(a, b, c)) leads(a, b, c); }
    }
    private void joins(int k, int x, int y, int z) {
        int i = i(x, y, z);
        int y1 = i >> bits, j = i & n - 1;
        opens[k][y1][j] = open[k][i] = 0;
        if (k == X && x == nx - 1 || k == Y && y == ny - 1 || k == Z && z == nz - 1) return;
        boolean si = sky(x, y, z), sj = sky(x + (k == X ? 1 : 0), y + (k == Y ? 1 : 0), z + (k == Z ? 1 : 0));
        if (si && sj || !si && air[i] == 0 || !sj && air[i + by[k]] == 0) return;
        opens[k][y1][j] = open[k][i] = 1;
        shares[k][y1][j] = part[k][i] = si || sj ? .25f : .125f;
        if (k == Y) inners[y1][j] = inner[i] = si || sj ? 0 : 1;
    }

    /** What may be asked of the air of a block: half of what it has; of the open air, as much as one likes. */
    double can(int i) { return i < 0 ? Double.MAX_VALUE : .5 * (rooms != null ? rooms.has(i) : e[i >> bits][i & n - 1] + E0); }
    void pays(int i, double joules) { if (rooms != null && i >= 0) rooms.pays(i, joules); else if (i < 0) outEnergy -= joules; else { e[i >> bits][i & n - 1] -= (float) joules; wakes(i); } }
    public void give(int i, double joules, double kg) { if (rooms != null && i >= 0) rooms.gives(i, joules, kg); else if (i < 0) { outEnergy += joules; return; } int y = i >> bits, j = i & n - 1; e[y][j] += (float) joules; mass[y][j] += (float) kg; smoke[y][j] += (float) kg; gave += kg; wakes(i); }
    /** What its gas burns with the room's air, J, where the gas is; what has left the box burns outside it. */
    double burn(double joules) {
        if (gave <= 0) return 0;
        for (int y = bottom(); y < top(); y++) burns(lowX * nz, highX * nz, (float) (joules / gave), smoke[y], e[y]);
        return joules * (1 - outSmoke / gave);
    }
    public double over(int i) { return i < 0 ? 0 : rooms != null ? rooms.over(i) : G1 * e[i >> bits][i & n - 1]; }
    /** The same at many blocks at once. */
    void over(int n, int[] at, double[] to) {
        if (rooms != null) { rooms.over(n, at, to); return; }
        int b = bits, c = this.n - 1;
        for (int q = 0; q < n; q++) { int i = at[q]; to[q] = i < 0 ? 0 : G1 * e[i >> b][i & c]; }
    }
    /** What the air has over the open air's, with its motion and what has gone out, J. */
    double energy() { double s = outEnergy; for (float[] v : gone) for (float o : v) s += o; if (rooms != null) return s + rooms.energy(); for (int y = 0; y < ny + 2; y++) for (int j = 0; j < flat; j++) s += airs[y][j] * e[y][j] + motion[y][j]; return s; }

    /** Goes on by dt, in as many steps as sound and wind ask for. */
    public void on(double dt) {
        if (rooms != null) { long was = rooms.steps; rooms.on(dt, tau, fine * PART); steps += rooms.steps - was; return; }
        double left = dt;
        while (left > 1e-12) {
            double h = longest();
            int many = (int) Math.ceil(left / h);
            h = left / many;
            while (!step((float) h)) { h /= 2; again++; }
            left -= h;
            steps++;
        }
    }

    /** What a block of quiet air asks for. */
    private static final float QUIET = 1.7320508f * (float) Math.sqrt(G * G1 * E0 / RHO0);
    // ---- once the waves have crossed
    private Rooms rooms;
    /** Goes on by large cells from here. */
    void settles(int[] lo, int[] hi) { if (rooms == null && from != null) rooms = new Rooms(this, from, before, new int[]{lo[0] - x0, lo[1] - y0, lo[2] - z0, hi[0] - x0, hi[1] - y0, hi[2] - z0}); }
    String rooms() { return rooms == null ? "none" : rooms.says(); }
    float[] air() { return air; }
    /** One array by number in place of the layers: what the large cells begin from. */
    private float[] one(float[][] v) { float[] to = f(); for (int y = 0; y < ny + 2; y++) System.arraycopy(v[y], 0, to, y * n, flat); return to; }
    float[] heat() { return one(e); }
    float[] kilos() { return one(mass); }
    float[] went() { return one(sum); }
    float[] motion() { return one(motion); }
    float[][] open() { return open; }
    float[][] wide() { return wide; }
    float[][] speeds() { return new float[][]{one(u[X]), one(u[Y]), one(u[Z])}; }
    /** What the air outside answers, by the faces of the rim. */
    void answers(float[][] to) { for (int k = 0; k < 3; k++) for (int j = 0; j < rim[k].length; j++) to[k][rim[k][j]] = moved[k][j]; }

    private double longest() {
        int lo = lowX * nz, hi = highX * nz;
        Arrays.fill(worst, 0);
        for (int y = bottom(), t = top(); y < t; y++) {
            before(u[X][y], nz, a, lo, hi); before(u[Z][y], 1, b, lo, hi);
            sound(lo, hi, e[y], mass[y], snd[y]);
            level(lo, hi, u[X][y], a, u[Z][y], b, c);
            quick(lo, hi, snd[y], c, u[Y][y], u[Y][y - 1], way0[y], worst);
        }
        // with what wears a swing away the longest step is shorter: dt (dt + 2 tau) <= 1 / (rate of the quickest swing)^2
        double one = 1 / Math.max(fold(worst), lowX > 0 || highX < nx || lowY > first || highY < last ? QUIET : 0);
        return fine * PART * (Math.sqrt(tau * tau + one * one) - tau);
    }

    /** False, and nothing has changed, if a block would give more than it has. */
    private boolean step(float dt) {
        // what presses is the pressure and, for tau, the way it has been going
        float ahead = before > 0 ? (float) (tau / before) : 0;
        do for (int y = bottom(), t = top(); y < t; y++) going(lowX * nz, highX * nz, e[y], sum[y], airs[y], ahead, press[y]); while (spreads());
        int lo = lowX * nz, hi = highX * nz, low = bottom(), high = top();
        for (int y = low; y < high; y++) {
            float[] p = press[y], m = mass[y], s = snd[y], is = airs[y];
            for (int k = X; k <= Z; k += 2) {
                int by = this.by[k];
                float[] v = u[k][y];
                before(v, by, a, lo, hi); after(v, by, b, lo, hi); after(is, by, c, lo, hi);
                wind(lo, hi, v, a, b, is, c, g);
                after(p, by, a, lo, hi); after(m, by, b, lo, hi); after(s, by, c, lo, hi);
                drives(lo, hi, dt * G1, p, a, f);
                speeds(lo, hi, dt, f, m, b, v, opens[k][y], g, f);
                within(lo, hi, f, s, c, un[k][y]);
            }
            float[] v = u[Y][y];
            wind(lo, hi, v, u[Y][y - 1], u[Y][y + 1], is, airs[y + 1], g);
            drives(lo, hi, dt * G1, p, press[y + 1], f);
            heavy(lo, hi, dt * .5f * GRAV, m, mass[y + 1], inners[y], f);
            speeds(lo, hi, dt, f, m, mass[y + 1], v, opens[Y][y], g, f);
            within(lo, hi, f, s, snd[y + 1], un[Y][y]);
        }
        if (from != null) for (int k = 0; k < 3; k++) lets(k, dt);
        shuts();
        Arrays.fill(worst, 0);
        for (float[] l : gy) Arrays.fill(l, lo, hi, 0);
        for (int y = low; y < high; y++) {
            for (int k : LEVEL) {
                float[] e1 = a, m1 = b, s1 = c;
                if (k == Y) { e1 = e[y + 1]; m1 = mass[y + 1]; s1 = smoke[y + 1]; }
                else { after(e[y], by[k], a, lo, hi); after(mass[y], by[k], b, lo, hi); if (carries) after(smoke[y], by[k], c, lo, hi); }
                float[][] to = k == X ? fx : k == Y ? fy : fz;
                lets(lo, hi, un[k][y], wides[k][y], v);
                goes(lo, hi, dt * G, v, e[y], e1, E0, to[0]);
                goes(lo, hi, dt, v, mass[y], m1, 0, to[1]);
                if (carries) goes(lo, hi, dt, v, smoke[y], s1, 0, to[2]);
            }
            for (int j = 0; j < (carries ? 3 : 2); j++) {
                before(fx[j], nz, gx[j], lo, hi); before(fz[j], 1, gz[j], lo, hi);
                leaves(lo, hi, fx[j], gx[j], fz[j], gz[j], fy[j], gy[j], j == 0 ? now[y] : j == 1 ? d : q);
                float[] t = fy[j]; fy[j] = gy[j]; gy[j] = t;
            }
            tooMuch(lo, hi, now[y], e[y], airs[y], worst);
            gives(lo, hi, e[y], now[y], airs[y], en[y]);
            keeps(lo, hi, mass[y], d, airs[y], RHO0, 1e-4f, massn[y]);
            if (carries) keeps(lo, hi, smoke[y], q, airs[y], 0, 0, smoken[y]);
        }
        if (fold(worst) > 0) return false;
        for (int k = 0; k < 3; k++) out(k, dt);
        float[][] t = e; e = en; en = t;
        t = mass; mass = massn; massn = t;
        if (carries) { t = smoke; smoke = smoken; smoken = t; }
        t = sum; sum = now; now = t;
        // what motion has gained its air has lost: a face's is of both its blocks, half and half, and at the rim all of the inner one's
        Arrays.fill(gy[0], lo, hi, 0);
        for (int y = low; y < high; y++) {
            float[] m = mass[y];
            after(m, nz, a, lo, hi); moves(lo, hi, m, a, un[X][y], shares[X][y], fx[0]);
            after(m, 1, a, lo, hi); moves(lo, hi, m, a, un[Z][y], shares[Z][y], fz[0]);
            moves(lo, hi, m, mass[y + 1], un[Y][y], shares[Y][y], fy[0]);
            before(fx[0], nz, gx[0], lo, hi); before(fz[0], 1, gz[0], lo, hi);
            sums(lo, hi, fx[0], gx[0], fz[0], gz[0], fy[0], gy[0], d);
            pay(lo, hi, d, motion[y], airs[y], e[y]);
            float[] o = fy[0]; fy[0] = gy[0]; gy[0] = o;
        }
        for (int k = 0; k < 3; k++) { t = u[k]; u[k] = un[k]; un[k] = t; }
        before = dt;
        if (half >= 0) mirror();
        return true;
    }

    // ---- the same on both sides of the charge: a quarter is worked, and three blocks past the middle given back to it after each step, as far as a step looks
    private int half = -1;
    /** The box begins three blocks below x = z = 0, whose middle is the mirror. */
    void mirrored() { half = 4; mirrored = true; }
    private void mirror() {
        for (float[][] v : new float[][][]{e, mass, smoke, sum, motion, u[Y]}) { side(v, X, 0, 1); side(v, Z, 0, 1); }
        side(u[X], X, 1, -1); side(u[X], Z, 0, 1); side(u[Z], X, 0, 1); side(u[Z], Z, 1, -1);
    }
    /** Cell -j is cell j; the face before it is the face after that one, the other way. */
    private void side(float[][] all, int k, int face, int sign) {
        for (int y = 2; y < ny; y++) for (int j = 1; j <= 3; j++) {
            float[] v = all[y];
            int to = half - j, of = half + j - face;
            if (k == X && sign > 0) System.arraycopy(v, of * nz, v, to * nz, nz);
            else if (k == X) for (int z = 0; z < nz; z++) v[to * nz + z] = -v[of * nz + z];
            else for (int x = 0; x < nx; x++) v[x * nz + to] = sign * v[x * nz + of];
        }
    }

    // ---- the rim: the open air past the box lets what comes go on as a ball does from the charge (Bayliss and Turkel 1980, as in Gas)
    private final int[][] rim = new int[3][];
    /** The place in its layer of each face of the rim, and where each layer begins among them. */
    private final int[][] col = new int[3][], row = new int[3][];
    private final float[][] way = new float[3][], away = new float[3][], cos = new float[3][], moved = new float[3][];
    /** What has gone out by each face of the rim, J. */
    private final float[][] gone = new float[3][];
    private final float[] ra, rb;
    private double[] from;
    private void rims(int k) {
        int[] l = new int[all];
        int t = 0;
        for (int y = 0; y < ny - (k == Y ? 1 : 0); y++) for (int x = 0; x < nx - (k == X ? 1 : 0); x++) for (int z = 0; z < nz - (k == Z ? 1 : 0); z++)
            if (sky(x, y, z) != sky(x + (k == X ? 1 : 0), y + (k == Y ? 1 : 0), z + (k == Z ? 1 : 0))) { int i = i(x, y, z); if (open[k][i] != 0) l[t++] = i; }
        rim[k] = Arrays.copyOf(l, t);
        col[k] = new int[t]; row[k] = new int[ny + 3];
        for (int j = 0; j < t; j++) { col[k][j] = l[j] & n - 1; row[k][(l[j] >> bits) + 1]++; }
        for (int y = 0; y < ny + 2; y++) row[k][y + 1] += row[k][y];
        way[k] = new float[t]; gone[k] = new float[t];
        for (int j = 0; j < t; j++) { int y = (l[j] >> bits) - 1, x = (l[j] & n - 1) / nz, z = (l[j] & n - 1) % nz; way[k][j] = sky(x, y, z) ? -1 : 1; if (k == Y && way[k][j] < 0) below = true; }
    }
    public void from(double x, double y, double z) {
        from = new double[]{x - x0, y - y0, z - z0};
        for (int k = 0; k < 3; k++) {
            int[] m = rim[k];
            away[k] = new float[m.length]; cos[k] = new float[m.length]; moved[k] = new float[m.length];
            for (int j = 0; j < m.length; j++) {
                int b = (m[j] >> bits) - 1, i = m[j] & n - 1;
                double[] d = {i / nz + (k == X ? 1 : .5) - from[0], b + (k == Y ? 1 : .5) - from[1], i % nz + (k == Z ? 1 : .5) - from[2]};
                double l = Math.max(1, Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]));
                away[k][j] = (float) l; cos[k][j] = (float) Math.max(.2, Math.abs(d[k]) / l);
            }
        }
    }
    /** Speed through the rim: pushed on by the inside alone, held back by what the air outside answers to it. */
    private void lets(int k, float dt) {
        if (still(k)) return;
        int[] m = col[k], row = this.row[k];
        int l = m.length, by = k == Y ? 0 : this.by[k], up = k == Y ? 1 : 0;
        float[] r = ra, t = rb;
        for (int y = 0; y < ny + 2; y++) if (row[y] < row[y + 1]) { float[] v = un[k][y], m0 = mass[y], m1 = mass[y + up]; for (int j = row[y], e = row[y + 1]; j < e; j++) { int i = m[j]; r[j] = v[i]; t[j] = m0[i] + m1[i + by]; } }
        holds(l, dt, t, away[k], cos[k], moved[k], way[k], r);
        for (int y = 0; y < ny + 2; y++) { float[] v = un[k][y]; for (int j = row[y], e = row[y + 1]; j < e; j++) v[m[j]] = r[j]; }
    }
    private static void holds(int l, float dt, float[] m, float[] r, float[] q, float[] s, float[] w, float[] v) {
        for (int j = 0; j < l; j++) { float c = 2 * dt * RHO0 / (m[j] * (1 / SOUND + dt / r[j])); v[j] = (v[j] + w[j] * c * s[j]) / (1 + c / q[j]); }
    }
    private static void answers(int l, float dt, float[] r, float[] q, float[] w, float[] v, float[] t) {
        for (int j = 0; j < l; j++) { float a = dt / r[j]; t[j] += a / (1 / SOUND + a) * (w[j] * v[j] / q[j] - t[j]); }
    }
    private void out(int k, float dt) {
        if (still(k)) return;
        int[] m = col[k], row = this.row[k];
        int l = m.length, by = k == Y ? 0 : this.by[k], up = k == Y ? 1 : 0;
        float[] w = way[k], r = ra, t = rb;
        double g = 0;
        for (int y = 0; y < ny + 2; y++) if (row[y] < row[y + 1]) {
            float[] v = un[k][y], f = wides[k][y], e0 = e[y], e1 = e[y + up], s0 = smoke[y], s1 = smoke[y + up];
            for (int j = row[y], z = row[y + 1]; j < z; j++) { int i = m[j]; t[j] = v[i]; r[j] = through(.5f * (dt * G), v[i] * f[i], e0[i] + E0, e1[i + by] + E0); }
            if (carries) for (int j = row[y], z = row[y + 1]; j < z; j++) { int i = m[j]; if (s0[i] + s1[i + by] > 0) g += Math.max(w[j] * through(.5f * dt, v[i] * f[i], s0[i] + 0, s1[i + by] + 0), 0); }
        }
        outSmoke += g;
        adds(l, w, r, gone[k]);
        if (from != null) answers(l, dt, away[k], cos[k], w, t, moved[k]);
    }
    private static void adds(int l, float[] w, float[] f, float[] to) { for (int j = 0; j < l; j++) to[j] += w[j] * f[j]; }

    // ---- plain loops, one index
    /** What stands at each block by what the block before it, or the one after it, has along the layer. */
    private static void before(float[] of, int by, float[] to, int lo, int hi) { int s = Math.max(lo, by); if (s > lo) Arrays.fill(to, lo, s, 0); System.arraycopy(of, s - by, to, s, hi - s); }
    private static void after(float[] of, int by, float[] to, int lo, int hi) { System.arraycopy(of, lo + by, to, lo, hi - lo); }
    private static void sound(int lo, int hi, float[] e, float[] mass, float[] to) { for (int i = lo; i < hi; i++) to[i] = (float) Math.sqrt(G * G1 * (e[i] + E0) / mass[i]); }
// a loop of some nine arrays is the longest the compiler still works by sixteens
    private static void level(int lo, int hi, float[] x0, float[] x1, float[] z0, float[] z1, float[] to) { for (int i = lo; i < hi; i++) to[i] = Math.abs(.5f * (x0[i] + x1[i])) + Math.abs(.5f * (z0[i] + z1[i])); }
    private static void quick(int lo, int hi, float[] snd, float[] level, float[] y0, float[] y1, float[] air, float[] most) { for (int i = lo; i < hi; i++) most[i] = Math.max(most[i], air[i] * (1.7320508f * snd[i] + level[i] + Math.abs(.5f * (y0[i] + y1[i])))); }
    private static void heavy(int lo, int hi, float by, float[] m0, float[] m1, float[] in, float[] to) { for (int i = lo; i < hi; i++) to[i] += by * in[i] * ((m0[i] - RHO0) + (m1[i] - RHO0)); }
    /** Carried on by the wind itself. */
    private static void wind(int lo, int hi, float[] u, float[] u0, float[] u1, float[] a0, float[] a1, float[] to) {
        for (int i = lo; i < hi; i++) { float v = u[i], s = Math.abs(v), here = .5f * (v + u0[i]) * a0[i], there = .5f * (u1[i] + v) * a1[i]; to[i] = .5f * (v * (here - there) + s * (here + there)) - s * v; }
    }
    private static void drives(int lo, int hi, float by, float[] p0, float[] p1, float[] to) { for (int i = lo; i < hi; i++) to[i] = by * (p1[i] - p0[i]); }
    private static void speeds(int lo, int hi, float dt, float[] push, float[] m0, float[] m1, float[] u, float[] open, float[] wind, float[] to) { for (int i = lo; i < hi; i++) to[i] = open[i] * (u[i] + dt * wind[i] - 2 * push[i] / (m0[i] + m1[i])); }
    /** No quicker than sound where it comes from; next to nothing is nothing, the same both ways. */
    private static void within(int lo, int hi, float[] v, float[] here, float[] there, float[] to) { for (int i = lo; i < hi; i++) { float w = Math.max(Math.min(v[i], here[i]), -there[i]); to[i] = .5f * ((w + DUST - DUST) + (w - DUST + DUST)); } }
    private static void lets(int lo, int hi, float[] v, float[] wide, float[] to) { for (int i = lo; i < hi; i++) to[i] = v[i] * wide[i]; }
    /** What goes through a face is of the side it comes from. */
    private static void goes(int lo, int hi, float by, float[] v, float[] here, float[] there, float add, float[] to) { float h = .5f * by; for (int i = lo; i < hi; i++) { float p = here[i] + add, q = there[i] + add; to[i] = h * (v[i] * (p + q) + Math.abs(v[i]) * (p - q)); } }
    private static float through(float h, float v, float p, float q) { return h * (v * (p + q) + Math.abs(v) * (p - q)); }
    /** What goes out of a block more than in: the two level ways first and the upright one after them, so that a turned house is the same to the last digit. */
    private static void leaves(int lo, int hi, float[] x, float[] x0, float[] z, float[] z0, float[] y, float[] y0, float[] to) { for (int i = lo; i < hi; i++) to[i] = (x[i] - x0[i]) + (z[i] - z0[i]) + (y[i] - y0[i]); }
    private static void tooMuch(int lo, int hi, float[] sum, float[] e, float[] air, float[] most) { for (int i = lo; i < hi; i++) most[i] = Math.max(most[i], air[i] * (sum[i] - .9f * (e[i] + E0))); }
    private static void going(int lo, int hi, float[] e, float[] sum, float[] air, float by, float[] to) { for (int i = lo; i < hi; i++) to[i] = e[i] - by * air[i] * sum[i]; }
    private static void gives(int lo, int hi, float[] e, float[] d, float[] air, float[] to) { for (int i = lo; i < hi; i++) to[i] = e[i] - air[i] * d[i]; }
    private static void keeps(int lo, int hi, float[] m, float[] d, float[] air, float rest, float least, float[] to) { for (int i = lo; i < hi; i++) to[i] = air[i] * Math.max(m[i] - d[i], least) + (1 - air[i]) * rest + DUST - DUST; }
    private static void sums(int lo, int hi, float[] x, float[] x0, float[] z, float[] z0, float[] y, float[] y0, float[] to) { for (int i = lo; i < hi; i++) to[i] = (x[i] + x0[i]) + (z[i] + z0[i]) + (y[i] + y0[i]); }
    private static void moves(int lo, int hi, float[] m0, float[] m1, float[] v, float[] part, float[] to) { for (int i = lo; i < hi; i++) to[i] = part[i] * (m0[i] + m1[i]) * v[i] * v[i]; }
    private static void pay(int lo, int hi, float[] now, float[] was, float[] air, float[] e) { for (int i = lo; i < hi; i++) { float k = air[i] * now[i]; e[i] = Math.max(-.95f * E0, e[i] - (k - was[i])) + DUST - DUST; was[i] = k; } }
    private static void burns(int lo, int hi, float by, float[] smoke, float[] e) { for (int i = lo; i < hi; i++) e[i] += by * smoke[i]; }
    /** Halves laid on each other: a largest number kept in one place is worked one by one. */
    private float fold(float[] v) {
        int m = n;
        while (m > 32) { m >>= 1; System.arraycopy(v, m, least, 0, m); max(m, least, v); }
        float most = 0;
        for (int i = 0; i < m; i++) most = Math.max(most, v[i]);
        return most;
    }
    private static void max(int m, float[] v, float[] to) { for (int i = 0; i < m; i++) to[i] = Math.max(to[i], v[i]); }
}
