package ua.zentix.destruction.law;

import java.util.*;

/**
 * The air of laws-one ({@code Flow}, #1672) where it is worked block by block, the only way it is beside a building that is awake: the same equations, steps and tolerances, over a plain box instead of a graph of links, so that
 * eight blocks go at once. Energy is kept as what is over the open air's, so 32 bits are enough. A share of a block's air is carried on by rounds over all blocks at once where Flow goes through them one by one.
 This is {@code Gas} of ../../laws-lead/joined with two changes, both the same to the last bit for one charge:
 * the gas of each moment burns by itself ({@link #fuels}), and the rim lets go what comes from several places ({@link #from}).
 */
final class SlowAir implements Sky {
    static final float G = 1.4f, G1 = .4f, P0 = 101325, RHO0 = (float) (101325 / (287 * 288.15)), GRAV = 9.81f, E0 = P0 / G1;
    static final double EMPTIES = .15;
    /** Added and taken away again: what is next to nothing becomes nothing, or a processor works it a hundred times slower. Pa, J, m/s, kg: nothing here means anything so small. */
    static final float DUST = 1e-9f;
    static final int X = 0, Y = 1, Z = 2;
    /** Blocks of a layer, and of the box with the open air round it. */
    final int x0, y0, z0, nx, ny, nz, n;
    /** By layer and place in it: energy over the open air's, J; mass and smoke, kg; whether it is air of ours. */
    final float[][] e, mass, air;
    /** What has not burnt yet of the charges of one moment, kg, with how much of it was given and how much has left the box. */
    static final class Fuel { float[][] at; double gave, out; }
    private final List<Fuel> fuels = new ArrayList<>();
    /** By way and layer, of the face to the next block: whether it is open, the speed in it, its energy of motion. */
    final float[][][] open = new float[3][][], u = new float[3][][], motion = new float[3][][];
    /** How much of a step's pressure and speed is that of its end. At 1 a step damps every swing of a room's air, and a tall tower's loss crept up by a tenth as the steps were halved; at a half nothing is damped, not even what a step makes up
     * itself. After Crank and Nicolson 1947, with the usual lean to the end. */
    static float LATE = Float.parseFloat(System.getProperty("late", ".55"));
    /**
     * What a jet fills of an opening: where the wall beside a face ends there and the room beside it is wider, the stream draws together behind the edge; an edge on one side takes {@link #EDGE}, so a hole of one block lets by 0.7 of its face, near the
     * 0.6 to 0.8 of a sharp one in any handbook (est.). A passage that is as narrow before and behind has no edge. Without it a room emptied quicker than a jet with no loss at all could do it.
     */
    private final float[][][] wide = new float[3][][];
    private static final float EDGE = .075f;
    private final float[][][] old = new float[3][][], go = new float[3][][];
    private final float[][][] un = new float[3][][], coef = new float[3][][], face = new float[3][][], cf = new float[3][][], cd = new float[3][][], flux = new float[3][][], up = new float[3][][], down = new float[3][][];
    private final float[][] inner, x, r, d, q, diag, inv, rhs, now, in, out, snd;
    private final float[] s0, s1, t0, t1, t2, t3, t4, one, none;
    double outEnergy;
    long steps, rounds, rounds2;

    SlowAir(Gas.Land l, int x0, int y0, int z0, int x1, int y1, int z1) {
        // one block more on every side: the open air
        this.x0 = x0 - 1; this.y0 = y0 - 1; this.z0 = z0 - 1;
        nx = x1 - x0 + 2; ny = y1 - y0 + 2; nz = z1 - z0 + 2;
        n = nx * nz;
        e = f(); mass = f(); air = f(); inner = f(); x = f(); r = f(); d = f(); q = f(); diag = f(); inv = f(); rhs = f(); now = f(); in = f(); out = f(); snd = f();
        for (float[] m : mass) Arrays.fill(m, RHO0);
        for (int k = 0; k < 3; k++) { wide[k] = f(); old[k] = f(); go[k] = f(); open[k] = f(); u[k] = f(); motion[k] = f(); un[k] = f(); coef[k] = f(); face[k] = f(); cf[k] = f(); cd[k] = f(); flux[k] = f(); up[k] = f(); down[k] = f(); }
        s0 = new float[n]; s1 = new float[n]; t0 = new float[n]; t1 = new float[n]; t2 = new float[n]; t3 = new float[n]; t4 = new float[n]; one = new float[n]; none = new float[n];
        Arrays.fill(one, 1);
        shape(l);
    }
    private float[][] f() { return new float[ny][n]; }

