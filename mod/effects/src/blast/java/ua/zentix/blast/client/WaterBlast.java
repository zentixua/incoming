package ua.zentix.blast.client;

import java.util.ArrayList;
import java.util.List;
import ua.zentix.blast.law.Water;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.matter.source.Unevenness;

/**
 * What a charge in water throws up: a column of drops, whose height and width go by the depth over ∜W, and the spray its fall drives out along the
 * water. Swisdak 1978, NSWC/WOL/TR 76-116 part II, table 14, for TNT; his numbers are for safe distances, seen ones are 1.4 times lower and 1.3 times
 * narrower. A deep charge heaves a low dome, a very deep one shows nothing.
 */
public final class WaterBlast {
    /** Depth over ∜W, height and radius over ∛W. */
    private static final double[] DEEP = {0, 1, 1.5, 2, 4, 5, 6, 7, 9, 12}, HIGH = {29.7, 38.6, 29, 20.6, 17.1, 15.4, 9.5, 5.9, 5.9, 0}, WIDE = {8.3, 8.3, 10, 12.8, 12.8, 10.6, 8.5, 6.4, 2.3, 0};
    /** Of the energy so much lifts water: a million tonnes 1800 m high by 23 kt (Glasstone and Dolan, 2.52), kg·m a kilogram of TNT. */
    private static final double LIFTS = 1e9 * 1800 / 23e6;
    private static final double G = 9.81;
    /**
     * Water thrown up is threads and drops of some 4 mm (est.): of half a millimetre it hid so much that the column had no shade and an edge like cut
     * paper. What its fall splashes up hides so much, m² a kilogram of the column (est.: .0015 of it in drops of 50 µm).
     */
    private static final double DROP = 4e-3, SPRAY = .045;
    /** Height of the ring of spray as it leaves, of the column's radius (est.): lower it lay on the water as a flat white sheet. */
    private static final double CREST = .3;
    /**
     * All of it is mist, which the air carries off, under a column so high, m; of a lower one its height's share: water that falls slower breaks into
     * coarser drops. The rest is a spray that is down again in seconds (est.).
     */
    private static final double FINE = 300;
    /** Not physical, for ordinary explosions only: the column of a TNT is 60 m high in life, over ponds of a dozen blocks. Half of it is seen whole from their shore. */
    static final double LOWER = .5;
    /** Water by the speed it leaves with, shares of the fastest: the top is a few thin jets, the foot a heavy dome (est.). */
    private static final double[] SPEEDS = {1, .7, .45}, SHARES = {.1, .3, .6}, THICK = {.3, .45, .65};
    private static final int[] JETS = {4, 7, 9}, FEW = {3, 4, 5};
    /** Share of its rise in which a jet is all out of the water. */
    private static final double LEAVES = .3;

    final double height, radius;

    private WaterBlast(double kg, double deep, double tall) {
        double w = Math.cbrt(kg), y = deep / Math.pow(kg, .25);
        height = table(HIGH, y) * w / 1.4 * tall;
        radius = table(WIDE, y) * w / 1.3 * Math.min(1, 1.3 * tall);
    }

    private WaterBlast(double height, double radius) { this.height = height; this.radius = radius; }

    /** A column of {@code mass} kg of water thrown {@code height} m high that comes down within {@code radius} m, by whatever threw it. */
    public static List<Emitter> thrown(double height, double radius, double mass, boolean few, long seed) {
        List<Emitter> out = new ArrayList<>(); if (height > .5 && radius > 0 && mass > 0) new WaterBlast(height, radius).column(out, mass, few, seed);
        return out;
    }

    private static double table(double[] of, double y) {
        for (int i = 1; i < DEEP.length; i++) if (y <= DEEP[i]) return of[i - 1] + (of[i] - of[i - 1]) * (y - DEEP[i - 1]) / (DEEP[i] - DEEP[i - 1]);
        return 0;
    }

