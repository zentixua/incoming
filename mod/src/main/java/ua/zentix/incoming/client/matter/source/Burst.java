package ua.zentix.incoming.client.matter.source;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Front;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.matter.source.Unevenness;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.nuclear.model.FuelFireball;
import ua.zentix.incoming.warhead.EjectaLaw;

import java.util.ArrayList;
import java.util.List;

/**
 * A charge going off on or above the ground: hot products, burning fuel, the crater's dust and throw, the wave's dust. Causes come from
 * {@link CloudModel}, {@link FuelFireball}, {@link CraterModel}, {@link EjectaLaw} and {@code DustModel}; the cloud's shape comes from
 * nothing here.
 */
public final class Burst {
    /** Largest radius of the shining product ball, m·kg^−⅓ (as {@link CloudModel}'s: est.). */
    static final double BALL_R = 1.7;
    /** Time the products take to burn with the air round them, s·kg^−⅓ (est.: tens of milliseconds for tens of kilograms). */
    static final double BURN_S = 0.02;
    /**
     * The products' own motion left in the air as eddies, share of {@link #PRODUCT_SPEED}: the ball overshoots, falls back and stops, and
     * its uneven parts do not cancel (est.; an even outward push is undone by the pressure, so only the unevenness stirs).
     */
    static final double STIRRED = 0.1, PRODUCT_SPEED = 2000;
    /** Gas a kilogram of TNT leaves at air pressure and temperature, m³: 0.03 kmol of CO, CO₂, N₂ and carbon's rest · 24 m³/kmol (est.). */
    static final double PRODUCT_GAS = 0.7;
    /**
     * Fuel soot left after the ball, as a share of the pool-fire yield: a ball sprayed by a charge burns with more air than a pool (est.;
     * no measurement). Held to footage of missile and Shahed-136 strikes, whose clouds are grey-brown (single-scattering albedo about
     * 0.6 with the crater's dust in it, {@link CloudModel#CAP_SOOT_SEEN}), not black.
     */
    static final double FUEL_SOOT_SURVIVES = 0.1;
    /**
     * Small dust (up to about 20 µm) a crater puts into the ball and into the column under it, and coarse dust it pushes out along the
     * ground, in shares of the crater's mass: COMBIC, ARL-TR-1831, app. B-2.1, table B-9, dry cohesive soil: 0.00253 and 0.00734, and
     * 1.875 times their sum.
     */
    static final double BALL_DUST = 0.00253, COLUMN_DUST = 0.00734, SKIRT_DUST = 1.875 * (BALL_DUST + COLUMN_DUST);
    /** Height of the layer the products push out along the ground, share of its seen top 4·W^⅓ m (est.: a wall jet thickens as it runs). */
    static final double SKIRT_TOP = 4, SKIRT_BORN = 0.25;
    /**
     * When the ring of coarse dust reaches its radius, s, and that radius in R₀ = 2·W^⅓ m: Ebersole, Vaglio-Laurin, Dvore, ASL-CR-80-32 (1980),
     * DIRTRAN (3×6.8 kg: 44×17 m, 3×55 kg: 54×30 m).
     */
    static final double SKIRT_S = 0.5, SKIRT_R0 = 2;
    /** Jets a crater throws its soil in: footage and crater rays show six to ten (est.). */
    static final int JETS = 8;
    /**
     * Ends of the classes of speed a jet's soil is split into, shares of the thrown mass from its fastest ({@link EjectaLaw#speed} of each
     * class at its middle): a few per cent fly tens of metres as thin streaks, half stays low round the crater.
     */
    static final double[] CLASSES = {0.008, 0.04, 0.15, 0.5, 1};
    /** Jets of each class: slow soil runs together (est.); the slowest stands over the crater as one. */
    static final int[] CLASS_JETS = {JETS, JETS, JETS / 2, 1};
    /** Share of the thrown soil in the slowest class. */
    private static final double SLOWEST = (1 - CLASSES[CLASSES.length - 2]) / (1 - CLASSES[0]);
    /** Half-width of a stream of soil per metre of its way (est.: about 4°), and the longest it sheds dust, s (est.). */
    static final double JET_SPREAD = 0.07, SHED_S = 2;
    /** Lump of cohesive soil, m (est.: {@code Matter} gives clods 2–30 cm): it flies on after the grains stop, trailing its dust. */
    static final double CLOD = 0.05;
    /** Piece of crushed hard ground that carries its dust out, m (est.: gravel size). */
    static final double FRAGMENT = 0.01;
    /** Unevenness of balls, of the ground layer and of the jets' shares (presentation: {@link Unevenness}). */
    static final double BALL_UNEVEN = 0.9, SKIRT_UNEVEN = 0.9, JET_UNEVEN = 0.5;

