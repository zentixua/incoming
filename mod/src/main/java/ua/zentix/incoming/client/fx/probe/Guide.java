package ua.zentix.incoming.client.fx.probe;

import java.util.Arrays;

/**
 * A strike's young phase in the ledger ({@code docs/design/smoke-matter.md} section 4, "Guided phase"): while its cloud
 * still rises, the ledger's puffs are the producing model's own clumps (cap layers, stem, wave dust, skirt), sampled from
 * the blast by {@link #step} and interpolated between samples by clump identity. A sample is a pure function of the
 * model and the age, so the guided state is observer-independent and re-integrates bit-identically; after {@link #end}
 * the puffs are free and follow the ledger's laws. Samples are appended by the client thread and read by the worker (the
 * array is republished whole). Minecraft-free.
 */
public final class Guide {
    /** Longest sample spacing, s of cloud age. */
    public static final double SAMPLE = 2;
    /** Shortest sample spacing, s: the first seconds' cloud is small and fast (a 0.1 s step follows the ball's rise). */
    public static final double FIRST = 0.1;

    /**
     * Spacing after a sample at cloud age {@code age}, s: a quarter of the age between {@link #FIRST} and {@link #SAMPLE}
     * (the cloud's motion slows as it ages: positions interpolate linearly between samples).
     */
    public static double step(double age) {
        return Math.clamp(0.25 * age, FIRST, SAMPLE);
    }
    /** Floats per clump in a sample: identity, place relative to the blast point, spreads, extinction per bin (m^2), rise. */
    public static final int FIELDS = 10;
    public static final int KEY = 0, GX = 1, GY = 2, GZ = 3, GSH = 4, GSV = 5, GSOOT = 6, GFINE = 7, GCOARSE = 8, GRISE = 9;

    /** One sample: cloud age, s, its clumps sorted by identity and its thermal ({@link FlowField}; null: none). */
    record Sample(double age, float[] rows, float[] thermal) {
        int count() {
            return rows.length / FIELDS;
        }
    }

    /** The blast point (world), and the guided ages, s of cloud age: from the seed to the free puffs. */
    public final double x0, y0, z0, start, end;
    /**
     * The young cloud's thinning laws (cap end, depth, life, then ground end, depth, life: {@code CloudModel.shown}), which
     * its freed puffs keep; null: no thinning. Clumps whose key is at least {@link #groundKey} are ground dust, below
     * {@link #capKey} the cap's layers.
     */
    public final double[] thinning;
    public final double groundKey, capKey;
    /** The young cloud's centre height every {@link #RISE_STEP} s of cloud age from 0, m; null: freed puffs keep their own rise law. */
    public final double[] heights;
    /** Spacing of {@link #heights}, s. */
    public static final double RISE_STEP = 2;
    private volatile Sample[] samples = new Sample[0];
    /** One clump's fields while it is written ({@link #at}: one reader, the ledger's owner). */
    private final double[] scratch = new double[FIELDS];

    public Guide(double x0, double y0, double z0, double start, double end) {
        this(x0, y0, z0, start, end, null, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, null);
    }

    public Guide(double x0, double y0, double z0, double start, double end, double[] thinning, double groundKey, double capKey, double[] heights) {
        this.thinning = thinning;
        this.groundKey = groundKey;
        this.capKey = capKey;
        this.heights = heights;
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        this.start = start;
        this.end = Math.max(start, end);
    }

    /** The young cloud's rise speed at cloud age {@code t}, m/s (the slope of {@link #heights}; 0 past its end). */
    public double rise(double t) {
        int i = (int) Math.floor(t / RISE_STEP);
        if (heights == null || i < 0 || i + 1 >= heights.length) return 0;
        return (heights[i + 1] - heights[i]) / RISE_STEP;
    }

    /** Appends the sample at {@code age} (after every earlier one); its rows sorted by {@link #KEY}. */
    public void add(double age, float[] rows) {
        add(age, rows, null);
    }

