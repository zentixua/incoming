package ua.zentix.matter.source;

import java.util.List;
import java.util.function.DoubleUnaryOperator;

/**
 * Something that runs out over the ground from a point and lifts dust as it passes, by distance and by kind of ground: straight between
 * nodes of distance, so its total over uniform ground is exact ({@link #total}).
 * <p>
 * It lifts dust only where it passes over open ground. The engine gives a column of ground its dust on the first surface
 * under open sky and nowhere else, so nothing rises inside a closed house; smoke and dust still blow in through an opening with the air.
 * No push goes with it, unless the wind behind it throws the air near the ground ahead and then up ({@code hurl.csh}): such a front stands up as a wall of lobes.
 *
 * @param r        nodes, m from the point, rising
 * @param arrival  when it comes, s
 * @param duration how long it lifts dust there, s ({@link #rising} of the share of it)
 * @param top      top of the layer it leaves, m
 * @param kinds    the kinds of ground it lifts something from; another gives nothing
 * @param dusts    the dust each of them gives here, whose colour the front has; by itself the ground's own kind
 * @param fine     by kind and node: fine dust, m² per m² of ground
 * @param coarse   coarse dust
 * @param mist     spray and snow powder
 * @param heat     buoyancy of heated ground, m³/s² (m⁴/s² per m²), given off evenly over {@code warm}
 * @param warm     how long the ground gives its heat, s
 * @param ahead    how fast the air near the ground is thrown ahead, m/s
 * @param up       how fast it is thrown up after that, m/s; it lifts the dust to about {@code top}. 0: this front only lifts dust. The throw lasts by {@code duration}, {@link #THROW} at least
 * @param once     by kind: fine dust, m² on a square metre, that lies there and is not found again once a wave has taken it, as on a street; 0: there is always more, as of soil
 * @param water   what it does over water; null: water is a kind of ground as any
 */
