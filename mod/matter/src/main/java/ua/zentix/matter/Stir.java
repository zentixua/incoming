package ua.zentix.matter;

import java.nio.FloatBuffer;
import java.util.Random;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL20C;

/**
 * Eddies too small for the cells to keep, as a motion of the matter ({@code ride.csh}, {@code stir.csh}): born of the eddies the cells do hold, weaker by Kolmogorov's law the smaller they are, carried by the gas and turning at their own pace. The air does not know of them.
 * A trial: {@code -Dmatter.small=} its strength, 0 (the default) none of it.
 */
final class Stir {
    static final float STRONG = Float.parseFloat(System.getProperty("matter.small", "0"));
    /** So many radians the eddies turn in the mean before a pattern is laid anew: about until the gas has drawn it out by itself. */
    private static final double LASTS = Double.parseDouble(System.getProperty("matter.small.lasts", ".5"));
    /** Share of their speed that the matter in the cells takes too. 0: tried, and it tore the cap's edge to rags and made its skin restless; what the eye sees is enough. */
    private static final float MOVES = Float.parseFloat(System.getProperty("matter.small.moves", "0"));
    private static final int WIDER = Integer.getInteger("matter.small.wider", 2); private static final boolean ROUND = Boolean.parseBoolean(System.getProperty("matter.small.round", "false"));
    private static final float HAD = Float.parseFloat(System.getProperty("matter.small.had", "0")), STRAYS = Float.parseFloat(System.getProperty("matter.strays", ".6"));
    /** How fast the eddies of the matter turn in the mean, 1/s: {@link #LASTS} turns (radians) is how long a pattern goes with the gas. Read back whole once a second: a trial's way, it waits for the card. */
    private double turns, asked = -2;
    private static final int SIDE = 64, CELLS = 8;
    private final MatterEngine e; private final MatterGl.Program ride = MatterGl.program("ride"), stir = MatterGl.program("stir"), astray = MatterGl.program("astray");
    private final int[] way, next; private final int psi, churn, own; private final double[] part = {0, .5}; private final float[][] laid = {{.1f, .2f, .3f}, {.6f, .5f, .9f}}; private final Random luck = new Random(3);

    Stir(MatterEngine e) {
        this.e = e; int p = MatterEngine.PAD, k = MatterPicture.NODES, f = MatterGl.RGBA16F; way = new int[2]; next = new int[2];
        for (int i = 0; i < 2; i++) { way[i] = MatterGl.volume(f, e.ax * k, e.ay * k, e.az * k, true); next[i] = MatterGl.volume(f, e.ax * k, e.ay * k, e.az * k, true); }
        psi = MOVES > 0 ? MatterGl.volume(f, e.ax * p, e.ay * p, e.az * p, true) : 0; own = MOVES > 0 ? MatterGl.volume(f, e.ax * p, e.ay * p, e.az * p, true) : 0;
        churn = e.picture.churn;
        constants();
    }

    void constants() { e.pictured(ride); e.pictured(stir); e.pictured(astray); }

