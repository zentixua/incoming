package ua.zentix.incoming.client.matter.source;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.incoming.client.fx.smoke.CloudModel;

import java.util.ArrayList;
import java.util.List;

/** Falling structures and ground: cold dust, broken by the fall and driven out along the ground by the air the fall squeezes out. */
public final class Collapse {
    /** Fall at which the dust per kilogram is the footage-held one ({@link #PER_KG}), m: a storey or two (est.). */
    static final double FALL = 8;
    /**
     * Share of the crushed fines' extinction that dust raised without heat draws (est., held to footage): street-level footage of
     * building collapses shows a dense brown-grey mass for tens of seconds, the street inside it seen 10–20 m deep (read by eye): by
     * Koschmieder (V = 3.9/σ) 0.2–0.4 1/m.
     */
    static final double HEATLESS_FINE = 0.15;
    /**
     * Dust seen in the air for a kilogram fallen {@link #FALL} m, kg (0.32 m² of the size mixture's extinction): the crushed share {@link CloudModel#DUST_LOFTED} seen at
     * {@link #HEATLESS_FINE} . It grows with the fall
     * as the energy that breaks grains does (Rittinger: new surface ∝ energy, m·g·h) (est.).
     */
    static final double PER_KG = CloudModel.DUST_LOFTED * HEATLESS_FINE;
    /** Layer the dust is born in, share of the fall (est.). */
    static final double LAYER = 0.3;
    static final double UNEVEN = 0.8;

    private Collapse() {}

    /** {@code volume} m³ of {@code ground}'s matter falling {@code fall} m on average within {@code radius} m of the event's point. */
    public static MatterSource of(Ground ground, double volume, double fall, double radius, long seed) {
        List<Emitter> out = new ArrayList<>();
        add(out, ground, volume, fall, radius, 0, seed);
        return MatterSource.of(out);
    }

    static void add(List<Emitter> out, Ground ground, double volume, double fall, double radius, double from, long seed) {
        if (!(volume > 0) || !(fall > 0) || !(radius > 0) || ground == Ground.WATER) return;
        double kg = volume * ground.matter.density * PER_KG * fall / FALL, s = Math.sqrt(2 * fall / Grains.G), speed = Grains.G * s;
        // air under the falling mass leaves sideways at about half the speed of the fall (est.)
        double push = Math.PI * radius * radius * fall * 0.5 * speed;
        Amounts a = ground.dust(kg * Grains.MIX_FINE, kg * Grains.MIX_COARSE).plus(Amounts.outward(push));
        out.add(Emitter.of(a, from + 0.3 * s, from + 1.8 * s, 8, new Emitter.Course() {
            @Override
            public double share(double f) {
                return f * f * (3 - 2 * f);
            }

            @Override
            public Shape shape(double f) {
                return Shape.ring(0, 0, radius * (1 + 0.5 * f), Math.max(0.5, LAYER * fall));
            }
        }, ground.dust, UNEVEN, seed));
    }
}
