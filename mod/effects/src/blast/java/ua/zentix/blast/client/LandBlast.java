package ua.zentix.blast.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import ua.zentix.base.api.Shock;
import ua.zentix.blast.law.Fireball;
import ua.zentix.blast.law.FuelBall;
import ua.zentix.blast.run.Shown;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Front;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.matter.source.Unevenness;
import ua.zentix.scene.Scene;

/**
 * What a charge on land or over it puts into the air: hot products with their soot, burning fuel, the stem that follows the ball, soil of the crater in
 * jets, a skirt of coarse dust along the ground and the dust its wave lifts. Only causes, in kilograms, joules and metres a second; the cloud's shape
 * is the engine's.
 */
public final class LandBlast {
    private static final double G = Amounts.G;
    /** Mass extinctions, m²/kg, 3/(density·size): dust of 3-40 µm and of 120-400 µm in a kilogram of a real mixture, the smallest and the largest alone, soot. */
    static final double FINE = 107, COARSE = 1.56, SMALL = 196, LARGE = 7.8, SOOT = 1e4;
    /** Free carbon that outlives the ball: 98.5 % of all carbon burns (EPA/600/R-98/103). */
    private static final double LEFT = .03;
    /**
     * Soot of the fuel left after the ball, share of what a pool gives: sprayed by a charge it burns with more air (est.; held to footage, whose clouds
     * are grey-brown, not black). And the share of its heat that goes off as light (CCPS 1994: 0.25 to 0.4).
     */
    private static final double SPRAYED = .1, SHINES = .3;
    /** Gas a kilogram leaves, m³ at rest and room temperature (est.). */
    public static final double GAS = .7;
    /** Stir its burst leaves in the air, m/s·kg a kilogram (est.). */
    private static final double STIR = 200;
    /** Shares of a crater's soil that go up as small dust with the gas and in the column, and as coarse dust along the ground: COMBIC, ARL-TR-1831, table B-9. */
    private static final double WITH_GAS = .00253, COLUMN = .00734, SKIRT = 1.875 * (WITH_GAS + COLUMN), ALL = WITH_GAS + COLUMN + SKIRT;
    /** Ends of the classes of speed thrown soil falls into, shares of its mass, and in how many jets each flies: crater rays number six to ten (est.). */
    private static final double[] CLASSES = {.008, .04, .15, .5, 1};
    private static final int[] JETS = {8, 8, 4, 1};
    private static final double SLOWEST = (1 - CLASSES[3]) / (1 - CLASSES[0]);
    /** Of what is thrown: how steep, degrees, and how much that varies; a stream widens by this a metre of its way, sheds dust this long at most, s, and is of lumps or, of hard ground, of pieces this big, m (est.). */
    public static final double STEEP = 45;
    private static final double VARIES = 10, SPREAD = .07, SHEDS = 2, LUMP = .05, PIECE = .01;
    /** The ring of coarse dust gets to 4·∛W m in so many seconds (Ebersole and others 1980, for charges of tens of kilograms). */
    private static final double SKIRT_S = .5, SKIRT_R = 4;
    /**
     * It runs no faster than the air that drives it: half of the wind right behind the wave where it ends (est.), the same 65 m/s for every charge, for a blast twice as
     * large is the same blast in twice the time. From some 700 kg on this is the longer time; at half a second for 100 t the ring ran at 340 m/s and took all smoke along.
     */
    private static final double SKIRT_V = .5 * Shock.wind(Shock.peak(SKIRT_R, Shock.GROUND));
    /**
     * Share of the heat and soot that stays in the crater and its soil and goes up after the ball, share of the slowest soil's small dust that goes with it, seconds it
     * takes for the fourth root of its buoyancy, and the radius of its foot in those of the gas (est., held to footage: the stem of a large burst stays
     * thick and feeds the head; COMBIC has three times the head's dust in it). Given at once with the ball, all left in one puff whose head parted from a thread.
     */
    private static final double AFTER = .3, AFTER_DUST = .4, AFTER_S = .8, AFTER_R = .8;

    private LandBlast() {}

