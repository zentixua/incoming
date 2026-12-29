package ua.zentix.incoming.client.matter.source;

import ua.zentix.destruction.client.Rubble;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;

import java.util.ArrayList;
import java.util.List;

/**
 * Falling structures and ground of which only the volume and the height are known: a recording from before the destruction library, the lab. What falls in the
 * world tells of its own blows. Cold dust by the same law ({@link Rubble}), driven out along the ground by the air the fall squeezes out.
 */
public final class Collapse {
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
        double s = Math.sqrt(2 * fall / Grains.G);
        Amounts all = Rubble.fallen(volume * ground.matter.density, fall), a = ground.dust(all.fine(), all.coarse()).plus(Amounts.outward(all.outward()));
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
