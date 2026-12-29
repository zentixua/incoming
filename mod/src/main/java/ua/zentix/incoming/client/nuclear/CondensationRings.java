package ua.zentix.incoming.client.nuclear;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.Air;
import ua.zentix.incoming.client.fx.smoke.Condensation;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.ThermalModel;

import java.util.ArrayList;
import java.util.List;

/**
 * The mist a nuclear wave leaves in moist air: rings where thin moist layers lie ({@link MoistLayers}), and a faint dome in the air between them (a Wilson
 * cloud). One law for both. Behind the front the air is rarer than before it and colder ({@link Condensation#temperature}); while it is supersaturated
 * droplets grow on the dust of the air, and when the pressure is back they dry again, all by diffusion: the square of a droplet's radius goes with the
 * integral of the supersaturation, d(r²)/dt = 2·G·s (Rogers and Yau, A Short Course in Cloud Physics, ch. 7), and the mist's extinction is 2·π·N·r².
 * All else follows from it. Droplets have a second to grow, so a sheet is seen through; the shock leaves the air near the ball warmer for good, so mist
 * there dries first and the middle opens; a sheet nearer to saturation is cooled below its dew point by a weaker wave, so its ring is wider and lasts
 * longer. Metres and seconds of the model; {@link Detonation#blocks} makes blocks of them.
 */
public final class CondensationRings {
    /** Growth of droplets by diffusion of vapour and heat near 15 °C, m²/s (Rogers and Yau, fig. 7.1), and droplets in a cubic metre of clean air (est., sea air). */
    static final double GROWTH = 1e-10, DROPLETS = 1.5e8;
    /** Extinction by all the water there can be in the air, 1/m (est.: 2 g/m³ in that many droplets). */
    static final double FULL = 2 * Math.PI * DROPLETS * Math.pow(3 * 2e-3 / (4 * Math.PI * 1000 * DROPLETS), 2 / 3.0);
    /** Nodes of a ring from its axis to its reach, and the phases of the wave from the end of the positive one to calm air. */
    public static final int NODES = 96;
    private static final int PHASES = 40;
    private static final double CALM = 9;
    /** Rows of the picture's table a detonation takes at most: its dome and its rings. */
    public static final int ROWS = 7;
    /**
     * (est.) The torn air behind the front mixes a sheet with the drier air over and under it in about this many seconds, for a half-thickness of 10 m of 15 kt. So the mist is
     * youngest and thickest at the rim, and melts inward: on the photograph of Dominic Yeso the discs are bright at the rim and open in the middle.
     */
    private static final double MIXES = 7.5;
    /** Sheets drawn in clear weather and in rain, at most: the moistest. */
    private static final int CLEAR = 3, WET = ROWS - 1;
    /** Farthest over the burst of 15 kt a sheet is still met by its cloud while there is mist, m: higher ones would stand as spots over it. */
    private static final double OVER = 900;
    /** Sheets stand at least so many times one over another. */
    private static final double APART = 1.4;
    /** (est.) A front weaker than this, kPa, leaves nothing to be seen, however wet the air: droplets have no time to grow (as {@link Condensation}'s 20 kPa for a small blast). */
    private static final double WEAKEST = 5;
    /**
     * presentation: mean depth straight through a sheet, and through the dome, is no more than these (the patches of the noise go to about 2.5 times). By the law mist close to the ball is as thick as a cloud for a second or two; on
     * the photographs of Dominic Sunset and Yeso higher rings and the sky show through the lower ones, and a thicker dome hides the burst by day (it nears its most as its own depth passes {@code DOME_FILLS}).
     */
    static final double SHEET = .15, DOME = .025, DOME_IN_RAIN = .4, DOME_FILLS = 3;

    /** Extinction gained in a second at a supersaturation of 1, 1/m. */
    private static final double RATE = 4 * Math.PI * DROPLETS * GROWTH;

    /** (est.) No air stays more supersaturated than this: more droplets form then and take the vapour. */
    private static final double KEPT = .25;

    /**
     * What is left of {@code sigma} after {@code step} s at {@code s} below saturation. Droplets are of many sizes (est.: exponentially by the square of their radius), so the small
     * go first and the mist thins ever slower; of one size all of it would go out at once.
     */
    private static double dry(double sigma, double most, double s, double step) { return most <= 0 ? 0 : sigma * Math.exp(RATE * s * step / most); }