    /**
     * Appends the sample at {@code age} with its thermal ({@link FlowField#FIELDS}): with thermals the cloud's own clumps (cap
     * and stem, keys under {@link #groundKey}) are not the ledger's puffs; their matter is, moved by the thermal's flow
     * ({@link #flows}).
     */
    public synchronized void add(double age, float[] rows, float[] thermal) {
        Sample[] s = samples;
        if (s.length > 0 && !(age > s[s.length - 1].age)) throw new IllegalArgumentException("samples go forward: " + age);
        Sample[] next = Arrays.copyOf(s, s.length + 1);
        next[s.length] = new Sample(age, rows, thermal);
        samples = next;
    }

    /** Age of the next sample due: {@link #start}, then by {@link #step}, the last at {@link #end}; NaN when complete. */
    public double nextAge() {
        Sample[] s = samples;
        if (s.length == 0) return start;
        double last = s[s.length - 1].age;
        if (last >= end) return Double.NaN;
        return Math.min(end, last + step(last));
    }

    /** Whether the state at {@code age} can be built (a sample at or after it, or the last one at {@link #end}). */
    public boolean has(double age) {
        Sample[] s = samples;
        return s.length > 0 && (s[s.length - 1].age >= Math.min(age, end));
    }

    public boolean complete() {
        return Double.isNaN(nextAge());
    }

    public int samples() {
        return samples.length;
    }

    /** Age of sample {@code i}, s. */
    public double age(int i) {
        return samples[i].age;
    }

    /**
     * The puffs at cloud {@code age} (needs {@link #has}) into {@code out} as ledger rows ({@link PuffLedger#STRIDE}), from
     * row 0; returns the row count. Between two samples a clump in both moves linearly; one only in the earlier fades out
     * and one only in the later fades in (extinction linear in time, so nothing pops). Dust of a clump with coarse
     * extinction becomes two rows: fine (light) and coarse (heavy).
     */
    public int at(double age, double[][] out) {
        Sample[] s = samples;
        flowRows = s.length > 0 && s[0].thermal != null;
        // the interval that ends at or after age: a step at a sample's age reads the same rows (and growth) whether or not
        // a later sample exists yet, so a waiting worker publishes what a re-integration would
        int j = 0;
        while (j < s.length - 1 && s[j].age < age) j++;
        if (j == 0) return write(s[0], null, 0, out);
        Sample a = s[j - 1], b = s[j];
        return write(a, b, Math.clamp((age - a.age) / (b.age - a.age), 0, 1), out);
    }

    /** Whether {@link #at} leaves out the cloud's own clumps (their matter moves by the flow). */
    private boolean flowRows;

    /** Whether this guide's cloud matter moves by its thermal's flow ({@link FlowField}): its samples carry thermals. */
    public boolean flows() {
        Sample[] s = samples;
        return s.length > 0 && s[0].thermal != null && groundKey > Double.NEGATIVE_INFINITY;
    }

    /** The thermal at cloud {@code age} into {@code out} ({@link FlowField#FIELDS}), linear between samples (needs {@link #has}). */
    public void thermal(double age, double[] out) {
        Sample[] s = samples;
        int j = 0;
        while (j < s.length - 1 && s[j].age < age) j++;
        Sample a = j == 0 ? s[0] : s[j - 1], b = s[j];
        double f = j == 0 || b.age <= a.age ? 0 : Math.clamp((age - a.age) / (b.age - a.age), 0, 1);
        for (int k = 0; k < FlowField.FIELDS; k++) out[k] = a.thermal[k] + (b.thermal[k] - a.thermal[k]) * f;
    }

    /**
     * The cloud's own matter at cloud {@code age} (cap and stem clumps, keys under {@link #groundKey}), m^2 of extinction:
     * soot, fine dust, coarse dust into {@code out}; linear between samples, as {@link #at} moves it.
     */
    public void matter(double age, double[] out) {
        Sample[] s = samples;
        int j = 0;
        while (j < s.length - 1 && s[j].age < age) j++;
        Sample a = j == 0 ? s[0] : s[j - 1], b = s[j];
        double f = j == 0 || b.age <= a.age ? 0 : Math.clamp((age - a.age) / (b.age - a.age), 0, 1);
        out[0] = out[1] = out[2] = 0;
        for (Sample q : new Sample[] {a, b}) {
            double w = q == a ? 1 - f : f;
            if (w == 0 || (q == b && a == b)) continue;
            for (int i = 0; i < q.count(); i++) {
                int o = i * FIELDS;
                if (q.rows[o + KEY] >= groundKey) continue;
                out[0] += w * q.rows[o + GSOOT];
                out[1] += w * q.rows[o + GFINE];
                out[2] += w * q.rows[o + GCOARSE];
            }
        }
    }

