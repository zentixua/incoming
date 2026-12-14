package ua.zentix.incoming.client.fx.grid;

import java.util.HashMap;
import java.util.Map;
import ua.zentix.incoming.client.fx.probe.Guide;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.ProbeSeeds;

/**
 * One strike's sources into the matter grid ({@code docs/design/smoke-options.md} section 3, "Sources"): the cloud model's
 * matter at its rates and places from t = 0. The model's clumps at each step ({@code ProbeSeeds.sample}, the matter the
 * young cloud draws) are compared by identity with the previous step's: a clump's growth in any bin is emitted at the
 * clump's place and spread. The model only creates matter here; moving, mixing, settling and thinning are the grid's
 * own laws, so nothing is emitted twice and nothing is drawn by a second method. Pure function of the model and the age.
 */
public final class StrikeSource {
    final CloudModel m;
    final ProbeSeeds.Look look;
    final double x0, y0, z0, floorRel;
    final Object[] paths = new Object[2];
    Map<Integer, float[]> last = new HashMap<>();
    /** The model's largest matter so far per bin: growth beyond it is emitted (its thinning is not taken back). */
    final double[] lastTotal = new double[MatterGrid.BINS];
    /** Extinction emitted so far per bin, m^2. */
    public final double[] emitted = new double[MatterGrid.BINS];

    public StrikeSource(CloudModel m, ProbeSeeds.Look look, double x0, double y0, double z0, double floorRel) {
        this.m = m;
        this.look = look;
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        this.floorRel = floorRel;
    }

    /** Where emitted matter goes: a Gaussian of extinction e[bin] (m^2) at (cx, cy, cz) with deviations sh (x, z), sv (y). */
    public interface Sink {
        void deposit(double cx, double cy, double cz, double sh, double sv, double[] e);
    }

    /** Emits what the model created between the last call and cloud age {@code t} (the first call emits everything at t). */
    public void emit(Sink g, double t) {
        if (t > ProbeSeeds.end(m) + 1e-9) return;
        float[] rows = ProbeSeeds.sample(m, t, look, floorRel, paths);
        Map<Integer, float[]> now = new HashMap<>();
        // per bin: the model's net growth since the last call, laid where its clumps grew (matter that only moves between
        // clumps is the grid's to move, never emitted again)
        double[] total = new double[MatterGrid.BINS], grown = new double[MatterGrid.BINS];
        for (int o = 0; o < rows.length; o += Guide.FIELDS) {
            int key = (int) rows[o + Guide.KEY];
            now.put(key, java.util.Arrays.copyOfRange(rows, o, o + Guide.FIELDS));
            float[] p = last.get(key);
            for (int s = 0; s < MatterGrid.BINS; s++) {
                total[s] += rows[o + Guide.GSOOT + s];
                grown[s] += Math.max(0, rows[o + Guide.GSOOT + s] - (p == null ? 0 : p[Guide.GSOOT + s]));
            }
        }
        double[] scale = new double[MatterGrid.BINS];
        for (int s = 0; s < MatterGrid.BINS; s++) scale[s] = grown[s] > 0 ? Math.max(0, total[s] - lastTotal[s]) / grown[s] : 0;
        double[] e = new double[MatterGrid.BINS];
        for (float[] r : now.values().stream().sorted((a, b) -> Float.compare(a[Guide.KEY], b[Guide.KEY])).toList()) {
            float[] p = last.get((int) r[Guide.KEY]);
            boolean grew = false;
            for (int s = 0; s < MatterGrid.BINS; s++) {
                e[s] = scale[s] * Math.max(0, r[Guide.GSOOT + s] - (p == null ? 0 : p[Guide.GSOOT + s]));
                grew |= e[s] > 0;
            }
            if (!grew) continue;
            g.deposit(x0 + r[Guide.GX], y0 + r[Guide.GY], z0 + r[Guide.GZ], r[Guide.GSH], r[Guide.GSV], e);
            for (int s = 0; s < MatterGrid.BINS; s++) emitted[s] += e[s];
        }
        for (int s = 0; s < MatterGrid.BINS; s++) lastTotal[s] = Math.max(lastTotal[s], total[s]);
        last = now;
    }

    /** The model's own matter at age t (its clumps' extinction per bin), m^2. */
    public static double[] modelTotal(CloudModel m, ProbeSeeds.Look look, double t, double floorRel) {
        float[] rows = ProbeSeeds.sample(m, t, look, floorRel);
        double[] out = new double[MatterGrid.BINS];
        for (int o = 0; o < rows.length; o += Guide.FIELDS) for (int s = 0; s < MatterGrid.BINS; s++) out[s] += rows[o + Guide.GSOOT + s];
        return out;
    }
}