    @Override public int at(int x, int y, int z) { x -= x0; y -= y0; z -= z0; return x <= 0 || y <= 0 || z <= 0 || x >= nx - 1 || y >= ny - 1 || z >= nz - 1 ? -1 : (y * nx + x) * nz + z; }

    private void shape(Gas.Land l) {
        for (int y = 1; y < ny - 1; y++) for (int a = 1; a < nx - 1; a++) for (int b = 1; b < nz - 1; b++) air[y][a * nz + b] = l.solid(a + x0, y + y0, b + z0) ? 0 : 1;
        for (int y = 0; y < ny; y++) for (int a = 0; a < nx; a++) for (int b = 0; b < nz; b++) {
            int i = a * nz + b;
            for (int k = 0; k < 3; k++) {
                open[k][y][i] = 0;
                if (k == X && a == nx - 1 || k == Y && y == ny - 1 || k == Z && b == nz - 1) continue;
                int ya = k == Y ? y + 1 : y, j = k == X ? i + nz : k == Z ? i + 1 : i;
                boolean si = sky(a, y, b), sj = sky(a + (k == X ? 1 : 0), ya, b + (k == Z ? 1 : 0));
                if (si && sj || !si && air[y][i] == 0 || !sj && air[ya][j] == 0) continue;
                open[k][y][i] = 1;
                if (k == Y) inner[y][i] = si || sj ? 0 : 1;
            }
        }
        for (int k = 0; k < 3; k++) for (int y = 0; y < ny; y++) for (int a = 0; a < nx; a++) for (int b = 0; b < nz; b++) {
            int i = a * nz + b, edges = 0;
            if (open[k][y][i] != 0) for (int o = 0; o < 3; o++) if (o != k) for (int d = -1; d <= 1; d += 2) {
                int a1 = a + (o == X ? d : 0), y1 = y + (o == Y ? d : 0), b1 = b + (o == Z ? d : 0), a2 = a1 + (k == X ? 1 : 0), y2 = y1 + (k == Y ? 1 : 0), b2 = b1 + (k == Z ? 1 : 0);
                if (a1 < 0 || y1 < 0 || b1 < 0 || a2 >= nx || y2 >= ny || b2 >= nz) continue;
                boolean free = sky(a1, y1, b1) || air[y1][a1 * nz + b1] != 0, free2 = sky(a2, y2, b2) || air[y2][a2 * nz + b2] != 0;
                if (free != free2) edges++;
            }
            wide[k][y][i] = 1 - EDGE * edges;
        }
    }
    private boolean sky(int a, int y, int b) { return a == 0 || y == 0 || b == 0 || a == nx - 1 || y == ny - 1 || b == nz - 1; }

    /** Blocks have gone: their room is the open air's. What moves goes on moving, for the faces that were open stay open: made still at every block that goes, a fence in the yard stopped the gas in the whole house. */
    void anew(Gas.Land l) { shape(l); }
    @Override public void opens(Stand s, int[] went, int many, Gas.Land l) { shape(l); }

    /** Half of what the air of a block has: no more can be asked of it; of the open air, as much as one likes. */
    @Override public double can(int i) { return i < 0 ? Double.MAX_VALUE : .5 * (e[i / n][i % n] + E0); }
    /** What the air has over the open air's, with its motion and what has gone out, J. */
    @Override public double energy() {
        double s = outEnergy;
        for (int y = 0; y < ny; y++) for (int i = 0; i < n; i++) { s += air[y][i] * e[y][i]; for (int k = 0; k < 3; k++) s += motion[k][y][i]; }
        return s;
    }

