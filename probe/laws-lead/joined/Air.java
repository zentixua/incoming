package ua.zentix.destruction.law;

import java.util.*;

/**
 * The air of {@link Gas} by steps that ask nobody: the same box of blocks, the same equations and the same borders, but speeds are worked from the pressure as it is and the air then goes by these speeds (leapfrog, as sound is
 * worked in Yee's grid and as blast codes do). {@code Gas} solves for the pressure of a step's end by rounds, which pays where a step is many times longer than sound needs over a block; beside a wall under a blow it never
 * is. No rounds, no tolerance, nothing added up over the box: turned or mirrored the same numbers come out.
 * <p>One plain index in every loop, a neighbour's numbers copied beside it first: only so does the compiler work eight or sixteen at once.
 */
public final class Air {
    static final float G = 1.4f, G1 = .4f, P0 = 101325, RHO0 = Gas.RHO0, GRAV = 9.81f, E0 = P0 / G1, DUST = 1e-9f, SOUND = 340.3f;
    /** Of the longest step at which a wave on such a grid stays what it is. */
    static double PART = Double.parseDouble(System.getProperty("part", ".95"));
    static final int X = 0, Y = 1, Z = 2;
    /** The two level ways first and the upright one after them: a house turned is the same to the last digit. */
    private static final int[] LEVEL = {X, Z, Y};
    final int x0, y0, z0, nx, ny, nz, n, all;
    /** So many blocks are worked in one go: few enough to stay in a processor's nearest memory, many enough that the ends of a loop do not count. */
    private final int run;
    private static final int RUN = Integer.getInteger("run", 1024);
    /** The layers with air of ours in them: the ground under the box and the sky over it are never worked. */
    private int first, last;
    /**
     * What is not quiet, and one block round it: layers, rows within a layer, and the stretches these make in the arrays, none longer than {@link #run}. Nothing outside has moved, and it is not worked before what
     * presses has come to the border with more than {@link #LOUD}; until then nothing goes through the border, so what one side gives the other gets. On six sides alike, for a house turned.
     */
    private static final float LOUD = Float.parseFloat(System.getProperty("loud", "1"));
    private int lowY, highY, lowX, highX, lowZ, highZ, parts;
    private int[] lows = new int[0], highs = lows;
    private boolean mirrored, below;
    /** What a way is in the arrays. */
    private final int[] by;
    /** Energy over the open air's, J; mass and smoke, kg; whether it is air of ours; the speed of sound. */
    private final float[] e, mass, smoke, air, snd;
    private final float[][] open = new float[3][], u = new float[3][], un = new float[3][], mid = new float[3][], part = new float[3][], flux = new float[3][], massflux = new float[3][], smokeflux = new float[3][];
    private float[] sum, now;
    /**
     * What a jet fills of an opening: where the wall beside a face ends there and the room beside it is wider, the stream draws together behind the edge; an edge on one side takes {@link #EDGE}, so a hole of one block lets by 0.7 of its face, near the
     * 0.6 to 0.8 of a sharp one in any handbook (est.). A passage that is as narrow before and behind has no edge.
     */
    private final float[][] wide = new float[3][];
    private final float[] thru;
    private static final float EDGE = .075f;
    /** Whether air of ours has a way out of its block at all: what is shut in one block goes nowhere, however hot, and asks for no short step. */
    private final float[] ways, inner, press, motion, dm, ds, a, b, c, d, f, g, worst, least;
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
        n = nx * nz;
        // a layer more below and above, so that no neighbour is outside the arrays
        all = n * (ny + 2);
        run = Math.min(all, RUN);
        by = new int[]{nz, n, 1};
        e = f(); mass = f(); smoke = f(); air = f(); snd = f(); inner = f(); ways = f(); sum = f(); now = f(); press = f(); motion = f(); dm = f(); ds = f(); a = f(); b = f(); c = f(); d = f(); f = f(); g = f(); thru = f();
        worst = new float[run]; least = new float[run];
        Arrays.fill(mass, RHO0);
        first = last = 2 * n;
        sound(0, all, e, mass, snd);
        lowY = lowX = lowZ = Integer.MAX_VALUE;
        for (int k = 0; k < 3; k++) { wide[k] = f(); open[k] = f(); u[k] = f(); un[k] = f(); mid[k] = f(); part[k] = f(); flux[k] = f(); massflux[k] = f(); smokeflux[k] = f(); }
        anew(l);
        for (int k = 0; k < 3; k++) rims(k);
        int most = Math.max(rim[X].length, Math.max(rim[Y].length, rim[Z].length));
        ra = new float[most]; rb = new float[most];
    }
    private float[] f() { return new float[all]; }
    private void wakes(int i) { int y = i / n, x = i % n / nz, z = i % nz; wakes(y - 1, y + 2, x - 1, x + 2, z - 1, z + 2); }
    private void wakes(int y0, int y1, int x0, int x1, int z0, int z1) {
        y0 = Math.max(Math.min(lowY, y0), 0); y1 = Math.min(Math.max(highY, y1), ny + 2); x0 = mirrored ? 0 : Math.max(Math.min(lowX, x0), 0); x1 = Math.min(Math.max(highX, x1), nx); z0 = Math.max(Math.min(lowZ, z0), 0); z1 = Math.min(Math.max(highZ, z1), nz);
        if (y0 == lowY && y1 == highY && x0 == lowX && x1 == highX && z0 == lowZ && z1 == highZ) return;
        lowY = y0; highY = y1; lowX = x0; highX = x1; lowZ = z0; highZ = z1;
        stretches();
    }
    private void stretches() {
        parts = 0;
        int layers = Math.min(highY, last / n) - Math.max(lowY, first / n);
        if (layers <= 0) return;
        int many = layers * ((highX - lowX) * nz / run + 1);
        if (lows.length < many) { lows = new int[many]; highs = new int[many]; }
        for (int y = Math.max(lowY, first / n); y < Math.min(highY, last / n); y++) for (int lo = y * n + lowX * nz, end = y * n + highX * nz; lo < end; lo += run) { lows[parts] = lo; highs[parts++] = Math.min(end, lo + run); }
    }
    /** Whether what presses has come to the border of what is worked; then the border goes a block on. Along a row all is worked, so there it is only kept how far it has come. */
    private boolean spreads() {
        int y0 = Math.max(lowY, first / n), y1 = Math.min(highY, last / n), a = lowY, b = highY, c = lowX, d = highX, f = lowZ, g = highZ;
        if (y1 <= y0) return false;
        int wide = (highX - lowX) * nz;
        if (a > 0 && a >= first / n && loud(a * n + lowX * nz, wide, 1)) a--;
        if (b < ny + 2 && b <= last / n && loud((b - 1) * n + lowX * nz, wide, 1)) b++;
        for (int y = y0; y < y1; y++) {
            if (c == lowX && c > 0 && loud(y * n + lowX * nz, nz, 1)) c--;
            if (d == highX && d < nx && loud(y * n + (highX - 1) * nz, nz, 1)) d++;
            if (f == lowZ && f > 0 && loud(y * n + lowX * nz + lowZ, highX - lowX, nz)) f--;
            if (g == highZ && g < nz && loud(y * n + lowX * nz + highZ - 1, highX - lowX, nz)) g++;
        }
        if (a == lowY && b == highY && c == lowX && d == highX && f == lowZ && g == highZ) return false;
        wakes(a, b, c, d, f, g);
        return true;
    }
    private boolean loud(int from, int many, int by) { for (int i = from, j = 0; j < many; j++, i += by) if (Math.abs(press[i]) > LOUD) return true; return false; }
    /** Nothing goes through the border of what is worked. */
    private void shuts() {
        if (lowX == 0 && highX == nx && lowZ == 0 && highZ == nz && lowY <= first / n && highY >= last / n) return;
        int y0 = Math.max(lowY, first / n), y1 = Math.min(highY, last / n), wide = (highX - lowX) * nz;
        if (y1 == highY && y1 < last / n) Arrays.fill(un[Y], (y1 - 1) * n + lowX * nz, (y1 - 1) * n + lowX * nz + wide, 0);
        for (int y = y0; y < y1; y++) {
            if (highX < nx) Arrays.fill(un[X], y * n + (highX - 1) * nz, y * n + highX * nz, 0);
            if (lowZ > 0) for (int x = lowX, i = y * n + x * nz + lowZ - 1; x < highX; x++, i += nz) un[Z][i] = 0;
            if (highZ < nz) for (int x = lowX, i = y * n + x * nz + highZ - 1; x < highX; x++, i += nz) un[Z][i] = 0;
        }
    }
    /** Whether the rim that way has anything to let out yet. */
    private boolean still(int k) { return k == X ? lowX > 0 && highX < nx : k == Y ? (lowY > 1 || !below) && highY < ny + 1 : lowZ > 0 && highZ < nz; }
    private int i(int x, int y, int z) { return ((y + 1) * nx + x) * nz + z; }
    private boolean sky(int x, int y, int z) { return x == 0 || y == 0 || z == 0 || x == nx - 1 || y == ny - 1 || z == nz - 1; }

    public int at(int x, int y, int z) { x -= x0; y -= y0; z -= z0; return x <= 0 || y <= 0 || z <= 0 || x >= nx - 1 || y >= ny - 1 || z >= nz - 1 ? -1 : i(x, y, z); }

    /** Blocks have gone: their room is the open air's, and what moves goes on moving. */
    void anew(Gas.Land l) {
        for (int y = 1; y < ny - 1; y++) for (int x = 1; x < nx - 1; x++) for (int z = 1; z < nz - 1; z++) air[i(x, y, z)] = l.solid(x + x0, y + y0, z + z0) ? 0 : 1;
        for (int y = 0; y < ny; y++) for (int x = 0; x < nx; x++) for (int z = 0; z < nz; z++) for (int k = 0; k < 3; k++) joins(k, x, y, z);
        for (int y = 0; y < ny; y++) for (int x = 0; x < nx; x++) for (int z = 0; z < nz; z++) for (int k = 0; k < 3; k++) draws(k, x, y, z);
        for (int y = 1; y < ny - 1; y++) for (int x = 1; x < nx - 1; x++) for (int z = 1; z < nz - 1; z++) leads(x, y, z);
    }
    private void draws(int k, int x, int y, int z) {
        int edges = 0;
        if (open[k][i(x, y, z)] != 0) for (int o = 0; o < 3; o++) if (o != k) for (int d = -1; d <= 1; d += 2) {
            int x1 = x + (o == X ? d : 0), y1 = y + (o == Y ? d : 0), z1 = z + (o == Z ? d : 0), x2 = x1 + (k == X ? 1 : 0), y2 = y1 + (k == Y ? 1 : 0), z2 = z1 + (k == Z ? 1 : 0);
            if (x1 < 0 || y1 < 0 || z1 < 0 || x2 >= nx || y2 >= ny || z2 >= nz) continue;
            if ((sky(x1, y1, z1) || air[i(x1, y1, z1)] != 0) != (sky(x2, y2, z2) || air[i(x2, y2, z2)] != 0)) edges++;
        }
        wide[k][i(x, y, z)] = 1 - EDGE * edges;
    }
    private void leads(int x, int y, int z) { int i = i(x, y, z); float o = 0; for (int k = 0; k < 3; k++) o = Math.max(o, Math.max(open[k][i], open[k][i - by[k]])); ways[i] = air[i] * o; if (air[i] > 0) holds(y); }
    /** The layer and the one under it, whose upper faces are its floor. */
    private void holds(int y) { if (first == last) { first = y * n; last = (y + 2) * n; } int a = Math.min(first, y * n), b = Math.max(last, (y + 2) * n); if (a != first || b != last) { first = a; last = b; if (highY > 0) stretches(); } }
    /** The one block has gone. */
    void opens(int x, int y, int z) {
        x -= x0; y -= y0; z -= z0;
        if (sky(x, y, z)) return;
        air[i(x, y, z)] = 1;
        if (rooms != null) rooms.opens(x, y, z);
        for (int k = 0; k < 3; k++) { joins(k, x, y, z); joins(k, x - (k == X ? 1 : 0), y - (k == Y ? 1 : 0), z - (k == Z ? 1 : 0)); }
        for (int a = Math.max(0, x - 1); a <= Math.min(nx - 1, x + 1); a++) for (int b = Math.max(0, y - 1); b <= Math.min(ny - 1, y + 1); b++) for (int c = Math.max(0, z - 1); c <= Math.min(nz - 1, z + 1); c++) for (int k = 0; k < 3; k++) draws(k, a, b, c);
        for (int q = 0; q < 7; q++) { int a = x + (q == 1 ? 1 : q == 2 ? -1 : 0), b = y + (q == 3 ? 1 : q == 4 ? -1 : 0), c = z + (q == 5 ? 1 : q == 6 ? -1 : 0); if (!sky(a, b, c)) leads(a, b, c); }
    }
    private void joins(int k, int x, int y, int z) {
        int i = i(x, y, z);
        open[k][i] = 0;
        if (k == X && x == nx - 1 || k == Y && y == ny - 1 || k == Z && z == nz - 1) return;
        boolean si = sky(x, y, z), sj = sky(x + (k == X ? 1 : 0), y + (k == Y ? 1 : 0), z + (k == Z ? 1 : 0));
        if (si && sj || !si && air[i] == 0 || !sj && air[i + by[k]] == 0) return;
        open[k][i] = 1;
        part[k][i] = si || sj ? .25f : .125f;
        if (k == Y) inner[i] = si || sj ? 0 : 1;
    }

    /** What may be asked of the air of a block: half of what it has; of the open air, as much as one likes. */
    double can(int i) { return i < 0 ? Double.MAX_VALUE : .5 * (rooms != null ? rooms.has(i) : e[i] + E0); }
    void pays(int i, double joules) { if (rooms != null && i >= 0) rooms.pays(i, joules); else if (i < 0) outEnergy -= joules; else { e[i] -= (float) joules; wakes(i); } }
    public void give(int i, double joules, double kg) { if (rooms != null && i >= 0) rooms.gives(i, joules, kg); else if (i < 0) { outEnergy += joules; return; } e[i] += (float) joules; mass[i] += (float) kg; smoke[i] += (float) kg; gave += kg; wakes(i); }
    /** What its gas burns with the room's air, J, where the gas is; what has left the box burns outside it. */
    double burn(double joules) {
        if (gave <= 0) return 0;
        if (rooms != null) { rooms.burns(joules / gave); return joules * (1 - (outSmoke + rooms.left) / gave); }
        for (int p = 0; p < parts; p++) burns(lows[p], highs[p], (float) (joules / gave), smoke, e);
        return joules * (1 - outSmoke / gave);
    }
    public double over(int i) { return i < 0 ? 0 : rooms != null ? rooms.over(i) : G1 * e[i]; }
    /** The same in whole Pa. */
    double says(int i) { return i < 0 ? 0 : rooms != null ? rooms.says(i) : Math.rint(G1 * e[i]); }
    /** What the air has over the open air's, with its motion and what has gone out, J. */
    double energy() { double s = outEnergy; for (float[] v : gone) for (float o : v) s += o; if (rooms != null) return s + rooms.energy(); for (int i = 0; i < all; i++) s += air[i] * e[i] + motion[i]; return s; }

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
    void settles() { if (rooms == null && from != null) rooms = new Rooms(this, from, before); }
    String rooms() { return rooms == null ? "none" : rooms.says(); }
    float[] air() { return air; }
    float[] heat() { return e; }
    float[] kilos() { return mass; }
    float[] went() { return sum; }
    float[] smoke() { return smoke; }
    float[] motion() { return motion; }
    float[][] open() { return open; }
    float[][] wide() { return wide; }
    float[][] speeds() { return u; }
    /** What the air outside answers, by the faces of the rim. */
    void answers(float[][] to) { for (int k = 0; k < 3; k++) for (int j = 0; j < rim[k].length; j++) to[k][rim[k][j]] = moved[k][j]; }

    private double longest() {
        Arrays.fill(worst, 0);
        for (int p = 0; p < parts; p++) {
            int lo = lows[p], hi = highs[p];
            sound(lo, hi, e, mass, snd);
            for (int k = 0; k < 3; k++) { copy(u[k], -by[k], a, lo, hi); middle(lo, hi, u[k], a, air, mid[k]); }
            quick(lo, hi, snd, mid[X], mid[Y], mid[Z], ways, a);
            most(hi - lo, lo, a, worst);
        }
        // with what wears a swing away the longest step is shorter: dt (dt + 2 tau) <= 1 / (rate of the quickest swing)^2
        double one = 1 / Math.max(fold(worst), lowX > 0 || highX < nx || lowY > first / n || highY < last / n ? QUIET : 0);
        return fine * PART * (Math.sqrt(tau * tau + one * one) - tau);
    }

    /** False, and nothing has changed, if a block would give more than it has. */
    private boolean step(float dt) {
        // what presses is the pressure and, for tau, the way it has been going
        float ahead = before > 0 ? (float) (tau / before) : 0;
        do for (int p = 0; p < parts; p++) going(lows[p], highs[p], e, sum, air, ahead, press); while (spreads());
        for (int p = 0; p < parts; p++) {
            int lo = lows[p], hi = highs[p];
            for (int k = 0; k < 3; k++) {
                copy(press, by[k], a, lo, hi); copy(mass, by[k], b, lo, hi); copy(mid[k], by[k], c, lo, hi); copy(snd, by[k], d, lo, hi);
                wind(lo, hi, u[k], mid[k], c, g);
                drives(lo, hi, dt * G1, press, a, f);
                if (k == Y) { heavy(lo, hi, dt * .5f * GRAV, mass, b, inner, a); add(lo, hi, a, f); }
                weighs(lo, hi, mass, b, f);
                speeds(lo, hi, dt, u[k], open[k], g, f, g);
                within(lo, hi, g, snd, d, un[k]);
            }
        }
        if (from != null) for (int k = 0; k < 3; k++) lets(k, dt);
        shuts();
        Arrays.fill(worst, 0);
        for (int p = 0; p < parts; p++) {
            int lo = lows[p], hi = highs[p];
            for (int k = 0; k < 3; k++) { copy(e, by[k], a, lo, hi); lets(lo, hi, un[k], wide[k], thru); goes(lo, hi, dt * G, thru, e, a, E0, flux[k]); }
            leaves(lo, hi, flux, now);
            tooMuch(lo, hi, now, e, air, d);
            most(hi - lo, lo, d, worst);
        }
        if (fold(worst) > 0) return false;
        for (int p = 0; p < parts; p++) {
            int lo = lows[p], hi = highs[p];
            for (int k = 0; k < 3; k++) {
                lets(lo, hi, un[k], wide[k], thru);
                copy(mass, by[k], a, lo, hi); goes(lo, hi, dt, thru, mass, a, 0, massflux[k]);
                if (carries) { copy(smoke, by[k], a, lo, hi); goes(lo, hi, dt, thru, smoke, a, 0, smokeflux[k]); }
            }
            leaves(lo, hi, massflux, dm);
            if (carries) leaves(lo, hi, smokeflux, ds);
        }
        for (int k = 0; k < 3; k++) out(k, dt);
        for (int p = 0; p < parts; p++) {
            gives(lows[p], highs[p], now, air, e);
            keeps(lows[p], highs[p], dm, air, RHO0, 1e-4f, mass);
            if (carries) keeps(lows[p], highs[p], ds, air, 0, 0, smoke);
        }
        // what motion has gained its air has lost: a face's is of both its blocks, half and half, and at the rim all of the inner one's
        for (int p = 0; p < parts; p++) {
            int lo = lows[p], hi = highs[p];
            for (int k = 0; k < 3; k++) { copy(mass, by[k], a, lo, hi); moves(lo, hi, mass, a, un[k], part[k], flux[k]); }
            for (int k : LEVEL) {
                copy(flux[k], -by[k], a, lo, hi);
                if (k == X) sums(lo, hi, flux[k], a, d); else { sums(lo, hi, flux[k], a, c); add(lo, hi, c, d); }
            }
            pay(lo, hi, d, motion, air, e);
        }
        for (int k = 0; k < 3; k++) { float[] t = u[k]; u[k] = un[k]; un[k] = t; }
        float[] t = sum; sum = now; now = t;
        before = dt;
        if (half >= 0) mirror();
        return true;
    }

    // ---- the same on both sides of the charge: a quarter is worked, and three blocks past the middle given back to it after each step, as far as a step looks
    private int half = -1;
    /** The box begins three blocks below x = z = 0, whose middle is the mirror. */
    void mirrored() { half = 4; mirrored = true; }
    private void mirror() {
        for (float[] v : new float[][]{e, mass, smoke, sum, motion, u[Y]}) { side(v, X, 0, 1); side(v, Z, 0, 1); }
        side(u[X], X, 1, -1); side(u[X], Z, 0, 1); side(u[Z], X, 0, 1); side(u[Z], Z, 1, -1);
    }
    /** Cell -j is cell j; the face before it is the face after that one, the other way. */
    private void side(float[] v, int k, int face, int sign) {
        for (int y = 1; y < ny - 1; y++) for (int j = 1; j <= 3; j++) {
            int to = half - j, of = half + j - face;
            if (k == X && sign > 0) System.arraycopy(v, i(of, y, 0), v, i(to, y, 0), nz);
            else if (k == X) for (int z = 0; z < nz; z++) v[i(to, y, z)] = -v[i(of, y, z)];
            else for (int x = 0; x < nx; x++) v[i(x, y, to)] = sign * v[i(x, y, of)];
        }
    }

    // ---- the rim: the open air past the box lets what comes go on as a ball does from the charge (Bayliss and Turkel 1980, as in Gas)
    private final int[][] rim = new int[3][];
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
        way[k] = new float[t]; gone[k] = new float[t];
        for (int j = 0; j < t; j++) { int y = l[j] / n - 1, x = l[j] % n / nz, z = l[j] % nz; way[k][j] = sky(x, y, z) ? -1 : 1; if (k == Y && way[k][j] < 0) below = true; }
    }
    public void from(double x, double y, double z) {
        from = new double[]{x - x0, y - y0, z - z0};
        for (int k = 0; k < 3; k++) {
            int[] m = rim[k];
            away[k] = new float[m.length]; cos[k] = new float[m.length]; moved[k] = new float[m.length];
            for (int j = 0; j < m.length; j++) {
                int b = m[j] / n - 1, i = m[j] % n;
                double[] d = {i / nz + (k == X ? 1 : .5) - from[0], b + (k == Y ? 1 : .5) - from[1], i % nz + (k == Z ? 1 : .5) - from[2]};
                double l = Math.max(1, Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]));
                away[k][j] = (float) l; cos[k][j] = (float) Math.max(.2, Math.abs(d[k]) / l);
            }
        }
    }
    /** Speed through the rim: pushed on by the inside alone, held back by what the air outside answers to it. */
    private void lets(int k, float dt) {
        if (still(k)) return;
        int[] m = rim[k];
        int l = m.length, step = by[k];
        float[] v = un[k], r = ra, t = rb;
        for (int j = 0; j < l; j++) { int i = m[j]; r[j] = v[i]; t[j] = mass[i] + mass[i + step]; }
        holds(l, dt, t, away[k], cos[k], moved[k], way[k], r);
        for (int j = 0; j < l; j++) v[m[j]] = r[j];
    }
    private static void holds(int l, float dt, float[] m, float[] r, float[] q, float[] s, float[] w, float[] v) {
        for (int j = 0; j < l; j++) { float c = 2 * dt * RHO0 / (m[j] * (1 / SOUND + dt / r[j])); v[j] = (v[j] + w[j] * c * s[j]) / (1 + c / q[j]); }
    }
    private static void answers(int l, float dt, float[] r, float[] q, float[] w, float[] v, float[] t) {
        for (int j = 0; j < l; j++) { float a = dt / r[j]; t[j] += a / (1 / SOUND + a) * (w[j] * v[j] / q[j] - t[j]); }
    }
    private void out(int k, float dt) {
        if (still(k)) return;
        int[] m = rim[k];
        int l = m.length;
        float[] w = way[k], f = flux[k], s = smokeflux[k], v = un[k], r = ra, t = rb;
        for (int j = 0; j < l; j++) { int i = m[j]; r[j] = f[i]; t[j] = v[i]; }
        adds(l, w, r, gone[k]);
        if (from != null) answers(l, dt, away[k], cos[k], w, t, moved[k]);
        if (carries) { double g = 0; for (int j = 0; j < l; j++) g += Math.max(w[j] * s[m[j]], 0); outSmoke += g; }
    }
    private static void adds(int l, float[] w, float[] f, float[] to) { for (int j = 0; j < l; j++) to[j] += w[j] * f[j]; }

    // ---- plain loops, one index
    private static void copy(float[] of, int by, float[] to, int lo, int hi) { System.arraycopy(of, lo + by, to, lo, hi - lo); }
    private static void sound(int lo, int hi, float[] e, float[] mass, float[] to) { for (int i = lo; i < hi; i++) to[i] = (float) Math.sqrt(G * G1 * (e[i] + E0) / mass[i]); }
    private static void middle(int lo, int hi, float[] u, float[] v, float[] air, float[] to) { for (int i = lo; i < hi; i++) to[i] = .5f * (u[i] + v[i]) * air[i]; }
    private static void quick(int lo, int hi, float[] snd, float[] x, float[] y, float[] z, float[] air, float[] to) { for (int i = lo; i < hi; i++) to[i] = air[i] * (1.7320508f * snd[i] + (Math.abs(x[i]) + Math.abs(z[i])) + Math.abs(y[i])); }
    private static void heavy(int lo, int hi, float by, float[] m0, float[] m1, float[] in, float[] to) { for (int i = lo; i < hi; i++) to[i] = by * in[i] * ((m0[i] - RHO0) + (m1[i] - RHO0)); }
    // no loop has more than some six arrays and ten sums: a longer one the compiler does not unroll, and then works one block at a time
    /** Carried on by the wind itself. */
    private static void wind(int lo, int hi, float[] u, float[] here, float[] there, float[] to) { for (int i = lo; i < hi; i++) { float v = u[i], s = Math.abs(v); to[i] = .5f * (v * (here[i] - there[i]) + s * (here[i] + there[i])) - s * v; } }
    private static void drives(int lo, int hi, float by, float[] p0, float[] p1, float[] to) { for (int i = lo; i < hi; i++) to[i] = by * (p1[i] - p0[i]); }
    private static void add(int lo, int hi, float[] a, float[] to) { for (int i = lo; i < hi; i++) to[i] += a[i]; }
    private static void diff(int lo, int hi, float[] a, float[] b, float[] to) { for (int i = lo; i < hi; i++) to[i] = a[i] - b[i]; }
    private static void weighs(int lo, int hi, float[] m0, float[] m1, float[] to) { for (int i = lo; i < hi; i++) to[i] = 2 * to[i] / (m0[i] + m1[i]); }
    private static void speeds(int lo, int hi, float dt, float[] u, float[] open, float[] wind, float[] push, float[] to) { for (int i = lo; i < hi; i++) to[i] = open[i] * (u[i] + dt * wind[i] - push[i]); }
    /** No quicker than sound where it comes from; next to nothing is nothing, the same both ways. */
    private static void within(int lo, int hi, float[] v, float[] here, float[] there, float[] to) { for (int i = lo; i < hi; i++) { float w = Math.max(Math.min(v[i], here[i]), -there[i]); to[i] = .5f * ((w + DUST - DUST) + (w - DUST + DUST)); } }
    private static void lets(int lo, int hi, float[] v, float[] wide, float[] to) { for (int i = lo; i < hi; i++) to[i] = v[i] * wide[i]; }
    /** What goes through a face is of the side it comes from. */
    private static void goes(int lo, int hi, float by, float[] v, float[] here, float[] there, float add, float[] to) { float h = .5f * by; for (int i = lo; i < hi; i++) { float p = here[i] + add, q = there[i] + add; to[i] = h * (v[i] * (p + q) + Math.abs(v[i]) * (p - q)); } }
    /** What goes out of a block more than in: the two level ways first and the upright one after them, so that a turned house is the same to the last digit. */
    private void leaves(int lo, int hi, float[][] of, float[] to) {
        copy(of[X], -nz, a, lo, hi); diff(lo, hi, of[X], a, to);
        copy(of[Z], -1, a, lo, hi); diff(lo, hi, of[Z], a, c); add(lo, hi, c, to);
        copy(of[Y], -n, a, lo, hi); diff(lo, hi, of[Y], a, c); add(lo, hi, c, to);
    }
    private static void tooMuch(int lo, int hi, float[] sum, float[] e, float[] air, float[] to) { for (int i = lo; i < hi; i++) to[i] = air[i] * (sum[i] - .9f * (e[i] + E0)); }
    private static void going(int lo, int hi, float[] e, float[] sum, float[] air, float by, float[] to) { for (int i = lo; i < hi; i++) to[i] = e[i] - by * air[i] * sum[i]; }
    private static void gives(int lo, int hi, float[] d, float[] air, float[] e) { for (int i = lo; i < hi; i++) e[i] = e[i] - air[i] * d[i]; }
    private static void keeps(int lo, int hi, float[] d, float[] air, float rest, float least, float[] m) { for (int i = lo; i < hi; i++) m[i] = air[i] * Math.max(m[i] - d[i], least) + (1 - air[i]) * rest + DUST - DUST; }
    private static void sums(int lo, int hi, float[] a, float[] b, float[] to) { for (int i = lo; i < hi; i++) to[i] = a[i] + b[i]; }
    private static void moves(int lo, int hi, float[] m0, float[] m1, float[] v, float[] part, float[] to) { for (int i = lo; i < hi; i++) to[i] = part[i] * (m0[i] + m1[i]) * v[i] * v[i]; }
    private static void pay(int lo, int hi, float[] now, float[] was, float[] air, float[] e) { for (int i = lo; i < hi; i++) { float k = air[i] * now[i]; e[i] = Math.max(-.95f * E0, e[i] - (k - was[i])) + DUST - DUST; was[i] = k; } }
    private static void burns(int lo, int hi, float by, float[] smoke, float[] e) { for (int i = lo; i < hi; i++) e[i] += by * smoke[i]; }
    /** The largest by place in a layer first, then halves laid on each other: a largest number kept in one place is worked one by one. */
    private void most(int m, int lo, float[] v, float[] to) { System.arraycopy(v, lo, least, 0, m); max(m, least, to); }
    private static void max(int m, float[] v, float[] to) { for (int i = 0; i < m; i++) to[i] = Math.max(to[i], v[i]); }
    private float fold(float[] v) {
        int m = run;
        float odd = 0;
        while (m > 32) { if ((m & 1) == 1) odd = Math.max(odd, v[--m]); m >>= 1; System.arraycopy(v, m, least, 0, m); max(m, least, v); }
        for (int i = 0; i < m; i++) odd = Math.max(odd, v[i]);
        return odd;
    }
}
