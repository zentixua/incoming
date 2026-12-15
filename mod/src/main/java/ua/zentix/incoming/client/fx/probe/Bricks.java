package ua.zentix.incoming.client.fx.probe;

import java.util.Arrays;

/**
 * The world-space sparse brick set the puffs are splatted into ({@code docs/design/smoke-options.md} sections 2 and 4):
 * world-aligned cells of {@code 0.5 m x 2^L}, bricks of 8^3 cells, two brick shapes (cubic, and flat 4:1 for ground-bound
 * puffs). Which level a puff takes is set by its own size only (cell = sigma / 2), never by the eye. Every brick has its
 * ancestors up to {@link #TOP} (the pyramid far reads use); a brick at level L gathers every puff of level L or coarser that
 * reaches it, and takes finer matter from its existing children by restriction ({@code splat.csh}), so each cell holds
 * the exact average of all the matter in it. A pure function of the puffs: every client with the same puffs gets the same
 * bricks. Minecraft-free; built on the probe's worker.
 */
public final class Bricks {
    /** Cells per brick edge, texels per brick edge in the atlas (one-cell apron each side). */
    public static final int N = 8, TEX = 10;
    /** Finest cell, m; coarsest level. */
    public static final double CELL0 = 0.5;
    public static final int TOP = 9;
    /**
     * Flat bricks: vertical cell = horizontal / FLAT. A wave-dust layer (sigma_h 9 m, sigma_v 0.55 m) at FLAT 4 took its
     * horizontal cell from its height and ~130 bricks a puff, nine tenths of a young strike's bricks, so ten strikes filled
     * the atlas and every puff went one level coarser; at 16 it takes ~10.
     */
    public static final int FLAT = 16;
    /**
     * A puff is flat from this width over height on (the cube root of {@link #FLAT}): below it a flat brick column's extra
     * vertical cells cost more than the cubic bricks' extra horizontal ones.
     */
    static final double FLAT_FROM = Math.cbrt(FLAT);
    /** Footprint, sigmas (3.5 sigma per axis keeps all but ~0.15 % of a puff's extinction). */
    public static final double REACH = 3.5;
    /** The origin bricks are counted from snaps to this many metres (every level's brick edge divides it). */
    public static final double SNAP = 4096;
    /** Bricks the atlas holds; a build over it coarsens every puff by one level and builds again (a shared-input rule). */
    public static final int MAX = 24576;

    /** Ints per brick: x, y, z (brick coords from the origin), level | shape << 4, list start, list count, ancestor-min level, 0. */
    public static final int BI = 8;
    /** Floats per brick: drift velocity (x, y, z, m/s), extinction-weighted; the finest level of the matter under it. */
    public static final int BF = 4;

    /** A built set. Brick i's atlas slot is i. */
    public record Set(double ox, double oy, double oz, int count, int[] bricks, float[] drift, int[] list, int listCount, int[] level,
                      int capacity, int[] keys, int[] slots, int bias, double[] box, int[] levelStart) {
        public static final Set EMPTY = new Set(0, 0, 0, 0, new int[0], new float[0], new int[0], 0, new int[0], 1, new int[] {0, 0, 0, -1},
                new int[] {-1}, 0, new double[6], new int[TOP + 2]);

        /** Cells stored (with the apron). */
        public long cells() {
            return (long) count * TEX * TEX * TEX;
        }
    }

    private Bricks() {}

    /** Cell edge of level {@code l}, horizontal, m. */
    public static double cell(int l) {
        return CELL0 * (1 << l);
    }

    /**
     * A puff's level and shape: cubic, cell nearest below sigma/2 (the smaller sigma); flat when it is at least
     * {@link #FLAT_FROM} times as wide as tall, its horizontal cell min(sigma_h / 2, FLAT sigma_v / 2), so either axis has a
     * cell of at most half its sigma. Returns level | shape << 4.
     */
    public static int levelOf(double sh, double sv, int bias) {
        boolean flat = sv * FLAT_FROM <= sh;
        double c = flat ? Math.min(sh / 2, FLAT * sv / 2) : Math.min(sh, sv) / 2;
        int l = (int) Math.floor(Math.log(Math.max(c, CELL0) / CELL0) / Math.log(2) + 1e-9) + bias;
        return Math.clamp(l, 0, TOP) | (flat ? 16 : 0);
    }