    @Override public void takes(Sky s) {
        SlowAir o = (SlowAir) s;
        for (int y = 0; y < o.ny; y++) for (int a = 0; a < o.nx; a++) for (int b = 0; b < o.nz; b++) {
            int i = a * o.nz + b, Y1 = y + o.y0 - y0, j = (a + o.x0 - x0) * nz + b + o.z0 - z0;
            for (int k = 0; k < 3; k++) { u[k][Y1][j] = o.u[k][y][i]; motion[k][Y1][j] = o.motion[k][y][i]; }
            if (o.sky(a, y, b)) continue;
            e[Y1][j] = o.e[y][i]; mass[Y1][j] = o.mass[y][i];
        }
        for (Fuel f : o.fuels) { float[][] t = f(); for (int y = 1; y < o.ny - 1; y++) for (int a = 1; a < o.nx - 1; a++) System.arraycopy(f.at[y], a * o.nz + 1, t[y + o.y0 - y0], (a + o.x0 - x0) * nz + 1 + o.z0 - z0, o.nz - 2); f.at = t; fuels.add(f); }
        outEnergy = o.outEnergy;
    }
    @Override public Object fuel() { Fuel f = new Fuel(); f.at = f(); fuels.add(f); return f; }
    @Override public void burnt(Object f) { fuels.remove(f); }
    @Override public void give(int i, double joules, double kg, Object fuel) { Fuel f = (Fuel) fuel; f.gave += kg; if (i < 0) { outEnergy += joules; f.out += kg; return; } e[i / n][i % n] += (float) joules; mass[i / n][i % n] += (float) kg; f.at[i / n][i % n] += (float) kg; }

    @Override public double burn(Object fuel, double joules) {
        Fuel f = (Fuel) fuel;
        float[][] smoke = f.at;
        double all = f.out, in = 0;
        for (float[] s : smoke) for (float v : s) all += v;
        if (all <= 0) return 0;
        for (int y = 0; y < ny; y++) for (int i = 0; i < n; i++) { float j = (float) (joules * smoke[y][i] / all); e[y][i] += j; in += j; }
        return in;
    }

    @Override public double over(int i) { return i < 0 ? 0 : G1 * e[i / n][i % n]; }
    @Override public void pays(int i, double joules) { if (i < 0) outEnergy -= joules; else e[i / n][i % n] -= (float) joules; }

    /** What the next block along a way has, and the one before: another layer as it is, or a row shifted. */
    private float[] next(float[][] f, int k, int y, float[] to) {
        if (k == Y) return y + 1 < ny ? f[y + 1] : none;
        int by = k == X ? nz : 1;
        System.arraycopy(f[y], by, to, 0, n - by);
        for (int i = n - by; i < n; i++) to[i] = 0;
        return to;
    }
    private float[] before(float[][] f, int k, int y, float[] to) {
        if (k == Y) return y > 0 ? f[y - 1] : none;
        int by = k == X ? nz : 1;
        System.arraycopy(f[y], 0, to, by, n - by);
        for (int i = 0; i < by; i++) to[i] = 0;
        return to;
    }

    // plain loops over whole arrays, one index
    private static void half(int n, float[] a, float[] b, float[] m, float[] to) { for (int i = 0; i < n; i++) to[i] = .5f * (a[i] + b[i]) * m[i]; }
    private static void mean(int n, float[] a, float[] b, float[] to) { for (int i = 0; i < n; i++) to[i] = .5f * (a[i] + b[i]); }
    private static void wants(int n, float dt, float[] u, float[] here, float[] there, float[] to) { for (int i = 0; i < n; i++) to[i] = u[i] + dt * (Math.max(u[i], 0) * here[i] + Math.max(-u[i], 0) * there[i]); }
    private static void falls(int n, float by, float[] m0, float[] m1, float[] rho, float[] in, float[] to) { for (int i = 0; i < n; i++) to[i] -= by * in[i] * ((m0[i] - RHO0) + (m1[i] - RHO0)) / rho[i]; }
    private static void eases(int n, float dt, float[] u, float[] open, float[] rho, float[] un, float[] coef) { for (int i = 0; i < n; i++) { float a = open[i] / (1 + dt * Math.abs(u[i])); un[i] *= a; coef[i] = a * dt / rho[i]; } }
    /** Of the block the air comes from. */
    private static void source(int n, float[] u, float[] here, float[] there, float[] to) { for (int i = 0; i < n; i++) to[i] = .5f * (here[i] + there[i] + Math.signum(u[i]) * (here[i] - there[i])); }
    private static void scale(int n, float by, float add, float[] a) { for (int i = 0; i < n; i++) a[i] = by * a[i] + add; }
    private static void mul(int n, float[] a, float[] b, float[] to) { for (int i = 0; i < n; i++) to[i] = a[i] * b[i]; }
    private static void sub(int n, float[] a, float[] to) { for (int i = 0; i < n; i++) to[i] -= a[i]; }
    private static void add(int n, float[] a, float[] to) { for (int i = 0; i < n; i++) to[i] += a[i]; }
    private static void less(int n, float[] c, float[] v, float[] to) { for (int i = 0; i < n; i++) to[i] -= c[i] * v[i]; }
    private static void two(int n, float[] c, float[] v, float[] d, float[] w, float[] to) { for (int i = 0; i < n; i++) to[i] -= c[i] * v[i] + d[i] * w[i]; }
    private static void more(int n, float[] c, float[] v, float[] to) { for (int i = 0; i < n; i++) to[i] += c[i] * v[i]; }
    private static void axpy(int n, float a, float[] v, float[] to) { for (int i = 0; i < n; i++) to[i] += a * v[i]; }
    private static void takes(int n, float a, float[] v, float[] to) { for (int i = 0; i < n; i++) to[i] = to[i] - a * v[i] + DUST - DUST; }
    private static void xpay(int n, float[] v, float b, float[] to) { for (int i = 0; i < n; i++) to[i] = v[i] + b * to[i] + DUST - DUST; }
    /** Halves laid on each other until few are left: eight at once, and rounding as small as by pairs. */
    private double dot(float[] a, float[] b) {
        float[] s = s0, t = s1;
        int m = n;
        mul(m, a, b, s);
        double odd = 0;
        while (m > 32) { if ((m & 1) == 1) odd += s[--m]; m >>= 1; System.arraycopy(s, m, t, 0, m); add(m, t, s); }
        for (int i = 0; i < m; i++) odd += s[i];
        return odd;
    }
    private static float most(int n, float[] a) { float m = 0; for (int i = 0; i < n; i++) m = Math.max(m, a[i]); return m; }

