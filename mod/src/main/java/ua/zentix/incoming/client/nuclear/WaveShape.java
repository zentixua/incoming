package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;

/**
 * How a nuclear wave's sounds move and swell at the listener, without the game (unit-tested). presentation: a real front passes the ear in a
 * millisecond; the rush of air behind it is drawn out to the couple of seconds in which one hears where it came from and where it went.
 */
final class WaveShape {
    /** The rush is overhead at half of this, s, and behind the listener after it. */
    static final double PASS_S = 1.5;
    /** Its two halves run this far to either side of the head when overhead, rad; ahead and behind they are close together. */
    static final double PASS_WIDE = Math.toRadians(55), PASS_NARROW = Math.toRadians(18);
    /** The crack is whole from the second pressure, absent below the first, psi. */
    static final double CRACK_FROM = 0.7, CRACK_FULL = 3;
    /** The deep push fades by e in this many seconds for each second of the positive phase, between these. */
    static final double PUSH_PER_PHASE = 4.2, PUSH_LEAST = 2.5, PUSH_MOST = 7;
    /** Wind behind the front comes up under the rush over this, s. */
    static final double WIND_UP_S = 0.5;

    private WaveShape() {}

    static double smooth(double x) {
        double u = Math.max(0, Math.min(1, x));
        return u * u * (3 - 2 * u);
    }

    /**
     * Direction of one half of the rush at {@code t} seconds: from the burst ({@code from}, unit vector from the ear) over the head and away
     * behind; {@code side} −1 or 1 (0: one voice for both, in the middle).
     */
    static Vec3 pass(Vec3 from, int side, double t) {
        Vec3 flat = flat(from), across = new Vec3(-flat.z, 0, flat.x);
        double turn = Math.PI * smooth(t / PASS_S), over = Math.sin(turn);
        double wide = side * (PASS_NARROW + (PASS_WIDE - PASS_NARROW) * over);
        // in the plane of the way the sound turns from the burst's side through the zenith to the far side; the halves lean out of it
        Vec3 way = new Vec3(flat.x * Math.cos(turn), over, flat.z * Math.cos(turn));
        return way.scale(Math.cos(wide)).add(across.scale(Math.sin(wide)));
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

    /** Share of the point-blank crack at {@code psi}. */
    static double crack(double psi) {
        return psi <= CRACK_FROM ? 0 : smooth(Math.log(psi / CRACK_FROM) / Math.log(CRACK_FULL / CRACK_FROM));
    }

    /** Volume of the deep push at {@code t} seconds behind a front with positive phase {@code phase} s; the recording itself fades by e in {@link #PUSH_MOST}. */
    static double push(double t, double phase) {
        return Math.exp(-t * (1 / fade(phase) - 1 / PUSH_MOST));
    }

    /** Seconds after which the push has sunk by 55 dB: its channel is free. */
    static double pushed(double phase) {
        return 6.4 * fade(phase);
    }

    private static double fade(double phase) {
        return Math.max(PUSH_LEAST, Math.min(PUSH_MOST, PUSH_PER_PHASE * phase));
    }

    /**
     * Volume of the far explosion's recording at {@code t} seconds: its first blow whole, then the thunder in it held down (in the recording it
     * swells over the blow itself 1.5 s later and again after 5, which made several arrivals of one).
     */
    static double roll(double t) {
        return 1 - 0.55 * smooth((t - 0.35) / 0.5);
    }

    /** Direction of the roll at {@code t} seconds: the blow from the burst's side, then the thunder fills the sky, heard by both ears. */
    static Vec3 sky(Vec3 from, double t) {
        double up = Math.toRadians(80) * smooth((t - 0.2) / 2);
        Vec3 flat = flat(from);
        return new Vec3(flat.x * Math.cos(up), Math.sin(up), flat.z * Math.cos(up));
    }

    /** Volume of the point-blank crack at {@code t} seconds: whole at first, then out of the way of the rush. */
    static double slam(double t) {
        return 0.4 + 0.6 * Math.exp(-t / 0.35);
    }
}