    /** One body of mist. Radii of a sheet are from the burst's axis, of the dome from the burst itself. */
    final class Mist {
        /** The sheet, null: the dome. */
        final MoistLayers.Layer layer;
        /** Middle above the ground, and what its nodes reach to, m. */
        final double height, reach;
        /** Time of the front, length of the positive phase, s; humidity of the calm air after the wave, less one; extinction it had at its thickest, and when. */
        private final double[] front = new double[NODES], phase = new double[NODES], calm = new double[NODES], most = new double[NODES], peak = new double[NODES];
        /** Extinction at the phases of the wave. */
        private final double[][] grown = new double[NODES][PHASES + 1];
        /** Seconds after the burst when all of it has dried. */
        double until;

        Mist(MoistLayers.Layer layer, double height, double humidity, double reach) {
            this.layer = layer; this.height = height; this.reach = reach;
            double lasts = mixes();
            for (int i = 0; i < NODES; i++) {
                double r = reach * i / (NODES - 1), up = height - hob, slant = layer == null ? Math.max(r, 1) : Math.max(1, Math.hypot(r, up));
                Vec3 at = place(layer == null ? slant : r, height);
                double kpa = d.overpressureKpa(at);
                front[i] = d.arrivalTicks(d.blocks(slant)) / (20 * d.scale()); phase[i] = d.positivePhaseSeconds(at);
                double w = Table.at(kpa); int q = Math.min((int) w, Table.FRONTS - 2);
                calm[i] = humidity * Mth.lerp(w - q, Table.RATIO[q][PHASES], Table.RATIO[q + 1][PHASES]) - 1;
                // no air is left where the ball was, only its own gas; toward its reach the mist thins out (in rain it would end there at once)
                double air = BlastWall.smooth(1, 1.7, slant / ball) * (1 - BlastWall.smooth(.75, 1, (double) i / (NODES - 1)));
                // presentation: a sheet over the burst is open there from its birth, where the cloud will break through it; whole, it began as a round spot in the sky
                if (layer != null && up > 0) air *= BlastWall.smooth(.35, 1, r / up);
                double sigma = 0, step = (CALM - 1) / PHASES * phase[i];
                for (int k = 1; k <= PHASES; k++) {
                    double s = humidity * Mth.lerp(w - q, Table.RATIO[q][k - 1], Table.RATIO[q + 1][k - 1]) - 1;
                    sigma = s >= 0 ? Math.min(sigma + RATE * Math.min(s, KEPT) * step, FULL) : dry(sigma, most[i], s, step);
                    grown[i][k] = air * sigma;
                    if (air * sigma > most[i]) { most[i] = air * sigma; peak[i] = front[i] + k * step + phase[i]; }
                }
                sigma *= air;
                if (most[i] <= 0) continue;
                // the last thousandth is not seen
                double left = calm[i] < 0 ? Math.max(0, Math.log(1000 * sigma / most[i])) * most[i] / (-RATE * calm[i]) : 1e9;
                until = Math.max(until, front[i] + CALM * phase[i] + (sigma > 0 ? Math.min(3 * lasts, left) : 0));
            }
            if (layer != null) for (int i = 1; i < 200; i++) { double t = until * i / 200, h = holds(t); if (h > whole) { whole = h; fullest = t; } }
        }

        /** (est.) A thicker sheet, and a greater burst's, holds together longer. */
        double mixes() { return MIXES * Math.sqrt((layer == null ? 10 : layer.half()) / 10 * ys); }

        /** Extinction at node {@code i}, 1/m, {@code t} s after the burst. */
        double extinction(int i, double t) {
            double x = (t - front[i]) / phase[i];
            if (x <= 1 || most[i] <= 0) return 0;
            double mixed = Math.exp(-(t - front[i]) * (t - front[i]) / (mixes() * mixes()));
            if (x < CALM) {
                double k = (x - 1) / (CALM - 1) * PHASES; int j = Math.min((int) k, PHASES - 1);
                return Mth.lerp(k - j, grown[i][j], grown[i][j + 1]) * mixed;
            }
            return dry(grown[i][PHASES], most[i], Math.min(calm[i], 0), t - front[i] - CALM * phase[i]) * mixed;
        }

        /** How far out mist can be by now, m: where the positive phase has just passed. Between the nodes too, so that what is measured from it does not jump. */
        double rim(double t) {
            int i = 0;
            while (i < NODES && front[i] + phase[i] < t) i++;
            if (i == 0 || i == NODES) return i == 0 ? 0 : reach;
            double from = front[i - 1] + phase[i - 1];
            return reach / (NODES - 1) * (i - 1 + (t - from) / (front[i] + phase[i] - from));
        }

        /** The most mist it ever holds ({@link #holds}), and when, s after the burst. */
        private double whole, fullest;