    /**
     * Where it goes off.
     *
     * @param high   of the charge over the ground, m
     * @param hole   radius of the crater, m; 0: none
     * @param volume of the crater, m³
     * @param open   how far the ground lies open round it, m, to the walls of the bowl it stands in
     * @param few    soil in one stream a class of speed, the same in sum: for what is far or one of many
     * @param round  the kinds of ground its wave may pass over
     * @param stays  share of its gas, and of what the gas takes along, that is given here; the rest is told of by the openings it leaves through
     */
    public record Place(Soil soil, double high, double hole, double volume, double open, boolean few, Map<Dust, Scene.Lies> round, double stays) {
        public Place(Soil soil, double high, double hole, double volume, double open, boolean few, Map<Dust, Scene.Lies> round) {
            this(soil, high, hole, volume, open, few, round, 1);
        }
    }

    /** The event's point is the charge. */
    public static MatterSource of(Shot c, Place at, long seed) {
        if (!(c.kg() > 0) && !(c.fuel() > 0)) return MatterSource.NONE;
        List<Emitter> out = new ArrayList<>();
        Soil g = at.soil;
        double high = Math.max(0, at.high), kg = at.hole > 0 ? at.volume * g.density() : 0;
        // the gas takes the small dust along, with that of the soil too slow to leave the crater: so soot and dust are one cloud, as sampled over open
        // detonations, 0.13 to 0.20 kg of PM10 a kilogram of TNT (Aurell and others 2011); here 0.17
        products(out, c, high, small(g, kg, WITH_GAS).plus(small(g, kg, COLUMN * SLOWEST * (1 - AFTER_DUST))), g.dust(), seed);
        fuel(out, c, high, g.dust(), seed + 1);
        if (at.stays < 1) out.replaceAll(e -> new Emitter(e.total().times(at.stays), e.keys(), e.dust(), e.uneven(), e.seed()));
        if (kg > 0) {
            after(out, at.hole, small(g, kg, COLUMN * SLOWEST * AFTER_DUST), g.dust(), -high, at.few, seed + 4);
            thrown(out, g, kg, at.hole, -high, STEEP, at.few, true, seed);
            skirt(out, g, kg, at.hole, c.kg(), -high, at.open, seed + 3);
        }
        return new MatterSource(out, c.kg() > 0 ? wave(at.round, c.kg(), high, at.hole) : null);
    }

    /** Small dust of {@code kg} of broken ground: of hard ground the crushed part is the whole mixture, shared as COMBIC shares it. */
    private static Amounts small(Soil g, double kg, double share) {
        double crushed = kg * g.fines() * share / ALL;
        return g.loose() ? g.air(kg * share * SMALL, 0) : g.air(crushed * FINE, crushed * COARSE);
    }

    /** Hot gas in a ball that grows as it expands, with its soot and the small dust of {@code broken} kg of ground. */
    public static void products(List<Emitter> out, Shot c, Soil g, double broken, long seed) {
        products(out, c, 0, small(g, broken, WITH_GAS), g.dust(), seed);
    }

    static void products(List<Emitter> out, Shot c, double high, Amounts taken, Dust dust, long seed) {
        double kg = c.kg();
        if (!(kg > 0)) return;
        double w = Math.cbrt(kg), volume = kg * GAS * 1500 / 1212, free = Math.cbrt(volume * 3 / (4 * Math.PI)), r = Math.min(Fireball.BALL * w, free * Math.cbrt(1 + Math.clamp(1 - high / free, 0, 1)));
        Amounts a = Amounts.heat(kg * Fireball.HE_HEAT).plus(Amounts.gas(kg * GAS)).plus(Amounts.matter(kg * c.carbon() * LEFT * SOOT, 0, 0, 0)).plus(taken).plus(Amounts.outward(kg * STIR / Amounts.RHO));
        out.add(Emitter.of(a, 0, .02 * w, 6, course(f -> Math.pow(f, 1.5), f -> {
            double now = r * Math.sqrt(Math.max(f, .02));
            return Shape.ball(0, FuelBall.onGround(now, high), 0, now);
        }), dust, .9, seed));
    }

