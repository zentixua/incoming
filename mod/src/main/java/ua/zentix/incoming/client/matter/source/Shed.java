package ua.zentix.incoming.client.matter.source;

import ua.zentix.incoming.nuclear.model.GroundTremor;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Shape;

/**
 * Dust the trembling ground sheds before the wave of a nuclear burst comes: a film shaken up off dry ground and flat roofs, and threads that run out of the
 * ceilings of a mine. Next to nothing by mass (est.); the strength of the shaking ({@link GroundTremor#felt}) says how much and when.
 */
public final class Shed {
    /** Peak ground speed from which dry ground gives any, and all it gives, m/s (est.: 1 cm/s rattles windows, 3 throw things off shelves). */
    static final double LEAST = .0065, MOST = .03;
    /** Extinction of the film over a square metre of loose dry ground at the most, m² (presentation: seen against the dark, hardly by day). */
    static final double FILM = .04;
    /** The film's height, m. */
    static final double LOW = .3;
    /** Extinction of what runs out of one crack of a loose ceiling at the most, m² (presentation), and of the crack's half width, m. */
    static final double THREAD = 12, CRACK = .2;
    /** Moments of a release. */
    private static final int KEYS = 12;

    private Shed() {}

    /** How much a ground gives beside loose dry earth: what is grown over or built holds nearly all, wet and wood all of it. */
    static double loose(Ground ground) {
        return switch (ground) {
            case SAND, SOIL -> 1;
            case STONE, TOWN, BRICK -> .3;
            case TURF -> .1;
            case SNOW, WOOD, WATER -> 0;
        };
    }

    /** Whether the open ground sheds any dust under such a tremor. */
    public static boolean outside(GroundTremor g) {
        return Math.max(g.firstMps(), g.frontMps()) > LEAST;
    }

    /** How freely open ground and roofs give dust at a ground speed, 0..1. */
    public static double freely(double mps) {
        return Math.sqrt(Math.clamp((mps - LEAST) / (MOST - LEAST), 0, 1));
    }

    /** Film off a patch of half width {@code r} at that place, m from the event; null: none. */
    public static Emitter film(GroundTremor g, Ground ground, double x, double y, double z, double r, long seed) {
        return shaken(g, ground, freely(Math.max(g.firstMps(), g.frontMps())) * loose(ground) * FILM * Math.PI * r * r, Shape.disc(x, y, z, r, LOW), seed);
    }

    /** Thread out of a ceiling at that place, m from the event, {@code high} m over the floor; null: none. */
    public static Emitter thread(GroundTremor g, Ground ground, double x, double y, double z, double high, long seed) {
        double felt = GroundTremor.felt(Math.max(g.firstMps(), g.frontMps()));
        return shaken(g, ground, felt * loose(ground) * THREAD, Shape.column(x, y, z, 0, -Math.min(high, 1), 0, CRACK), seed);
    }

    /** {@code area} m² given as the ground shakes, by the square of its speed (est.: its energy). */
    private static Emitter shaken(GroundTremor g, Ground ground, double area, Shape shape, long seed) {
        if (!(area > 1e-3)) return null;
        double from = g.firstAt(), until = Math.max(g.frontAt(), from + .2);
        double[] sum = new double[KEYS + 1];
        for (int i = 1; i <= KEYS; i++) {
            double v = g.mps(from + (until - from) * (i - .5) / KEYS);
            sum[i] = sum[i - 1] + v * v;
        }
        return Emitter.of(ground.dust(.6 * area, .4 * area), from, until, KEYS, new Emitter.Course() {
            @Override
            public double share(double f) {
                return sum[(int) Math.round(f * KEYS)];
            }

            @Override
            public Shape shape(double f) {
                return shape;
            }
        }, ground.dust, .9, seed);
    }
}
