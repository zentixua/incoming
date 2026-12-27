package ua.zentix.incoming.client.matter.source;

import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import java.util.List;

/**
 * Dust of masonry a nuclear wave breaks: it leaves the breach while the wind behind the front blows, strung along the way of the air. It is of
 * one colour with the wave's own ({@link GroundWave#dust}), or pale clouds stand in the dark wall.
 */
public final class Breach {
    /**
     * The layer of the wind's eddies over the way of the air: upward 0.02–0.08 of it (Kuhl et al. 1992, §3.4), sideways 0.04–0.12 (est.), middles.
     */
    static final double RISE = 0.05, SPREAD = 0.07;
    static final double UNEVEN = 0.6;

    private Breach() {}

    /**
     * {@code kg} of fine debris from a breach of half-size {@code radius} m at the event's point.
     *
     * @param arrival of the front, s of the detonation's age; {@code phase}: how long the wind blows, s
     * @param wayX    how far it carries the air, east, m; {@code wayZ}: south
     */
    public static MatterSource of(Ground ground, double kg, double radius, double arrival, double phase, double wayX, double wayZ, long seed) {
        double way = Math.hypot(wayX, wayZ);
        // wind u ∝ (1 − x)·e^(−x) after the front (Friedlander): the air's way so far is x·e^(1−x) of the whole
        return MatterSource.of(List.of(Emitter.of(ground.dust(kg * Grains.MIX_FINE, kg * Grains.MIX_COARSE), arrival, arrival + phase, 8, new Emitter.Course() {
            @Override
            public double share(double f) {
                return f * Math.exp(1 - f);
            }

            @Override
            public Shape shape(double f) {
                double s = share(f);
                return Shape.column(0, 0, 0, wayX * s, RISE * way * s, wayZ * s, radius + SPREAD * way * s / 2);
            }
        }, GroundWave.dust(ground), UNEVEN, seed)));
    }
}
