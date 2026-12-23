package ua.zentix.blast.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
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
 * What a charge on land or over it puts into the air: hot products with their soot, soil of the crater in jets, a skirt of coarse dust along the
 * ground and the dust its wave lifts. Only causes, in kilograms, joules and metres a second; the cloud's shape is the engine's.
 */
final class LandBlast {
    private static final double G = 9.81;
    /** Mass extinctions, m²/kg, 3/(density·size): dust of 3-40 µm and of 120-400 µm in a kilogram of a real mixture, the smallest and the largest alone, soot. */
    static final double FINE = 107, COARSE = 1.56, SMALL = 196, LARGE = 7.8, SOOT = 1e4;
    /** Free carbon of TNT that outlives the ball, kg/kg: 98.5 % of all carbon burns (EPA/600/R-98/103). */
    private static final double SOOTY = .19 * .03;
    /** Gas a kilogram leaves, m³ at rest and room temperature, and the stir its burst leaves in the air, m/s·kg/kg (est.). */
    private static final double GAS = .7, STIR = 200;
    /** Shares of a crater's soil that go up as small dust with the gas and in the column, and as coarse dust along the ground: COMBIC, ARL-TR-1831, table B-9. */
    private static final double WITH_GAS = .00253, COLUMN = .00734, SKIRT = 1.875 * (WITH_GAS + COLUMN);
    /** Of hard ground only what is crushed turns to dust: this share of the mass (est.). */
    private static final double CRUSHED = .005;
    /** Ends of the classes of speed thrown soil falls into, shares of its mass, and in how many jets each flies: crater rays number six to ten (est.). */
    private static final double[] CLASSES = {.008, .04, .15, .5, 1};
    private static final int[] JETS = {8, 8, 4, 1};
    /** A stream of soil widens by this a metre of its way, sheds dust this long at most, s, and is of lumps this big, m (est.). */
    private static final double SPREAD = .07, SHEDS = 2, LUMP = .05;
    private static final double SKIRT_S = .5;

    private LandBlast() {}

    /** Ground as it is dug and lifted. */
    private enum Ground {
        BARE(1600, .5), GRASS(1600, .5), SAND(1600, 0), SNOW(400, 0), HARD(2300, 1);

        final double density, lumps;

        Ground(double density, double lumps) {
            this.density = density;
            this.lumps = lumps;
        }

        Amounts dust(double fine, double coarse) {
            return this == SNOW ? Amounts.matter(0, 0, 0, fine + coarse) : Amounts.matter(0, fine, coarse, 0);
        }
    }

    /**
     * @param soft the ground is soil, sand or snow; {@code grass}: under a turf
     * @param round the kinds of ground its wave may pass over
     */
    static MatterSource of(Shown.Seen s, Dust dust, boolean soft, boolean grass, Map<Dust, Scene.Lies> round, long seed) {
        List<Emitter> out = new ArrayList<>();
        double kg = s.kg(), w = Math.cbrt(kg), high = s.high();
        Ground g = !soft ? Ground.HARD : dust == Dust.SAND ? Ground.SAND : dust == Dust.SNOW ? Ground.SNOW : grass ? Ground.GRASS : Ground.BARE;
        // radius .325·∛W, half as deep; rock gives a fifth less
        double hole = s.digs() ? .325 * w * (g == Ground.HARD ? .8 : 1) : 0, soil = Math.PI / 2 * hole * hole * hole * g.density;
        double slowest = (1 - CLASSES[3]) / (1 - CLASSES[0]);
        products(out, kg, high, small(g, soil, WITH_GAS).plus(small(g, soil, COLUMN * slowest)), dust, seed);
        if (soil > 0) {
            thrown(out, g, soil, hole, -high, dust, seed);
            skirt(out, g, soil, hole, w, -high, dust, seed);
        }
        return new MatterSource(out, wave(round, kg, high, hole));
    }

    private static Amounts small(Ground g, double soil, double share) {
        // the crushed part of hard ground is the whole mixture, shared as COMBIC shares it
        double crushed = soil * CRUSHED * share / (WITH_GAS + COLUMN + SKIRT);
        return g == Ground.HARD ? g.dust(crushed * FINE, crushed * COARSE) : g.dust(soil * share * SMALL, 0);
    }

    /** Hot gas in a ball that grows as it expands, with its soot and the small dust it takes along. */
    static void products(List<Emitter> out, double kg, double high, Amounts taken, Dust dust, long seed) {
        double w = Math.cbrt(kg), volume = kg * GAS * 1500 / 1212, free = Math.cbrt(volume * 3 / (4 * Math.PI)), r = Math.min(Shown.BALL * w, free * Math.cbrt(1 + Math.clamp(1 - high / free, 0, 1)));
        Amounts a = Amounts.heat(kg * Fireball.HEAT).plus(Amounts.gas(kg * GAS)).plus(Amounts.matter(kg * SOOTY * SOOT, 0, 0, 0)).plus(taken).plus(Amounts.outward(kg * STIR / Amounts.RHO));
        out.add(Emitter.of(a, 0, .02 * w, 6, course(f -> Math.pow(f, 1.5), f -> {
            double now = r * Math.sqrt(Math.max(f, .02));
            return Shape.ball(0, Math.max(0, now - high) * .45, 0, now);
        }), dust, .9, seed));
    }