        /** Its mist as it is seen from above, what dries at its patches left out; no unit. */
        double holds(double t) {
            double sum = 0;
            for (int i = 0; i < NODES; i++) { double e = extinction(i, t); if (e > 0) { double wet = 1 - dried(i, t); sum += i * veil(e * layer.half(), SHEET) * wet * wet; } }
            return sum;
        }

        /**
         * presentation: the last tenth of a ring fades all round at once. By the melting of its patches alone two or three lone spots of it were left in the sky for a second.
         */
        double leaves(double t) { return layer == null || whole <= 0 || t < fullest ? 1 : BlastWall.smooth(.02, .14, holds(t) / whole); }

        /** How much of its mist node {@code i} has lost since it was thickest, 0..1: by this it melts. */
        double dried(int i, double t) {
            // from nothing at its thickest: a step there stood in the ring as a drawn circle
            return most[i] <= 0 ? 0 : (1 - Math.min(1, extinction(i, t) / most[i])) * BlastWall.smooth(peak[i], peak[i] + 2 * phase[i], t);
        }
    }

    final Detonation d;
    /** Height of the burst, m; its size against 15 kt; radius of its ball, m. */
    private final double hob, ys, ball;
    final List<Mist> mists = new ArrayList<>();
    /** Humidity of the air between the layers. */
    final double humidity;
    private double until;

    public CondensationRings(Detonation d, double sea) { this(d, sea, humidity(d)); }

    /**
     * Made by a worker: thousands of the wave's pressures, some milliseconds, fifty in cold code.
     */
    static java.util.concurrent.CompletableFuture<CondensationRings> making(Detonation d, double sea) {
        return java.util.concurrent.CompletableFuture.supplyAsync(() -> new CondensationRings(d, sea), net.minecraft.Util.backgroundExecutor()).exceptionally(e -> {
            ua.zentix.incoming.Incoming.LOG.error("Condensation rings of detonation {} not made", d.id(), e);
            return null;
        });
    }

    CondensationRings(Detonation d, double sea, double humidity) {
        this.d = d; this.humidity = humidity;
        hob = Math.max(0, d.hobMetres()); ys = Math.cbrt(d.yieldKt() / 15); ball = FireballModel.maxRadius(d.yieldKt(), d.surface());
        double ground = d.metres(d.groundY() - sea);
        add(null, hob, humidity);
        for (MoistLayers.Layer l : MoistLayers.over(d.burst().x, d.burst().z, d.gameTime(), humidity))
            if (l.height() - ground > 2.5 * l.half() + 20 && l.height() - ground - hob < OVER * ys) add(l, l.height() - ground, l.humidity());
        // one of two close together goes, the drier: their rings would cross into one tangle
        for (int i = mists.size() - 1; i > 1; i--) if (mists.get(i).height < APART * mists.get(i - 1).height) mists.remove(weight(mists.get(i)) < weight(mists.get(i - 1)) ? i : i - 1);
        // more than the picture takes: those of the least mist go, once for the burst's life
        while (mists.size() > 1 + (humidity > .99 ? WET : CLEAR)) mists.remove(mists.stream().filter(m -> m.layer != null).min(java.util.Comparator.comparingDouble(CondensationRings::weight)).orElseThrow());
        for (Mist m : mists) until = Math.max(until, m.until);
    }

    private static double weight(Mist m) { return java.util.Arrays.stream(m.most).sum() * m.reach; }

    private void add(MoistLayers.Layer layer, double height, double humidity) {
        if (humidity <= 0) return;
        // the weakest wave that still brings such air below its dew point says how far its mist reaches
        double weak = Math.max(WEAKEST, weakest(humidity));
        if (Double.isInfinite(weak)) return;
        double lo = 1, hi = 60_000 * ys;
        for (int i = 0; i < 24; i++) {
            double r = Math.sqrt(lo * hi);
            if (d.overpressureKpa(place(r, height)) > weak) lo = r;
            else hi = r;
        }
        if (lo < 30) return;
        Mist m = new Mist(layer, height, humidity, lo);
        if (m.until > 0) mists.add(m);
    }

    private Vec3 place(double r, double height) { return new Vec3(d.burst().x + d.blocks(r), d.groundY() + d.blocks(height), d.burst().z); }

    /** The world's air at the burst, as the server told everybody by its visibility: a late player's own weather may be another. */
    static double humidity(Detonation d) { return d.visibility() < .5 * (ThermalModel.VISIBILITY_CLEAR + ThermalModel.VISIBILITY_RAIN) ? 1 : Air.SURFACE_CLEAR; }