    /**
     * Share of the heat and soot of products and fuel that stays in the crater, its thrown soil and the fuel sprayed on the ground and goes up after the
     * ball; share of the slowest soil's small dust that goes with it, the rest going at once; seconds it takes for a quarter power of the
     * buoyancy, m⁴/s² (all est., held to footage: the stem of a large burst stays thick, feeds the head and leans with it; COMBIC has three times the
     * cap's dust in the stem); radius of its foot, of the ball the gas fills.
     */
    static final double AFTER = 0.3, AFTER_DUST = 0.4, AFTER_S = 0.8, AFTER_R = 0.8;

    private Burst() {}

    /**
     * Charge {@code c} at {@code hob} m above ground {@code ground}, its tank flying at ({@code vx}, {@code vy}, {@code vz}) m/s when it
     * went off. The event's point is the charge.
     */
    public static MatterSource of(Charge c, Ground ground, double hob, double vx, double vy, double vz, long seed) {
        return of(c, ground, hob, vx, vy, vz, false, Double.POSITIVE_INFINITY, seed);
    }

    /**
     * As above; {@code few}: the crater's soil in one stream a class of speed, the same totals, for far strikes and raids;
     * {@code open}: how far the ground lies open round it, m, to the walls of the bowl it stands in ({@link #skirt}).
     */
    public static MatterSource of(Charge c, Ground ground, double hob, double vx, double vy, double vz, boolean few, double open, long seed) {
        if (!(c.tnt() > 0) && !(c.fuelKg() > 0)) return MatterSource.NONE;
        List<Emitter> out = new ArrayList<>();
        double h = Math.max(0, hob), crater = CraterModel.chargeRadius(c.tnt(), ground.soil);
        boolean digs = CraterModel.digs(CraterModel.chargeDepth(c.tnt(), ground.soil), h) && ground != Ground.WATER;
        double kg = digs ? CraterModel.chargeVolume(c.tnt(), ground.soil) * ground.matter.density : 0;
        // the products dig the crater and take its small dust along (the table's charges are bare, burning fuel has no part in it), with that of the soil too slow to
        // leave the crater: grains of 3 and 15 µm stop in millimetres of air and go where the gas goes. So soot and dust lie in one cloud, as sampled in plumes over
        // open detonations: 0.13 to 0.20 kg of PM10 a kilogram of TNT, soil taken in (Aurell et al. 2011 and the optical measurement in J. Air Waste Manage. Assoc., doi 10.1080/10962247.2013.851045); here 0.17
        products(out, c.tnt(), c.freeCarbon(), h, digs ? ballDust(ground, kg).plus(columnDust(ground, kg).times(SLOWEST * (1 - AFTER_DUST))) : Amounts.NONE, ground, seed);
        fuel(out, c, h, vx, vy, vz, ground, seed + 1);
        if (digs) {
            after(out, crater, columnDust(ground, kg).times(SLOWEST * AFTER_DUST), ground, -h, few, seed + 4);
            crater(out, kg, crater, ground, -h, EjectaLaw.ANGLE_DEG, few, true, seed + 2);
            skirt(out, kg, crater, c.tnt(), ground, -h, open, seed + 3);
        }
        Front wave = c.tnt() > 0 ? GroundWave.chemical(c.tnt(), h, digs ? crater : 0) : null;
        return new MatterSource(out, wave);
    }

    /** Ground {@code volume} m³ thrown out of a hole of radius {@code r}, m, without heat: a body striking it. */
    public static MatterSource thrown(Ground ground, double volume, double r, long seed) {
        List<Emitter> out = new ArrayList<>();
        crater(out, volume * ground.matter.density, r, ground, 0, EjectaLaw.ANGLE_DEG, false, false, seed);
        return MatterSource.of(out);
    }