    /** Round tops with creases between them in place of smooth waves: three patterns of cell noise, as the drawn lumps are (noise.csh), no stronger than {@code of}. */
    private static FloatBuffer rounded(FloatBuffer of) {
        int n = SIDE; FloatBuffer to = BufferUtils.createFloatBuffer(4 * n * n * n); Random r = new Random(7);
        for (int c = 0; c < 3; c++) {
            double[][] at = new double[CELLS * CELLS * CELLS][3]; for (double[] q : at) for (int a = 0; a < 3; a++) q[a] = r.nextDouble(); double[] v = new double[n * n * n]; double mean = 0, all = 0, own = 0;
            for (int z = 0; z < n; z++) for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
                double px = (x + .5) * CELLS / n, py = (y + .5) * CELLS / n, pz = (z + .5) * CELLS / n, least = 9; int ix = (int) px, iy = (int) py, iz = (int) pz;
                for (int k = 0; k < 27; k++) { int jx = ix + k % 3 - 1, jy = iy + k / 3 % 3 - 1, jz = iz + k / 9 - 1; double[] q = at[Math.floorMod(jx, CELLS) + CELLS * (Math.floorMod(jy, CELLS) + CELLS * Math.floorMod(jz, CELLS))]; double dx = jx + q[0] - px, dy = jy + q[1] - py, dz = jz + q[2] - pz; least = Math.min(least, dx * dx + dy * dy + dz * dz); }
                int i = x + n * (y + n * z); v[i] = -least; mean -= least; own += of.get(4 * i + c) * of.get(4 * i + c); }
            mean /= v.length; for (double w : v) all += (w - mean) * (w - mean); double by = Math.sqrt(own / all); for (int i = 0; i < v.length; i++) to.put(4 * i + c, (float) ((v[i] - mean) * by));
        }
        return to;
    }

    /** The drawn pattern: {@link #churned} with waves half, a quarter and an eighth as wide, each of which takes the smoke as much less far as it is narrower. */
    static int frayed() {
        int n = 2 * SIDE; FloatBuffer one = ROUND ? rounded(churned()) : churned(), to = BufferUtils.createFloatBuffer(4 * n * n * n);
        for (int z = 0; z < n; z++) for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) for (int c = 0; c < 4; c++) { double v = 0; for (int o = 0; o < 4; o++) v += read(one, (x + .5) * .5 * (1 << o) + 17.3 * o, (y + .5) * .5 * (1 << o) + 5.1 * o, (z + .5) * .5 * (1 << o) + 41.7 * o, c) / Math.pow(1 << o, FRAYS); to.put(4 * (x + n * (y + n * z)) + c, (float) v); }
        int t = MatterGl.volume(MatterGl.RGBA16F, n, n, n, true); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, t); for (int w : new int[]{GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_TEXTURE_WRAP_R}) GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, w, GL11C.GL_REPEAT);
        GL12C.glTexSubImage3D(GL12C.GL_TEXTURE_3D, 0, 0, 0, 0, n, n, n, GL11C.GL_RGBA, GL11C.GL_FLOAT, to); return t;
    }
    private static final double FRAYS = Double.parseDouble(System.getProperty("matter.small.frays", "1.17"));
    private static double read(FloatBuffer f, double x, double y, double z, int c) {
        x -= .5; y -= .5; z -= .5; int i = (int) Math.floor(x), j = (int) Math.floor(y), k = (int) Math.floor(z); double a = x - i, b = y - j, d = z - k, v = 0;
        for (int q = 0; q < 8; q++) v += ((q & 1) == 0 ? 1 - a : a) * ((q & 2) == 0 ? 1 - b : b) * ((q & 4) == 0 ? 1 - d : d) * f.get(4 * (Math.floorMod(i + (q & 1), SIDE) + SIDE * (Math.floorMod(j + (q >> 1 & 1), SIDE) + SIDE * Math.floorMod(k + (q >> 2), SIDE))) + c); return v;
    }

    /** {@link #churned} on the card. */
    static int churn() {
        int f = MatterGl.RGBA16F, churn = MatterGl.volume(f, SIDE, SIDE, SIDE, true); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, churn); for (int w : new int[]{GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_TEXTURE_WRAP_R}) GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, w, GL11C.GL_REPEAT);
        GL12C.glTexSubImage3D(GL12C.GL_TEXTURE_3D, 0, 0, 0, 0, SIDE, SIDE, SIDE, GL11C.GL_RGBA, GL11C.GL_FLOAT, churned());
        return churn;
    }

    /** Gradient noise of three numbers, {@link #CELLS} cells across, whose curl by a fifth of the tile is 1 in the mean. */
    static FloatBuffer churned() {
        int n = SIDE; double[][] v = new double[3][n * n * n]; Random r = new Random(11);
        for (int c = 0; c < 3; c++) {
            double[][] g = new double[CELLS * CELLS * CELLS][3]; for (double[] q : g) { double l; do { l = 0; for (int i = 0; i < 3; i++) { q[i] = r.nextGaussian(); l += q[i] * q[i]; } } while (l < 1e-6); for (int i = 0; i < 3; i++) q[i] /= Math.sqrt(l); }
            for (int z = 0; z < n; z++) for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
                double[] p = {(x + .5) * CELLS / n, (y + .5) * CELLS / n, (z + .5) * CELLS / n}; double sum = 0;
                for (int k = 0; k < 8; k++) { double w = 1, dot = 0; int at = 0; int[] o = {k & 1, k >> 1 & 1, k >> 2}, by = {1, CELLS, CELLS * CELLS}; int[] i = new int[3]; for (int a = 0; a < 3; a++) i[a] = (int) Math.floor(p[a]) + o[a]; for (int a = 0; a < 3; a++) at += i[a] % CELLS * by[a];
                    for (int a = 0; a < 3; a++) { double d = p[a] - i[a], t = 1 - Math.abs(d); w *= t * t * t * (t * (6 * t - 15) + 10); dot += d * g[at][a]; } sum += w * dot; }
                v[c][x + n * (y + n * z)] = sum;
            }
        }
        double all = 0, h = 5. / n; for (int z = 0; z < n; z++) for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) for (int a = 0; a < 3; a++) { int b = (a + 1) % 3, c = (a + 2) % 3; double q = (at(v[c], x, y, z, b, n) - at(v[b], x, y, z, c, n)) / (2 * h); all += q * q; }
        double by = 1 / Math.sqrt(all / (n * n * n)); FloatBuffer to = BufferUtils.createFloatBuffer(4 * n * n * n); for (int i = 0; i < n * n * n; i++) to.put((float) (v[0][i] * by)).put((float) (v[1][i] * by)).put((float) (v[2][i] * by)).put(0); return to.flip();
    }
    /** What stands a place on along {@code a} less what stands a place back. */
    private static double at(double[] v, int x, int y, int z, int a, int n) { int[] p = {x, y, z}, q = {x, y, z}; p[a] = (p[a] + 1) % n; q[a] = (q[a] + n - 1) % n; return v[p[0] + n * (p[1] + n * p[2])] - v[q[0] + n * (q[1] + n * q[2])]; }

    private void bind(int[] into) { MatterGl.read(2, way[0]); MatterGl.read(3, way[1]); MatterGl.read(0, e.u); MatterGl.read(1, e.a); for (int i = 0; i < 2; i++) MatterGl.write(i, into[i], MatterGl.RGBA16F); }

    /** {@code n} new bricks of the bound list go on with what their parents carry. */
    void born(int n) { e.air(ride, 0); ride.i("BIRTH", 1); ride.i("OFS", 0); bind(way); MatterGl.run(n, 1, 1); MatterGl.barrier(); }

    /** The motion that carries this step's matter: the gas's own, or with {@link #MOVES} theirs in it. */
    int step(float dt) {
        if (e.time > asked + 1) { double w = pace(); if (w > 0) { turns = Math.clamp(w, .02, 2); asked = e.time; } }
        float[] anew = new float[2]; for (int k = 0; k < 2; k++) { part[k] += dt * turns / LASTS; if (part[k] >= 1) { part[k] %= 1; anew[k] = 1; wide[k] = (float) (WIDE * Math.pow(2, Math.rint(Math.log(cells) / Math.log(2)))); for (int i = 0; i < 3; i++) laid[k][i] = luck.nextFloat(); Matter.LOG.info("[matter] eddies laid anew: pattern {} at {} s, waves of {} m, cells of {} m, turning {} 1/s", k, e.time, wide[k], cells, turns); } }
        e.air(ride, dt); ride.i("BIRTH", 0); ride.f2("NEW", anew[0], anew[1]); ride.f("STRONG", STRONG); ride.i("WIDER", WIDER); bind(next); e.over(ride, 1); for (int i = 0; i < 2; i++) { int t = way[i]; way[i] = next[i]; next[i] = t; }
        if (MOVES <= 0) return e.u;
        e.air(stir, dt); bind(new int[]{psi, own}); pattern(stir);
        stir.f("MOVES", MOVES); stir.i("WHAT", 0); MatterGl.write(0, psi, MatterGl.RGBA16F); e.over(stir, 27); stir.i("WHAT", 1); MatterGl.read(5, psi); MatterGl.write(0, own, MatterGl.RGBA16F); e.over(stir, 27); return own;
    }

    private void pattern(MatterGl.Program q) {
        MatterGl.read(4, e.picture.churn); q.f2("PART", (float) Math.sin(Math.PI * part[0]), (float) Math.sin(Math.PI * part[1]));
        GL20C.glUniform3fv(q.at("LAID_"), new float[]{laid[0][0], laid[0][1], laid[0][2], laid[1][0], laid[1][1], laid[1][2]});
    }

    /** What the march needs of the solution just lit ({@code astray.csh}). */
    void stray(int strays, int high) { astray.use(); GL20C.glUniform4fv(astray.at("LAIDS"), new float[]{laid[0][0], laid[0][1], laid[0][2], 1 / (5 * wide[0]), laid[1][0], laid[1][1], laid[1][2], 1 / (5 * wide[1])}); astray.f2("SHARES", STRAYS * wide[0] * (float) Math.sin(Math.PI * part[0]), STRAYS * wide[1] * (float) Math.sin(Math.PI * part[1])); MatterGl.read(2, way[0]); MatterGl.read(3, way[1]); astray.i("HIGH", high); astray.f("HAD", HAD); MatterGl.write(0, strays, MatterGl.RGBA16F); e.over(astray, 1); }

    /** The same for the march's program: each pattern's waves are {@link #WIDE} of the matter's cells, as they were when it was laid. */
    void seen(MatterGl.Program q) { q.f2("TILED", 1 / (5 * wide[0]), 1 / (5 * wide[1])); }
    private static final float WIDE = Float.parseFloat(System.getProperty("matter.small.wide", "4")); private final float[] wide = {256, 256}; private double cells = 64;

    private double pace() {
        FloatBuffer d = LabRead.volume(way[0]), m = LabRead.volume(e.m); int p = MatterEngine.PAD, k = MatterPicture.NODES, w = e.ax * p, h = e.ay * p; double sum = 0, all = 0, size = 0;
        for (Brick b : e.grid.at) if (b != null && MatterGrid.ACROSS[b.level] >= 16) for (int z = 1; z < 9; z++) for (int y = 1; y < 9; y++) for (int x = 1; x < 9; x++) {
            int sx = b.slot % e.ax, sy = b.slot / e.ax % e.ay, sz = b.slot / (e.ax * e.ay); float v = d.get(4 * (((sz * k + z) * e.ay * k + sy * k + y) * e.ax * k + sx * k + x) + 3), load = 0; int i = 4 * (((sz * p + 2 * z - 1) * h + sy * p + 2 * y - 1) * w + sx * p + 2 * x - 1); for (int c = 0; c < 3; c++) load += m.get(i + c);
            float a = MatterGrid.ACROSS[b.level]; if (load * a < 1) continue; double r = 1;       // a node, not a cubic metre: thin dust in the widest cells would say it for the cloud
            sum += r * 6.2832 * v / (8 * a); all += r; size += r * Math.log(a); }
        if (all > 0) cells = Math.exp(size / all); return all > 0 ? sum / all : 0;
    }

    /** The motion that carried the matter last. */
    int moved() { return MOVES > 0 ? own : e.u; }

    /** What the eddies are by level, for the log: bricks, their speed in cells that hold matter, mean and most, m/s. */
    String told() {
        FloatBuffer d = LabRead.volume(way[0]), m = LabRead.volume(e.m); int p = MatterEngine.PAD, k = MatterPicture.NODES, w = e.ax * p, h = e.ay * p; StringBuilder s = new StringBuilder(String.format(java.util.Locale.ROOT, "SMALL turn %.3f 1/s", turns));
        for (int l = 0; l < e.grid.deep; l++) {
            double sum = 0, all = 0, most = 0; for (Brick b : e.grid.levels.get(l)) for (int z = 1; z < 9; z++) for (int y = 1; y < 9; y++) for (int x = 1; x < 9; x++) {
                int sx = b.slot % e.ax, sy = b.slot / e.ax % e.ay, sz = b.slot / (e.ax * e.ay); float v = d.get(4 * (((sz * k + z) * e.ay * k + sy * k + y) * e.ax * k + sx * k + x) + 3), load = 0; int i = 4 * (((sz * p + 2 * z - 1) * h + sy * p + 2 * y - 1) * w + sx * p + 2 * x - 1); for (int c = 0; c < 3; c++) load += m.get(i + c);
                if (load * MatterGrid.ACROSS[l] < 1) continue; sum += v; all++; most = Math.max(most, v); }
            if (all > 0) s.append(String.format(java.util.Locale.ROOT, "  L%d %.0f: %.1f, %.1f", l, all, sum / all, most));
        }
        return s.toString();
    }

    void close() { MatterGl.free(way); MatterGl.free(next); if (MOVES > 0) MatterGl.free(psi, own); }

    /** A volume of the card, four numbers a place. */
    static final class LabRead {
        static FloatBuffer volume(int t) {
            GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, t); int n = 4; for (int q : new int[]{GL11C.GL_TEXTURE_WIDTH, GL11C.GL_TEXTURE_HEIGHT, GL12C.GL_TEXTURE_DEPTH}) n *= GL11C.glGetTexLevelParameteri(GL12C.GL_TEXTURE_3D, 0, q);
            FloatBuffer to = BufferUtils.createFloatBuffer(n); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, to); return to;
        }
    }
}
