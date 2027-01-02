package ua.zentix.blast.law;

import java.lang.ref.SoftReference;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.stream.IntStream;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Shock;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Removals;
import ua.zentix.destruction.law.Stuff;

/**
 * The wave through blocks: a front that grows cell by cell from the charge. Every cell takes from the cells between it and the charge,
 * by how the way from the charge crosses them; a block in the way answers {@link Break#ask} with what it lets on, and the wave turns
 * into the shade from the side. One pass whatever the charge, no rays: near cells are not asked twice, far ones are not missed.
 * <p>
 * Runs on a snapshot, off the server thread. {@link #peakAt} and {@link #impulseAt} stay readable for bodies afterwards, until {@link #free}. One instance is
 * reused by its thread.
 */
public final class Wave {
    /**
     * What the weakest wall, boards, still gives way to at some pressure and momentum, kPa and Pa·s: (p - 8)·(i - 95) = 800, drawn just
     * outside what {@link Break} answers for charges from 1 kg to 5 t (tested). Glass goes further and is swept by a simpler rule.
     */
    private static final double SOFT_P = 8, SOFT_I = 95, SOFT = 800;
    /** Furthest the front is followed, blocks. */
    public static final int FURTHEST = 64;
    /** What is left of the wave a metre further round a corner (est.; behind a wall as high as the way to it about a third is left, UFC 3-340-02). */
    private static final float BEND_PEAK = .85f, BEND_IMPULSE = .9f;

    /** What the front does to one block. */
    public interface Broken {
        void at(int x, int y, int z, double seconds, double vx, double vy, double vz);

        /** It held, bent this far by now ({@link Break#strain}). */
        default void held(int x, int y, int z, double strain) {}
    }

    /** Reach, blocks; -1: there is no wave. */
    private int r = -1, ox, oy, oz;
    private double cx, cy, cz, kg;
    /**
     * What the front leaves behind, by layers, as it comes to them: cells {@code n} steps from the charge are one layer, in rows of dx and dy, the one below the
     * charge's plane of z beside the one above. A layer asks only the one inside it and the one outside it, so the front runs through memory in one direction;
     * in a plain cube its neighbours lie far apart, and a strong wave waits for main memory. An array of its own for each, for a strong wave takes twenty
     * megabytes: in one piece the collector has to clear its heap to find room for it, and the game stops for that.
     */
    private static final class Memory {
        static final int LAYERS = layers(FURTHEST) + 1;
        /** Shares of the open wave behind each cell, of its peak and of its impulse; what reaches a solid one from outside is not kept. */
        final float[][] share = new float[LAYERS][];
        /** 1: something stands there, 2: opened by the hole, 3: dug out or water, nothing goes through. */
        final byte[][] solid = new byte[LAYERS][];

        /** A layer of so many cells, with nothing in it. */
        void clear(int n, int cells) {
            if (solid[n] == null || solid[n].length < cells) {
                share[n] = new float[2 * cells];
                solid[n] = new byte[cells];
            } else {
                Arrays.fill(share[n], 0, 2 * cells, 0);
                Arrays.fill(solid[n], 0, cells, (byte) 0);
            }
        }
    }

    /** Of waves that are over, for the next, any thread's: so many at most, and only while the heap has room. */
    private static final ArrayDeque<SoftReference<Memory>> SPARE = new ArrayDeque<>();
    private static final int SPARES = 4;
    private @Nullable Memory memory;
    /** The furthest layer there is: one more than has cells within reach, for what stands there is asked for. */
    private int last;
    /** Of the layer under way. */
    private float[] share;
    private byte[] solid;
    private float[] arrival;

    // the layer under way: its cells in the order they were met, the steps to each, 8 bits an axis, with three marks, and what comes to it
    private int[] layer = new int[1024], steps = new int[1024];
    private float[] in = new float[1024], late = new float[1024];
    private final float[] weight = new float[FURTHEST + 1];
    private static final int STANDS = 1 << 24, TURNED = 1 << 25, SHADED = 1 << 26;
    /** Of the twelve ways to a cell that touches by an edge, those that stay in the layer: by the signs of the steps, x first. */
    private static final int[][] MOVES = new int[27][];
    /** The twelve ways: a step along two axes at once. */
    private static final int[] MX = new int[12], MY = new int[12], MZ = new int[12];