    /** Hot products of {@code tnt} kg: heat and gas in a ball that grows as they expand, with their soot and the dust they take along. */
    static void products(List<Emitter> out, double tnt, double freeCarbon, double hob, Amounts dust, Ground ground, long seed) {
        if (!(tnt > 0)) return;
        double s = BURN_S * Math.cbrt(tnt);
        Amounts a = Amounts.heat(tnt * CloudModel.HE_HEAT).plus(Amounts.gas(tnt * PRODUCT_GAS))
                .plus(Amounts.matter(tnt * freeCarbon * CloudModel.SOOT_SURVIVES * Grains.SOOT, 0, 0, 0)).plus(dust)
                .plus(Amounts.outward(tnt * PRODUCT_SPEED * STIRRED / CloudAir.RHO));
        // the ball the gas fills when it has cooled to the end of its shining, half of it over the ground when the charge stands there
        double volume = a.gas() * CloudModel.HE_BALL_END / (CloudModel.HE_BALL_END - CloudModel.T_AIR_K), free = Math.cbrt(volume * 3 / (4 * Math.PI));
        double r = Math.min(BALL_R * Math.cbrt(tnt), free * Math.cbrt(1 + Math.clamp(1 - hob / free, 0, 1)));
        // expansion slows as it goes: radius as √t, matter evenly over the ball's volume
        out.add(Emitter.of(a, 0, s, 6, new Emitter.Course() {
            @Override
            public double share(double f) {
                return Math.pow(f, 1.5);
            }

            @Override
            public Shape shape(double f) {
                double now = r * Math.sqrt(Math.max(f, 0.02));
                return Shape.ball(0, FuelFireball.onGround(now, hob), 0, now);
            }
        }, ground.dust, BALL_UNEVEN, seed));
    }

    /** Heat and soot of the tank's fuel burning in the air: the burning zone's size, place and time are CCPS's ({@link FuelFireball}). */
    static void fuel(List<Emitter> out, Charge c, double hob, double vx, double vy, double vz, Ground ground, long seed) {
        double kg = FuelFireball.ballKg(c.fuelKg());
        if (!(kg > 0) || !(c.fuel().heatJPerKg > 0)) return;
        double d = FuelFireball.diameter(kg), s = FuelFireball.seconds(kg);
        // the sprayed fuel keeps its flight along the ground; the ground stops its fall
        double down = hob > 0.5 * d ? vy : 0;
        Amounts a = Amounts.heat(kg * c.fuel().heatJPerKg * (1 - CloudModel.RADIANT))
                .plus(Amounts.matter(kg * c.fuel().sootYield * FUEL_SOOT_SURVIVES * Grains.SOOT, 0, 0, 0))
                .plus(Amounts.push(kg * vx / CloudAir.RHO, kg * down / CloudAir.RHO, kg * vz / CloudAir.RHO))
                // the spray runs to the ball's edge in the fifth of the burn the ball grows for
                .plus(Amounts.outward(kg * 0.5 * d / (0.2 * s) / CloudAir.RHO));
        out.add(Emitter.of(a, 0, s, 10, new Emitter.Course() {
            @Override
            public double share(double f) {
                // burnt at the surface of what is left: rate ∝ m^⅔, so the rest falls as (1 − f)³
                return 1 - Math.pow(1 - f, 3);
            }

            @Override
            public Shape shape(double f) {
                double t = Math.clamp(f, 0.01, 0.999) * s;
                return Shape.ball(0, FuelFireball.height(d, s, t, hob), 0, FuelFireball.radius(d, s, t));
            }
        }, ground.dust, BALL_UNEVEN, seed));
    }

    /**
     * The stem: what of the heat and soot of {@code out} stays with the ground, and with it crater's dust, goes up from there with the ball and long after it. Given at
     * once with the ball it all left in one puff, whose head parted from a thread within ten seconds. {@code few}: in half the time, so that a raid's step has
     * no more sources than it can pay for.
     */
    private static void after(List<Emitter> out, double crater, Amounts dust, Ground ground, double floor, boolean few, long seed) {
        Amounts from = Amounts.NONE;
        double wide = 0;
        for (int i = 0; i < out.size(); i++) {
            Emitter e = out.get(i);
            Amounts t = e.total(), hot = new Amounts(t.soot(), 0, 0, 0, 0, t.heat(), t.heat() / Grains.G, 0, 0, 0, 0).times(AFTER);
            wide = Math.max(wide, Math.cbrt(t.gas() * 3 / (4 * Math.PI)));
            from = from.plus(hot);
            out.set(i, new Emitter(t.plus(hot.times(-1)), e.keys(), e.dust(), e.uneven(), e.seed()));
        }
        if (!(from.heat() > 0)) return;
        double r = Math.max(crater, AFTER_R * wide);
        Shape foot = Shape.column(0, floor, 0, 0, r, 0, r);
        out.add(Emitter.of(from.plus(dust), 0, AFTER_S * (few ? 0.5 : 1) * Math.pow(from.heat() / AFTER, 0.25), 24, new Emitter.Course() {
            @Override
            public double share(double f) {
                return 1 - (1 - f) * (1 - f);       // it dies down
            }

            @Override
            public Shape shape(double f) {
                return foot;
            }
        }, ground.dust, BALL_UNEVEN, seed));
    }