    /**
     * The eye the bricks are built for: world position and the march's footprint per metre of distance
     * ({@code ProbePass.pixelAngle}). The march reads the level whose cell is nearest the pixel's footprint and never a finer
     * one, so a puff's bricks finer than that level at its nearest point are never read; {@link #viewLevel} leaves them out.
     */
    public record View(double x, double y, double z, double pixelAngle) {}

    /**
     * The finest level the march can read anywhere in a puff's footprint seen from {@code v}: the level under the footprint
     * at its nearest point ({@code march.fsh}: floor(log2(w / 0.5)) with a non-negative dither), one level finer for the
     * eye's motion until the next build (it would have to come twice as near in {@code SmokeProbe.BUILD_EVERY} ticks).
     */
    static int viewLevel(View v, double x, double y, double z, double reach) {
        if (v == null) return 0;
        double d = Math.max(Math.sqrt((x - v.x) * (x - v.x) + (y - v.y) * (y - v.y) + (z - v.z) * (z - v.z)) - reach, 0);
        double w = d * v.pixelAngle;
        // unclamped below zero: over the atlas, near matter takes the bias only after the levels it lies under
        return (int) Math.floor(Math.log(Math.max(w, 1e-6) / CELL0) / Math.log(2) + 1e-9) - 1;
    }

    /** Builds the set of {@code count} puffs ({@link PuffLedger#STRIDE} floats each, world coordinates). */
    public static Set build(float[] p, int count) {
        return build(p, count, (View) null);
    }

    /** As {@link #build(float[], int)}, each puff no finer than the march reads it from {@code view} (null: every level). */
    public static Set build(float[] p, int count, View view) {
        return build(p, count, view, 0);
    }

    /**
     * As {@link #build(float[], int, View)}, trying biases from {@code from - 1} (the last build's bias: a raid's matter
     * changes little between builds, and each try over the atlas costs a partial build), down to 0 while the set fits.
     * With a view the bias coarsens by the footprint ({@link #viewLevel}): over the atlas far matter goes coarse first.
     */
    public static Set build(float[] p, int count, View view, int from) {
        if (count == 0) return Set.EMPTY;
        int bias = Math.clamp(from - 1, 0, TOP);
        Set s = build(p, count, bias, false, view);
        if (s != null) {
            // finer while it fits (a raid's end frees the atlas)
            while (bias > 0) {
                Set finer = build(p, count, bias - 1, false, view);
                if (finer == null) break;
                s = finer;
                bias--;
            }
            return s;
        }
        // a coarser bias until the set fits; at TOP + 1 every puff sits on the top level, the coarsest set there is
        for (bias++; s == null && bias <= TOP; bias++) s = build(p, count, bias, false, view);
        return s != null ? s : build(p, count, TOP + 1, true, view);
    }