    /** Goes on by dt in as many steps as its speed and its pressure ask for, at most ten. */
    double fine = 1;
    @Override public void fine(double f) { fine = f; }
    @Override public long steps() { return steps; }
    @Override public void on(double dt) {
        double left = dt;
        int s = 0, many = (int) Math.ceil(10 / fine);
        while (left > 1e-9) {
            double h = s >= many - 1 ? left : Math.min(left, Math.max(dt / many, longest()));
            step((float) h);
            left -= h;
            s++;
        }
    }

    private double longest() {
        float fast = 0, hard = 0;
        for (int y = 0; y < ny; y++) {
            float[] o = out[y], j = in[y];
            Arrays.fill(o, 0);
            Arrays.fill(j, 0);
            sound(n, e[y], mass[y], snd[y]);
            for (int k = 0; k < 3; k++) {
                leaves(n, u[k][y], before(u[k], k, y, t0), o);
                jets(n, e[y], next(e, k, y, t1), open[k][y], snd[y], mass[y], j);
                jets(n, e[y], before(e, k, y, t1), before(open[k], k, y, t0), snd[y], mass[y], j);
            }
            mul(n, air[y], o, o);
            mul(n, air[y], j, j);
            fast = Math.max(fast, most(n, o));
            hard = Math.max(hard, most(n, j));
        }
        return fine * Math.min(1 / Math.max(1e-9, fast), EMPTIES / Math.max(1e-9, hard));
    }