public record Front(double[] r, double[] arrival, double[] duration, double[] top, List<Dust> kinds, List<Dust> dusts, double[][] fine, double[][] coarse, double[][] mist,
                    double[] heat, double warm, double[] ahead, double[] up, double[] once, @org.jetbrains.annotations.Nullable Water water) {
    /** Shortest time a throw takes, s: two or three steps. In less, some rings of the ground would be met between two steps and not thrown at all. */
    public static final double THROW = .25;

    /** One that only lifts dust. */
    public Front(double[] r, double[] arrival, double[] duration, double[] top, List<Dust> kinds, double[][] fine, double[][] coarse, double[][] mist, double[] heat, double warm) {
        this(r, arrival, duration, top, kinds, kinds, fine, coarse, mist, heat, warm, new double[r.length], new double[r.length], new double[kinds.size()], null);
    }

    /** The same front with a wind that throws the air, by its nodes. */
    public Front thrown(double[] ahead, double[] up) { return new Front(r, arrival, duration, top, kinds, dusts, fine, coarse, mist, heat, warm, ahead, up, once, water); }

    /** The same front over kinds of ground whose dust lies there once ({@code once}). */
    public Front lying(double[] once) { return new Front(r, arrival, duration, top, kinds, dusts, fine, coarse, mist, heat, warm, ahead, up, once, water); }

    /** The same front whose dust from each of its kinds of ground is one of these. */
    public Front of(List<Dust> dusts) { return new Front(r, arrival, duration, top, kinds, dusts, fine, coarse, mist, heat, warm, ahead, up, once, water); }

    public Front {
        kinds = List.copyOf(kinds);
        dusts = List.copyOf(dusts);
        if (r.length < 2) throw new IllegalArgumentException("a front needs two distances");
        for (int i = 1; i < r.length; i++) if (!(r[i] > r[i - 1])) throw new IllegalArgumentException("distances out of order: " + r[i - 1] + ", " + r[i]);
        if (fine.length != kinds.size() || coarse.length != kinds.size() || mist.length != kinds.size() || dusts.size() != kinds.size() || once.length != kinds.size()) throw new IllegalArgumentException("a row for each kind of ground");
        if (ahead.length != r.length || up.length != r.length) throw new IllegalArgumentException("a throw for each distance");
        duration = duration.clone();
        for (int i = 0; i < r.length; i++) if (up[i] > 0) duration[i] = Math.max(duration[i], THROW);
    }

    /** Whether it drives the air anywhere. */
    public boolean throwing() {
        for (double v : up) if (v > 0) return true;
        return false;
    }

    /**
     * A front over water. It goes on with the dust of the land it has crossed, as {@link #fine} and {@link #coarse} of that kind say, and has lost it after some way: from {@code keeps} m past the shore to twice that its wall
     * goes over into spray. On land it has its dust again at once.
     *
     * @param kind   the ground that is water
     * @param spray  what it throws there
     * @param lifts  how much of it, by node, m² on a square metre
     * @param begins whether it comes from over open water
     */
    public record Water(Dust kind, Dust spray, double[] lifts, double keeps, boolean begins) {}

    /** The same front that knows of water. */
    public Front over(Water water) { return new Front(r, arrival, duration, top, kinds, dusts, fine, coarse, mist, heat, warm, ahead, up, once, water); }

    /** Spray it throws from open water {@code at} m from the point. */
    public double sprayed(double at) { if (water == null || at < r[0] || at >= outer()) return 0; int i = node(at); return mix(water.lifts, i, (at - r[i]) / (r[i + 1] - r[i])); }

    /** Share of a place's dust in the air after share {@code s} of the time it is lifted ({@code wave.csh} has the same): early quickly, then as the wind dies. */
    public static double rising(double s) {
        double x = Math.max(0, Math.min(1, s)), y = 1 - x;
        return (0.25 - Math.exp(-2 * x) * (y * y / 2 - y / 2 + 0.25)) / ((1 - Math.exp(-2)) / 4);
    }

    /**
     * The same front where a metre is {@code scale} blocks and all lasts as many times longer, coming when {@code arrival} says: s at blocks
     * from the point. A square metre gives the same dust; the layers are lower with the scale, the air is thrown as fast.
     */
    public Front scaled(double scale, DoubleUnaryOperator arrival) {
        double[] at = new double[r.length], when = new double[r.length], lasts = new double[r.length], high = new double[r.length], warms = new double[r.length];
        for (int i = 0; i < r.length; i++) {
            at[i] = r[i] * scale; when[i] = arrival.applyAsDouble(at[i]); lasts[i] = duration[i] * scale; high[i] = top[i] * scale; warms[i] = heat[i] * scale * scale;
        }
        return new Front(at, when, lasts, high, kinds, dusts, fine, coarse, mist, warms, warm, ahead, up, once, water == null ? null : new Water(water.kind, water.spray, water.lifts, water.keeps * scale, water.begins));
    }

    /** The same front over ground soaked by rain: grains that stick together stay where they lie, powder and warmth go up as before. */
    public Front soaked() {
        return new Front(r, arrival, duration, top, kinds, dusts, new double[kinds.size()][r.length], new double[kinds.size()][r.length], mist, heat, warm, ahead, up, once, water);
    }

    /** Dust thinner than this optical depth, seen from above, gets no bricks. */
    public static final float SEEN = .012f;

    /** Whether any ground gives dust of optical depth {@code depth} seen from above. */
    public boolean gives(double depth) {
        for (int k = 0; k < fine.length; k++) for (int i = 0; i < r.length; i++) if (fine[k][i] + coarse[k][i] + mist[k][i] >= depth) return true;
        return false;
    }

    public double outer() {
        return r[r.length - 1];
    }

    /** Age after which it lifts nothing more, s. */
    public double end() {
        double end = 0;
        for (int i = 0; i < r.length; i++) end = Math.max(end, arrival[i] + (heat[i] > 0 ? Math.max(duration[i], warm) : duration[i]));
        return end;
    }

    /** Age when it has gone by at {@code at} m from the point and the wind behind it has lifted its dust, s; the warm ground goes on giving its heat. */
    public double passes(double at) {
        if (at <= r[0]) return arrival[0] + duration[0];
        if (at >= outer()) return arrival[r.length - 1] + duration[r.length - 1];
        int i = node(at);
        double f = (at - r[i]) / (r[i + 1] - r[i]);
        return mix(arrival, i, f) + mix(duration, i, f);
    }

    /** Age when its edge comes to {@code at} m from the point, s. */
    public double arrivalAt(double at) {
        if (at <= r[0]) return arrival[0]; if (at >= outer()) return arrival[r.length - 1]; int i = node(at); return mix(arrival, i, (at - r[i]) / (r[i + 1] - r[i]));
    }

    /** What lies once on this kind of ground, m² on a square metre; 0: there is always more. */
    public double once(Dust kind) { int k = row(kind); return k < 0 ? 0 : once[k]; }

    /** Whether it takes anything that lies there once. */
    public boolean sweeps() { for (int k = 0; k < once.length; k++) if (once[k] > 0) for (double m : fine[k]) if (m > 0) return true; return false; }

    /** The dust it gives over this kind of ground. */
    public Dust dust(Dust kind) {
        int k = row(kind);
        return k < 0 ? kind : dusts.get(k);
    }

    /** Its row for this kind of ground; -1: none. */
    private int row(Dust kind) {
        for (int k = 0; k < kinds.size(); k++) if (kinds.get(k) == kind) return k;
        return kinds.indexOf(kind);
    }

    /**
     * Per square metre of open ground {@code kind} at {@code at} m from the point, from age {@code from} to {@code until}, s:
     * matter in m² and heat in m⁴/s², born between the ground and {@link #topAt} (a front that throws: and as high as its wall stands there, at most that). The heat is the same on any ground that warms.
     */
    public Amounts lifted(Dust kind, double at, double from, double until) {
        if (at < r[0] || at >= outer()) return Amounts.NONE;
        int i = node(at);
        double f = (at - r[i]) / (r[i + 1] - r[i]), a = mix(arrival, i, f), d = mix(duration, i, f);
        double share = rising((until - a) / d) - rising((from - a) / d);
        double given = Math.clamp((until - a) / warm, 0, 1) - Math.clamp((from - a) / warm, 0, 1);
        if (share <= 0 && given <= 0) return Amounts.NONE;
        double b = kind.warms() ? mix(heat, i, f) * given : 0;
        int k = row(kind);
        return k < 0 ? new Amounts(0, 0, 0, 0, 0, b, b / Amounts.G, 0, 0, 0, 0)
                : new Amounts(0, mix(fine[k], i, f) * share, mix(coarse[k], i, f) * share, mix(mist[k], i, f) * share, 0, b, b / Amounts.G, 0, 0, 0, 0);
    }

    /** Top of the layer it leaves {@code at} m from the point, m. */
    public double topAt(double at) {
        if (at <= r[0]) return top[0];
        if (at >= outer()) return top[top.length - 1];
        int i = node(at);
        return mix(top, i, (at - r[i]) / (r[i + 1] - r[i]));
    }

    /** All it lifts from uniform open ground {@code kind}: ∫ 2πr·m dr of the straight pieces. */
    public Amounts total(Dust kind) {
        int k = row(kind);
        double b = kind.warms() ? integral(heat) : 0;
        return new Amounts(0, k < 0 ? 0 : integral(fine[k]), k < 0 ? 0 : integral(coarse[k]), k < 0 ? 0 : integral(mist[k]), 0, b, b / Amounts.G, 0, 0, 0, 0);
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