    /** The fuel burns in a ball of its own size, place and time ({@link FuelBall}); the spray keeps its flight, the ground stops its fall. */
    static void fuel(List<Emitter> out, Shot c, double high, Dust dust, long seed) {
        double kg = c.fuel();
        if (!(kg > 0) || !(c.joules() > 0)) return;
        double d = FuelBall.diameter(kg), s = FuelBall.seconds(kg), down = high > .5 * d ? c.vy() : 0, m = kg / Amounts.RHO;
        Amounts a = Amounts.heat(kg * c.joules() * (1 - SHINES)).plus(Amounts.matter(kg * c.soot() * SPRAYED * SOOT, 0, 0, 0)).plus(Amounts.push(m * c.vx(), m * down, m * c.vz()))
                // it runs to the ball's edge while the ball grows, a fifth of the time
                .plus(Amounts.outward(m * .5 * d / (.2 * s)));
        // burnt at the surface of what is left: the rest falls as (1 - f)³
        out.add(Emitter.of(a, 0, s, 10, course(f -> 1 - Math.pow(1 - f, 3), f -> {
            double t = Math.clamp(f, .01, .999) * s;
            return Shape.ball(0, FuelBall.height(d, s, t, high), 0, FuelBall.radius(d, s, t));
        }), dust, .9, seed));
    }

    /** The stem, from what was given so far. {@code few}: in half the time, so that a step of many has no more sources than it can pay for. */
    private static void after(List<Emitter> out, double hole, Amounts taken, Dust dust, double floor, boolean few, long seed) {
        Amounts from = Amounts.NONE;
        double wide = 0;
        for (int i = 0; i < out.size(); i++) {
            Emitter e = out.get(i);
            Amounts t = e.total(), hot = new Amounts(t.soot(), 0, 0, 0, 0, t.heat(), t.heat() / G, 0, 0, 0, 0).times(AFTER);
            wide = Math.max(wide, Math.cbrt(t.gas() * 3 / (4 * Math.PI)));
            from = from.plus(hot);
            out.set(i, new Emitter(t.plus(hot.times(-1)), e.keys(), e.dust(), e.uneven(), e.seed()));
        }
        if (!(from.heat() > 0)) return;
        double r = Math.max(hole, AFTER_R * wide);
        Shape foot = Shape.column(0, floor, 0, 0, r, 0, r);
        out.add(Emitter.of(from.plus(taken), 0, AFTER_S * (few ? .5 : 1) * Math.pow(from.heat() / AFTER, .25), 24, course(f -> 1 - (1 - f) * (1 - f), f -> foot), dust, .9, seed));
    }

    /** Soil leaves at .55·√(gR)·u^(−1/3µ) for the share u of it nearer the middle: Housen, Schmidt and Holsapple 1983. */
    static double speed(double hole, double share) {
        return .55 * Math.sqrt(G * hole) * Math.pow(Math.max(share, .008), -1 / (3 * .41));
    }