    private void step(float dt) {
        steps++;
        for (int k = 0; k < 3; k++) {
            for (int y = 0; y < ny; y++) half(n, u[k][y], before(u[k], k, y, t0), air[y], now[y]);
            for (int y = 0; y < ny; y++) {
                float[] m = next(mass, k, y, t2);
                mean(n, mass[y], m, t3);
                wants(n, dt, u[k][y], now[y], next(now, k, y, t1), un[k][y]);
                if (k == Y) falls(n, .5f * GRAV * dt, mass[y], m, t3, inner[y], un[k][y]);
                eases(n, dt, u[k][y], open[k][y], t3, un[k][y], coef[k][y]);
                source(n, u[k][y], e[y], next(e, k, y, t1), face[k][y]);
                scale(n, G * dt, G * dt * E0, face[k][y]);
                mul(n, face[k][y], wide[k][y], face[k][y]);
            }
        }
        if (from != null) for (int k = 0; k < 3; k++) { int[] m = rim(k); for (int j = 0; j < m.length; j++) {
            int y = m[j] / n, i = m[j] % n;
            float z = 1 / (1 / (RHO0 * SOUND) + dt / (RHO0 * away[k][j])), c = coef[k][y][i], f = 1 / (1 + c * z / cos[k][j]);
            un[k][y][i] = (un[k][y][i] + (sky[m[j]] ? -1 : 1) * c * z * moved[k][j]) * f;
            coef[k][y][i] = c * f;
        } }
        for (int k = 0; k < 3; k++) for (int y = 0; y < ny; y++) { System.arraycopy(u[k][y], 0, old[k][y], 0, n); less(n, (1 - LATE) * G1, coef[k][y], next(e, k, y, t0), e[y], un[k][y]); }
        for (int y = 0; y < ny; y++) sound(n, e[y], mass[y], snd[y]);
        for (int again = 0; again < 2; again++) {
            // the pressure air leaves with is that at the end of the step too: asked twice
            if (again > 0) for (int k = 0; k < 3; k++) for (int y = 0; y < ny; y++) {
                source(n, u[k][y], e[y], next(e, k, y, t1), t2);
                source(n, u[k][y], x[y], next(x, k, y, t1), t3);
                leaving(n, dt, t2, t3, face[k][y]);
                mul(n, face[k][y], wide[k][y], face[k][y]);
            }
            for (int y = 0; y < ny; y++) { System.arraycopy(e[y], 0, rhs[y], 0, n); Arrays.fill(diag[y], 1 / G1); }
            for (int k = 0; k < 3; k++) {
                for (int y = 0; y < ny; y++) { blend(n, LATE, un[k][y], old[k][y], now[y]); mul(n, face[k][y], now[y], now[y]); mul(n, coef[k][y], face[k][y], cf[k][y]); scale(n, LATE * LATE, 0, cf[k][y]); }
                for (int y = 0; y < ny; y++) {
                    float[] c = before(cf[k], k, y, t0);
                    System.arraycopy(c, 0, cd[k][y], 0, n);
                    add(n, cf[k][y], diag[y]); add(n, c, diag[y]);
                    sub(n, now[y], rhs[y]); add(n, before(now, k, y, t1), rhs[y]);
                }
            }
            solve(again > 0);
            for (int k = 0; k < 3; k++) for (int y = 0; y < ny; y++) {
                speeds(n, LATE, un[k][y], coef[k][y], next(x, k, y, t0), x[y], u[k][y]);
                clamp(n, snd[y], next(snd, k, y, t1), u[k][y]);
            }
        }
        if (from != null) for (int k = 0; k < 3; k++) { int[] m = rim(k); for (int j = 0; j < m.length; j++) {
            float z = 1 / (1 / (RHO0 * SOUND) + dt / (RHO0 * away[k][j])), out = (sky[m[j]] ? -1 : 1) * u[k][m[j] / n][m[j] % n];
            moved[k][j] += dt * z * (out / cos[k][j] - moved[k][j]) / (RHO0 * away[k][j]);
        } }
        for (int k = 0; k < 3; k++) for (int y = 0; y < ny; y++) { blend(n, LATE, u[k][y], old[k][y], go[k][y]); mul(n, face[k][y], go[k][y], flux[k][y]); }
        // a block gives at most what it has and what comes in
        for (int turn = 0; turn < 4; turn++) {
            passes();
            boolean all = true;
            for (int y = 1; y < ny - 1; y++) {
                exceeds(n, air[y], out[y], e[y], in[y], t0);
                if (most(n, t0) <= 0) continue;
                all = false;
                for (int i = 0; i < n; i++) if (t0[i] > 0) give(y, i, .9f * (e[y][i] + E0 + in[y][i]) / out[y][i]);
            }
            if (all) break;
            if (turn == 3) passes();
        }
        for (int k = 0; k < 3; k++) for (int c : rim(k)) outEnergy += sky[c] ? -flux[k][c / n][c % n] : flux[k][c / n][c % n];
        // of what a block has and gets, the share that goes by each face: of energy with the work it does, so of the air itself 1/g of that
        for (int y = 0; y < ny; y++) share(n, e[y], in[y], q[y]);
        for (int k = 0; k < 3; k++) for (int y = 0; y < ny; y++) { source(n, go[k][y], q[y], next(q, k, y, t0), t1); mul(n, t1, flux[k][y], cf[k][y]); }
        for (int k = 0; k < 3; k++) for (int y = 0; y < ny; y++) { rest(n, before(flux[k], k, y, t1), flux[k][y], air[y], t2); add(n, t2, e[y]); }
        carry(mass, null, dt);
        for (Fuel f : fuels) carry(f.at, f, dt);
        // what motion has gained the air at both ends has lost, by what each has
        for (int k = 0; k < 3; k++) for (int y = 0; y < ny; y++) {
            moves(n, mass[y], next(mass, k, y, t0), u[k][y], t3);
            gains(n, t3, motion[k][y], flux[k][y]);
            parts(n, air[y], e[y], next(air, k, y, t2), next(e, k, y, t1), t4);
            mul(n, flux[k][y], t4, up[k][y]);
            sub2(n, flux[k][y], up[k][y], down[k][y]);
        }
        for (int y = 0; y < ny; y++) {
            Arrays.fill(t2, 0);
            for (int k = 0; k < 3; k++) { add(n, up[k][y], t2); add(n, before(down[k], k, y, t1), t2); }
            pays(n, air[y], t2, e[y]);
        }
    }