    /** Pressure against calm air, Pa, at {@code x} positive phases after a front of {@code kpa}: Friedlander's wave, as deep as a nuclear one gets ({@link BlastWall#UNDER_MAX_KPA}). */
    static double under(double kpa, double x) {
        double tail = Math.clamp(CALM - x, 0, 1);
        return -1000 * Math.min(BlastWall.UNDER_MAX_KPA * (x - 1) * Math.exp(2 - x), kpa * (x - 1) * Math.exp(-x)) * tail * tail * (3 - 2 * tail);
    }

    /** Vapour pressure over the saturated one in air saturated before the wave, after a front of {@code kpa} at {@code pa} against calm air. */
    static double saturated(double kpa, double pa) {
        double calm = 1000 * ua.zentix.incoming.nuclear.model.BlastModel.P0;
        return (calm + pa) / calm * Condensation.saturation(Condensation.temperature(0, 0)) / Condensation.saturation(Condensation.temperature(kpa, pa));
    }

    /** {@link #saturated} by the front, kPa, and the middle of each phase, the last: calm air. The same for every burst. */
    private static final class Table {
        static final int FRONTS = 200;
        static final double LEAST = .3, MOST = 4000, STEP = Math.log(MOST / LEAST) / (FRONTS - 1);
        static final double[][] RATIO = new double[FRONTS][PHASES + 1];

        static {
            for (int i = 0; i < FRONTS; i++) {
                double kpa = LEAST * Math.exp(STEP * i);
                for (int k = 0; k < PHASES; k++) RATIO[i][k] = saturated(kpa, under(kpa, 1 + (CALM - 1) * (k + .5) / PHASES));
                RATIO[i][PHASES] = saturated(kpa, 0);
            }
        }

        static double at(double kpa) { return Math.clamp(Math.log(Math.max(kpa, 1e-9) / LEAST) / STEP, 0, FRONTS - 1.0); }
    }

    /** The weakest front, kPa, behind which air of {@code humidity} is ever supersaturated; infinite: none. */
    static double weakest(double humidity) {
        for (int i = 0; i < Table.FRONTS; i++) for (int k = 0; k < PHASES; k++)
            if (humidity * Table.RATIO[i][k] > 1) return Table.LEAST * Math.exp(Table.STEP * i);
        return Double.POSITIVE_INFINITY;
    }

    /**
     * Makes ready what every burst shares, in background once per launch: the table, the way to a worker, and the code that writes a ring's life out, which cold takes two milliseconds of a
     * frame for .03. At a burst it was 35 to 75 ms of a worker beside all the burst itself asks of them.
     */
    static void warm(Detonation d) {
        making(d, 63).thenAccept(r -> {
            if (r == null) return;
            float[] out = new float[ROWS * TEXELS * 4];
            for (int i = 0; i < 300; i++) r.write(r.until * i / 300, d.burst(), 0, out, 0);
        });
    }

    // ---------------------------------------------------------------- the picture ({@code rings.glsl})

    /** Texels of a row: its numbers, then its nodes. */
    public static final int HEAD = 4, TEXELS = HEAD + NODES;
    private final double[] sigma = new double[NODES];

    /**
     * Its mist {@code t} s after the burst as rows of the picture's table into {@code out} from row {@code row}, at most {@link #ROWS}; returns how many. {@code column}: its ball's
     * place among the frame's. The nearest to the height of the eye comes last: from there it lies before the others.
     */
    int write(double t, Vec3 eye, int column, float[] out, int row) {
        if (!on(t)) return 0;
        int n = 0;
        mists.sort((a, b) -> a.layer == null ? -1 : b.layer == null ? 1 : Double.compare(Math.abs(metresUp(eye) - b.height), Math.abs(metresUp(eye) - a.height)));
        for (Mist m : mists) if (t < m.until && t > m.front[0] * .5 && put(m, t, eye, column, out, (row + n) * TEXELS * 4)) n++;
        return n;
    }

    private double metresUp(Vec3 eye) { return d.metres(eye.y - d.groundY()); }