    /**
     * {@code kg} of ground thrown out of a hole of radius {@code hole}, m, {@code steep} degrees over the ground, from {@code floor} m over the event's point: in jets, each a stream for a class of speed.
     *
     * @param gas products over the crater have taken the small dust of the slowest
     */
    public static void thrown(List<Emitter> out, Soil g, double kg, double hole, double floor, double steep, boolean few, boolean gas, long seed) {
        if (!(kg > 0)) return;
        // lumps are not matter of the air
        double grains = g.loose() ? kg * (1 - g.fines()) * (1 - g.lumps()) : 0, piece = !g.loose() ? PIECE : g.lumps() > 0 ? LUMP : g.grain();
        double stop0 = 4 * piece * g.grainDensity() / (3 * Amounts.RHO * .5), slows = falls(g.grain(), g.grainDensity()) / G;
        // grains are seen as a curtain
        Amounts seen = Amounts.grains(grains > 0 ? grains * 3 / (g.grainDensity() * g.grain()) : 0), all = seen.plus(small(g, kg, COLUMN));
        for (int c = 1; c < CLASSES.length; c++) {
            int jets = few ? 1 : JETS[c - 1];
            double part = (CLASSES[c] - CLASSES[c - 1]) / (1 - CLASSES[0]), v = speed(hole, .5 * (CLASSES[c] + CLASSES[c - 1])), sum = 0;
            double[] weight = new double[jets];
            for (int i = 0; i < jets; i++) sum += weight[i] = 1 + .5 * (2 * Unevenness.hash((int) seed, i, 0, c) - 1);
            for (int i = 0; i < jets; i++) {
                boolean one = jets == 1;
                double az = 2 * Math.PI * (i + Unevenness.hash((int) seed, i, 1, c)) / jets, el = one ? Math.PI / 2 : Math.toRadians(Math.min(85, steep + VARIES * (2 * Unevenness.hash((int) seed, i, 2, c) - 1)));
                double foot = one ? 0 : .4 * hole, wide = one ? .7 * hole : .2 * hole, x = Math.cos(az) * Math.cos(el), y = Math.sin(el), z = Math.sin(az) * Math.cos(el);
                double mine = part * weight[i] / sum, rise = v * y / G, s = Math.clamp(rise, .05, SHEDS), stop = Math.max(stop0, together(kg * mine, 2 * wide));
                double run = stop * Math.log1p(v * s / stop), end = wide + SPREAD * run, air = Amounts.RHO * Math.PI * run * (wide * wide + wide * end + end * end) / 3;
                // grains and the air they fly through end at one speed at most
                double flying = grains * mine, push = flying * v * 2 * rise / (2 * rise + slows) * air / Math.max(air + flying, 1e-9) / Amounts.RHO;
                out.add(Emitter.of((gas && c == CLASSES.length - 1 ? seen : all).times(mine).plus(Amounts.push(push * x, push * y, push * z)), 0, s, 6, course(f -> f, f -> {
                    double t = f * s, way = stop * Math.log1p(v * t / stop), up = Math.max(way * y - .5 * G * t * t, .1);
                    return Shape.column(Math.cos(az) * foot, floor, Math.sin(az) * foot, x * way, up, z * way, wide + SPREAD * way);
                }), g.dust(), 0, seed + 10 * c + i));
            }
        }
    }

    /** Fall speed of a grain in air, m/s: Ferguson and Church 2004. */
    private static double falls(double grain, double density) {
        double w = (density / Amounts.RHO - 1) * G * grain * grain;
        return grain > 0 ? w / (18 * 1.48e-5 + Math.sqrt(.75 * .4 * w * grain)) : 0;
    }

    /** Way over which a stream slows as one body: it has swept its own mass of air. */
    private static double together(double kg, double from) {
        double way = 0, mass = 0;
        while (mass < kg && way < 200) {
            double half = .5 * from + SPREAD * way;
            mass += Amounts.RHO * Math.PI * half * half * .25;
            way += .25;
        }
        return way;
    }

    /**
     * Coarse dust of {@code broken} kg of ground that the gas of {@code kg} TNT drives out along the ground: a ring. The walls of a bowl, {@code open} m away, turn the gas up: the
     * dust stays between them.
     */
    public static void skirt(List<Emitter> out, Soil g, double broken, double hole, double kg, double floor, double open, long seed) {
        // walls nearer than its own crater go with it
        double w = Math.cbrt(kg), free = SKIRT_R * w, reach = open > hole ? Math.min(free, open) : free, dust = broken * (g.loose() ? SKIRT : g.fines() * SKIRT / ALL), width = .25 * reach, s = Math.max(SKIRT_S, (reach - hole) / SKIRT_V);
        if (!(dust > 0) || !(reach > hole)) return;
        Amounts a = (g.loose() ? g.air(0, dust * LARGE) : g.air(dust * FINE, dust * COARSE)).plus(Amounts.outward(dust * (reach - hole) / s / Amounts.RHO));
        // even over the disc it runs across
        out.add(Emitter.of(a, 0, s, 6, course(f -> {
            double at = hole + (reach - hole) * f;
            return (at * at - hole * hole) / (reach * reach - hole * hole);
        }, f -> {
            double at = hole + (reach - hole) * f;
            return Shape.ring(floor, Math.max(0, at - width), at, w * (.3 + .7 * f));
        }), g.dust(), .9, seed));
    }

