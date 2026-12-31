package ua.zentix.incoming.trial;

import java.util.Arrays;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Shock;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/**
 * A trial, not the mod's code (docs/design/laws/trial-blast.md): one front for a charge of any size. It is worked shell by shell from the
 * charge outwards; a cell takes from the shell before it along the ray (short characteristics, Kunasz and Auer 1988) and trades with its
 * neighbours across the way (the paraxial form of diffraction: a shade's edge spreads as the root of wave length times way). Cells grow
 * with the way, {@code size = max(1, way / }{@link #N}{@code )} rounded to a power of two; where they are larger than a block, a chunk is
 * looked at again in blocks, with what the large cells say at its rim. No size of charge is asked about anywhere.
 */
public final class OneFront {
    /** Cells from the charge to the rim of a level: what fixes the detail, one block at 64 m, two at 128. */
    public static final int N = 64;
    /** Blocks round a chunk that are looked at with it, on the side the wave comes from and on the others. */
    static final int AHEAD = 16, BESIDE = 6;
    /** Fitted to the Euler equations (tools: trial-blast.md): how fast a shade fills from its edge, in wave lengths times way; of the peak and of the impulse. */
    public static double SPREAD_PEAK = .7, SPREAD_IMPULSE = 2;
    /** The power of the share that is kept as it spreads: 2 would be the energy of the wave. */
    public static double KEEPS_PEAK = 2, KEEPS_IMPULSE = 2;

    static float root(float v, boolean impulse) {
        double n = impulse ? KEEPS_IMPULSE : KEEPS_PEAK;
        return v <= 0 ? 0 : v == 1 || n == 1 ? v : n == 2 ? (float) Math.sqrt(v) : (float) Math.pow(v, 1 / n);
    }

    static float raise(double v, boolean impulse) {
        double n = impulse ? KEEPS_IMPULSE : KEEPS_PEAK;
        return (float) (v <= 0 ? 0 : v == 1 || n == 1 ? v : n == 2 ? v * v : Math.pow(v, n));
    }

    /** UFC 3-340-02, 2-15.3: drag of a face with the wave on both its sides; how long a wall takes to give (as WaveLoad has them). */
    private static final double DRAG = 1.3, FRONT = 10, GIVES = .1;

    /** The land: blocks, {@link Stuff#UNKNOWN} where it is not in memory, and the highest block of a column (or below {@link #low}). */
    public interface Land extends Cells {
        int top(int x, int z);

        int low();

        int high();

        /** Whether the chunk is in memory. */
        default boolean known(int cx, int cz) {
            return true;
        }
    }

    public interface Out {
        void gone(int x, int y, int z, float seconds);
    }

    final Land land;
    final int ox, oy, oz;
    final double kg;
    /** Metres to which the weakest thing there gives way. */
    public final int reach;
    private final Field[] levels;
    /** Cells worked, blocks the strength law was asked about. */
    public long cells, asked;

    /** @param kg working in free air: the charge with what the ground gives back */
    public OneFront(Land land, int x, int y, int z, double kg, int reach) {
        this.land = land;
        ox = x;
        oy = y;
        oz = z;
        this.kg = kg;
        this.reach = reach;
        int n = 1;
        while (N << n - 1 < reach) n++;
        levels = new Field[n];
    }

    /** Where a pane, or without panes a boarded wall, still gives way, m. */
    public static int reach(double kg, boolean panes) {
        int m = 2;
        for (double r = 2; r < 2e5; r *= 1.02) {
            double p = Shock.peak(r, kg), i = Shock.impulse(r, kg);
            boolean soft = panes ? pane(p, i) : (p / 1000 - 8) * (i - 95) >= 800 && p > 8000;
            if (!soft) break;
            m = (int) Math.ceil(r * 1.02);
        }
        return m;
    }

    /** Whether the weakest pane breaks when the wave meets it straight, by {@link Break} itself. */
    private static boolean pane(double p, double i) {
        for (int k = 0; k < 40; k++) if (Break.breaks(Break.ask(PANE, k, 0, 0, p, i, 1, 0, 0))) return true;
        return false;
    }

    private static final Stuff GLASS = Stuff.of(ua.zentix.base.api.Material.GLASS, 1);
    private static final Cells PANE = (x, y, z) -> y == 0 && z == 0 ? x % 2 == 0 || x == 39 ? GLASS : Stuff.AIR : Stuff.AIR;