    private boolean put(Mist m, double t, Vec3 eye, int column, float[] out, int at) {
        boolean any = false;
        for (int i = 0; i < NODES; i++) any |= (sigma[i] = m.extinction(i, t)) > 0;
        if (!any) return false;
        MoistLayers.Layer l = m.layer;
        // the wind takes the mist along as it takes the cloud, stronger with height (the power law of neutral air)
        double way = l == null ? 0 : d.blocks(d.windSpeed() * Math.pow(Math.clamp(m.height / 10, 1, 100), .14) * t);
        out[at] = (float) (d.burst().x + Math.cos(d.windDir()) * way - eye.x); out[at + 1] = (float) (d.groundY() + d.blocks(m.height) - eye.y);
        out[at + 2] = (float) (d.burst().z + Math.sin(d.windDir()) * way - eye.z); out[at + 3] = l == null ? 2 : 1;
        double half = l == null ? 0 : l.half();
        out[at + 4] = (float) d.blocks(half); out[at + 5] = (float) d.blocks(SWAY * half); out[at + 6] = (float) d.blocks(m.reach); out[at + 7] = column;
        int k = l == null ? 0 : l.number() + 1;
        out[at + 8] = (float) Mth.frac(k * .754877 + d.id() * .37); out[at + 9] = (float) Mth.frac(k * .569840 + d.id() * .61);
        // patches of the noise outward: as large as the burst's own size makes its eddies, and no finer than its sheet is thick
        out[at + 10] = (float) (1 / d.blocks(Math.max(2600 * ys, 40 * half))); out[at + 11] = (float) (d.groundY() - eye.y);
        // where there is mist at all: the picture looks nowhere else. One node more on each side, for it is read between nodes, and inward by the bend of the rim (ringBent)
        int first = 0, end = NODES - 1;
        while (sigma[first] <= 0) first++;
        while (sigma[end] <= 0) end--;
        double step = d.blocks(m.reach) / (NODES - 1);
        out[at + 12] = (float) uneven(t); out[at + 13] = (float) (Math.min(end + 1, NODES - 1) * step);
        out[at + 14] = l == null ? 0 : (float) (Math.max(first - 1, 0) * step / BENT); out[at + 15] = l == null ? 0 : (float) d.blocks(m.rim(t));
        int nodes = at + 4 * HEAD;
        if (l == null) {
            dome(m, out, nodes);
            return true;
        }
        double across = Math.sqrt(Math.PI) * half, leaves = m.leaves(t);
        double most = 0;
        for (int i = 0; i < NODES; i++) {
            double tau = veil(sigma[i] * across, SHEET);
            // from the thickest place outward alone: inward of it nothing is thicker yet
            most = Math.max(most, tau);
            out[nodes + 4 * i] = (float) (leaves * crisp(tau, most) / across / d.scale());
            out[nodes + 4 * i + 1] = (float) m.dried(i, t);
            out[nodes + 4 * i + 2] = out[nodes + 4 * i + 3] = 0;
        }
        return true;
    }

    /**
     * How far a ring has grown uneven round its circle {@code t} s after the burst, 0..1. All but smooth while young, as on the photograph of Dominic Yeso; then its patches
     * part (est.), at the pace of the burst's size.
     */
    double uneven(double t) { return BlastWall.smooth(2.8, 5.2, t / ys); }

    /** Most of {@code ringBent}. */
    static final double BENT = 1.23;

    /** (est.) A sheet sways up and down by so many of its half-thicknesses: seen from the side it is strokes, not a line. */
    private static final double SWAY = 1.1;

    /**
     * presentation: depth {@code tau} at the outer rim of a sheet whose thickest place is {@code most}: the rim is crisper than by the law, about by half. Droplets need the same time to
     * grow behind any wave, and the wave of 15 kt goes a tenth of the ring's radius meanwhile; of 3 Mt a thirtieth, by this law as on the photograph of Dominic Yeso, the look we go by.
     */
    static double crisp(double tau, double most) { double left = most > 0 ? 1 - tau / most : 1; return most * (1 - left * left * left); }

    /** Depth {@code tau} as it is shown, less than {@code most}. */
    static double veil(double tau, double most) { return most * (1 - Math.exp(-tau / most)); }

    /** The dome is round, so a ray's depth goes by its nearest way to the middle alone: half of it on each side of there, and where along that half the mist lies. */
    private void dome(Mist m, float[] out, int at) {
        double step = m.reach / (NODES - 1), most = humidity > .99 ? DOME_IN_RAIN : DOME;
        for (int i = 0; i < NODES; i++) {
            double q = i * step, depth = 0, way = 0, last = 0;
            for (int k = i; k < NODES - 1; k++) {
                double b = Math.sqrt((k + 1) * step * (k + 1) * step - q * q), s = .5 * (sigma[k] + sigma[k + 1]) * (b - last);
                depth += s; way += s * .5 * (b + last); last = b;
            }
            out[at + 4 * i] = (float) (most * (1 - Math.exp(-depth / DOME_FILLS))); out[at + 4 * i + 1] = (float) (depth > 0 ? way / depth / m.reach : 0);
            out[at + 4 * i + 2] = out[at + 4 * i + 3] = 0;
        }
    }

    /** Some of it may be seen {@code t} s after the burst. */
    boolean on(double t) { return t > 0 && t < until; }

    double until() { return until; }
}