    /**
     * Dust the wind behind the wave lifts from bare ground, by distance over ∛W, for one kilogram, m² of fine dust on a square metre; it grows as W^.2. From the
     * entrainment law of Gaj and Small 1991, a fifth of it: this wind lasts hundredths of a second (est.). Then when it comes, how long it blows and how
     * high it leaves the layer, all over ∛W. A turf gives a little where it is torn, sand a little more than soil.
     */
    private static final double[] AT = {.33, .5, .76, 1.16, 1.77, 2.69, 4.09, 6.22, 9.47, 14.4, 21.9}, LIFTS = {95, 53, 26, 10.7, 4.15, 1.75, .76, .31, .098, .016, 0},
            COMES = {0, .0001, .0002, .0005, .0012, .0027, .0057, .0111, .0199, .0338, .0554}, BLOWS = {.0019, .002, .0018, .0015, .0016, .0022, .0031, .004, .0048, .0057, .0064},
            TOP = {.15, .147, .136, .114, .105, .121, .153, .189, .226, .276, .324}, TORN = {.0123, .0123, .0123, .0123, .0123, .0123, .0121, .0114, .009, .0026, 0};

    /**
     * Fine dust that lies on what is hard and dry under the sky, kg/m²: for streets with little traffic AP-42, 13.2.1, has 2.5 g in 1996 and 0.6 g in
     * 2011. presentation: twice the later one, so that a wave is seen to run along a street. The same wind takes it, but no more than there is.
     */
    private static final double SETTLED = .0012;
    /** The same as the engine counts it, m² on a square metre; it lies there once ({@link Front#once}). */
    static final double LIES = SETTLED * FINE;

    /** The wave of {@code kg} TNT {@code high} m over the ground, past its crater of radius {@code hole}. */
    public static Front wave(Map<Dust, Scene.Lies> round, double kg, double high, double hole) {
        double w = Math.cbrt(kg), grows = Math.pow(kg, .2);
        int from = 0;
        // under a charge in the air the wind has a long way to the ground
        while (from < AT.length - 2 && AT[from] * w < Math.max(hole, high)) from++;
        int n = AT.length - from;
        double[] r = new double[n], comes = new double[n], blows = new double[n], top = new double[n];
        // the same order in every game
        List<Dust> kinds = round.keySet().stream().sorted(Comparator.comparing(Dust::name)).toList();
        double[][] fine = new double[kinds.size()][n], coarse = new double[kinds.size()][n], mist = new double[kinds.size()][n];
        double[] once = new double[kinds.size()];
        for (int d = 0; d < once.length; d++) if (round.get(kinds.get(d)) == Scene.Lies.SETTLED) once[d] = LIES;
        for (int i = 0; i < n; i++) {
            int k = i + from;
            r[i] = AT[k] * w;
            comes[i] = COMES[k] * w;
            blows[i] = BLOWS[k] * w;
            top[i] = TOP[k] * w;
            double loose = LIFTS[k] * grows;
            for (int d = 0; d < kinds.size(); d++) {
                Scene.Lies lies = round.get(kinds.get(d));
                double m = switch (lies) {
                    case LOOSE, SNOW -> loose;
                    case SAND -> 1.06 * loose;
                    case TURF -> TORN[k];
                    case SETTLED -> Math.min(LIES, loose);
                };
                if (lies == Scene.Lies.SNOW) mist[d][i] = m * (1 + COARSE / FINE);
                else {
                    fine[d][i] = m;
                    coarse[d][i] = m * COARSE / FINE;
                }
            }
        }
        return new Front(r, comes, blows, top, kinds, fine, coarse, mist, new double[n], 60).lying(once);
    }

    interface Share {
        double at(double f);
    }

    interface Form {
        Shape at(double f);
    }

    static Emitter.Course course(Share share, Form form) {
        return new Emitter.Course() {
            @Override
            public double share(double f) {
                return share.at(f);
            }

            @Override
            public Shape shape(double f) {
                return form.at(f);
            }
        };
    }
}
