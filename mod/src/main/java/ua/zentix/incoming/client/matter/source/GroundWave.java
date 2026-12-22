package ua.zentix.incoming.client.matter.source;

import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.nuclear.model.BlastLitter;
import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.model.ChemicalFront;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.nuclear.model.HobBlast;
import ua.zentix.incoming.nuclear.model.WaterModel;
import ua.zentix.incoming.util.StandardAtmosphere;

import java.util.function.DoublePredicate;
import java.util.function.DoubleUnaryOperator;

/**
 * Dust the blast wave's wind lifts from the ground, by distance and by kind of ground: straight between nodes of distance, so its total
 * over uniform ground is exact ({@link #total}). The mass is {@link DustModel}'s (Gaj and Small's entrainment, Kuhl's layer).
 * <p>
 * The wind lifts dust only where the wave passes over open ground. The engine gives a column of ground its dust on the first surface
 * under open sky and nowhere else, so nothing rises inside a closed house; smoke and dust still blow in through an opening with the air.
 * No push goes with it: behind a conventional front the air moves by about a decimetre and returns, below any grid cell.
 *
 * @param r        nodes, m from the point under the burst, rising
 * @param arrival  front's arrival, s
 * @param duration how long the wind lifts dust there, s ({@link DustModel#lifted} of the share of it)
 * @param top      top of the layer it leaves, m ({@link DustModel#waveTop})
 * @param fine     by {@link Ground} ordinal and node: fine dust, m² per m² of ground
 * @param coarse   coarse dust
 * @param mist     snow powder
 * @param heat     buoyancy of ground heated by a nuclear flash, m³/s² (m⁴/s² per m²), given off evenly over {@link DustModel#RISE_S}
 */