    /** Soil leaves at .55·√(gR)·u^(−1/3µ) for the share u of it nearer the middle: Housen, Schmidt and Holsapple 1983. */
    static double speed(double hole, double share) {
        return .55 * Math.sqrt(G * hole) * Math.pow(Math.max(share, .008), -1 / (3 * .41));
    }

    private static void thrown(List<Emitter> out, Ground g, double soil, double hole, double floor, Dust dust, long seed) {
        boolean hard = g == Ground.HARD;
        // grains of a millimetre are seen as a curtain; lumps are not matter of the air
        double grains = hard ? 0 : soil * (1 - g.lumps), stop0 = 4 * (hard ? .01 : g.lumps > 0 ? LUMP : .001) * 2650 / (3 * Amounts.RHO * .5);
        Amounts seen = Amounts.grains(grains * 3 / (2650 * (g == Ground.SAND ? 3.5e-4 : 1e-3))), small = small(g, soil, COLUMN);
        for (int c = 1; c < CLASSES.length; c++) {
            int jets = JETS[c - 1];
            double part = (CLASSES[c] - CLASSES[c - 1]) / (1 - CLASSES[0]), v = speed(hole, .5 * (CLASSES[c] + CLASSES[c - 1])), sum = 0;
            double[] weight = new double[jets];
            for (int i = 0; i < jets; i++) sum += weight[i] = 1 + .5 * (2 * Unevenness.hash((int) seed, i, 0, c) - 1);
            for (int i = 0; i < jets; i++) {
                boolean one = jets == 1;
                double az = 2 * Math.PI * (i + Unevenness.hash((int) seed, i, 1, c)) / jets, el = one ? Math.PI / 2 : Math.toRadians(35 + 20 * Unevenness.hash((int) seed, i, 2, c));
                double foot = one ? 0 : .4 * hole, wide = one ? .7 * hole : .2 * hole, x = Math.cos(az) * Math.cos(el), y = Math.sin(el), z = Math.sin(az) * Math.cos(el);
                double mass = soil * part * weight[i] / sum, rise = v * y / G, s = Math.clamp(rise, .05, SHEDS), stop = Math.max(stop0, together(mass, 2 * wide));
                double run = stop * Math.log1p(v * s / stop), end = wide + SPREAD * run, air = Amounts.RHO * Math.PI * run * (wide * wide + wide * end + end * end) / 3;
                // grains and the air they fly through end at one speed at most
                double flying = grains * mass / soil, push = flying * v * 2 * rise / (2 * rise + .4) * air / Math.max(air + flying, 1e-9) / Amounts.RHO;
                out.add(Emitter.of((c == CLASSES.length - 1 ? seen : seen.plus(small)).times(mass / soil).plus(Amounts.push(push * x, push * y, push * z)), 0, s, 6, course(f -> f, f -> {
                    double t = f * s, way = stop * Math.log1p(v * t / stop), up = Math.max(way * y - .5 * G * t * t, .1);
                    return Shape.column(Math.cos(az) * foot, floor, Math.sin(az) * foot, x * way, up, z * way, wide + SPREAD * way);
                }), dust, 0, seed + 10 * c + i));
            }
        }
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

    /** Coarse dust driven out along the ground: a ring that reaches 4·∛W m in half a second (Ebersole and others 1980). */
    private static void skirt(List<Emitter> out, Ground g, double soil, double hole, double w, double floor, Dust dust, long seed) {
        double reach = 4 * w, kg = soil * (g == Ground.HARD ? CRUSHED * SKIRT / (WITH_GAS + COLUMN + SKIRT) : SKIRT), width = .25 * reach;
        Amounts a = (g == Ground.HARD ? g.dust(kg * FINE, kg * COARSE) : g.dust(0, kg * LARGE)).plus(Amounts.outward(kg * (reach - hole) / SKIRT_S / Amounts.RHO));
        out.add(Emitter.of(a, 0, SKIRT_S, 6, course(f -> {
            double at = hole + (reach - hole) * f;
            return (at * at - hole * hole) / (reach * reach - hole * hole);
        }, f -> {
            double at = hole + (reach - hole) * f;
            return Shape.ring(floor, Math.max(0, at - width), at, w * (.3 + .7 * f));
        }), dust, .9, seed + 3));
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

    static Front wave(Map<Dust, Scene.Lies> round, double kg, double high, double hole) {
        double w = Math.cbrt(kg), grows = Math.pow(kg, .2);
        int from = 0;
        // under a charge in the air the wind has a long way to the ground
        while (from < AT.length - 2 && AT[from] * w < Math.max(hole, high)) from++;
        int n = AT.length - from;
        double[] r = new double[n], comes = new double[n], blows = new double[n], top = new double[n];
        // the same order in every game
        List<Dust> kinds = round.keySet().stream().sorted(Comparator.comparing(Dust::name)).toList();
        double[][] fine = new double[kinds.size()][n], coarse = new double[kinds.size()][n], mist = new double[kinds.size()][n];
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
                    case SETTLED -> Math.min(SETTLED * FINE, loose);
                };
                if (lies == Scene.Lies.SNOW) mist[d][i] = m * (1 + COARSE / FINE);
                else {
                    fine[d][i] = m;
                    coarse[d][i] = m * COARSE / FINE;
                }
            }
        }
        return new Front(r, comes, blows, top, kinds, fine, coarse, mist, new double[n], 60);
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