    /** {@code force}: past {@link #MAX} anyway (the top level, which nothing coarser can relieve). */
    private static Set build(float[] p, int count, int bias, boolean force, View view) {
        double mx = 0, my = 0, mz = 0;
        for (int i = 0; i < count; i++) {
            mx += p[i * PuffLedger.STRIDE + PuffLedger.X];
            my += p[i * PuffLedger.STRIDE + PuffLedger.Y];
            mz += p[i * PuffLedger.STRIDE + PuffLedger.Z];
        }
        double ox = Math.floor(mx / count / SNAP) * SNAP, oy = Math.floor(my / count / SNAP) * SNAP, oz = Math.floor(mz / count / SNAP) * SNAP;
        int[] level = new int[count];
        LongMap map = new LongMap(1024);
        IntList bricks = new IntList();
        double[] box = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        // leaves over each puff's footprint at its level, then their ancestors
        for (int i = 0; i < count; i++) {
            int o = i * PuffLedger.STRIDE;
            double sh = p[o + PuffLedger.SH], sv = p[o + PuffLedger.SV];
            int ls = levelOf(sh, sv, bias);
            // a cap instance draws the young cloud's domes (two per cap radius, ProbeMath.CAP_R sigmas): one level finer
            // puts 4.6 to 9 cells across a dome, where its own level's 2.3 to 4.6 blurred them to a smooth plateau
            if (p[o + PuffLedger.KIND] == PuffLedger.CAP) ls = Math.max((ls & 15) - CAP_FINER, 0) | (ls & 16);
            if (view != null) {
                // over the atlas the bias coarsens by the footprint, not the size: far matter first, near matter last
                int lv = viewLevel(view, p[o + PuffLedger.X], p[o + PuffLedger.Y], p[o + PuffLedger.Z], REACH * Math.max(sh, sv)) + bias;
                int own = levelOf(sh, sv, 0);
                if (p[o + PuffLedger.KIND] == PuffLedger.CAP) own = Math.max((own & 15) - CAP_FINER, 0) | (own & 16);
                ls = Math.clamp(Math.max(own & 15, lv), 0, TOP) | (own & 16);
            }
            level[i] = ls;
            int l = ls & 15, shape = ls >> 4;
            double bh = N * cell(l), bv = shape == 1 ? bh / FLAT : bh;
            double x = p[o + PuffLedger.X] - ox, y = p[o + PuffLedger.Y] - oy, z = p[o + PuffLedger.Z] - oz;
            double rh = REACH * sh, rv = REACH * sv;
            box[0] = Math.min(box[0], x - rh);
            box[1] = Math.min(box[1], y - rv);
            box[2] = Math.min(box[2], z - rh);
            box[3] = Math.max(box[3], x + rh);
            box[4] = Math.max(box[4], y + rv);
            box[5] = Math.max(box[5], z + rh);
            int x0 = fl((x - rh) / bh), x1 = fl((x + rh) / bh), y0 = fl((y - rv) / bv), y1 = fl((y + rv) / bv), z0 = fl((z - rh) / bh), z1 = fl((z + rh) / bh);
            for (int bx = x0; bx <= x1; bx++)
                for (int by = y0; by <= y1; by++)
                    for (int bz = z0; bz <= z1; bz++) {
                        int ax = bx, ay = by, az = bz;
                        for (int k = l; k <= TOP; k++) {
                            if (!add(map, bricks, ax, ay, az, k | shape << 4)) break;
                            ax = Math.floorDiv(ax, 2);
                            ay = Math.floorDiv(ay, 2);
                            az = Math.floorDiv(az, 2);
                        }
                        if (!force && bricks.size / BI > MAX) return null;
                    }
        }
        int n = bricks.size / BI;
        // per brick the puffs (of its level or coarser) reaching it with its apron: each puff descends from its level
        IntList[] lists = new IntList[n];
        double[] vel = new double[n * 4];
        int[] stack = new int[4 * 64 * (TOP + 1)];
        for (int i = 0; i < count; i++) {
            int o = i * PuffLedger.STRIDE;
            int ls = level[i], l = ls & 15, shape = ls >> 4;
            double sh = p[o + PuffLedger.SH], sv = p[o + PuffLedger.SV];
            double x = p[o + PuffLedger.X] - ox, y = p[o + PuffLedger.Y] - oy, z = p[o + PuffLedger.Z] - oz;
            double rh = REACH * sh, rv = REACH * sv;
            double e = p[o + PuffLedger.SOOT] + p[o + PuffLedger.FINE] + p[o + PuffLedger.COARSE];
            double vx = p[o + PuffLedger.AGE], vy = p[o + PuffLedger.VY], vz = p[o + PuffLedger.RISE];
            // bricks whose apron the footprint reaches
            double bh = N * cell(l), bv = shape == 1 ? bh / FLAT : bh, ah = cell(l), av = shape == 1 ? ah / FLAT : ah;
            int x0 = fl((x - rh - ah) / bh), x1 = fl((x + rh + ah) / bh), y0 = fl((y - rv - av) / bv), y1 = fl((y + rv + av) / bv),
                    z0 = fl((z - rh - ah) / bh), z1 = fl((z + rh + ah) / bh);
            for (int bx = x0; bx <= x1; bx++)
                for (int by = y0; by <= y1; by++)
                    for (int bz = z0; bz <= z1; bz++) {
                        int sp = 0;
                        stack[sp++] = bx;
                        stack[sp++] = by;
                        stack[sp++] = bz;
                        stack[sp++] = l;
                        while (sp > 0) {
                            int k = stack[--sp], cz = stack[--sp], cy = stack[--sp], cx = stack[--sp];
                            int b = map.get(key(cx, cy, cz, k | shape << 4));
                            if (b < 0) continue;
                            // the brick's box with its apron, against the footprint
                            double ch = cell(k), cv = shape == 1 ? ch / FLAT : ch, eh = N * ch, ev = N * cv;
                            if (cx * eh - ch > x + rh || (cx + 1) * eh + ch < x - rh || cz * eh - ch > z + rh || (cz + 1) * eh + ch < z - rh
                                    || cy * ev - cv > y + rv || (cy + 1) * ev + cv < y - rv) continue;
                            if (lists[b] == null) lists[b] = new IntList();
                            lists[b].add(i);
                            vel[b * 4] += e * vx;
                            vel[b * 4 + 1] += e * vy;
                            vel[b * 4 + 2] += e * vz;
                            vel[b * 4 + 3] += e;
                            if (k == 0) continue;
                            for (int c = 0; c < 8; c++) {
                                stack[sp++] = 2 * cx + (c & 1);
                                stack[sp++] = 2 * cy + (c >> 1 & 1);
                                stack[sp++] = 2 * cz + (c >> 2 & 1);
                                stack[sp++] = k - 1;
                            }
                        }
                    }
        }
        int total = 0;
        for (IntList li : lists) if (li != null) total += li.size;
        int[] list = new int[Math.max(1, total)];
        int[] out = bricks.data;
        float[] drift = new float[n * BF];
        int at = 0;
        for (int b = 0; b < n; b++) {
            out[b * BI + 4] = at;
            int c = lists[b] == null ? 0 : lists[b].size;
            out[b * BI + 5] = c;
            if (c > 0) System.arraycopy(lists[b].data, 0, list, at, c);
            at += c;
            double w = vel[b * 4 + 3];
            for (int a = 0; a < 3; a++) drift[b * BF + a] = w > 0 ? (float) (vel[b * 4 + a] / w) : 0;
        }
        // the finest level under each brick (its matter's own scale where the brick is a restriction)
        for (int b = 0; b < n; b++) out[b * BI + 6] = out[b * BI + 3] & 15;
        for (int b = 0; b < n; b++) {
            int ls = out[b * BI + 3], l = ls & 15;
            int ax = out[b * BI], ay = out[b * BI + 1], az = out[b * BI + 2];
            for (int k = l + 1; k <= TOP; k++) {
                ax = Math.floorDiv(ax, 2);
                ay = Math.floorDiv(ay, 2);
                az = Math.floorDiv(az, 2);
                int a = map.get(key(ax, ay, az, k | (ls & 16)));
                if (a < 0) break;
                out[a * BI + 6] = Math.min(out[a * BI + 6], l);
            }
        }
        // slots ordered by level (the splat restricts finest first, one dispatch a level)
        int[] start = new int[TOP + 2];
        for (int b = 0; b < n; b++) start[(out[b * BI + 3] & 15) + 1]++;
        for (int l = 0; l <= TOP; l++) start[l + 1] += start[l];
        int[] fillAt = Arrays.copyOf(start, TOP + 1);
        int[] sorted = new int[n * BI];
        float[] sdrift = new float[n * BF];
        for (int b = 0; b < n; b++) {
            int d = fillAt[out[b * BI + 3] & 15]++;
            System.arraycopy(out, b * BI, sorted, d * BI, BI);
            System.arraycopy(drift, b * BF, sdrift, d * BF, BF);
            sdrift[d * BF + 3] = out[b * BI + 6];
        }
        out = sorted;
        drift = sdrift;
        // the GPU's table: open addressing, linear probing, the same hash as splat.csh and march.fsh; a run longer than the
        // GPU's probe limit (bricks.glsl, 256) would read as a hole there, so the table doubles until every run is shorter
        int cap = Integer.highestOneBit(Math.max(16, n * 2)) * 2;
        int[] keys, slots;
        while (true) {
            keys = new int[cap * 4];
            slots = new int[cap];
            for (int i = 0; i < cap; i++) keys[i * 4 + 3] = -1;
            Arrays.fill(slots, -1);
            int longest = 0;
            for (int b = 0; b < n; b++) {
                int h = hash(out[b * BI], out[b * BI + 1], out[b * BI + 2], out[b * BI + 3]) & (cap - 1);
                int run = 0;
                while (keys[h * 4 + 3] >= 0) {
                    h = (h + 1) & (cap - 1);
                    run++;
                }
                longest = Math.max(longest, run);
                System.arraycopy(out, b * BI, keys, h * 4, 4);
                slots[h] = b;
            }
            if (longest < PROBE_LIMIT / 2) break;
            cap *= 2;
        }
        return new Set(ox, oy, oz, n, out, drift, list, total, level, cap, keys, slots, bias, box, start);
    }