    /** The large cells to the rim, on the caller's thread; the smallest are blocks and give theirs out at once. */
    public void field(Out out) {
        for (int k = 0; k < levels.length; k++) {
            int s = 1 << k, m = Math.min(N, (reach + s - 1) / s);
            int y0 = Math.max(land.low() - 1, k == 0 ? oy - m : Integer.MIN_VALUE), y1 = land.high() + 1;
            Field f = new Field(this, s, -m, Math.max(-m, Math.floorDiv(y0 - oy, s)), -m, m, Math.min(m, Math.ceilDiv(y1 - oy, s)), m);
            f.sky = f.y1 < m;
            if (k > 0) f.inherit(levels[k - 1], N / 2);
            f.run(k == 0 ? 1 : N / 2 + 1, m, k == 0 ? out : null, null);
            levels[k] = f;
            if (k > 0) levels[k - 1].pack();
        }
        levels[levels.length - 1].pack();
    }

    /** Bytes the fields hold. */
    public long bytes() {
        long n = 0;
        for (Field f : levels) if (f != null) n += f.bytes();
        return n;
    }

    /** Whether the blocks of a chunk are not all given out with the fields. */
    public boolean far(int cx, int cz) {
        int x = cx * 16 - ox, z = cz * 16 - oz;
        return levels.length > 1 && Math.max(Math.max(Math.abs(x), Math.abs(x + 15)), Math.max(Math.abs(z), Math.abs(z + 15))) > N && nearest(cx, cz) <= reach;
    }

    /** The same charge and fields over the land as it is now: chunks that have come since. */
    public OneFront with(Land now) {
        OneFront f = new OneFront(now, ox, oy, oz, kg, reach);
        System.arraycopy(levels, 0, f.levels, 0, levels.length);
        return f;
    }

    /** For the trial's own check: a chunk within the smallest cells, looked at as one beyond them, from cells twice as large. */
    void chunkAgain(int cx, int cz, Out out) {
        OneFront f = with(land);
        Field two = new Field(f, 2, -N / 2, Math.floorDiv(land.low() - 1 - oy, 2), -N / 2, N / 2, Math.ceilDiv(land.high() + 1 - oy, 2), N / 2);
        two.sky = true;
        two.inherit(levels[0], 4);
        two.run(5, N / 2, null, null);
        two.pack();
        f.levels[0] = two;
        f.again = true;
        f.chunk(cx, cz, out);
    }

    private boolean again;

    /** The share in blocks at a place relative to the charge's front wall, for the trial's own scenes at x = 0: from the fields. */
    float inside(int x, int y, int z) {
        return share(x, y, z, false);
    }

    /** From the charge to the nearest column of a chunk. */
    public double nearest(int cx, int cz) {
        double x = Math.max(0, Math.max(cx * 16 - ox, ox - cx * 16 - 15)), z = Math.max(0, Math.max(cz * 16 - oz, oz - cz * 16 - 15));
        return Math.sqrt(x * x + z * z);
    }

    /** One chunk in blocks; any thread, any order: it reads the fields, the land and nothing another chunk has done. @return cells worked */
    public long chunk(int cx, int cz, Out out) {
        int x0 = cx * 16 - ox, z0 = cz * 16 - oz, x1 = x0 + 15, z1 = z0 + 15, top = land.low(), low = Integer.MAX_VALUE;
        int ax0 = x0 - (x1 > 0 ? AHEAD : BESIDE), ax1 = x1 + (x0 < 0 ? AHEAD : BESIDE), az0 = z0 - (z1 > 0 ? AHEAD : BESIDE), az1 = z1 + (z0 < 0 ? AHEAD : BESIDE);
        for (int x = ax0; x <= ax1; x++) for (int z = az0; z <= az1; z++) {
            int t = land.top(ox + x, oz + z);
            if (t < land.low()) continue;
            top = Math.max(top, t);
            low = Math.min(low, t);
        }
        if (low > top) return 0;
        Field f = new Field(this, 1, ax0, Math.max(land.low() - 1, low - 6) - oy, az0, ax1, top + 2 - oy, az1);
        f.rim();
        int near = Math.max(1, Math.max(Math.max(ax0, -ax1), Math.max(az0, -az1))), far = Math.max(Math.max(Math.abs(ax0), Math.abs(ax1)), Math.max(Math.max(Math.abs(az0), Math.abs(az1)), Math.max(Math.abs(f.y0), Math.abs(f.y1))));
        f.run(near, far, out, new int[]{x0, z0, x1, z1});
        return f.worked;
    }