    /** Small dust of a crater of {@code kg} kg in the ball over it. */
    static Amounts ballDust(Ground g, double kg) {
        return small(g, kg, BALL_DUST, CloudModel.CAP_SHARE);
    }

    /** Small dust of the soil a crater of {@code kg} kg throws. */
    private static Amounts columnDust(Ground g, double kg) {
        return small(g, kg, COLUMN_DUST, CloudModel.STEM_SHARE);
    }

    /** Dust of {@code kg} kg of crater: share {@code dug} of dug soil in small dust, share {@code part} of the crushed fines of hard ground. */
    private static Amounts small(Ground g, double kg, double dug, double part) {
        double fines = kg * g.matter.fines * part;
        return g.hard() ? g.dust(fines * Grains.MIX_FINE, fines * Grains.MIX_COARSE) : g.dust(kg * dug * Grains.SMALL, 0);
    }

    /**
     * Soil thrown out of a crater of radius {@code r}, {@code kg} kg, at {@code angle}° above the ground: a few jets, each a stream for
     * every class of speed, with its share of the column's small dust, of the thrown grains and of the push the grains give the air they
     * fly through ({@link EjectaLaw}). {@code gas}: products over the crater have taken the small dust of the slowest soil.
     */
    static void crater(List<Emitter> out, double kg, double r, Ground ground, double floor, double angle, boolean few, boolean gas, long seed) {
        if (!(kg > 0)) return;
        var m = ground.matter;
        double thrown = ground.hard() ? 0 : kg * (1 - m.fines) * (1 - m.clods), relax = fall(m.grain, m.grainDensity) / Grains.G;
        Amounts small = columnDust(ground, kg), grains = Amounts.grains(thrown * m.extinction()), dust = small.plus(grains);
        double piece = ground.hard() ? FRAGMENT : m.clods > 0 ? CLOD : m.grain;
        for (int c = 1; c < CLASSES.length; c++) {
            int jets = few ? 1 : CLASS_JETS[c - 1];
            double[] weight = new double[jets];
            double sum = 0;
            for (int i = 0; i < jets; i++) sum += weight[i] = 1 + JET_UNEVEN * (2 * Unevenness.hash((int) seed, i, 0, c) - 1);
            for (int i = 0; i < jets; i++) {
                boolean one = jets == 1;
                double az = 2 * Math.PI * (i + Unevenness.hash((int) seed, i, 1, c)) / jets, foot = one ? 0 : 0.4 * r, wide = one ? 0.7 * r : 0.5 * foot;
                double part = (CLASSES[c] - CLASSES[c - 1]) / (1 - CLASSES[0]), w = weight[i] / sum * part;
                double v = EjectaLaw.speed(r, 0.5 * (CLASSES[c] + CLASSES[c - 1]));
                double el = Math.toRadians(Math.min(85, angle + EjectaLaw.SPREAD_DEG * (2 * Unevenness.hash((int) seed, i, 2, c) - 1)));
                if (one) el = 0.5 * Math.PI;
                double x = Math.cos(az) * Math.cos(el), y = Math.sin(el), z = Math.sin(az) * Math.cos(el);
                // it rises to the top of its arc; grains of fall speed v slow to the air's motion in v/g, and the air gains what they lose (est.)
                double rise = v * y / Grains.G, s = Math.clamp(rise, 0.05, SHED_S);
                double stop = Math.max(stopping(piece, m.grainDensity), together(kg * w, 2 * wide));
                double run = stop * Math.log(1 + v * s / stop), end = wide + JET_SPREAD * run;
                // grains and the air of their stream end at one speed at most: the air never outruns them (est.)
                double air = CloudAir.RHO * Math.PI * run * (wide * wide + wide * end + end * end) / 3, soil = thrown * w;
                double push = soil * v * 2 * rise / (2 * rise + relax) * air / Math.max(air + soil, 1e-9) / CloudAir.RHO;
                out.add(Emitter.of((gas && c == CLASSES.length - 1 ? grains : dust).times(w).plus(Amounts.push(push * x, push * y, push * z)), 0, s, 6, new Emitter.Course() {
                    @Override
                    public double share(double f) {
                        return f;
                    }

                    @Override
                    public Shape shape(double f) {
                        // drag ∝ speed²: way = stop·ln(1 + v·t/stop), bent down by the fall
                        double t = f * s, way = stop * Math.log1p(v * t / stop), up = Math.max(way * y - 0.5 * Grains.G * t * t, 0);
                        return Shape.column(Math.cos(az) * foot, floor, Math.sin(az) * foot, x * way, Math.max(up, 0.1), z * way, wide + JET_SPREAD * way);
                    }
                }, ground.dust, 0, seed + 10 * c + i));
            }
        }
    }

