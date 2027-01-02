package ua.zentix.matter;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Front;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Smoke and dust made with the engine's public types alone, by quantities anyone can look up: a campfire, a factory chimney, ground fog, a
 * dust storm. What goes wrong here is the engine's fault, never a weapon law's. Each is played, checked by numbers and photographed.
 */
final class LabExamples {
    private LabExamples() {}

    /** Mass extinction, m²/kg: fresh soot, wood smoke, and drops of fog and steam (5 µm: 3/(2ρr)). */
    static final double SOOT = 8_700, WOOD_SMOKE = 4_500, DROPS = 300;

    /** Wood smoke: droplets of tar smaller than the light's waves, which throw back the blue; a thick cloud of it is grey. */
    private static final Dust WOOD = Dust.of("wood smoke", 0.50, 0.57, 0.66);

    /** Fire of dry wood, 50 kW: 15 MJ a kilogram, a third of the heat radiated, 3 % of the wood leaving as smoke and 0.1 % as soot (est.). */
    static MatterSource campfire(double seconds, long seed) {
        double watts = 50_000, wood = watts / 15e6;
        Amounts second = Amounts.matter(wood * 0.001 * SOOT, wood * 0.03 * WOOD_SMOKE, 0, 0).plus(Amounts.heat(watts * 2 / 3));
        return MatterSource.of(Emitter.steady(second.times(seconds), 0, seconds, Shape.disc(0, 0, 0, 0.7, 0.6), WOOD, 0.5, seed));
    }

    /** Mouth of a chimney {@code height} m high, 1.5 m in radius: 30 m³ of gas a second at 150 °C leaves at 4 m/s with 5 g of soot and 0.4 kg of drops. */
    static MatterSource chimney(double height, double seconds, long seed) {
        double gas = 30, speed = 4, kelvin = 130, joules = Amounts.RHO * Amounts.T / (Amounts.T + kelvin) * gas * Amounts.CP * kelvin;
        Amounts second = Amounts.matter(0.005 * SOOT, 0, 0, 0.4 * DROPS).plus(Amounts.heat(joules)).plus(Amounts.gas(gas * Amounts.T / (Amounts.T + kelvin))).plus(Amounts.push(0, gas * speed, 0));
        return MatterSource.of(Emitter.steady(second.times(seconds), 0, seconds, Shape.disc(0, height, 0, 1.5, 1), Dust.GREY, 0.3, seed));
    }

    /** A barrel's pool of diesel oil, 4 MW: 43 MJ a kilogram, 0.3 of it radiated, 6 % of it leaving as soot (est.). */
    static MatterSource oil(double seconds, long seed) {
        double watts = 2.4e6, kilos = watts / 43e6;
        Amounts second = Amounts.matter(kilos * 0.04 * SOOT, 0, 0, 0).plus(Amounts.heat(watts * .7));
        return MatterSource.of(Emitter.steady(second.times(seconds), 0, seconds, Shape.column(0, 0, 0, 0, 2.7, 0, 1.26), Dust.GREY, 0.4, seed));
    }

    /** Fog over {@code radius} m of low ground, 3 m deep: 50 m of sight (3.9 over it is its extinction), 2 K colder than the air over it. */
    static MatterSource fog(double radius, double seconds, long seed) {
        double volume = Math.PI * radius * radius * 3;
        Amounts all = Amounts.matter(0, 0, 0, volume * 3.912 / 50).plus(new Amounts(0, 0, 0, 0, 0, -Amounts.G * 2 / Amounts.T * volume, 0, 0, 0, 0, 0));
        return MatterSource.of(Emitter.steady(all, 0, seconds, Shape.disc(0, 0, 0, radius, 3), Dust.WATER, 0.6, seed));
    }