    private void give(int y, int i, float by) {
        for (int k = 0; k < 3; k++) {
            if (flux[k][y][i] > 0) { flux[k][y][i] *= by; u[k][y][i] *= by; go[k][y][i] *= by; }
            int b = k == Y ? y - 1 : y, j = k == X ? i - nz : k == Z ? i - 1 : i;
            if (flux[k][b][j] < 0) { flux[k][b][j] *= by; u[k][b][j] *= by; go[k][b][j] *= by; }
        }
    }

    private void passes() {
        for (int y = 0; y < ny; y++) {
            Arrays.fill(out[y], 0);
            Arrays.fill(in[y], 0);
            for (int k = 0; k < 3; k++) { float[] b = before(flux[k], k, y, t0); leaves(n, flux[k][y], b, out[y]); leaves(n, b, flux[k][y], in[y]); }
        }
    }

    /** Mass and smoke go with the energy, by rounds: what a block has with what comes in in the step, of which each face takes its share. The sky's air comes in as it is there. */
    private void carry(float[][] of, Fuel fuel, float dt) {
        boolean still = fuel == null;
        for (int y = 0; y < ny; y++) System.arraycopy(of[y], 0, rhs[y], 0, n);
        // by the faces of the rim: so much of the open air as the speed brings
        for (int k = 0; k < 3; k++) for (int c : rim(k)) {
            int y = c / n, i = c % n, a = k == Y ? y + 1 : y, j = k == X ? i + nz : k == Z ? i + 1 : i;
            float v = go[k][y][i];
            boolean low = sky[c];
            if (low != v >= 0) continue;
            cf[k][y][i] = 0;
            if (still) { if (low) rhs[a][j] += RHO0 * dt * Math.abs(v); else rhs[y][i] += RHO0 * dt * Math.abs(v); }
        }
        for (int k = 0; k < 3; k++) for (int y = 0; y < ny; y++) { above(n, before(cf[k], k, y, t0), 1, up[k][y]); above(n, cf[k][y], -1, down[k][y]); }
        for (int y = 0; y < ny; y++) System.arraycopy(rhs[y], 0, now[y], 0, n);
        for (int turn = 0; turn < 60; turn++) {
            float off = 0;
            for (int y = 0; y < ny; y++) {
                System.arraycopy(rhs[y], 0, q[y], 0, n);
                for (int k = 0; k < 3; k++) both(n, up[k][y], before(now, k, y, t0), down[k][y], next(now, k, y, t1), q[y]);
                off(n, q[y], now[y], t2);
                off = Math.max(off, most(n, t2));
            }
            for (int y = 0; y < ny; y++) { float[] t = now[y]; now[y] = q[y]; q[y] = t; }
            rounds2++;
            if (off <= 0) break;
        }
        for (int y = 0; y < ny; y++) {
            Arrays.fill(t2, 0);
            for (int k = 0; k < 3; k++) { above(n, cf[k][y], 1, t0); add(n, t0, t2); above(n, before(cf[k], k, y, t1), -1, t0); add(n, t0, t2); }
            keeps(n, now[y], t2, of[y]);
            clean(n, air[y], still ? RHO0 : 0, still ? 1e-4f : 0, of[y]);
        }
        if (!still) for (int k = 0; k < 3; k++) for (int c : rim(k)) { int y = c / n, i = c % n; fuel.out += !sky[c] ? Math.max(cf[k][y][i], 0) * now[y][i] : Math.max(-cf[k][y][i], 0) * (k == Y ? now[y + 1][i] : now[y][k == X ? i + nz : i + 1]); }
    }