    /**
     * The event's point is on the surface over the charge.
     *
     * @param deep  of the charge under it, m
     * @param water its depth, m
     * @param tall  of the column's height so much; 1: as in life
     * @param few   fewer and thicker jets, the same in sum: for what is far or one of many
     */
    public static MatterSource of(Shot c, double deep, double water, double tall, boolean few, long seed) {
        double kg = c.kg(), air = Water.vents(kg, deep);
        if (!(kg > 0)) return MatterSource.NONE;
        WaterBlast b = new WaterBlast(kg, deep, tall);
        List<Emitter> out = new ArrayList<>();
        // the fuel burns over the water as over land, less of it the deeper the tank breaks (est.)
        if (kg * air > .1) {
            LandBlast.products(out, c.times(air), 0, Amounts.NONE, Dust.WATER, seed);
            LandBlast.fuel(out, c.times(air), 0, Dust.WATER, seed + 1);
        }
        if (b.height > .5) {
            // a puddle has no more than what lies in reach of the gas bubble
            double bubble = .5 * b.radius; b.column(out, Math.min(LIFTS * tall * tall * kg / b.height, 1000 * Math.PI * bubble * bubble * Math.max(.2, water)), few, seed + 2);
        }
        return MatterSource.of(out);
    }

    private void column(List<Emitter> out, double mass, boolean few, long seed) {
        double speed = Math.sqrt(2 * G * height), mouth = Math.max(.5, .15 * radius);
        for (int c = 0; c < SPEEDS.length; c++) for (int i = 0, jets = few ? FEW[c] : JETS[c]; i < jets; i++) {
            // one jet upright, the others round it, each with its own reach
            boolean middle = i == 0;
            double v = speed * SPEEDS[c] * (middle ? 1 : .7 + .35 * Unevenness.hash((int) seed, i, 3, c));
            // all of it comes down within the radius: so the slower, the more aslant, and the foot opens as a crown round the jets
            double lean = .5 * Math.asin(Math.min(1, radius * G / (v * v)));
            double az = 2 * Math.PI * (i + Unevenness.hash((int) seed, i, 1, c)) / Math.max(1, jets - 1), tilt = middle ? .15 * lean : lean * (.4 + .6 * Unevenness.hash((int) seed, i, 2, c));
            double x = Math.cos(az) * Math.sin(tilt), y = Math.cos(tilt), z = Math.sin(az) * Math.sin(tilt);
            double s = LEAVES * v / G, foot = middle ? 0 : mouth, thick = Math.max(.35, mouth * THICK[c]) * Math.sqrt((double) JETS[c] / jets), way = v * s, end = thick + .05 * way;
            // the engine's air has no weight of the drops in it: it gets their speed over all the room they fill, then falls as they do
            double push = v * Math.PI * way * (thick * thick + thick * end + end * end) / 3;
            Amounts a = Amounts.grains(mass * SHARES[c] / jets * 3 / (2000 * DROP)).plus(Amounts.push(push * x, push * y, push * z));
            out.add(Emitter.of(a, 0, s, 6, LandBlast.course(f -> f, f -> {
                double t = f * s, far = v * t;
                return Shape.column(Math.cos(az) * foot, 0, Math.sin(az) * foot, x * far, Math.max(.3, y * far - .5 * G * t * t), z * far, thick + .05 * far);
            }), Dust.WATER, 0, seed + 10 * c + i));
        }
        // the slow water is back first and drives the spray out before the last has come down
        double lands = 1.2 * speed / G, runs = radius, top = Math.max(.6, CREST * radius), s = 1.5 * speed / G, wind = Math.PI * radius * top * top * .3 * speed, fine = Math.min(1, height / FINE);
        out.add(Emitter.of(Amounts.matter(0, 0, mass * SPRAY * (1 - fine), mass * SPRAY * fine).plus(Amounts.outward(wind)), lands, lands + s, 6, LandBlast.course(f -> 1 - Math.exp(-2 * f), f -> {
            double at = radius * .5 + runs * (1 - Math.exp(-2 * f));
            return Shape.ring(0, Math.max(0, at - .7 * radius), at, top);
        }), Dust.WATER, .9, seed + 40));
    }
}