public record GroundWave(double[] r, double[] arrival, double[] duration, double[] top, double[][] fine, double[][] coarse, double[][] mist,
                         double[] heat) {
    static final int NODES = 48;
    /** No wave weaker than this lifts seen dust, psi: the search for its reach starts here. */
    private static final double WEAKEST_PSI = 0.1;
    /**
     * Share of the entrainment law's dust a conventional wave leaves in the air (est.). The law is held to winds of a second and more; behind a
     * conventional front they last hundredths of one, and most of what they stir falls back. Whole, it gave ten times the dust of the burst
     * itself, a bright floor that footage of strikes on sand does not show: there the main mass is the burst's.
     */
    private static final double SHORT = 0.2;
    /** Inner edge of the wave's dust, m, and the surface overpressure below which the wind behind the front no longer entrains soil, psi (est.). */
    private static final double INNER = 0.1, OUTER_PSI = 0.3;

    /** Spray of a nuclear wave's wind over water, 1/m where it stands as a wall: one sees 60 m in it (est.). */
    private static final double SPRAY = 3.912 / 60;
    /** Buoyancy of heated ground over the square of the layer height it gives, 1/s³. */
    private static final double KINEMATIC = Grains.G / StandardAtmosphere.T0 * DustModel.LAPSE / (2 * (1 + 2 * DustModel.ENTRAIN));
    private static final DustModel.Column NO_SOIL = new DustModel.Column(1, 0, 0, 1, 0, 0, 0, 0, 0, 1);

    /** Wave of {@code tnt} kg TNT at {@code hob} m above the ground, from {@code inner} m (the crater's edge) out. */
    static GroundWave chemical(double tnt, double hob, double inner) {
        double kt = CloudModel.equivalentKt(tnt), outer = HobBlast.rangeFor(OUTER_PSI, hob, kt);
        double ball = Burst.BALL_R * Math.cbrt(tnt);
        ChemicalFront front = ChemicalFront.cached(tnt, hob <= ball);
        return build(hob, kt, Math.max(inner, INNER), outer, (g, r) -> {
            if (g.surface == null) return null;
            DustModel.Column c = DustModel.chemical(r, hob, kt, ball, g.surface);
            if (g != Ground.TURF) return new Node(SHORT * c.mass(), c);
            // grass gives a little of the soil it held, by how hard the front tears it
            double tears = BlastLitter.tearing(front, r, hob);
            double torn = tears > 0 ? tears * Math.min(Ground.TORN, DustModel.chemical(r, hob, kt, ball, DustModel.Surface.FIELD).mass()) : 0;
            return new Node(torn, c);
        });
    }

    /** Wave of a nuclear burst of {@code kt} kilotons in air of visibility {@code visibilityM}, out to where its dust is seen. */
    static GroundWave nuclear(double kt, double hob, boolean surfaceBurst, double visibilityM, double inner) {
        return build(hob, kt, Math.max(inner, 1), reach(kt, hob, surfaceBurst, visibilityM), (g, r) -> {
            if (g == Ground.WATER) {
                double wind = BlastModel.windSpeed(HobBlast.psi(r, hob, kt) * BlastModel.KPA_PER_PSI) * Math.sqrt(HobBlast.alongGround(r, hob, kt));
                return new Node(SPRAY * WaterModel.spray(wind) * WaterModel.sprayHeight(wind), NO_SOIL);
            }
            DustModel.Surface s = g.nuclear();
            if (s == null) return null;
            DustModel.Column c = DustModel.column(r, hob, kt, surfaceBurst, visibilityM, s);
            return new Node(c.mass(), c);
        });
    }

    /**
     * Farthest distance at which the dust over sand or a town is seen, m. Searched from outside in: under an air burst the wind blows down,
     * not along the ground, so the middle may give no dust while the ring round it does.
     */
    private static double reach(double kt, double hob, boolean surfaceBurst, double visibilityM) {
        DoublePredicate seen = r -> DustModel.column(r, hob, kt, surfaceBurst, visibilityM, Ground.SAND.nuclear()).lifted() >= CloudModel.SEEN
                || DustModel.column(r, hob, kt, surfaceBurst, visibilityM, Ground.TOWN.nuclear()).lifted() >= CloudModel.SEEN;
        double far = HobBlast.rangeFor(WEAKEST_PSI, hob, kt), near = far;
        while (near > 1 && !seen.test(near)) {
            far = near;
            near *= 0.95;
        }
        for (int i = 0; i < 20 && near > 1; i++) {
            double mid = 0.5 * (near + far);
            if (seen.test(mid)) near = mid;
            else far = mid;
        }
        return far;
    }

    private record Node(double kg, DustModel.Column column) {}

    private interface Law {
        /** Dust of ground {@code g} at {@code r}; null: it gives none. */
        Node at(Ground g, double r);
    }

    private static GroundWave build(double hob, double kt, double inner, double outer, Law law) {
        if (!(outer > inner)) outer = inner * 2;
        int kinds = Ground.values().length;
        double[] r = new double[NODES], arrival = new double[NODES], duration = new double[NODES], top = new double[NODES], heat = new double[NODES];
        double[][] fine = new double[kinds][NODES], coarse = new double[kinds][NODES], mist = new double[kinds][NODES];
        for (int i = 0; i < NODES; i++) {
            r[i] = inner * Math.pow(outer / inner, i / (NODES - 1.0));
            arrival[i] = HobBlast.arrivalSeconds(r[i], hob, kt);
            duration[i] = HobBlast.positivePhaseSeconds(r[i], hob, kt);
            top[i] = DustModel.waveTop(r[i], hob, kt, duration[i]);
            // the last node ends the table: nothing beyond it, and no step there
            boolean last = i == NODES - 1;
            for (Ground g : Ground.values()) {
                Node n = last ? null : law.at(g, r[i]);
                if (n == null) continue;
                // spray comes as optical depth already
                Amounts a = g == Ground.WATER ? Amounts.matter(0, 0, 0, n.kg) : g.dust(n.kg * Grains.MIX_FINE, n.kg * Grains.MIX_COARSE);
                int k = g.ordinal();
                fine[k][i] = a.fine();
                coarse[k][i] = a.coarse();
                mist[k][i] = a.mist();
                // the layer over heated ground grows to b² = 2(1 + 2A)·H/(ρ·c_p·Γ): the heat H back from its top b
                if (g == Ground.SOIL) heat[i] = KINEMATIC * n.column.buoyant() * n.column.buoyant();
            }
        }
        return new GroundWave(r, arrival, duration, top, fine, coarse, mist, heat);
    }

    /**
     * The same wave on the game's map scale: {@code scale} blocks to a metre and as many times longer, its front coming when the game's
     * does, {@code arrival}: s at blocks from the point under the burst. A square metre gives the same dust; the layers are lower with the map.
     */
    public GroundWave scaled(double scale, DoubleUnaryOperator arrival) {
        double[] at = new double[r.length], when = new double[r.length], lasts = new double[r.length], high = new double[r.length], warm = new double[r.length];
        for (int i = 0; i < r.length; i++) {
            at[i] = r[i] * scale; when[i] = arrival.applyAsDouble(at[i]); lasts[i] = duration[i] * scale; high[i] = top[i] * scale; warm[i] = heat[i] * scale * scale;
        }
        return new GroundWave(at, when, lasts, high, fine, coarse, mist, warm);
    }

    /** Whether any ground gives dust of optical depth {@code depth} seen from above. */
    public boolean gives(double depth) {
        for (int k = 0; k < fine.length; k++) for (int i = 0; i < r.length; i++) if (fine[k][i] + coarse[k][i] + mist[k][i] >= depth) return true;
        return false;
    }

    /**
     * What is left of it in the air at age {@code age}, s, as a wave that lifts this at once: for a viewer who did not see it lifted. The
     * layers have grown to their tops, the grains settle and the fines thin by {@link DustModel.Column}'s law; spray is gone.
     */
    public GroundWave left(double age) {
        int n = r.length, water = Ground.WATER.ordinal();
        double[] when = new double[n], lasts = new double[n], high = new double[n];
        double[][] f = new double[fine.length][n], c = new double[fine.length][n], m = new double[fine.length][n];
        for (int i = 0; i < n; i++) {
            lasts[i] = 1;
            double since = age - arrival[i];
            DustModel.Column layer = new DustModel.Column(Math.max(duration[i], 1e-3), 1, 0, Math.max(top[i], 1), Math.sqrt(heat[i] / KINEMATIC), 0, 0, 0, 0, 1);
            high[i] = layer.height(Math.max(since, duration[i] + 1e-3));
            double fines = layer.remains(0, Grains.FINE_BINS, since), coarser = layer.remains(Grains.FINE_BINS, DustModel.bins(), since);
            for (int k = 0; k < fine.length; k++) {
                f[k][i] = fine[k][i] * fines;
                c[k][i] = coarse[k][i] * coarser;
                m[k][i] = k == water ? 0 : mist[k][i] * fines;
            }
        }
        return new GroundWave(r, when, lasts, high, f, c, m, new double[n]);
    }

    public double outer() {
        return r[r.length - 1];
    }

    /** Age after which it lifts nothing more, s. */
    public double end() {
        double end = 0;
        for (int i = 0; i < r.length; i++) end = Math.max(end, arrival[i] + (heat[i] > 0 ? Math.max(duration[i], DustModel.RISE_S) : duration[i]));
        return end;
    }

    /**
     * Per square metre of open ground {@code g} at {@code at} m from the point under the burst, from age {@code from} to {@code until}, s:
     * matter in m² and heat in m⁴/s², born between the ground and {@link #topAt}. Ground heat is the flash's, the same on any kind of dry
     * ground and none on water.
     */
    public Amounts lifted(Ground g, double at, double from, double until) {
        if (at < r[0] || at >= outer()) return Amounts.NONE;
        int i = node(at);
        double f = (at - r[i]) / (r[i + 1] - r[i]), a = mix(arrival, i, f), d = mix(duration, i, f);
        double share = DustModel.lifted((until - a) / d) - DustModel.lifted((from - a) / d);
        double warm = Math.clamp((until - a) / DustModel.RISE_S, 0, 1) - Math.clamp((from - a) / DustModel.RISE_S, 0, 1);
        if (share <= 0 && warm <= 0) return Amounts.NONE;
        double b = g == Ground.WATER ? 0 : mix(heat, i, f) * warm;
        int k = g.ordinal();
        return new Amounts(0, mix(fine[k], i, f) * share, mix(coarse[k], i, f) * share, mix(mist[k], i, f) * share, 0, b, b / Grains.G, 0, 0, 0, 0);
    }

    /** Top of the layer it leaves {@code at} m from the point, m. */
    public double topAt(double at) {
        if (at <= r[0]) return top[0];
        if (at >= outer()) return top[top.length - 1];
        int i = node(at);
        return mix(top, i, (at - r[i]) / (r[i + 1] - r[i]));
    }

    /** All it lifts from uniform open ground {@code g}: ∫ 2πr·m dr of the straight pieces. */
    public Amounts total(Ground g) {
        int k = g.ordinal();
        double b = g == Ground.WATER ? 0 : integral(heat);
        return new Amounts(0, integral(fine[k]), integral(coarse[k]), integral(mist[k]), 0, b, b / Grains.G, 0, 0, 0, 0);
    }

    private double integral(double[] m) {
        double sum = 0;
        for (int i = 1; i < r.length; i++) {
            double a = r[i - 1], b = r[i], slope = (m[i] - m[i - 1]) / (b - a), at0 = m[i - 1] - slope * a;
            sum += Math.PI * at0 * (b * b - a * a) + 2 * Math.PI / 3 * slope * (b * b * b - a * a * a);
        }
        return sum;
    }

    private int node(double at) {
        int lo = 0, hi = r.length - 1;
        while (hi - lo > 1) {
            int mid = (lo + hi) >>> 1;
            if (r[mid] <= at) lo = mid;
            else hi = mid;
        }
        return lo;
    }

    private static double mix(double[] v, int i, double f) {
        return v[i] + (v[i + 1] - v[i]) * f;
    }
}