    /** The table hash (32-bit wrap, as GLSL uint). */
    public static int hash(int x, int y, int z, int ls) {
        return (x * 73856093) ^ (y * 19349663) ^ (z * 83492791) ^ (ls * 0x9E3779B1);
    }

    private static boolean add(LongMap map, IntList bricks, int x, int y, int z, int ls) {
        long k = key(x, y, z, ls);
        if (map.get(k) >= 0) return false;
        map.put(k, bricks.size / BI);
        bricks.add(x);
        bricks.add(y);
        bricks.add(z);
        bricks.add(ls);
        bricks.add(0);
        bricks.add(0);
        bricks.add(0);
        bricks.add(0);
        return true;
    }

    static long key(int x, int y, int z, int ls) {
        return ((long) (x & 0x7FFFF)) | ((long) (y & 0x7FFFF) << 19) | ((long) (z & 0x7FFFF) << 38) | ((long) ls << 57);
    }

    private static int fl(double v) {
        return (int) Math.floor(v);
    }

    /** Growable int array. */
    static final class IntList {
        int[] data = new int[16];
        int size;

        void add(int v) {
            if (size == data.length) data = Arrays.copyOf(data, size * 2);
            data[size++] = v;
        }
    }

    /** Open-addressing long to int map (no boxing). */
    static final class LongMap {
        long[] keys;
        int[] vals;
        int size;