    /**
     * The open air past the box is not still: what comes to the rim goes on as a ball does from {@code from}: u = p / (rho c) + the time's sum of p / (rho r). With the pressure held at nothing there the rim sucked, and a house's loss
     * hung on how far off it was. After Bayliss and Turkel 1980, their first condition.
     */
    @Override public void from(double[][] of) {
        from = of;
        for (int k = 0; k < 3; k++) {
            int[] m = rim(k);
            if (moved[k] == null) { away[k] = new float[m.length]; cos[k] = new float[m.length]; moved[k] = new float[m.length]; }
            for (int j = 0; j < m.length; j++) {
                int b = m[j] / n, i = m[j] % n;
                double[] r = Sky.rim(of, i / nz + (k == X ? 1 : .5) + x0, b + (k == Y ? 1 : .5) + y0, i % nz + (k == Z ? 1 : .5) + z0, k);
                away[k][j] = (float) r[0]; cos[k][j] = (float) r[1];
            }
        }
    }
    private static final float SOUND = 340.3f;
    private double[][] from;
    private final float[][] away = new float[3][], cos = new float[3][], moved = new float[3][];
    private boolean[] sky;
    private final int[][] rims = new int[3][];
    private int[] rim(int k) {
        if (sky == null) { sky = new boolean[n * ny]; for (int y = 0; y < ny; y++) for (int a = 0; a < nx; a++) for (int b = 0; b < nz; b++) sky[y * n + a * nz + b] = sky(a, y, b); }
        int go = k == X ? nz : k == Y ? n : 1;
        if (rims[k] == null) { int[] l = new int[n * ny]; int t = 0; for (int i = 0; i + go < n * ny; i++) if (sky[i] != sky[i + go]) l[t++] = i; rims[k] = Arrays.copyOf(l, t); }
        return rims[k];
    }

    /** Conjugate gradients with the diagonal, over the pressure above the open air's. */
    private void solve(boolean on) {
        // the second time from what the first has found
        if (!on) for (int y = 0; y < ny; y++) scaled(n, G1, e[y], air[y], x[y]);
        double rz = 0;
        float all = 0;
        for (int y = 0; y < ny; y++) {
            times(x, y, t4);
            over(n, air[y], diag[y], inv[y]);
            rest(n, rhs[y], t4, air[y], r[y]);
            mul(n, r[y], inv[y], d[y]);
            rz += dot(r[y], d[y]);
            all = Math.max(all, largest(n, d[y]));
        }
        float enough = Math.max(1e-2f, 1e-5f * all);
        for (int t = 0; t < 400 && all > enough; t++) {
            double dq = 0;
            for (int y = 1; y < ny - 1; y++) { times(d, y, q[y]); dq += dot(d[y], q[y]); }
            if (dq <= 0) break;
            float a = (float) (rz / dq);
            double was = rz;
            rz = 0;
            all = 0;
            for (int y = 1; y < ny - 1; y++) {
                axpy(n, a, d[y], x[y]);
                takes(n, a, q[y], r[y]);
                mul(n, r[y], inv[y], out[y]);
                rz += dot(r[y], out[y]);
                all = Math.max(all, largest(n, out[y]));
            }
            for (int y = 1; y < ny - 1; y++) xpay(n, out[y], (float) (rz / was), d[y]);
            rounds++;
        }
    }

    private void times(float[][] v, int y, float[] to) {
        mul(n, diag[y], v[y], to);
        for (int k = 0; k < 3; k++) two(n, cf[k][y], next(v, k, y, t0), cd[k][y], before(v, k, y, t1), to);
        mul(n, air[y], to, to);
    }

