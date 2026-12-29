package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;

/**
 * What surrounds a nuclear wave's front ({@link FrontLaw}) at the listener, without the game (unit-tested): where its sounds stand, the thunder that comes back from far off.
 */
final class WaveShape {
    /** Wind behind the front comes up under its push over this, s. */
    static final double WIND_UP_S = 0.5;

    private WaveShape() {}

    static double smooth(double x) {
        double u = Math.max(0, Math.min(1, x));
        return u * u * (3 - 2 * u);
    }

    /** {@code from} turned by {@code angle} round the vertical, level with the ear. */
    static Vec3 beside(Vec3 from, double angle) {
        Vec3 f = flat(from);
        double c = Math.cos(angle), s = Math.sin(angle);
        return new Vec3(f.x * c - f.z * s, 0, f.x * s + f.z * c);
    }

    /** Level part of a direction; a burst right overhead has none, any side is as good. */
    private static Vec3 flat(Vec3 v) {
        double h = Math.hypot(v.x, v.z);
        return h < 1e-3 ? new Vec3(1, 0, 0) : new Vec3(v.x / h, 0, v.z / h);
    }

    /** Seconds after the front at which the thunder's recording starts: it is at its height {@link #SWELL_S} later. */
    static double returns(double km) {
        return Math.max(1.2, 5.6 + 0.26 * Math.min(km, 20) - SWELL_S);
    }

    /** The thunder's recording swells for so long, s. */
    static final double SWELL_S = 4.3;

    /** Volume of the returned thunder at {@code t} seconds of its recording: from farther it rolls on longer. */
    static double thunder(double t, double km) {
        return Math.exp(-Math.max(0, t - SWELL_S) * Math.max(0, 0.11 - 0.011 * km));
    }

}