        LongMap(int cap) {
            keys = new long[cap];
            vals = new int[cap];
            Arrays.fill(vals, -1);
        }

        int get(long k) {
            int m = keys.length - 1, h = mix(k) & m;
            while (vals[h] >= 0) {
                if (keys[h] == k) return vals[h];
                h = (h + 1) & m;
            }
            return -1;
        }

        void put(long k, int v) {
            if ((size + 1) * 2 > keys.length) grow();
            int m = keys.length - 1, h = mix(k) & m;
            while (vals[h] >= 0 && keys[h] != k) h = (h + 1) & m;
            if (vals[h] < 0) size++;
            keys[h] = k;
            vals[h] = v;
        }

        private void grow() {
            long[] ok = keys;
            int[] ov = vals;
            keys = new long[ok.length * 2];
            vals = new int[ok.length * 2];
            Arrays.fill(vals, -1);
            size = 0;
            for (int i = 0; i < ok.length; i++) if (ov[i] >= 0) put(ok[i], ov[i]);
        }

        private static int mix(long k) {
            k ^= k >>> 33;
            k *= 0xFF51AFD7ED558CCDL;
            k ^= k >>> 33;
            return (int) k;
        }
    }
    /**
     * The drawn puffs: each strike's cap layers joined into one cap instance (the young cloud's cap kernel draws a strike's
     * cap whole, {@code ProbePass.upload} gives it the kernel's torus and billow phase): its matter the layers' sum, its
     * centre and velocities their extinction-weighted means, its sigmas per axis the layers' own sigma squared plus the
     * spread of their centres (HeroShape's cap: a layer stack's second moment). The kernel reaches one cap radius
     * ({@code ProbeMath.CAP_R} sigmas) plus its edge and domes, inside the bricks' {@link #REACH}. Other puffs as they
     * are, caps after them.
     */
    public static float[] joinCaps(float[] p, int count) {
        int caps = 0, strikes = 0;
        for (int i = 0; i < count; i++) {
            int o = i * PuffLedger.STRIDE;
            if (p[o + PuffLedger.KIND] == PuffLedger.CAP) caps++;
            strikes = Math.max(strikes, (int) p[o + PuffLedger.HEAVY] + 1);
        }
        // the first count rows only: the caller's array may hold unused rows past them (the plumes' room), zero-sized puffs
        // that splat to NaN
        if (caps == 0) return p.length == count * PuffLedger.STRIDE ? p : java.util.Arrays.copyOf(p, count * PuffLedger.STRIDE);
        double[][] m = new double[strikes][];
        float[] out = new float[(count - caps + strikes) * PuffLedger.STRIDE];
        int n = 0;
        for (int i = 0; i < count; i++) {
            int o = i * PuffLedger.STRIDE, seed = (int) p[o + PuffLedger.HEAVY];
            if (p[o + PuffLedger.KIND] != PuffLedger.CAP) {
                System.arraycopy(p, o, out, n++ * PuffLedger.STRIDE, PuffLedger.STRIDE);
                continue;
            }
            double e = p[o + PuffLedger.SOOT] + p[o + PuffLedger.FINE] + p[o + PuffLedger.COARSE];
            if (!(e > 0)) continue;
            double[] c = m[seed];
            if (c == null) c = m[seed] = new double[CAP_SUMS];
            double x = p[o + PuffLedger.X], y = p[o + PuffLedger.Y], z = p[o + PuffLedger.Z];
            double sh = p[o + PuffLedger.SH], sv = p[o + PuffLedger.SV];
            c[0] += e;
            c[1] += p[o + PuffLedger.SOOT];
            c[2] += p[o + PuffLedger.FINE];
            c[3] += p[o + PuffLedger.COARSE];
            c[4] += e * x;
            c[5] += e * y;
            c[6] += e * z;
            c[7] += e * x * x;
            c[8] += e * y * y;
            c[9] += e * z * z;
            c[10] += e * sh * sh;
            c[11] += e * sv * sv;
            c[12] += e * p[o + PuffLedger.AGE];
            c[13] += e * p[o + PuffLedger.RISE];
            c[14] += e * p[o + PuffLedger.VY];
            c[15] += e * p[o + PuffLedger.GH];
            c[16] += e * p[o + PuffLedger.GV];
        }
        for (int seed = 0; seed < strikes; seed++) {
            double[] c = m[seed];
            if (c == null) continue;
            double w = c[0], x = c[4] / w, y = c[5] / w, z = c[6] / w;
            double vx = Math.max(c[7] / w - x * x, 0), vy = Math.max(c[8] / w - y * y, 0), vz = Math.max(c[9] / w - z * z, 0);
            int o = n++ * PuffLedger.STRIDE;
            out[o + PuffLedger.X] = (float) x;
            out[o + PuffLedger.Y] = (float) y;
            out[o + PuffLedger.Z] = (float) z;
            out[o + PuffLedger.SH] = (float) Math.sqrt(c[10] / w + 0.5 * (vx + vz));
            out[o + PuffLedger.SV] = (float) Math.sqrt(c[11] / w + vy);
            out[o + PuffLedger.SOOT] = (float) c[1];
            out[o + PuffLedger.FINE] = (float) c[2];
            out[o + PuffLedger.COARSE] = (float) c[3];
            out[o + PuffLedger.AGE] = (float) (c[12] / w);
            out[o + PuffLedger.RISE] = (float) (c[13] / w);
            out[o + PuffLedger.VY] = (float) (c[14] / w);
            out[o + PuffLedger.HEAVY] = seed;
            out[o + PuffLedger.GH] = (float) (c[15] / w);
            out[o + PuffLedger.GV] = (float) (c[16] / w);
            out[o + PuffLedger.KIND] = PuffLedger.CAP;
        }
        return n * PuffLedger.STRIDE == out.length ? out : java.util.Arrays.copyOf(out, n * PuffLedger.STRIDE);
    }

    private static final int CAP_SUMS = 17;
    /** The GPU's longest probe run ({@code bricks.glsl brickFind}). */
    static final int PROBE_LIMIT = 256;

    /** Levels a cap instance draws finer than its sigmas' own ({@link #build}). */
    static final int CAP_FINER = 1;
}