    private static void exceeds(int n, float[] air, float[] out, float[] e, float[] in, float[] to) { for (int i = 0; i < n; i++) to[i] = air[i] * (out[i] - .9f * (e[i] + E0 + in[i])); }
    private static void share(int n, float[] e, float[] in, float[] to) { for (int i = 0; i < n; i++) to[i] = 1 / (G * (e[i] + E0 + in[i])); }
    private static void leaving(int n, float dt, float[] e, float[] x, float[] to) { for (int i = 0; i < n; i++) to[i] = G / G1 * dt * Math.max(.05f * G1 * (e[i] + E0), x[i] + P0); }
    private static void sub2(int n, float[] a, float[] b, float[] to) { for (int i = 0; i < n; i++) to[i] = a[i] - b[i]; }
    private static void pays(int n, float[] air, float[] of, float[] e) { for (int i = 0; i < n; i++) e[i] = Math.max(-.95f * E0, e[i] - air[i] * of[i]) + DUST - DUST; }
    private static void clean(int n, float[] air, float rest, float least, float[] a) { for (int i = 0; i < n; i++) a[i] = air[i] * Math.max(a[i], least) + (1 - air[i]) * rest + DUST - DUST; }
    private static void less(int n, float by, float[] c, float[] there, float[] here, float[] v) { for (int i = 0; i < n; i++) v[i] -= by * c[i] * (there[i] - here[i]); }
    private static void blend(int n, float by, float[] a, float[] b, float[] to) { for (int i = 0; i < n; i++) to[i] = by * a[i] + (1 - by) * b[i]; }
    private static void speeds(int n, float by, float[] w, float[] c, float[] there, float[] x, float[] v) { for (int i = 0; i < n; i++) v[i] = w[i] - by * c[i] * (there[i] - x[i]) + DUST - DUST; }
    private static void clamp(int n, float[] here, float[] there, float[] v) { for (int i = 0; i < n; i++) v[i] = Math.max(Math.min(v[i], here[i]), -there[i]); }
    private static void sound(int n, float[] e, float[] mass, float[] to) { for (int i = 0; i < n; i++) to[i] = (float) Math.sqrt(G * G1 * (e[i] + E0) / mass[i]); }
    private static void leaves(int n, float[] u, float[] v, float[] to) { for (int i = 0; i < n; i++) to[i] += Math.max(u[i], 0) + Math.max(-v[i], 0); }
    private static void jets(int n, float[] e, float[] o, float[] open, float[] sound, float[] rho, float[] to) { for (int i = 0; i < n; i++) to[i] += open[i] * Math.min(.46f * sound[i], .8f * (float) Math.sqrt(2 * Math.max(G1 * (e[i] - o[i]) - 100, 0) / rho[i])); }
    private static void moves(int n, float[] m0, float[] m1, float[] v, float[] to) { for (int i = 0; i < n; i++) to[i] = .25f * (m0[i] + m1[i]) * v[i] * v[i]; }
    private static void gains(int n, float[] a, float[] m, float[] to) { for (int i = 0; i < n; i++) { to[i] = a[i] - m[i]; m[i] = a[i]; } }
    private static void parts(int n, float[] a0, float[] e0, float[] a1, float[] e1, float[] to) { for (int i = 0; i < n; i++) { float a = a0[i] * (e0[i] + E0), b = a1[i] * (e1[i] + E0); to[i] = a / Math.max(a + b, 1f); } }
    private static void keeps(int n, float[] a, float[] gives, float[] to) { for (int i = 0; i < n; i++) to[i] = a[i] - a[i] * gives[i]; }
    private static void above(int n, float[] a, float by, float[] to) { for (int i = 0; i < n; i++) to[i] = Math.max(by * a[i], 0); }
    private static void both(int n, float[] a, float[] b, float[] c, float[] d, float[] to) { for (int i = 0; i < n; i++) to[i] += a[i] * b[i] + c[i] * d[i] + DUST - DUST; }
    private static void off(int n, float[] a, float[] b, float[] to) { for (int i = 0; i < n; i++) to[i] = Math.abs(a[i] - b[i]) - 1e-5f * (a[i] + 1e-3f); }
    private static void scaled(int n, float by, float[] a, float[] m, float[] to) { for (int i = 0; i < n; i++) to[i] = by * a[i] * m[i] + DUST - DUST; }
    private static void over(int n, float[] a, float[] b, float[] to) { for (int i = 0; i < n; i++) to[i] = a[i] / b[i]; }
    private static void rest(int n, float[] a, float[] b, float[] m, float[] to) { for (int i = 0; i < n; i++) to[i] = (a[i] - b[i]) * m[i]; }
    private static float largest(int n, float[] a) { float m = 0; for (int i = 0; i < n; i++) m = Math.max(m, Math.abs(a[i])); return m; }
}