    static {
        for (int e = 0; e < 12; e++) {
            int a = e >> 2, u = (e & 1) * 2 - 1, v = (e & 2) - 1;
            MX[e] = a == 2 ? 0 : u;
            MY[e] = a == 0 ? v : a == 2 ? u : 0;
            MZ[e] = a == 0 ? 0 : v;
        }
        for (int s = 0; s < 27; s++) {
            int x = s / 9 - 1, y = s / 3 % 3 - 1, z = s % 3 - 1;
            // one step out and one step in
            MOVES[s] = IntStream.range(0, 12).filter(e -> Math.abs(2 * x + MX[e]) + Math.abs(2 * y + MY[e]) + Math.abs(2 * z + MZ[e]) == 2 * (Math.abs(x) + Math.abs(y) + Math.abs(z))).toArray();
        }
    }

    /** Where in the layer a cell stands, true only if the layer says so too. */
    private int[] slot = new int[0];

    /**
     * @param kg working charge ({@link Charge#working})
     * @param contact what the charge opened by touch; each block of its hole lets {@link Removals#lets} on
     */
    public void run(Cells cells, double x, double y, double z, double kg, Removals contact, Broken out) {
        cx = x;
        cy = y;
        cz = z;
        this.kg = kg;
        r = reach(kg);
        double limit = (r + .5) * (r + .5);
        last = layers(r);
        if (memory == null) memory = spare();
        for (int n = 0; n <= last; n++) memory.clear(n, 2 * wide(n) * wide(n));
        if (slot.length < 2 * wide(r) * wide(r)) slot = new int[2 * wide(r) * wide(r)];
        arrival = Shock.arrival(2 * r, kg);
        ox = Charge.floor(x);
        oy = Charge.floor(y);
        oz = Charge.floor(z);
        if (contact != null) for (int i = 0; i < contact.size; i++) {
            int dx = contact.x[i] - ox, dy = contact.y[i] - oy, dz = contact.z[i] - oz;
            if (!within(dx, dy, dz)) continue;
            int n = steps(dx, dy, dz), c = cell(dx, dy, dz);
            memory.solid[n][c] = (byte) (contact.crater[i] ? 3 : 2);
            // what the hole lets on is there before the front comes round
            if (!contact.crater[i]) memory.share[n][2 * c] = memory.share[n][2 * c + 1] = contact.lets[i];
        }
        memory.share[0][0] = memory.share[0][1] = 1;
        for (int n = 1; n < last; n++) {
            share = memory.share[n];
            solid = memory.solid[n];
            int count = gather(cells, n, limit);
            if (count == 0) break;
            count = turn(cells, count, limit);
            for (int k = 0; k < count; k++) if ((steps[k] & STANDS) != 0) hit(cells, k, out);
        }
    }

    /** Cells a row of a layer is long, and how many rows it has. */
    private int wide(int n) {
        return 2 * Math.min(n, r) + 1;
    }

    private static int layers(int r) {
        return (int) Math.sqrt(3 * (r + .5) * (r + .5)) + 1;
    }

    /** The layer of a cell. */
    private static int steps(int dx, int dy, int dz) {
        return Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
    }

    /** Where in its layer a cell lies. */
    private int cell(int dx, int dy, int dz) {
        int m = Math.min(steps(dx, dy, dz), r);
        return 2 * ((dx + m) * (2 * m + 1) + dy + m) + (dz >>> 31);
    }

