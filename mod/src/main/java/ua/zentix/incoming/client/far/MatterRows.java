package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every smoke and dust source that is not a blast cloud's analytic volume ({@link HeroShape}) as matter rows of the
 * same table ({@code hero.glsl}, kind 1): fire-smoke plumes of crater fuel and substations, the ejecta curtain, condensation,
 * water spray and mist, launch clouds, burning-debris smoke, blast clouds past the volume cap, and a cloud's own parts while
 * its volume slot fades, front dust, breach streaks and other scattered matter. The matter is the clumps the source emits,
 * replayed by the preparation ({@code SmokePreparation}: budgeted refreshes, moved on by each clump's rate between them), so
 * its laws stay the source's.
 * <p>
 * A row holds {@link #PER_ROW} capsules (a Gaussian of σ around a segment: the sinks' own segment, tube piece and point
 * clump), each moment-matched to one bin of the source's clumps; the bins split the clumps in emission order at equal shares
 * of extinction (a clump on a boundary split there), so a bin holds the same matter frame to frame. A source takes
 * {@link #ROWS_PER_SOURCE} rows by screen
 * size while rows last; past them, sources share rows one capsule each (the far, small ones merged). A scattered source
 * ({@link SmokeGrid.Source#scattered}: front dust patches, breach streaks, the flash's wisps) is one capsule per part instead,
 * five a row in spatial order, within {@link #SCATTERED_ROWS} of the rows. Render thread only.
 */
public final class MatterRows {
    /** Capsules per row and the texels holding them (two each: centre and σ; half-axis and peak extinction). */
    public static final int PER_ROW = 5;
    static final int[] CAPSULE_TEXELS = {0, 1, 2, 3, 4, 5, 6, 8, 12, 13};
    /** Rows a source takes while rows last: ten capsules (a plume's 20–40 tube pieces at two to four each). */
    static final int ROWS_PER_SOURCE = 2;
    /**
     * Most clumps captured per source per frame (a larger source's clumps beyond it share the last bin): a blast's site dust beside
     * the eye reaches about a thousand puffs, and at 512 its later half merged into one wide capsule.
     */
    static final int MAX_CLUMPS = 2048;
    /** Most parts of a scattered source per frame ({@link SmokeGrid.Source#scattered}; parts past it are not drawn). */
    static final int MAX_PARTS = 2048;
    /** Share of the rows scattered sources' parts take at most: small matter never pushes the clouds' rows out. */
    static final double SCATTERED_ROWS = 0.5;
    /** Cell of the spatial order a scattered source's parts are packed into rows by, m ({@link #morton}). */
    static final double PACK_CELL = 16;

    /** One source's clumps this frame: capsule data per clump (centre, half-axis, σ, extinction-weighted, colour sums). */
    static final class Capture implements SmokeGrid.Sink {
        final SmokeGrid.Source source;
        /** x, y, z, ax, ay, az, σ, extinction (1/m·m³), soot extinction, colour r·e, g·e, b·e. */
        double[] c = new double[64 * 12];
        int n;
        boolean heroPart;
        double share;
        /** A scattered source's parts: where each starts among the clumps ({@link SmokeGrid.Sink#part}); the first at 0. */
        int[] partFrom = new int[16];
        int parts;
        private final boolean scattered;

        Capture(SmokeGrid.Source source) {
            this.source = source;
            scattered = source.scattered();
        }

        void begin() {
            n = 0;
            parts = 1;
            partFrom[0] = 0;
            joint.reset();
            heroPart = false;
            share = Math.clamp(source.heroShare(), 0, 1);
        }

        @Override
        public void hero(boolean part) {
            heroPart = part;
        }

        @Override
        public void part() {
            if (!scattered || n == partFrom[parts - 1] || parts == MAX_PARTS) return;
            if (parts == partFrom.length) partFrom = Arrays.copyOf(partFrom, 2 * parts);
            partFrom[parts++] = n;
        }

        /** End of part j among the clumps. */
        int partTo(int j) {
            return j + 1 < parts ? partFrom[j + 1] : n;
        }

        @Override
        public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                            double water, float dustR, float dustG, float dustB, double kelvin, double rise) {
            // parts the source's volume draws take what its slot leaves (the slot's crossfade, Sink.hero)
            double keep = heroPart ? 1 - share : 1;
            if (!(keep > 0)) return;
            // soot at the law's extinction (FirePlume.tau, the clouds' volume: CloudModel.SOOT_K); the transport-reduced
            // SmokeGrid.SOOT_K draws a plume 9 % thinner than the clouds beside it
            double es = ua.zentix.incoming.client.fx.smoke.CloudModel.SOOT_K * soot * keep, ed = SmokeGrid.dustK(dustR, dustG, dustB) * dust * keep, ew = SmokeGrid.DROP_K * water * keep;
            double e = es + ed + ew;
            if (!(e > 0)) return;
            // a scattered source's parts are each one capsule: its clumps are never merged into another part's
            int cap = scattered ? MAX_PARTS : MAX_CLUMPS;
            if (scattered && n >= cap) return;
            int i = Math.min(n, cap - 1);
            if (i * 12 + 12 > c.length) c = Arrays.copyOf(c, c.length * 2);
            int at = i * 12;
            if (n >= cap) {
                // past the cap: merged into the last clump by its moments (rare: debris smoke of a whole raid in one source)
                merge(at, x, y, z, Math.sqrt(sh * sv), e, es, ed * dustR + ew * SmokeGrid.DROP_W, ed * dustG + ew * SmokeGrid.DROP_W,
                        ed * dustB + ew * SmokeGrid.DROP_W);
                return;
            }
            c[at] = x; c[at + 1] = y; c[at + 2] = z; c[at + 3] = ax; c[at + 4] = ay; c[at + 5] = az;
            c[at + 6] = Math.sqrt(Math.max(sh, 1e-3) * Math.max(sv, 1e-3));
            c[at + 7] = e; c[at + 8] = es;
            c[at + 9] = ed * dustR + ew * SmokeGrid.DROP_W; c[at + 10] = ed * dustG + ew * SmokeGrid.DROP_W; c[at + 11] = ed * dustB + ew * SmokeGrid.DROP_W;
            n++;
        }

        private void merge(int at, double x, double y, double z, double s, double e, double es, double r, double g, double b) {
            double e0 = c[at + 7], w = e0 + e;
            double cx = (c[at] * e0 + x * e) / w, cy = (c[at + 1] * e0 + y * e) / w, cz = (c[at + 2] * e0 + z * e) / w;
            double v0 = c[at + 6] * c[at + 6] + sq(c[at] - cx) + sq(c[at + 1] - cy) + sq(c[at + 2] - cz);
            double v1 = s * s + sq(x - cx) + sq(y - cy) + sq(z - cz);
            c[at] = cx; c[at + 1] = cy; c[at + 2] = cz;
            c[at + 6] = Math.sqrt((v0 * e0 + v1 * e) / w);
            c[at + 7] = w; c[at + 8] += es; c[at + 9] += r; c[at + 10] += g; c[at + 11] += b;
        }

        /** Ribbons of the frame this source's strips go to ({@link #strip}); null — none (unit tests capturing clumps only). */
        FarView view;
        SmokeRibbons.Out out;
        private final SmokeRibbons.StripJoint joint = new SmokeRibbons.StripJoint();
        private final FarSprites.End a = new FarSprites.End(), b = new FarSprites.End();

        /**
         * A smoke trail's piece (debris smoke, a spent booster) is a trail, drawn as every trail is: a ribbon
         * ({@code SmokeRibbons.strip}), never a capsule of the volume (one mechanism per phenomenon).
         */
        @Override
        public void strip(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                          double shb, double svb, double sootB, double dustB, float albedoR, float albedoG, float albedoB, double kelvin, double rise,
                          double alongA, double alongB, double ageA, double ageB) {
            if (view == null) return;
            double visA = source.visible(ay, 3 * Math.max(sha, sva)), visB = source.visible(by, 3 * Math.max(shb, svb));
            SmokeRibbons.strip(view, out, ax, ay, az, Math.sqrt(sha * sva), sootA * visA, dustA * visA, bx, by, bz, Math.sqrt(shb * svb),
                    sootB * visB, dustB * visB, albedoR, albedoG, albedoB, 1, alongA, alongB, ageA, ageB, SmokeRibbons.noiseSeed(source.seed()), joint, a, b);
        }

        /**
         * Projected size from eye e: extent over distance (row priority; a ranking, not a physical quantity). A clump spans its
         * half-axes plus 2σ (95 % of a Gaussian's mass); distance to the box, floored at half its size plus a block, so a box
         * around the eye ranks by its size and not as infinitely near.
         */
        double priority(Vec3 eye) {
            if (n == 0) return 0;
            double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE,
                    maxZ = -Double.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                int at = i * 12;
                double r = 2 * c[at + 6] + Math.abs(c[at + 3]) + Math.abs(c[at + 4]) + Math.abs(c[at + 5]);
                minX = Math.min(minX, c[at] - r); maxX = Math.max(maxX, c[at] + r);
                minY = Math.min(minY, c[at + 1] - r); maxY = Math.max(maxY, c[at + 1] + r);
                minZ = Math.min(minZ, c[at + 2] - r); maxZ = Math.max(maxZ, c[at + 2] + r);
            }
            double size = Math.max(maxX - minX, Math.max(maxY - minY, maxZ - minZ));
            double dx = Math.max(Math.max(minX - eye.x, eye.x - maxX), 0), dy = Math.max(Math.max(minY - eye.y, eye.y - maxY), 0),
                    dz = Math.max(Math.max(minZ - eye.z, eye.z - maxZ), 0);
            return size / Math.max(Math.sqrt(dx * dx + dy * dy + dz * dz), 0.5 * size + 1);
        }
    }

    private static final Map<SmokeGrid.Source, Capture> CAPTURES = new IdentityHashMap<>();
    private static final List<Capture> FRAME = new ArrayList<>();
    private static long frameId = -1;
    /** Last frame's rows, capsules, merged sources (sharing rows) and clumps captured (scenario log). */
    static int rows, capsules, shared, clumps, sources;
    static long nanos;

    private MatterRows() {}

    /** The volume available this frame; without it the sources' matter is drawn as ribbons ({@link #ribbons}). */
    public static boolean on() {
        return ua.zentix.incoming.client.fx.smoke.SmokeFrame.volumeOn;
    }

    /**
     * Rows the ribbon fallback plans at most ({@link #ribbons}): 160 capsules, each one ribbon piece and two tube ends, at most
     * 1440 pieces into the ribbon budget, which keeps the most visible of them ({@code SmokeRibbons.Draw.fit}).
     */
    static final int FALLBACK_ROWS = 32;
    /**
     * Rows a whole source takes in the fallback: the volume's ten capsules (five merged a cloud's cap and skirt into one
     * blob twice the cloud's size). A ribbon below the visibility threshold fades out ({@code FarSprites.Ribbons.end}), so a
     * thin cloud's overlapping capsules lose matter the volume would sum.
     */
    static final int FALLBACK_PER_SOURCE = ROWS_PER_SOURCE;
    /** The fallback's fade out once the volume is back, s: a cloud's slot fade ({@code FarBlasts.HERO_FADE}). */
    static final double FALLBACK_FADE = 0.6;
    /** Share of the sources' matter the ribbons draw: 1 while the volume is off, then down to 0 over {@link #FALLBACK_FADE}. */
    static double fallback;
    static long fallbackNanos;

    /** The frame's volume state ({@code SmokeFrame.build}, every view): moves the {@link #fallback} share by the wall time since. */
    public static void volume(boolean on) {
        long now = System.nanoTime();
        double dt = fallbackNanos == 0 ? 0 : Math.min(0.25, (now - fallbackNanos) * 1e-9);
        fallbackNanos = now;
        fallback = fallback(fallback, on, dt);
    }

    /**
     * The fallback share after dt seconds: whole at once while the volume is off (nothing else draws the matter then), fading out
     * over {@link #FALLBACK_FADE} once it is on, while the rows take the rest ({@link #write}): matter rows and clouds' volumes
     * come back as a crossfade, not a swap.
     */
    static double fallback(double share, boolean on, double dt) {
        return on ? Math.max(0, share - dt / FALLBACK_FADE) : 1;
    }

    /**
     * Without the volume (its programs failed, the GPU watch turned it off, its first seconds before it is ready) the frame's
     * sources are the matter rows' capsules ({@link #plan}, at most {@link #FALLBACK_ROWS}) drawn as smoke ribbons, the trails' own
     * mechanism ({@link SmokeRibbons#strip}): each capsule a tube of its σ along its axis with soft tube ends
     * ({@code RibbonNoise} end pieces, as {@code Puffs} lays a lone puff), its soot and its dust at its own colour, at the
     * {@link #fallback} share of its matter. Simpler than the volume (no billows of its own, the ribbon's light), never nothing.
     * Called after the frame's sources were sunk ({@code frame}: their capture frame).
     */
    static void ribbons(FarView view, SmokeRibbons.Out out, long frame) {
        double share = fallback;
        if (!(share > 0) || frame != frameId || ua.zentix.incoming.client.fx.smoke.SmokeFrame.scenarioVolume < 0) return;
        long t0 = System.nanoTime();
        plan(view.camera(), FALLBACK_ROWS, FALLBACK_PER_SOURCE, (index, bins, first, count, floor) -> {
            for (int j = first; j < first + count; j++) {
                Capture c = BIN_SOURCE[j];
                if (c != null) capsule(view, out, bins, j * 12, share, SmokeRibbons.noiseSeed(c.source.seed() + j));
            }
        });
        nanos = System.nanoTime() - t0;
    }

    private static final SmokeRibbons.StripJoint JOINT = new SmokeRibbons.StripJoint();
    private static final FarSprites.End END_A = new FarSprites.End(), END_B = new FarSprites.End();

    /**
     * One capsule at {@code o} of {@code bins} as ribbon pieces at {@code share} of its matter: its segment as one piece (none if
     * shorter than its σ: a sliver across the tube) and a tube end beyond each end of it, along the axis (upright for a point
     * clump), each end holding its matter as drawn ({@code RibbonNoise.endMatter}), so the pieces hold the capsule's whole.
     */
    static void capsule(FarView view, SmokeRibbons.Out out, double[] bins, int o, double share, int seed) {
        double e = bins[o + 7] * share;
        if (!(e > 0)) return;
        double es = bins[o + 8] * share, en = Math.max(e - es, 0), sigma = bins[o + 6];
        float wr = 0.5f, wg = 0.5f, wb = 0.5f;
        if (en > 0) {
            wr = (float) Math.clamp(bins[o + 9] * share / en, 0, 1);
            wg = (float) Math.clamp(bins[o + 10] * share / en, 0, 1);
            wb = (float) Math.clamp(bins[o + 11] * share / en, 0, 1);
        }
        // the capsule's matter in the strip's terms: soot at the volume's extinction, dust (and drops) at the mixture's colour
        double soot = es / ua.zentix.incoming.client.fx.smoke.CloudModel.SOOT_K, dust = en / SmokeGrid.dustK(wr, wg, wb);
        double ax = bins[o + 3], ay = bins[o + 4], az = bins[o + 5], a = Math.sqrt(ax * ax + ay * ay + az * az);
        boolean point = 2 * a < sigma;
        double ux = 0, uy = 1, uz = 0, half = 0;
        if (!point) {
            ux = ax / a;
            uy = ay / a;
            uz = az / a;
            half = a;
        }
        // centre depth across the tube: the matter over the axis it covers, its ends as drawn (two steps settle it, as Puffs.endTau)
        double perSigma = e / (Math.sqrt(2 * Math.PI) * sigma);
        double tau = perSigma / (2 * half + 2 * sigma * Math.sqrt(Math.PI / 2));
        for (int n = 0; n < 2; n++) tau = perSigma / (2 * half + 2 * sigma * ua.zentix.incoming.client.fx.layer.RibbonNoise.endMatter(tau));
        double length = 2 * half + 2 * sigma * ua.zentix.incoming.client.fx.layer.RibbonNoise.endMatter(tau);
        double ls = soot / length, ld = dust / length;
        double cx = bins[o], cy = bins[o + 1], cz = bins[o + 2];
        JOINT.reset();
        end(view, out, cx - ux * half, cy - uy * half, cz - uz * half, -ux, -uy, -uz, sigma, tau, ls, ld, wr, wg, wb, -half, true, seed);
        if (!point) SmokeRibbons.strip(view, out, cx - ux * half, cy - uy * half, cz - uz * half, sigma, ls, ld, cx + ux * half, cy + uy * half,
                cz + uz * half, sigma, ls, ld, wr, wg, wb, 1, -half, half, 0, 0, seed, JOINT, END_A, END_B);
        end(view, out, cx + ux * half, cy + uy * half, cz + uz * half, ux, uy, uz, sigma, tau, ls, ld, wr, wg, wb, half, false, seed);
    }

    /**
     * A tube's end from its node (x, y, z) outward along (ux, uy, uz) in {@code RibbonNoise.END_PIECES} pieces, its matter falling
     * as the Gaussian across: {@code inward} — laid from its outer tip in to the node (the capsule's first end), else from the node out.
     */
    private static void end(FarView view, SmokeRibbons.Out out, double x, double y, double z, double ux, double uy, double uz, double sigma,
                            double tau, double soot, double dust, float wr, float wg, float wb, double along, boolean inward, int seed) {
        int n = ua.zentix.incoming.client.fx.layer.RibbonNoise.END_PIECES;
        for (int m = 1; m <= n; m++) {
            int ka = inward ? n - m + 1 : m - 1, kb = inward ? n - m : m;
            double xa = ua.zentix.incoming.client.fx.layer.RibbonNoise.endAt(ka, tau) * sigma, xb = ua.zentix.incoming.client.fx.layer.RibbonNoise.endAt(kb, tau) * sigma;
            double fa = ua.zentix.incoming.client.fx.layer.RibbonNoise.endShare(ka, tau), fb = ua.zentix.incoming.client.fx.layer.RibbonNoise.endShare(kb, tau);
            double sa = along + (inward ? -xa : xa), sb = along + (inward ? -xb : xb);
            SmokeRibbons.strip(view, out, x + ux * xa, y + uy * xa, z + uz * xa, sigma, soot * fa, dust * fa, x + ux * xb, y + uy * xb, z + uz * xb,
                    sigma, soot * fb, dust * fb, wr, wg, wb, 1, sa, sb, 0, 0, seed, JOINT, END_A, END_B);
        }
    }

    /** The sink for source s this frame (the preparation replays its clumps into it); its strips go to the frame's ribbons. */
    static SmokeGrid.Sink sink(SmokeGrid.Source s, long frame, FarView view, SmokeRibbons.Out out) {
        Capture c = sink(s, frame);
        c.view = view;
        c.out = out;
        return c;
    }

    /** The sink for source s this frame, clumps only. */
    static Capture sink(SmokeGrid.Source s, long frame) {
        if (frame != frameId) {
            frameId = frame;
            FRAME.clear();
            // here, not in write: with the volume off no rows are written, yet sources still pass their strips on
            CAPTURES.values().removeIf(c -> c.source.ended());
        }
        Capture c = CAPTURES.computeIfAbsent(s, Capture::new);
        c.begin();
        FRAME.add(c);
        return c;
    }

    /** World change, replay seek. */
    public static void reset() {
        CAPTURES.clear();
        FRAME.clear();
    }

    private static final double[] BINS = new double[ROWS_PER_SOURCE * PER_ROW * 12];
    private static final Capture[] ORDER = new Capture[4096];
    private static final double[] PRIO = new double[4096];

    /**
     * This frame's matter rows into {@code table} after the volume rows at {@code row} (cloud numbers {@code from} on, at most
     * {@code max}), eye-relative: the number of rows written. While the ribbons still hold a share of the matter ({@link #fallback},
     * the volume's first frames back) the rows take the rest.
     */
    public static int write(Vec3 eye, float[] table, int row, int from, int max) {
        double keep = 1 - fallback;
        return plan(eye, max, ROWS_PER_SOURCE, (index, bins, first, count, floor) ->
                writeRow(table, row + (from + index) * HeroShape.TEXELS * 4, bins, first, count, eye, floor, keep));
    }

    /** Where {@link #plan} puts each row: its index, capsules {@code first}… of {@code bins} ({@link #BIN_SOURCE} their sources), floor. */
    interface Rows {
        void row(int index, double[] bins, int first, int count, double floor);
    }

    /** The source of each capsule in {@link #BINS} as {@link #plan} hands a row over. */
    private static final Capture[] BIN_SOURCE = new Capture[ROWS_PER_SOURCE * PER_ROW];

    /**
     * This frame's captured sources as at most {@code max} rows of capsules into {@code rows}: scattered sources' parts first
     * within their share, then whole sources ({@code perSource} rows each) largest on screen first while the rest can share rows
     * one capsule each. The number of rows.
     */
    static int plan(Vec3 eye, int max, int perSource, Rows rows) {
        long t0 = System.nanoTime();
        int k = 0;
        clumps = 0;
        int scatteredRows = 0, budget = (int) (SCATTERED_ROWS * max), written = 0, caps = 0;
        // scattered sources first, largest on screen first: each part one capsule, five a row in spatial order, within their share
        int s = 0;
        for (Capture c : FRAME) {
            if (c.n == 0 || !c.scattered || s >= ORDER.length) continue;
            clumps += c.n;
            ORDER[s] = c;
            PRIO[s] = c.priority(eye);
            s++;
        }
        sortByPriority(s);
        for (int i = 0; i < s; i++) {
            Capture c = ORDER[i];
            int room = (budget - scatteredRows) * PER_ROW;
            if (room <= 0) break;
            if (PARTS.length < c.parts * 12) PARTS = new double[Math.max(c.parts * 12, 2 * PARTS.length)];
            if (PACK.length < c.parts) PACK = new long[Math.max(c.parts, 2 * PACK.length)];
            for (int j = 0; j < c.parts; j++) bin(c, c.partFrom[j], c.partTo(j), 1, PARTS, j * 12);
            int take = c.parts;
            if (take > room) {
                // past the share, the parts nearest the eye (distance in float bits keeps the order)
                for (int j = 0; j < c.parts; j++) {
                    double d = Math.sqrt(sq(PARTS[j * 12] - eye.x) + sq(PARTS[j * 12 + 1] - eye.y) + sq(PARTS[j * 12 + 2] - eye.z));
                    PACK[j] = (long) Float.floatToIntBits((float) d) << 20 | j;
                }
                Arrays.sort(PACK, 0, c.parts);
                take = room;
            } else {
                for (int j = 0; j < c.parts; j++) PACK[j] = j;
            }
            for (int j = 0; j < take; j++) {
                int q = (int) (PACK[j] & 0xFFFFF);
                PACK[j] = morton(PARTS[q * 12], PARTS[q * 12 + 2]) << 20 | q;
            }
            Arrays.sort(PACK, 0, take);
            int need = (take + PER_ROW - 1) / PER_ROW;
            for (int r = 0; r < need; r++) {
                int nr = Math.min(PER_ROW, take - r * PER_ROW);
                for (int j = 0; j < nr; j++) {
                    System.arraycopy(PARTS, (int) (PACK[r * PER_ROW + j] & 0xFFFFF) * 12, BINS, j * 12, 12);
                    BIN_SOURCE[j] = c;
                }
                rows.row(written, BINS, 0, nr, c.source.floor());
                written++;
                caps += nr;
            }
            scatteredRows += need;
        }
        Arrays.fill(ORDER, 0, s, null);
        for (Capture c : FRAME) {
            if (c.n == 0 || c.scattered || k >= ORDER.length) continue;
            clumps += c.n;
            ORDER[k] = c;
            PRIO[k] = c.priority(eye);
            k++;
        }
        sources = k + s;
        sortByPriority(k);
        int merged = 0;
        // full sources while the rest can still share rows one capsule each
        int i = 0;
        for (; i < k; i++) {
            int left = k - i - 1, rowsLeft = max - written;
            int need = perSource + (left + PER_ROW - 1) / PER_ROW;
            if (need > rowsLeft) break;
            Capture c = ORDER[i];
            // always its two rows' bins, however few clumps: a bin count following the clumps (min(10, n)) regrouped the whole
            // source when n crossed it (a water strike's last jets landing: 10 bins to 8, a ray's transmittance 0.27 in a frame)
            int bins = perSource * PER_ROW;
            bin(c, bins, BINS);
            Arrays.fill(BIN_SOURCE, c);
            for (int r = 0; r * PER_ROW < bins; r++) {
                int nr = Math.min(PER_ROW, bins - r * PER_ROW);
                rows.row(written, BINS, r * PER_ROW, nr, c.source.floor());
                written++;
                caps += nr;
            }
        }
        // the rest: one capsule each, PER_ROW to a row (the far, small sources merged)
        while (i < k && written < max) {
            int nr = Math.min(PER_ROW, k - i);
            double floor = Double.POSITIVE_INFINITY;
            for (int j = 0; j < nr; j++) {
                bin(ORDER[i + j], 1, BINS, j * 12);
                BIN_SOURCE[j] = ORDER[i + j];
                floor = Math.min(floor, ORDER[i + j].source.floor());
            }
            rows.row(written, BINS, 0, nr, floor);
            written++;
            caps += nr;
            merged += nr;
            i += nr;
        }
        Arrays.fill(ORDER, 0, k, null);
        Arrays.fill(BIN_SOURCE, null);
        MatterRows.rows = written;
        capsules = caps;
        shared = merged;
        nanos = System.nanoTime() - t0;
        return written;
    }

    private static double[] PARTS = new double[64 * 12];
    private static long[] PACK = new long[64];

    /** ORDER and PRIO's first k, largest on screen first (insertion by priority: a few hundred sources at most). */
    private static void sortByPriority(int k) {
        for (int i = 1; i < k; i++) {
            Capture c = ORDER[i];
            double p = PRIO[i];
            int j = i - 1;
            while (j >= 0 && PRIO[j] < p) { ORDER[j + 1] = ORDER[j]; PRIO[j + 1] = PRIO[j]; j--; }
            ORDER[j + 1] = c;
            PRIO[j + 1] = p;
        }
    }

    /** Z-order key of the {@link #PACK_CELL} cell over (x, z), 40 bits: parts near each other share rows. */
    static long morton(double x, double z) {
        long a = Math.floorMod((long) Math.floor(x / PACK_CELL), 1L << 20), b = Math.floorMod((long) Math.floor(z / PACK_CELL), 1L << 20);
        long key = 0;
        for (int i = 0; i < 20; i++) key |= (a >> i & 1) << 2 * i | (b >> i & 1) << 2 * i + 1;
        return key;
    }

    private static void bin(Capture c, int bins, double[] out) {
        bin(c, 0, c.n, bins, out, 0);
    }

    static void bin(Capture c, int bins, double[] out, int at) {
        bin(c, 0, c.n, bins, out, at);
    }

    /**
     * Source c's clumps {@code from} to {@code to} (all of them, or one part of a scattered source) in {@code bins} bins at equal
     * shares of extinction in emission order, each moment-matched to a capsule
     * into {@code out} at {@code at}: centre; half-axis along the principal direction of the bin's second moment; σ the mean of
     * the two across; extinction, soot extinction and colour sums. A clump across a share's boundary is split there by its
     * extinction, so the bins move with the matter: whole clumps jumped from one bin to the next as shares shifted (a water
     * strike's mist ring regrouped with its landing jets: up to 29 % of the near optical depth in one frame,
     * {@code WaterMatterSwitchTest}).
     */
    static void bin(Capture c, int from, int to, int bins, double[] out, int at) {
        double total = 0;
        for (int i = from; i < to; i++) total += c.c[i * 12 + 7];
        double per = total / bins, used = 0;
        int i = from;
        for (int b = 0; b < bins; b++) {
            boolean last = b == bins - 1;
            double room = per;
            double w = 0, sx = 0, sy = 0, sz = 0, es = 0, cr = 0, cg = 0, cb = 0;
            double xx = 0, yy = 0, zz = 0, xy = 0, xz = 0, yz = 0, iso = 0;
            // the bin's share of the extinction, the clump at its boundary split there (used: what earlier bins took of clump i)
            while (i < to && (last || room > 0)) {
                int q = i * 12;
                double whole = c.c[q + 7], left = whole - used, e = last ? left : Math.min(left, room);
                double f = whole > 0 ? e / whole : 0;
                w += e; sx += e * c.c[q]; sy += e * c.c[q + 1]; sz += e * c.c[q + 2];
                double ax = c.c[q + 3], ay = c.c[q + 4], az = c.c[q + 5], s2 = c.c[q + 6] * c.c[q + 6];
                // second moment of a clump about the origin: centre² + σ² (isotropic) + a uniform segment's a²/3 along it
                xx += e * (c.c[q] * c.c[q] + ax * ax / 3); yy += e * (c.c[q + 1] * c.c[q + 1] + ay * ay / 3); zz += e * (c.c[q + 2] * c.c[q + 2] + az * az / 3);
                xy += e * (c.c[q] * c.c[q + 1] + ax * ay / 3); xz += e * (c.c[q] * c.c[q + 2] + ax * az / 3); yz += e * (c.c[q + 1] * c.c[q + 2] + ay * az / 3);
                iso += e * s2;
                es += f * c.c[q + 8]; cr += f * c.c[q + 9]; cg += f * c.c[q + 10]; cb += f * c.c[q + 11];
                room -= e;
                used += e;
                if (last || e >= left) {
                    i++;
                    used = 0;
                }
            }
            int o = at + b * 12;
            if (!(w > 0)) {
                Arrays.fill(out, o, o + 12, 0);
                continue;
            }
            double mx = sx / w, my = sy / w, mz = sz / w;
            double cxx = xx / w - mx * mx, cyy = yy / w - my * my, czz = zz / w - mz * mz;
            double cxy = xy / w - mx * my, cxz = xz / w - mx * mz, cyz = yz / w - my * mz, s2 = iso / w;
            // principal direction by power iteration on the centres' spread (the isotropic σ² adds to every axis alike)
            double vx = 1, vy = 1, vz = 1;
            if (cxx + cyy + czz > 1e-6) {
                vx = cxx + 0.1; vy = cyy + 0.2; vz = czz + 0.3;
                for (int it = 0; it < 12; it++) {
                    double nx = cxx * vx + cxy * vy + cxz * vz, ny = cxy * vx + cyy * vy + cyz * vz, nz = cxz * vx + cyz * vy + czz * vz;
                    double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
                    if (!(len > 1e-12)) break;
                    vx = nx / len; vy = ny / len; vz = nz / len;
                }
            }
            double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
            vx /= vl; vy /= vl; vz /= vl;
            double l1 = cxx * vx * vx + cyy * vy * vy + czz * vz * vz + 2 * (cxy * vx * vy + cxz * vx * vz + cyz * vy * vz);
            double rest = Math.max(cxx + cyy + czz - l1, 0) / 2;
            // across: the clumps' σ² and the centres' spread across the axis; along: a uniform segment of half-length a (a²/3)
            double sigma = Math.sqrt(s2 + rest);
            double a = Math.sqrt(3 * Math.max(l1 - rest, 0));
            out[o] = mx; out[o + 1] = my; out[o + 2] = mz;
            out[o + 3] = vx * a; out[o + 4] = vy * a; out[o + 5] = vz * a;
            out[o + 6] = Math.max(sigma, 0.25); out[o + 7] = w; out[o + 8] = es; out[o + 9] = cr; out[o + 10] = cg; out[o + 11] = cb;
        }
    }

    /**
     * One matter row (kind 1, layout in {@code hero.glsl}): capsules {@code first}…{@code first + count − 1} of {@code bins},
     * eye-relative, with the peak extinction of each (the capsule's integral 2πσ²·2a + (2π)^{3/2}σ³ holds its extinction). Its
     * bounds end at world height {@code floor} ({@link SmokeGrid.Source#floor}; a shared row: its sources' lowest): the ray
     * marches matter only inside them.
     */
    static void writeRow(float[] table, int at, double[] bins, int first, int count, Vec3 eye, double floor) {
        writeRow(table, at, bins, first, count, eye, floor, 1);
    }

    /** As {@link #writeRow(float[], int, double[], int, int, Vec3, double)} at {@code keep} of the capsules' matter. */
    static void writeRow(float[] table, int at, double[] bins, int first, int count, Vec3 eye, double floor, double keep) {
        Arrays.fill(table, at, at + HeroShape.TEXELS * 4, 0f);
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE,
                maxZ = -Double.MAX_VALUE;
        double w = 0, es = 0, cr = 0, cg = 0, cb = 0, size = 0;
        for (int j = 0; j < count; j++) {
            int o = (first + j) * 12;
            double e = bins[o + 7] * keep;
            if (!(e > 0)) continue;
            double s = bins[o + 6], ax = bins[o + 3], ay = bins[o + 4], az = bins[o + 5], a = Math.sqrt(ax * ax + ay * ay + az * az);
            double peak = e / (2 * Math.PI * s * s * 2 * a + Math.pow(2 * Math.PI, 1.5) * s * s * s);
            double x = bins[o] - eye.x, y = bins[o + 1] - eye.y, z = bins[o + 2] - eye.z;
            int ta = at + CAPSULE_TEXELS[2 * j] * 4, tb = at + CAPSULE_TEXELS[2 * j + 1] * 4;
            table[ta] = (float) x; table[ta + 1] = (float) y; table[ta + 2] = (float) z; table[ta + 3] = (float) s;
            table[tb] = (float) ax; table[tb + 1] = (float) ay; table[tb + 2] = (float) az; table[tb + 3] = (float) peak;
            double r = reach(peak, s);
            minX = Math.min(minX, x - Math.abs(ax) - r); maxX = Math.max(maxX, x + Math.abs(ax) + r);
            minY = Math.min(minY, y - Math.abs(ay) - r); maxY = Math.max(maxY, y + Math.abs(ay) + r);
            minZ = Math.min(minZ, z - Math.abs(az) - r); maxZ = Math.max(maxZ, z + Math.abs(az) + r);
            w += e; es += bins[o + 8] * keep; cr += bins[o + 9] * keep; cg += bins[o + 10] * keep; cb += bins[o + 11] * keep;
            size = Math.max(size, s + a);
        }
        if (!(w > 0)) return;
        minY = Math.max(minY, floor - eye.y);
        if (!(minY < maxY)) {
            Arrays.fill(table, at, at + HeroShape.TEXELS * 4, 0f);
            return;
        }
        double dust = Math.max(w - es, 1e-9);
        // 7: dust (and drop) albedo ω' of the non-soot matter, the row's weight
        table[at + 28] = (float) (cr / dust); table[at + 29] = (float) (cg / dust); table[at + 30] = (float) (cb / dust); table[at + 31] = 1f;
        // 9: soot share of the extinction, size (light sample spacing), 0, 0
        table[at + 36] = (float) (es / w); table[at + 37] = (float) size;
        // 10, 11: bounds, kind 1 (matter row) in 10.w
        table[at + 40] = (float) minX; table[at + 41] = (float) minY; table[at + 42] = (float) minZ; table[at + 43] = 1f;
        table[at + 44] = (float) maxX; table[at + 45] = (float) maxY; table[at + 46] = (float) maxZ;
        // 14.z: the glow's smoke share (none glows: fire light reaches matter through SmokeBalls)
        table[at + 58] = 1f;
        // 15: one column box over the bounds (HeroTiles), no low part
        table[at + 60] = (float) (0.5 * (minX + maxX)); table[at + 61] = (float) minY; table[at + 62] = (float) (0.5 * (minZ + maxZ));
        table[at + 63] = (float) (0.5 * Math.max(maxX - minX, maxZ - minZ));
    }

    /** Scenario log. */
    public static String describe() {
        return String.format(java.util.Locale.ROOT, "matter sources %d clumps %d rows %d capsules %d shared %d cpu %.2f ms", sources, clumps, rows,
                capsules, shared, nanos * 1e-6);
    }

    /**
     * A capsule's visible reach around its segment, m: where its optical depth across falls to 0.01 (τ across a Gaussian line
     * √(2π)σ·peak), between 1.5σ and 3σ; a faint plume's 3σ box listed screen tiles of clear air ({@code HeroTiles}).
     */
    public static double reach(double peak, double sigma) {
        double tau = Math.sqrt(2 * Math.PI) * sigma * peak;
        double k = tau > 0.01 ? Math.sqrt(2 * Math.log(tau / 0.01)) : 0;
        return sigma * Math.clamp(k, 1.5, 3);
    }

    static double sq(double v) {
        return v * v;
    }
}