    /**
     * The gust front that runs out from under a thunderstorm at {@code speed} m/s: from sand it lifts two grams of fine dust a square metre
     * (600 m²/kg), from other ground a tenth of it, for twenty seconds at each place, up to 25 m.
     */
    static MatterSource storm(double from, double to, double speed) {
        int n = 24; double[] r = new double[n], arrival = new double[n], duration = new double[n], top = new double[n];
        List<Dust> kinds = List.of(Dust.SAND, Dust.EARTH); double[][] fine = new double[2][n], coarse = new double[2][n], mist = new double[2][n];
        for (int i = 0; i < n; i++) {
            r[i] = from + (to - from) * i / (n - 1); arrival[i] = (r[i] - from) / speed; duration[i] = 20; top[i] = 25;
            for (int k = 0; k < 2 && i < n - 1; k++) { fine[k][i] = 1.2 / (k == 0 ? 1 : 10); coarse[k][i] = 0.1 * fine[k][i]; }
        }
        return new MatterSource(List.of(), new Front(r, arrival, duration, top, kinds, fine, coarse, mist, new double[n], 1));
    }

    /** What an example must hold when it has been played. */
    private interface Check { String fault(MatterEngine e, Amounts given); }

    private record Example(String name, LabWorld world, MatterSource source, float y, float windX, float windZ, float seconds, float step, int slots, float[] eye, MatterLab.Light light, Check check) {}

    private static final double[] ALL = null;
    /** Soot, fine, coarse dust and mist held in a box. */
    private static double matter(MatterEngine e, double... box) { double[] h = LabReads.held(e, box.length == 0 ? ALL : box); return h[0] + h[1] + h[2] + h[4]; }

    private static String lost(MatterEngine e, Amounts given) {
        double held = matter(e), all = given.matter(); return Math.abs(held / all - 1) > .02 ? String.format(Locale.ROOT, "holds %.1f of %.1f m² given", held, all) : null;
    }

    private static final double W = 1000;

    private static LabWorld plain() { return new LabWorld(-64, -64, 128, 128, -8, 24); }

    private static List<Example> all() {
        LabWorld camp = new LabWorld(-32, -32, 64, 64, -8, 24); camp.box(-1, 0, 2, 2, 1, 3, 2); camp.box(-7, 0, 4, -2, 4, 8, 2); camp.box(-6, 0, 4, -3, 3, 7, 0);       // a log and a hut
        LabWorld works = new LabWorld(-64, -64, 128, 128, -8, 48); works.box(-3, 0, -3, 4, 34, 4, 2); works.box(-1, 1, -1, 2, 34, 2, 0); works.box(-30, 0, 5, 4, 10, 30, 2);
        LabWorld low = new LabWorld(-64, -64, 128, 128, -16, 24); for (int i = 0; i < 6; i++) low.box(-40 + 3 * i, -1 - i, -40 + 3 * i, 41 - 3 * i, -i, 41 - 3 * i, 0);      // a hollow of steps, with a barn in it
        low.box(-12, -6, 4, -2, 1, 12, 2);
        LabWorld desert = new LabWorld(-64, -64, 128, 128, -8, 24); desert.ground = Dust.SAND; desert.box(-10, 0, -6, 2, 7, 6, 2); desert.box(-9, 0, -5, 1, 6, 5, 0); desert.box(14, 0, 8, 22, 12, 16, 2);
        return List.of(
                new Example("campfire", camp, campfire(20, 3), 0, 1.2f, .3f, 9, .1f, 192, new float[]{3, 1.7f, -13, 2, 5, 0, 65}, MatterLab.Light.DAY, (e, g) -> {
                    double up = matter(e, -W, 3, -W, W, W, W), down = matter(e, 0, 0, -W, W, W, W), n = matter(e);          // a cold source leaves it all under the first metres
                    return up < .25 * n ? String.format(Locale.ROOT, "the smoke does not rise: %.2f of it over 3 m", up / n) : down < .8 * n ? "the wind does not carry it" : null;
                }),
                new Example("oil", plain(), oil(20, 7), 0, 4, 1, 3.2f, .05f, 256, new float[]{0, 1.6f, -25, 1.5f, 3, 0, 28}, MatterLab.Light.DAY, (e, g) -> null),
                new Example("chimney", works, chimney(34, 40, 5), 0, 4, .7f, 10, .1f, 256, new float[]{20, 2, -95, 22, 34, 0, 60}, MatterLab.Light.LOW, (e, g) -> {
                    double n = matter(e), high = matter(e, -W, 32, -W, W, W, W), far = matter(e, 10, 0, -W, W, W, W);
                    return high < .9 * n ? "the plume sinks" : far < .4 * n ? "the wind does not bend it" : null;
                }),
                new Example("fog", low, fog(30, 4, 7), -6, .4f, .1f, 15, .1f, 256, new float[]{8, 5, -52, 0, -4, 0, 60}, MatterLab.Light.DULL, (e, g) -> {
                    double n = matter(e), high = matter(e, -W, 3, -W, W, W, W); return high > .1 * n ? "the fog does not lie" : null;
                }),
                new Example("storm", desert, storm(180, 420, 15), 0, 9, 2, 9, .1f, 320, new float[]{-6, 4, -40, 0, 9, 0, 70}, MatterLab.Light.DAY, (e, g) -> {
                    double here = matter(e, -60, 0, -W, -20, W, W), house = matter(e, -9, 0, -5, 1, 6, 5); return here < 1 ? "no dust where the front has been" : house > 1e-3 * here ? "dust in a shut house" : null;
                }));
    }