    /** Share of the open wave's peak (or impulse) at metres from the charge, by the cells of that range. */
    float at(int dx, int dy, int dz, boolean impulse) {
        int m = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))), k = 0;
        while (k < levels.length - 1 && m > N << k && !again) k++;
        return levels[k].mean(dx, dy, dz, impulse);
    }

    /** The share at a place of the world, for tests and bodies: the cells' own, in large cells their mean. */
    public float share(int x, int y, int z, boolean impulse) {
        return at(x - ox, y - oy, z - oz, impulse);
    }

    /** A box of cells of one size and the wave in it. Cells are counted from the charge, which is in the middle of one. */
    static final class Field {
        final OneFront of;
        final int s, x0, y0, z0, x1, y1, z1, sx, sy, sz;
        /** What a cell sends on, share of the open wave times the part of its face it goes through, and that part. */
        float[] peak, late, open;
        /** 0: not looked at, 1: given from outside, 2: worked. */
        byte[] done;
        /** In a box of blocks: what stands there. */
        @Nullable Stuff[] what;
        /** What the standing blocks let round them, of the peak: is there a wave behind a wall? */
        private float @Nullable [] behind;
        private int @Nullable [] tops;
        private boolean peakOnly;
        boolean sky;
        long worked;

        /** Below this a cell is dark. */
        private static final float DARK = 4e-6f;

        // one plane at work
        private float[] v = new float[0], w = new float[0], a = new float[0], up = new float[0], diag = new float[0], div = new float[0];
        private int[] at = new int[0];
        private final double[] fill = new double[3];

        Field(OneFront of, int s, int x0, int y0, int z0, int x1, int y1, int z1) {
            this.of = of;
            this.s = s;
            this.x0 = x0;
            this.y0 = y0;
            this.z0 = z0;
            this.x1 = x1;
            this.y1 = y1;
            this.z1 = z1;
            sy = 1;
            sz = y1 - y0 + 1;
            sx = sz * (z1 - z0 + 1);
            int n = sx * (x1 - x0 + 1);
            peak = new float[n];
            late = new float[n];
            open = new float[n];
            done = new byte[n];
            what = s == 1 ? new Stuff[n] : null;
            tops = s == 1 ? new int[(x1 - x0 + 1) * (z1 - z0 + 1)] : null;
            if (tops != null) for (int x = x0, k = 0; x <= x1; x++) for (int z = z0; z <= z1; z++) tops[k++] = of.land.top(of.ox + x, of.oz + z) - of.oy;
        }

        long bytes() {
            return peak != null ? peak.length * (13L + (what == null ? 0 : 4)) : 3L * kept.length;
        }

        /** What is asked of it from now on, in three bytes a cell: shares and the open part, in 255ths. */
        private byte @Nullable [] kept, keptLate, keptOpen;

        void pack() {
            int n = peak.length;
            kept = new byte[n];
            keptLate = new byte[n];
            keptOpen = new byte[n];
            for (int i = 0; i < n; i++) if (done[i] != 0 && open[i] > 0) {
                kept[i] = (byte) Math.round(255 * Math.min(1, root(peak[i] / open[i], false)));
                keptLate[i] = (byte) Math.round(255 * Math.min(1, root(late[i] / open[i], true)));
                keptOpen[i] = (byte) Math.max(1, Math.round(255 * open[i]));
            }
            peak = late = open = v = w = a = null;
            behind = null;
            done = null;
            what = null;
            tops = null;
        }

        int index(int x, int y, int z) {
            return (x - x0) * sx + (z - z0) * sz + y - y0;
        }

        boolean in(int x, int y, int z) {
            return x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1;
        }

        /** Mean share of the open part of the cells round a place, m from the charge. */
        float mean(int dx, int dy, int dz, boolean impulse) {
            float[] f = impulse ? late : peak;
            double fx = dx / (double) s, fy = dy / (double) s, fz = dz / (double) s, sum = 0, of = 0;
            int ix = (int) Math.floor(fx), iy = (int) Math.floor(fy), iz = (int) Math.floor(fz);
            for (int k = 0; k < 8; k++) {
                int x = ix + (k & 1), y = iy + (k >> 1 & 1), z = iz + (k >> 2);
                double g = (1 - Math.abs(fx - x)) * (1 - Math.abs(fy - y)) * (1 - Math.abs(fz - z));
                if (g <= 0) continue;
                if (!in(x, y, z)) {
                    if (y > y1) {
                        sum += g;
                        of += g;
                    }
                    continue;
                }
                int i = index(x, y, z);
                if (f == null) {
                    double part = (keptOpen[i] & 255) / 255.0;
                    sum += g * part * raise(((impulse ? keptLate[i] : kept[i]) & 255) / 255.0, impulse);
                    of += g * part;
                    continue;
                }
                if (done[i] == 0) continue;
                sum += g * f[i];
                of += g * open[i];
            }
            return of < 1e-6 ? 0 : root((float) (sum / of), impulse);
        }

        /** The shell where the level inside ends. */
        void inherit(Field in, int shell) {
            for (int x = Math.max(x0, -shell); x <= Math.min(x1, shell); x++) for (int z = Math.max(z0, -shell); z <= Math.min(z1, shell); z++) {
                boolean side = Math.max(Math.abs(x), Math.abs(z)) == shell;
                for (int y = Math.max(y0, -shell); y <= Math.min(y1, shell); y += side || y == shell ? 1 : Math.max(1, shell - Math.max(y, -shell))) {
                    if (!side && Math.abs(y) != shell) continue;
                    int i = index(x, y, z);
                    solid(x, y, z, Math.abs(x) == shell ? 0 : Math.abs(z) == shell ? 2 : 1);
                    open[i] = (float) (1 - fill[0]);
                    peak[i] = raise(in.mean(x * s, y * s, z * s, false), false) * open[i];
                    late[i] = raise(in.mean(x * s, y * s, z * s, true), true) * open[i];
                    done[i] = 1;
                }
            }
        }

        /** The outermost cells of a chunk's box, from the large cells. */
        void rim() {
            for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
                boolean side = x == x0 || x == x1 || z == z0 || z == z1;
                for (int y = y0; y <= y1; y += side ? 1 : Math.max(1, y1 - y0)) {
                    int i = index(x, y, z);
                    done[i] = 1;
                    if (stuff(i, x, y, z).solid()) continue;
                    open[i] = 1;
                    peak[i] = raise(of.at(x, y, z, false), false);
                    late[i] = raise(of.at(x, y, z, true), true);
                }
            }
        }

        private Stuff stuff(int i, int x, int y, int z) {
            Stuff c = what[i];
            if (c == null) {
                // over the highest block of the column there is air, or nothing is known
                c = y > tops[(x - x0) * (z1 - z0 + 1) + z - z0] ? Stuff.AIR : of.land.at(of.ox + x, of.oy + y, of.oz + z);
                // what is not in memory shades nothing: nobody knows of it
                what[i] = c == Stuff.UNKNOWN && of.oy + y >= of.land.low() ? c = Stuff.AIR : c;
            }
            return c;
        }

        /** Into {@link #fill}: share of a large cell's face that is blocked along an axis, by at most four looks a side; and a block of what blocks it that could break. */
        private boolean solid(int x, int y, int z, int axis) {
            fill[0] = 0;
            if (what != null) {
                Stuff c = stuff(index(x, y, z), x, y, z);
                fill[0] = c.solid() ? 1 : 0;
                return false;
            }
            int n = Math.min(4, s), step = s / n, bx = of.ox + x * s - s / 2 + step / 2, by = of.oy + y * s - s / 2 + step / 2, bz = of.oz + z * s - s / 2 + step / 2, shut = 0;
            boolean soft = false, any = false;
            for (int i = 0; i < n && !any; i++) for (int k = 0; k < n; k++) if (of.land.top(bx + i * step, bz + k * step) >= by) {
                any = true;
                break;
            }
            if (!any) return false;
            for (int i = 0; i < n; i++) for (int k = 0; k < n; k++) for (int j = 0; j < n; j++) {
                int px = bx + (axis == 0 ? j : i) * step, py = by + (axis == 1 ? j : axis == 0 ? i : k) * step, pz = bz + (axis == 2 ? j : axis == 0 ? k : axis == 1 ? k : 0) * step;
                if (axis == 2) px = bx + i * step;
                Stuff c = of.land.at(px, py, pz);
                if (!c.solid() || c == Stuff.UNKNOWN && py >= of.land.low()) continue;
                shut++;
                if (!c.natural() && !soft) {
                    soft = true;
                    sx_ = px;
                    sy_ = py;
                    sz_ = pz;
                }
                break;
            }
            fill[0] = shut / (double) (n * n);
            return soft;
        }

        private int sx_, sy_, sz_;

        /** @param core blocks beyond the fields are given out only in these columns; null: all */
        void run(int from, int to, @Nullable Out out, int @Nullable [] core) {
            if (from == 1 && s == 1 && in(0, 0, 0)) {
                int i = index(0, 0, 0);
                peak[i] = late[i] = open[i] = 1;
                done[i] = 1;
            }
            if (sky) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
                int i = index(x, y1, z);
                if (done[i] != 0) continue;
                peak[i] = late[i] = open[i] = 1;
                done[i] = 1;
            }
            // a wave still there when the reflected blow has cleared asks what is behind a wall: once more over the standing blocks, first
            if (out != null && lasts(to)) {
                byte[] was = done.clone();
                float[] p = peak.clone(), l = late.clone(), o = open.clone();
                peakOnly = true;
                for (int m = from; m <= to; m++) shell(m, null, null, false);
                peakOnly = false;
                behind = new float[peak.length];
                for (int i = 0; i < behind.length; i++) behind[i] = open[i] > 0 ? root(peak[i] / open[i], false) : 0;
                System.arraycopy(was, 0, done, 0, was.length);
                System.arraycopy(p, 0, peak, 0, p.length);
                System.arraycopy(l, 0, late, 0, l.length);
                System.arraycopy(o, 0, open, 0, o.length);
            }
            for (int m = from; m <= to; m++) shell(m, out, core, true);
        }

        /** Whether at the rim the push outlasts the clearing of a face one block wide: below that nothing depends on what is behind. */
        private boolean lasts(int to) {
            double p = Shock.peak(to * s, of.kg), i = Shock.impulse(to * s, of.kg);
            return 2 * i / p > 3 / Shock.front(p);
        }

        private void shell(int m, @Nullable Out out, int @Nullable [] core, boolean breaks) {
            for (int sign = -1; sign <= 1; sign += 2) {
                if (sign * m >= x0 && sign * m <= x1) plane(0, sign, m, 1, y0, y1, m, 2, z0, z1, m, out, core, breaks);
                if (sign * m >= z0 && sign * m <= z1) plane(2, sign, m, 1, y0, y1, m, 0, x0, x1, m - 1, out, core, breaks);
                if (sign * m >= y0 && sign * m <= y1) plane(1, sign, m, 2, z0, z1, m - 1, 0, x0, x1, m - 1, out, core, breaks);
            }
        }

        private int stride(int axis) {
            return axis == 0 ? sx : axis == 1 ? sy : sz;
        }

        private void plane(int axis, int sign, int m, int b, int b0, int b1, int bm, int c, int c0, int c1, int cm, @Nullable Out out, int @Nullable [] core, boolean breaks) {
            b0 = Math.max(b0, -bm);
            b1 = Math.min(b1, bm);
            c0 = Math.max(c0, -cm);
            c1 = Math.min(c1, cm);
            int nb = b1 - b0 + 1, nc = c1 - c0 + 1;
            if (nb <= 0 || nc <= 0) return;
            if (v.length < nb * nc) {
                v = new float[nb * nc];
                w = new float[nb * nc];
                a = new float[nb * nc];
                at = new int[nb * nc];
            }
            if (up.length < Math.max(nb, nc)) {
                up = new float[Math.max(nb, nc)];
                diag = new float[Math.max(nb, nc)];
                div = new float[Math.max(nb, nc)];
            }
            int sa = stride(axis), sb = stride(b), sc = stride(c), base = (axis == 0 ? sign * m - x0 : axis == 1 ? sign * m - y0 : sign * m - z0) * sa - low(b) * sb - low(c) * sc;
            double t = (m - 1) / (double) m;
            boolean even = true;
            float first = Float.NaN;
            int known = 0;
            for (int j = c0, q = 0; j <= c1; j++) for (int i = b0; i <= b1; i++, q++) {
                int o = at[q] = base + i * sb + j * sc;
                if (done[o] == 1) {
                    a[q] = open[o];
                    v[q] = a[q] > 0 ? peak[o] / a[q] : 0;
                    w[q] = a[q] > 0 ? late[o] / a[q] : 0;
                    known++;
                } else {
                    double qb = i * t, qc = j * t;
                    int ib = (int) Math.floor(qb), ic = (int) Math.floor(qc);
                    float fb = (float) (qb - ib), fc = (float) (qc - ic), p = 0, l = 0, face = 0;
                    int u = o - sign * sa + (ib - i) * sb + (ic - j) * sc;
                    for (int k = 0; k < 4; k++) {
                        float g = ((k & 1) == 0 ? 1 - fb : fb) * ((k & 2) == 0 ? 1 - fc : fc);
                        if (g <= 0) continue;
                        int jb = ib + (k & 1), jc = ic + (k >> 1);
                        if (jb < low(b) || jb > high(b) || jc < low(c) || jc > high(c)) continue;
                        int e = u + (k & 1) * sb + (k >> 1) * sc;
                        p += g * peak[e];
                        l += g * late[e];
                        face += g * open[e];
                    }
                    int x = axis == 0 ? sign * m : c == 0 ? j : i, y = axis == 1 ? sign * m : i, z = axis == 2 ? sign * m : axis == 0 ? j : i;
                    solid(x, y, z, axis);
                    a[q] = (float) (1 - fill[0]);
                    // what was open and is so still is lit as before; what opens behind something is lit by what came past it
                    float over = Math.max(Math.max(a[q], face), 1e-6f);
                    v[q] = p / over;
                    w[q] = l / over;
                    // a solid cell keeps in v what came to it straight
                }
                if (a[q] > 0) {
                    if (first != first) first = v[q];
                    else if (Math.abs(v[q] - first) > 1e-4f) even = false;
                }
            }
            worked += nb * nc - known;
            if (!even) {
                double r = m * s, len = 2 * Shock.impulse(r, of.kg) / Shock.peak(r, of.kg) * Shock.SOUND;
                spread(v, nb, nc, (float) (SPREAD_PEAK * len / s), b0, c0, m);
                if (!peakOnly) spread(w, nb, nc, (float) (SPREAD_IMPULSE * len / s), b0, c0, m);
            }
            for (int j = c0, q = 0; j <= c1; j++) for (int i = b0; i <= b1; i++, q++) {
                int o = at[q];
                if (done[o] == 1) continue;
                done[o] = 2;
                open[o] = a[q];
                float p = v[q], l = w[q];
                if (a[q] >= 1) {
                    if (what != null && what[o] != Stuff.AIR) {
                        // grass, fences, leaves: they let part of it by and may be torn off
                        int x = axis == 0 ? sign * m : c == 0 ? j : i, y = axis == 1 ? sign * m : i, z = axis == 2 ? sign * m : axis == 0 ? j : i;
                        double cover = what[o].cover();
                        if (breaks && p > DARK) {
                            long ans = strike(o, x, y, z, root(p, false), root(l, true), 0, out, core);
                            peak[o] = p * raise(Break.peakShare(ans), false);
                            late[o] = l * raise(Break.impulseShare(ans), true);
                        } else {
                            peak[o] = p * raise(1 - cover, false);
                            late[o] = l * raise(1 - cover, true);
                        }
                    } else {
                        peak[o] = p;
                        late[o] = l;
                    }
                    continue;
                }
                peak[o] = p * a[q];
                late[o] = l * a[q];
                if (!breaks) continue;
                int x = axis == 0 ? sign * m : c == 0 ? j : i, y = axis == 1 ? sign * m : i, z = axis == 2 ? sign * m : axis == 0 ? j : i;
                if (what != null) {
                    // a face is met by the whole wave in front of it, whatever shades the block's neighbours in the wall
                    int before = o - sign * sa;
                    int bestSide = axis * 2 + (sign > 0 ? 1 : 0);
                    if (open[before] <= 0) p = l = 0;
                    else {
                        p = peak[before];
                        l = late[before];
                    }
                    if (i > b0 && a[q - 1] >= 1 && v[q - 1] > p) {
                        p = v[q - 1];
                        l = w[q - 1];
                        bestSide = b * 2 + 1;
                    }
                    if (i < b1 && a[q + 1] >= 1 && v[q + 1] > p) {
                        p = v[q + 1];
                        l = w[q + 1];
                        bestSide = b * 2;
                    }
                    if (j > c0 && a[q - nb] >= 1 && v[q - nb] > p) {
                        p = v[q - nb];
                        l = w[q - nb];
                        bestSide = c * 2 + 1;
                    }
                    if (j < c1 && a[q + nb] >= 1 && v[q + nb] > p) {
                        p = v[q + nb];
                        l = w[q + nb];
                        bestSide = c * 2;
                    }
                    if (p <= DARK) continue;
                    long ans = strike(o, x, y, z, root(p, false), root(l, true), bestSide, out, core);
                    if (Break.breaks(ans)) {
                        open[o] = 1;
                        peak[o] = p * raise(Break.peakShare(ans), false);
                        late[o] = l * raise(Break.impulseShare(ans), true);
                    }
                } else if (p > DARK && solid(x, y, z, axis)) {
                    // what blocks a large cell gives way or not as one block of it does
                    double d = Math.sqrt((double) x * x + (double) y * y + (double) z * z) * s;
                    of.asked++;
                    long ans = Break.ask(of.land, sx_, sy_, sz_, Shock.peak(d, of.kg) * root(p, false), Shock.impulse(d, of.kg) * root(l, true), x * s / d, y * s / d, z * s / d);
                    if (Break.breaks(ans)) {
                        peak[o] += p * (1 - a[q]) * raise(Break.peakShare(ans), false);
                        late[o] += l * (1 - a[q]) * raise(Break.impulseShare(ans), true);
                        open[o] = 1;
                    }
                }
            }
        }

        private int low(int axis) {
            return axis == 0 ? x0 : axis == 1 ? y0 : z0;
        }

        private int high(int axis) {
            return axis == 0 ? x1 : axis == 1 ? y1 : z1;
        }

        /** Across the way, along both sides of the plane: an implicit step, so a long wave may heal a shade at once; walls let nothing by. */
        private void spread(float[] u, int nb, int nc, float k, int b0, int c0, int m) {
            if (s == 1) {
                // open or shut, nothing between: the same divisors for every stretch
                float before = 0;
                for (int i = 0; i < Math.max(nb, nc); i++) up[i] = before = k * (div[i] = 1 / (1 + (i == 0 ? 0 : k * (1 - before)) + k));
                for (int j = 0; j < nc; j++) stretch(u, j * nb, 1, nb, k);
                for (int i = 0; i < nb; i++) stretch(u, i, nb, nc, k);
                return;
            }
            for (int j = 0; j < nc; j++) line(u, j * nb, 1, nb, k);
            for (int i = 0; i < nb; i++) line(u, i, nb, nc, k);
        }

        /** {@link #line} where cells are open or shut. */
        private void stretch(float[] u, int from, int step, int n, float k) {
            int start = 0;
            while (start < n) {
                while (start < n && a[from + start * step] <= 0) start++;
                int end = start;
                float lo = Float.MAX_VALUE, hi = -1;
                for (int q = from + end * step; end < n && a[q] > 0; end++, q += step) {
                    float x = u[q];
                    if (x < lo) lo = x;
                    if (x > hi) hi = x;
                }
                if (end - start > 1 && hi - lo > 1e-4f) {
                    float x = 0;
                    int q = from + start * step, m = end - start - 1;
                    for (int i = 0; i < m; i++, q += step) {
                        x = (u[q] + k * x) * div[i];
                        // a processor is a hundred times slower with numbers next to nothing
                        u[q] = x < 1e-12f ? x = 0 : x;
                    }
                    u[q] = x = (u[q] + k * x) / (1 + k * (1 - up[m - 1]));
                    for (int i = m - 1; i >= 0; i--) {
                        q -= step;
                        u[q] = x = u[q] + up[i] * x;
                    }
                }
                start = end;
            }
        }

        /** Thomas' way through one line. */
        private void line(float[] u, int from, int step, int n, float k) {
            int start = 0;
            while (start < n) {
                while (start < n && a[from + start * step] <= 0) start++;
                int end = start;
                float lo = Float.MAX_VALUE, hi = -1;
                while (end < n && a[from + end * step] > 0) {
                    float x = u[from + end * step];
                    lo = Math.min(lo, x);
                    hi = Math.max(hi, x);
                    end++;
                }
                if (end - start > 1 && hi - lo > 1e-4f) {
                    float before = 0;
                    for (int i = start; i < end; i++) {
                        int q = from + i * step;
                        float own = a[q], on = i + 1 < end ? k * Math.min(own, a[q + step]) : 0, e = own + before + on;
                        if (i > start) e -= before * up[i - 1];
                        up[i] = on / e;
                        diag[i] = (own * u[q] + (i > start ? before * diag[i - 1] : 0)) / e;
                        before = on;
                    }
                    for (int i = end - 1; i >= start; i--) u[from + i * step] = diag[i] = i + 1 < end ? diag[i] + up[i] * diag[i + 1] : diag[i];
                }
                start = end;
            }
        }

        /** What the wave does to one block: the blow until it clears, then the push of what is before it less what is behind. */
        private long strike(int o, int x, int y, int z, float p, float l, int side, @Nullable Out out, int @Nullable [] core) {
            double d = Math.max(.5, Math.sqrt((double) x * x + (double) y * y + (double) z * z)), near = Math.max(.5, d - .5);
            double pa = Shock.peak(near, of.kg) * p, im = Shock.impulse(near, of.kg) * l, wx = x / d, wy = y / d, wz = z / d, phase = 2 * im / pa;
            Cells cells = of.land;
            int bx = of.ox + x, by = of.oy + y, bz = of.oz + z;
            long ans;
            double size = 1;
            worked++;
            if (behind == null) ans = Break.ask(cells, bx, by, bz, pa, im, wx, wy, wz);
            else {
                size = rise(bx, by, bz);
                double q = Shock.dynamic(pa), turned = Math.max(0, side < 2 ? (side == 0 ? -wx : wx) : side < 4 ? (side == 2 ? -wy : wy) : side == 4 ? -wz : wz);
                double back = Math.min(1, back(x, y, z, side) / Math.max(1e-3, p)), hold = pa * (1 - back) + q * (back * DRAG + (1 - back) * turned);
                double face = Shock.reflected(pa), clears = 3 * size / Shock.front(pa);
                double blow = (Math.max(0, face - hold) * Math.min(phase, clears) / 2 + Math.min(face, hold) * Math.min(phase / 2, Math.max(phase < clears ? phase / 2 : 0, GIVES))) * pa / face;
                ans = Break.ask(cells, bx, by, bz, pa, Math.min(im, blow), wx, wy, wz);
                // the push that stays when the blow is over
                if (!Break.breaks(ans) && phase > clears) {
                    long held = Break.ask(cells, bx, by, bz, hold, hold * phase / 2, 0, 0, 0);
                    if (Break.breaks(held)) ans = held;
                }
            }
            if (Break.breaks(ans) && out != null && mine(x, y, z, core)) out.gone(bx, by, bz, (float) d);
            return ans;
        }

        private boolean mine(int x, int y, int z, int @Nullable [] core) {
            if (core == null) return (double) x * x + y * y + z * z <= (double) of.reach * of.reach;
            return x >= core[0] && x <= core[2] && z >= core[1] && z <= core[3] && (of.again || Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) > N) && (double) x * x + (double) z * z <= (double) of.reach * of.reach;
        }

        /** Of the wave, what stands behind the plate the block is in, on the side away from {@code side}. */
        private float back(int x, int y, int z, int side) {
            int dx = side == 0 ? -1 : side == 1 ? 1 : 0, dy = side == 2 ? -1 : side == 3 ? 1 : 0, dz = side == 4 ? -1 : side == 5 ? 1 : 0;
            for (int k = 1; k <= Break.DEEP; k++) {
                int px = x + dx * k, py = y + dy * k, pz = z + dz * k;
                if (!in(px, py, pz)) return 0;
                int i = index(px, py, pz);
                if (!stuff(i, px, py, pz).solid()) return behind[i];
            }
            return 0;
        }

        /** Height of what stands there over the land round it, m: how soon the blow clears. */
        private double rise(int x, int y, int z) {
            int t = of.land.top(x, z), low = y;
            for (int k = 0; k < 4; k++) {
                int g = of.land.top(x + (k == 0 ? 6 : k == 1 ? -6 : 0), z + (k == 2 ? 6 : k == 3 ? -6 : 0));
                if (g >= of.land.low()) low = Math.min(low, g);
            }
            return Math.min(FRONT, Math.max(1, t - low));
        }
    }
}