    /** Whether there is such a cell. */
    private boolean within(int dx, int dy, int dz) {
        return Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))) <= r && steps(dx, dy, dz) <= last;
    }

    /** Blocks to follow the front of a working charge to. */
    public static int reach(double kg) {
        int m = 2;
        while (m < FURTHEST) {
            double p = Shock.peak(m, kg) / 1000 - SOFT_P, i = Shock.impulse(m, kg) - SOFT_I;
            if (p <= 0 || i <= 0 || p * i < SOFT) break;
            m++;
        }
        return m;
    }

    /** The cells n steps from the charge that anything can reach, with what comes straight to them. */
    private int gather(Cells cells, int n, double limit) {
        int count = 0, m = Math.min(n, r), w = wide(n), before = wide(n - 1);
        // where the rows of this layer and of the one before would have their dy of 0
        int here = 2 * (m * w + m), there = 2 * (Math.min(n - 1, r) * (before + 1));
        float[] share = this.share, came = memory.share[n - 1];
        byte[] solid = this.solid, stood = memory.solid[n - 1];
        for (int k = 0; k <= m; k++) weight[k] = k / (float) n;
        for (int dx = -m; dx <= m; dx++) {
            int left = n - Math.abs(dx), high = Math.min(left, r), row = here + 2 * dx * w, rowBefore = there + 2 * dx * before, sx = 2 * Integer.signum(dx) * before;
            float wx = weight[Math.abs(dx)];
            for (int dy = -high; dy <= high; dy++) {
                int rest = left - Math.abs(dy);
                if (rest > r || dx * dx + dy * dy + rest * rest > limit) continue;
                float wy = weight[Math.abs(dy)], wz = weight[rest];
                for (int s = rest == 0 ? 1 : -1; s <= 1; s += 2) {
                    int dz = rest * s, below = dz >>> 31, i = row + 2 * dy + below, on = rowBefore + 2 * dy + below;
                    // on an axis' own plane nothing comes along it, and the weight says so
                    int px = dx == 0 ? 0 : on - sx, py = dy == 0 ? 0 : on - 2 * Integer.signum(dy), pz = dz == 0 ? 0 : dz == -1 ? on - 1 : on;
                    float p = wx * came[2 * px] + wy * came[2 * py] + wz * came[2 * pz];
                    byte was = solid[i];
                    // a dark cell is not even read; light from the side finds it later
                    if (p <= 0 && was != 2) continue;
                    float q = wx * came[2 * px + 1] + wy * came[2 * py + 1] + wz * came[2 * pz + 1];
                    if (was == 0) was = look(cells, solid, i, dx, dy, dz);
                    if (was == 1) {
                        // a face is met by the whole wave in front of it, whatever shades the block's neighbours in the wall
                        for (int k = 0; k < 3; k++) {
                            int o = k == 0 ? px : k == 1 ? py : pz;
                            if ((k == 0 ? dx : k == 1 ? dy : dz) == 0 || stood[o] == 1) continue;
                            p = Math.max(p, came[2 * o]);
                            q = Math.max(q, came[2 * o + 1]);
                        }
                    } else {
                        if (was == 2) {
                            p = Math.max(p, share[2 * i]);
                            q = Math.max(q, share[2 * i + 1]);
                        } else if (was == 3) p = q = 0;
                        share[2 * i] = p;
                        share[2 * i + 1] = q;
                    }
                    int marks = was == 1 ? STANDS : dx != 0 && shaded(came, stood, px) || dy != 0 && shaded(came, stood, py) || dz != 0 && shaded(came, stood, pz) ? SHADED : 0;
                    count = add(count, i, dx + r << 16 | dy + r << 8 | dz + r | marks, p, q);
                }
            }
        }
        return count;
    }

    private int add(int count, int i, int way, float p, float q) {
        if (count == layer.length) {
            layer = Arrays.copyOf(layer, count * 2);
            steps = Arrays.copyOf(steps, count * 2);
            in = Arrays.copyOf(in, count * 2);
            late = Arrays.copyOf(late, count * 2);
        }
        slot[i] = count;
        layer[count] = i;
        steps[count] = way;
        in[count] = p;
        late[count] = q;
        return count + 1;
    }

    private int dx(int k) {
        return (steps[k] >> 16 & 255) - r;
    }

    private int dy(int k) {
        return (steps[k] >> 8 & 255) - r;
    }

    private int dz(int k) {
        return (steps[k] & 255) - r;
    }

    /** Into the shade from the side: between cells equally far from the charge that touch by an edge, past an open corner. */
    private int turn(Cells cells, int count, double limit) {
        int lit = count;
        for (int k = 0; k < lit; k++) {
            boolean dim = in[k] < BEND_PEAK;
            // in the open there is nothing to turn into: the ways here from the charge are all lit
            if (!dim && (steps[k] & SHADED) == 0) continue;
            float gives = (steps[k] & STANDS) != 0 ? 0 : share[2 * layer[k]] * BEND_PEAK;
            if (!dim && gives < .01f) continue;
            int x = dx(k), y = dy(k), z = dz(k);
            for (int e : MOVES[9 * Integer.signum(x) + 3 * Integer.signum(y) + Integer.signum(z) + 13]) {
                int bx = x + MX[e], by = y + MY[e], bz = z + MZ[e];
                if (bx * bx + by * by + bz * bz <= limit) count = trade(cells, k, x, y, z, bx, by, bz, gives, dim, lit, count);
            }
        }
        for (int k = 0; k < count; k++) if ((steps[k] & (STANDS | TURNED)) == TURNED) {
            share[2 * layer[k]] = in[k];
            share[2 * layer[k] + 1] = late[k];
        }
        return count;
    }

    /**
     * What a lit cell of the layer gives to one beside it, b, and a dim one takes. On its own: as one method with the loops round it the compiler
     * worked on it for a second, and the first big charge of a game waited for that.
     *
     * @param p what it gives of its peak
     * @return cells in the layer now
     */
    private int trade(Cells cells, int k, int x, int y, int z, int bx, int by, int bz, float p, boolean dim, int lit, int count) {
        int i = layer[k], j = cell(bx, by, bz), m = slot[j];
        boolean known = m < count && layer[m] == j, gives = p >= .01f && solid[j] != 3 && !(known && in[m] >= p);
        boolean takes = dim && known && m < lit && solid[j] != 1 && solid[i] != 3 && share[2 * j] * BEND_PEAK > in[k];
        if (!gives && !takes) return count;
        // two cells lie between them; both shut, nothing passes
        if (bx != x ? shut(cells, bx, y, z) && (by != y ? shut(cells, x, by, z) : shut(cells, x, y, bz)) : shut(cells, x, by, z) && shut(cells, x, y, bz)) return count;
        if (takes) {
            in[k] = share[2 * j] * BEND_PEAK;
            late[k] = Math.max(late[k], share[2 * j + 1] * BEND_IMPULSE);
            steps[k] |= TURNED;
        }
        if (!gives) return count;
        float q = share[2 * i + 1] * BEND_IMPULSE;
        if (known) {
            in[m] = p;
            late[m] = Math.max(late[m], q);
            steps[m] |= TURNED;
            return count;
        }
        shut(cells, bx, by, bz);
        return add(count, j, bx + r << 16 | by + r << 8 | bz + r | TURNED | (solid[j] == 1 ? STANDS : 0), p, q);
    }

    private static boolean shaded(float[] share, byte[] solid, int i) {
        return solid[i] != 0 || share[2 * i] < BEND_PEAK;
    }

    /** Whether something stands in a cell; remembered. */
    private boolean shut(Cells cells, int dx, int dy, int dz) {
        int n = steps(dx, dy, dz), i = cell(dx, dy, dz);
        byte is = memory.solid[n][i];
        if (is == 0 && memory.share[n][2 * i] == 0) is = look(cells, memory.solid[n], i, dx, dy, dz);
        return is == 1 || is == 3;
    }

    private byte look(Cells cells, byte[] solid, int i, int dx, int dy, int dz) {
        Stuff c = cells.at(ox + dx, oy + dy, oz + dz);
        return c == Stuff.AIR ? 0 : (solid[i] = (byte) (Blast.water(c) ? 3 : 1));
    }

    /** What the front does to a block of the layer. */
    private void hit(Cells cells, int k, Broken out) {
        float p = in[k], q = late[k];
        if (p <= .002f) return;
        int i = layer[k], x = ox + dx(k), y = oy + dy(k), z = oz + dz(k);
        double dx = x + .5 - cx, dy = y + .5 - cy, dz = z + .5 - cz, d = Math.max(.1, Math.sqrt(dx * dx + dy * dy + dz * dz)), near = Math.max(.5, d - .5);
        long a = Break.ask(cells, x, y, z, Shock.peak(near, kg) * p, Shock.impulse(near, kg) * q, dx / d, dy / d, dz / d);
        share[2 * i] = (float) (p * Break.peakShare(a));
        share[2 * i + 1] = (float) (q * Break.impulseShare(a));
        if (!Break.breaks(a)) {
            out.held(x, y, z, Break.strain(a));
            return;
        }
        // half along the wave, half the way the wall gives
        double v = Break.speed(a), sx = dx / d + Break.wayX(a), sy = dy / d + Break.wayY(a), sz = dz / d + Break.wayZ(a), l = Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (l < 1e-3) l = 1;
        out.at(x, y, z, seconds(near), sx / l * v, sy / l * v, sz / l * v);
    }

    void clear() {
        r = -1;
    }

    /** Forgets the wave; its memory, up to twenty megabytes, goes to the next one. */
    public void free() {
        clear();
        if (memory == null) return;
        synchronized (SPARE) {
            SPARE.removeIf(m -> m.refersTo(null));
            if (SPARE.size() < SPARES) SPARE.add(new SoftReference<>(memory));
        }
        memory = null;
        share = null;
        solid = null;
    }

    private static Memory spare() {
        synchronized (SPARE) {
            while (!SPARE.isEmpty()) {
                Memory m = SPARE.removeLast().get();
                if (m != null) return m;
            }
        }
        return new Memory();
    }

    /** When the front has gone {@code d} metres. */
    public double seconds(double d) {
        int m = (int) d;
        if (m >= arrival.length - 1) return arrival[arrival.length - 1] + (d - arrival.length + 1) / Shock.SOUND;
        return arrival[m] + (arrival[m + 1] - arrival[m]) * (d - m);
    }

    /** Overpressure of the wave that came to a place, Pa; 0: none or out of reach. */
    public double peakAt(double x, double y, double z) {
        double s = shareAt(x, y, z);
        return s == 0 ? 0 : s * Shock.peak(away(x, y, z), kg);
    }

    /** Impulse of the wave that came to a place, Pa·s. */
    public double impulseAt(double x, double y, double z) {
        double s = shareAt(x, y, z, 1);
        return s == 0 ? 0 : s * Shock.impulse(away(x, y, z), kg);
    }

    /** Share of the open wave that came to a place, 0..1. */
    public double shareAt(double x, double y, double z) {
        return shareAt(x, y, z, 0);
    }

    /** @param of 0: of its peak, 1: of its impulse */
    private double shareAt(double x, double y, double z, int of) {
        int dx = Charge.floor(x) - ox, dy = Charge.floor(y) - oy, dz = Charge.floor(z) - oz;
        return within(dx, dy, dz) ? memory.share[steps(dx, dy, dz)][2 * cell(dx, dy, dz) + of] : 0;
    }

    /**
     * Kilograms in the open that would give the wave that came out to the rim: what a cellar or a closed house kept in is missing. Far away the
     * wave heals behind what it went round, so the mean over the sky decides.
     */
    public double beyond() {
        if (r < 0) return 0;
        double all = 0;
        int n = 0;
        for (int k = 0; k < 48; k++) {
            double up = Math.sin(Math.PI / 2 * (k % 3 + .5) / 3), flat = Math.sqrt(1 - up * up), turn = Math.PI / 8 * (k / 3), d = r - 1;
            all += shareAt(cx + d * flat * Math.cos(turn), cy + .5 + d * up, cz + d * flat * Math.sin(turn));
            n++;
        }
        double share = Math.min(1, all / n);
        return kg * share * share * share;
    }

    /** The same as a share of the charge. */
    public double away() {
        return kg > 0 ? beyond() / kg : 0;
    }

    private double away(double x, double y, double z) {
        return Math.max(.3, Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy) + (z - cz) * (z - cz)));
    }

    /** Where it began, and the charge it was worked with, kg. */
    public double[] from() {
        return new double[]{cx, cy, cz, kg};
    }

    /** Blocks the front was followed to. */
    public int radius() {
        return Math.max(0, r);
    }
}