    private int write(Sample a, Sample b, double f, double[][] out) {
        int n = 0, ia = 0, ib = 0, na = a.count(), nb = b == null ? 0 : b.count();
        while (ia < na || ib < nb) {
            float ka = ia < na ? a.rows[ia * FIELDS + KEY] : Float.MAX_VALUE, kb = ib < nb ? b.rows[ib * FIELDS + KEY] : Float.MAX_VALUE;
            double dt = b == null ? 0 : b.age - a.age;
            if (b != null && ka == kb) n = put(a.rows, ia++ * FIELDS, b.rows, ib++ * FIELDS, f, 1, dt, out, n);
            else if (ka < kb) n = put(a.rows, ia++ * FIELDS, null, 0, 0, 1 - f, 0, out, n);
            else n = put(b.rows, ib++ * FIELDS, null, 0, 0, f, 0, out, n);
        }
        return n;
    }

    /**
     * Clump {@code pa} (moved toward {@code pb} by {@code f} when given, its sigma growth over the {@code dt} s between
     * them), extinction times {@code w}, as one or two rows; none when it carries nothing.
     */
    private int put(float[] ra, int pa, float[] rb, int pb, double f, double w, double dt, double[][] out, int n) {
        double[] v = scratch;
        for (int k = 1; k < FIELDS; k++) v[k] = rb == null ? ra[pa + k] : ra[pa + k] + (rb[pb + k] - ra[pa + k]) * f;
        double gh = rb == null || dt <= 0 ? PuffLedger.GROW_H : Math.max(0, (rb[pb + GSH] - ra[pa + GSH]) / dt);
        double gv = rb == null || dt <= 0 ? PuffLedger.GROW_V : Math.max(0, (rb[pb + GSV] - ra[pa + GSV]) / dt);
        double soot = v[GSOOT] * w, fine = v[GFINE] * w, coarse = v[GCOARSE] * w;
        double key = ra[pa + KEY];
        if (flowRows && key < groundKey) return n;
        if (soot + fine > 0) n = row(out, n, v, soot, fine, 0, false, gh, gv, key);
        if (coarse > 0) n = row(out, n, v, 0, 0, coarse, true, gh, gv, key + 0.5);
        return n;
    }

    private int row(double[][] out, int n, double[] v, double soot, double fine, double coarse, boolean heavy, double gh, double gv, double key) {
        double[] r = out[0];
        if ((n + 1) * PuffLedger.STRIDE > r.length) r = out[0] = Arrays.copyOf(r, Math.max(r.length * 2, (n + 1) * PuffLedger.STRIDE));
        int o = n * PuffLedger.STRIDE;
        Arrays.fill(r, o, o + PuffLedger.STRIDE, 0);
        r[o + PuffLedger.X] = x0 + v[GX];
        r[o + PuffLedger.Y] = y0 + v[GY];
        r[o + PuffLedger.Z] = z0 + v[GZ];
        r[o + PuffLedger.SH] = Math.max(0.25, v[GSH]);
        r[o + PuffLedger.SV] = Math.max(0.25, v[GSV]);
        r[o + PuffLedger.SOOT] = soot;
        r[o + PuffLedger.FINE] = fine;
        r[o + PuffLedger.COARSE] = coarse;
        r[o + PuffLedger.RISE] = heavy ? 0 : v[GRISE];
        r[o + PuffLedger.VY] = heavy ? 0 : v[GRISE];
        r[o + PuffLedger.HEAVY] = heavy ? 1 : 0;
        r[o + PuffLedger.GH] = gh;
        r[o + PuffLedger.GV] = gv;
        r[o + PuffLedger.NOISE] = PuffLedger.phase(key, x0, z0);
        r[o + PuffLedger.KIND] = key >= groundKey ? PuffLedger.GROUND : key < capKey ? PuffLedger.CAP : PuffLedger.CLOUD;
        return n + 1;
    }
}
