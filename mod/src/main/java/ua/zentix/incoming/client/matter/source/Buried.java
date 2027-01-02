package ua.zentix.incoming.client.matter.source;

import ua.zentix.destruction.law.Crater;
import ua.zentix.blast.client.LandBlast;
import ua.zentix.blast.client.Shot;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Front;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.destruction.law.Cut;
import ua.zentix.incoming.warhead.BuriedBlast;

import java.util.ArrayList;
import java.util.List;

/**
 * A charge going off under the ground ({@link BuriedBlast}). Breaking out, it throws a crater, steeper the deeper it lies, with the share
 * of heat and wave that reaches the air. Held in, it blows its gas out through the bore it came by, and the ground may fall in after.
 */
public final class Buried {
    /** Steepening of the throw from a surface burst's 45° to the breakout depth's, degrees (est.: deep bursts throw a narrow plume). */
    static final double STEEPER = 30;
    /** Heat the gas still has after the rock and the bore, share of a surface burst's (est.). */
    static final double VENTED_HEAT = 0.1;
    /** Bore wall the gas tears off, m (est.). */
    static final double BORE_WALL = 0.05;

    /** Dust the jolt shakes off loose ground above a charge that is held in, m² of extinction a m² (est.: seen through from above, a low haze from the side). */
    static final double SHAKEN = 0.15;
    /** How fast the jolt runs out over the ground, m/s, and the height it throws dust to, m (est.). */
    static final double JOLT = 40, THROWN = 1;

    private Buried() {}

    /**
     * Burst {@code b} under ground {@code ground}; {@code freeCarbon} as {@link Charge}, {@code bore} m² the hole the bomb made (0: none).
     * The event's point is on the ground above the charge.
     */
    public static MatterSource of(BuriedBlast b, double freeCarbon, Ground ground, double bore, long seed) {
        return of(b, freeCarbon, ground, bore, Double.POSITIVE_INFINITY, seed);
    }

    /** As above; {@code open} as in {@link LandBlast.Place}. */
    public static MatterSource of(BuriedBlast b, double freeCarbon, Ground ground, double bore, double open, long seed) {
        // ground only: in water a charge throws a column (Burst.inWater)
        if (!(b.tnt() > 0) || ground == Ground.WATER) return MatterSource.NONE;
        List<Emitter> out = new ArrayList<>();
        double air = b.airCharge(bore);
        Front wave = null;
        if (b.breaches()) {
            Crater crater = b.crater(ground.soil);
            double r = crater.radius(), kg = crater.volume() * ground.matter.density;
            LandBlast.products(out, Shot.bare(air, freeCarbon), ground.dug, kg, seed);
            LandBlast.thrown(out, ground.dug, kg, r, 0, LandBlast.STEEP + STEEPER * Math.max(0, b.scaledDepth()), false, false, seed + 2);
            // the gas in the air runs along the ground, and its share of dust was measured over surface bursts: it gets the crater a surface burst of that
            // charge digs. What the depth adds to the crater goes up with the throw (est.)
            LandBlast.skirt(out, ground.dug, Math.min(kg, ground.soil.crater(air).volume() * ground.matter.density), r, air, 0, open, seed + 3);
            wave = LandBlast.wave(Ground.LIES, air, 0, r);
        } else {
            shaken(out, b, ground, seed + 7);
            double vented = 0;
            if (bore > 0) {
                vented = vent(out, b, freeCarbon, ground, bore, seed);
                wave = LandBlast.wave(Ground.LIES, air, 0, Math.sqrt(bore / Math.PI));
            }
            Cut in = ground == Ground.STONE ? Cut.ROCK : Cut.EARTH;
            if (b.subsides(in)) {
                // the roof of the cavity falls stone by stone up to the ground: the last of it as deep as the cavity's volume leaves
                double volume = b.hollow(in), r = Math.cbrt(3 * volume / (4 * Math.PI));
                // it stands while the gas holds it up
                double delay = vented + Math.sqrt(2 * b.chimney() / Grains.G);
                Collapse.add(out, ground, volume, r, r, delay, seed + 5);
            }
        }
        return new MatterSource(out, wave);
    }

    /** Only the jolt of charge {@code b}, held in. */
    public static MatterSource jolt(BuriedBlast b, Ground ground, long seed) {
        List<Emitter> out = new ArrayList<>();
        if (b.tnt() > 0 && !b.breaches() && ground != Ground.WATER) shaken(out, b, ground, seed + 7);
        return MatterSource.of(out);
    }

    /** The jolt of a charge held in: loose ground within its fracture zone jumps and lets its dust go. Turf, water and hard ground hold theirs. */
    private static void shaken(List<Emitter> out, BuriedBlast b, Ground ground, long seed) {
        double r = Math.sqrt(Math.max(0, b.fracture() * b.fracture() - b.depth() * b.depth()));
        if (ground.surface == null || ground == Ground.TURF || !(r > 1)) return;
        double area = Math.PI * r * r * SHAKEN / (Grains.MIX_FINE + Grains.MIX_COARSE);
        out.add(Emitter.of(ground.dust(area * Grains.MIX_FINE, area * Grains.MIX_COARSE), 0, r / JOLT, 6, new Emitter.Course() {
            @Override
            public double share(double f) {
                return f * f;
            }

            @Override
            public Shape shape(double f) {
                return Shape.ring(0, 0, Math.max(1, r * f), THROWN);
            }
        }, ground.dust, 0.8, seed));
    }

    /** Only the gas of charge {@code b}, held in, leaving through the bore of {@code bore} m². */
    public static MatterSource vented(BuriedBlast b, double freeCarbon, Ground ground, double bore, long seed) {
        List<Emitter> out = new ArrayList<>();
        if (b.tnt() > 0 && bore > 0) vent(out, b, freeCarbon, ground, bore, seed);
        return MatterSource.of(out);
    }

    /** Gas leaving through the bore at the speed of sound (choked) until the cavity's is out; returns when that is, s. */
    private static double vent(List<Emitter> out, BuriedBlast b, double freeCarbon, Ground ground, double bore, long seed) {
        double heat = b.tnt() * CloudModel.HE_HEAT * VENTED_HEAT, r = Math.sqrt(bore / Math.PI);
        Amounts a = Amounts.heat(heat).plus(Amounts.gas(b.tnt() * LandBlast.GAS));
        double s = a.gas() / (bore * CloudAir.SOUND);
        double fines = 2 * Math.PI * r * b.depth() * BORE_WALL * ground.matter.density * ground.matter.fines;
        a = a.plus(Amounts.matter(b.tnt() * freeCarbon * CloudModel.SOOT_SURVIVES * Grains.SOOT, 0, 0, 0))
                .plus(ground.dust(fines * Grains.MIX_FINE, fines * Grains.MIX_COARSE)).plus(Amounts.push(0, b.tnt() * LandBlast.GAS * CloudAir.SOUND, 0));
        out.add(Emitter.of(a, 0, s, 8, new Emitter.Course() {
            @Override
            public double share(double f) {
                // the pressure falls as it empties
                return 1 - Math.exp(-3 * f);
            }

            @Override
            public Shape shape(double f) {
                return Shape.jet(0, r, 0, 0, 1, 0, r);
            }
        }, ground.dust, 0, seed));
        return s;
    }
}