    /** Way over which a stream of {@code kg} kg slows as one body: it has swept its own mass of air, {@code from} m wide at first, widening by {@link #JET_SPREAD}. */
    private static double together(double kg, double from) {
        double way = 0, step = 0.25, mass = 0;
        while (mass < kg && way < 200) {
            double half = 0.5 * from + JET_SPREAD * way;
            mass += CloudAir.RHO * Math.PI * half * half * step;
            way += step;
        }
        return way;
    }

    /** Radius at {@link #SKIRT_S} of the ring of coarse dust round a charge of {@code tnt} kg, m. */
    static double skirtRadius(double tnt) {
        return SKIRT_R0 * 2 * Math.cbrt(Math.max(tnt, 0));
    }

    /**
     * Coarse dust the products push out along the ground: a ring running from the crater to {@link #skirtRadius} in half a second. The walls of a
     * bowl, {@code open} m away, turn the gas up: the dust stays between them, none is born on the ground above.
     */
    static void skirt(List<Emitter> out, double kg, double r, double tnt, Ground ground, double floor, double open, long seed) {
        // walls nearer than its own crater go with it
        double reach = open > r ? Math.min(skirtRadius(tnt), open) : skirtRadius(tnt), s = SKIRT_S, h = SKIRT_BORN * SKIRT_TOP * Math.cbrt(tnt);
        double dust = kg * (ground.hard() ? ground.matter.fines * CloudModel.SKIRT_SHARE : SKIRT_DUST);
        if (!(dust > 0) || !(reach > r)) return;
        Amounts a = (ground.hard() ? ground.dust(dust * Grains.MIX_FINE, dust * Grains.MIX_COARSE) : ground.dust(0, dust * Grains.COARSE))
                .plus(Amounts.outward(dust * (reach - r) / s / CloudAir.RHO));
        double width = 0.25 * reach;
        out.add(Emitter.of(a, 0, s, 6, new Emitter.Course() {
            @Override
            public double share(double f) {
                // even over the disc it runs across
                double at = r + (reach - r) * f;
                return (at * at - r * r) / (reach * reach - r * r);
            }

            @Override
            public Shape shape(double f) {
                double at = r + (reach - r) * f;
                return Shape.ring(floor, Math.max(0, at - width), at, h * (0.3 + 0.7 * f));
            }
        }, ground.dust, SKIRT_UNEVEN, seed));
    }

    /** Fall speed of a grain {@code d} m across in air, m/s: Ferguson and Church, J. Sediment. Res. 74 (2004), with air's numbers. */
    static double fall(double d, double density) {
        double w = (density / CloudAir.RHO - 1) * Grains.G * d * d;
        return d <= 0 ? 0 : w / (18 * 1.48e-5 + Math.sqrt(0.75 * 0.4 * w * d));
    }

    /** Path over which air slows a grain {@code d} m across by e at high speed, m: 4ρ·d/(3ρ_a·C_d), C_d 0.5 (sphere, Re 10³–10⁵). */
    static double stopping(double d, double density) {
        return 4 * density * d / (3 * CloudAir.RHO * 0.5);
    }
}