    /** Plays the examples ({@code only=fog}), saves {@code examples.jpg}, a row for each at a third and at the end; {@code every=8}: and each eighth step of the second half; {@code angle}: of a cell seen from the eye, rad. */
    static void run(File out, Map<String, String> set) throws Exception {
        List<String> only = set.containsKey("only") ? Arrays.asList(set.get("only").split(",")) : null; boolean bad = false; MatterLab last = null; int n = 0;
        for (Example x : all()) {
            if (only != null && !only.contains(x.name)) continue;
            MatterLab lab = new MatterLab(x.world, x.slots, out); MatterEngine e = lab.engine; lab.light = x.light; 
            if (last != null) lab.sheet.addAll(last.sheet);
            if (x.world.ground == Dust.SAND) lab.turf = new float[]{.47f, .39f, .26f};
            float[] c = x.eye; if (set.containsKey("angle")) e.law.angle = Float.parseFloat(set.get("angle")); e.law.windX = x.windX; e.law.windZ = x.windZ; e.eye(c[0], c[1], c[2]);
            Front front = x.source.wave(); if (front != null) e.wave(front, -260, 0, 0, 9);
            Amounts given = Amounts.NONE; int steps = Math.round(x.seconds / x.step); long t0 = System.nanoTime();
            for (int k = 0; k < steps; k++) {
                List<Release> now = new ArrayList<>();
                for (Emitter m : x.source.emitters()) { Release r = Release.of(m, 0, x.y, 0, k * x.step, (k + 1) * x.step); if (r != null) { now.add(r); given = given.plus(r.amounts()); } }
                e.step(x.step, now);
                if (set.containsKey("log") && k % 10 == 9) lab.log(x.name);
                if (k == steps / 3 || k == steps - 1 || set.containsKey("every") && k % Integer.parseInt(set.get("every")) == 0 && k >= steps / 2) lab.shoot(c[0], c[1], c[2], c[3], c[4], c[5], c[6]);
            }
            String fault = front == null ? lost(e, given) : null; if (fault == null) fault = x.check.fault(e, given);
            double[] h = LabReads.held(e);
            System.out.printf(Locale.ROOT, "%s: %s; given %.1f m², held soot %.1f fine %.1f coarse %.1f mist %.1f heat %.1f; top %.0f m, bricks %d, %.0f s%n", x.name, fault == null ? "holds" : "FAILS, " + fault, given.matter(), h[0], h[1], h[2], h[4], h[3], e.top, e.bricksInUse(), (System.nanoTime() - t0) / 1e9);
            bad |= fault != null; e.close(); last = lab; n++;
        }
        if (n > 0) last.save(set.getOrDefault("name", "examples"), 2);
        if (bad) System.exit(1);
    }
}
