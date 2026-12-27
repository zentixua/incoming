package ua.zentix.base.api;

import net.minecraft.world.level.Level;

/**
 * World wind shared by everything: clouds and what falls out of them, client smoke, dust and plumes,
 * projectile flight drift. Depends only on game time, so server and client compute identically without a packet.
 * Each {@link #DAY} game ticks has its own wind: uniform direction, speed 5–15 m/s; between them, smoothly turns and
 * changes strength as a vector (reversal passes through calm).
 * <p>
 * Not physical: the wind's period is {@link #DAY} game ticks (one vanilla day), not the world's day ({@code WorldClock}),
 * so a 24-hour day sees 72 winds a day. It stays on game ticks because a sleep or {@code /time} jump moves the world's
 * day in one tick, and a wind on that clock would swing smoke, plumes, flight drift and fallout at once (guide
 * {@code not-physical.md}, {@code WindTest.windStaysOnGameTicks}).
 * <p>
 * Wind is above the surface layer at height {@link #REFERENCE}, where high clouds drift. Below it, weakens by
 * u(z) = U·(z/{@link #REFERENCE})^p ({@link #at(double, double)}); p from stability class ({@link Stability#alpha}:
 * 0.07 by day to 0.55 on clear nights, EPA via Irwin 1979). Profile measured in surface layer, extended here to 1 km
 * reference height, the usual daytime mixing-layer upper bound (est.): at ground level (10 m), neutral wind is half,
 * clear calm night less than a tenth.
 *
 * @param direction direction, rad: blows toward (cos, sin) in the x–z plane
 * @param speed     speed at {@link #REFERENCE}, m/s
 */
public record Wind(double direction, double speed) {
    /** Speed reference height above ground, m. */
    public static final double REFERENCE = 1000;
    /** Profile not extended below this height above ground (grass/shrub roughness), m. */
    static final double FLOOR = 1;
    private static final double LOW = .45;
    /** Wind period, game ticks: one vanilla day (not physical, see the class note). */
    public static final long DAY = 24_000;
    /** Speed: SLOWEST to SLOWEST + SPREAD, m/s. */
    static final double SLOWEST = 5, SPREAD = 10;

    /** Height, m, up to which the wind goes on turning. */
    public static final double ALOFT = 10_000;
    /** Turn of the wind from {@link #REFERENCE} to {@link #ALOFT}, rad: 40–100 degrees to either side (est.: a marked but ordinary shear); less while one day's turn blends into the next. */
    static final double LEAST_TURN = Math.toRadians(40), MOST_TURN = Math.toRadians(100);
    /** Swerve of the wind from place to place: at most this, rad, over this many blocks (est.: hills, coasts and warm ground, tens of km). */
    static final double SWERVE = Math.toRadians(40);
    static final double SWERVE_SIZE = 12_000;

    /**
     * The wind here, at this height, at this moment: the general question to the world's air. Three rules give it: the
     * world's wind of the moment ({@link #at(long)}); with height it turns evenly from {@link #REFERENCE} to
     * {@link #ALOFT}, by the {@link #turn} of the day; from place to place it swerves smoothly. All three depend on their arguments alone, so
     * the answer is the same on both sides and known for any moment ahead. The speed is the one at {@link #REFERENCE}
     * ({@link #at(double, double)} lowers it near the ground).
     * <p>
     * For what falls through the whole height of the air over tens of kilometres. Smoke, clouds and flight still read one wind
     * for all places and heights ({@link #at(long)}).
     *
     * @param x      world x, blocks
     * @param height height above ground, m
     * @param z      world z, blocks
     */
    public static Wind at(double x, double height, double z, long gameTime) {
        long day = Math.floorDiv(gameTime, DAY);
        double k = blend(gameTime, day);
        double up = Math.clamp((height - REFERENCE) / (ALOFT - REFERENCE), 0, 1);
        double swerve = swerve(day, x, z) * (1 - k) + swerve(day + 1, x, z) * k;
        Wind w = at(gameTime);
        return new Wind(w.direction + turn(gameTime) * up + SWERVE * swerve, w.speed);
    }

    /**
     * How far the wind at {@link #ALOFT} is turned from {@link #direction}, rad (positive — from +x toward +z). Each
     * {@link #DAY} has its own turn and side, blended smoothly like the wind.
     */
    static double turn(long gameTime) {
        long day = Math.floorDiv(gameTime, DAY);
        double k = blend(gameTime, day);
        return turnOf(day) * (1 - k) + turnOf(day + 1) * k;
    }

    private static double turnOf(long day) {
        double u = 2 * unit(mix(day, 0xA24BAED4963EE407L)) - 1;
        return Math.signum(u) * (LEAST_TURN + (MOST_TURN - LEAST_TURN) * Math.abs(u));
    }

    /** Smooth noise −1..1 over the world, a field of its own each day. */
    private static double swerve(long day, double x, double z) {
        double gx = x / SWERVE_SIZE, gz = z / SWERVE_SIZE, fx = Math.floor(gx), fz = Math.floor(gz);
        double u = fade(gx - fx), v = fade(gz - fz);
        long i = (long) fx, j = (long) fz, s = mix(day, 0x8EBC6AF09C88C6E3L);
        double near = corner(s, i, j) * (1 - u) + corner(s, i + 1, j) * u, far = corner(s, i, j + 1) * (1 - u) + corner(s, i + 1, j + 1) * u;
        return near * (1 - v) + far * v;
    }

    private static double corner(long s, long i, long j) {
        return 2 * unit(mix(mix(s ^ i, 0x589965CC75374CC3L) ^ j, 0x1D8E4E27C47D124FL)) - 1;
    }

    private static double fade(double f) {
        return f * f * f * (f * (f * 6 - 15) + 10);
    }

    /** Share of the next day's wind in the wind of the moment, 0..1. */
    private static double blend(long gameTime, long day) {
        double f = (double) (gameTime - day * DAY) / DAY;
        return f * f * (3 - 2 * f);
    }

    /** Wind at game tick gameTime. */
    public static Wind at(long gameTime) {
        long day = Math.floorDiv(gameTime, DAY);
        double k = blend(gameTime, day);
        double a0 = angle(day), a1 = angle(day + 1), s0 = speed(day), s1 = speed(day + 1);
        double x = s0 * Math.cos(a0) * (1 - k) + s1 * Math.cos(a1) * k, z = s0 * Math.sin(a0) * (1 - k) + s1 * Math.sin(a1) * k;
        return new Wind(Math.atan2(z, x), Math.sqrt(x * x + z * z));
    }

    /** Speed at height meters above ground with profile exponent alpha, m/s (above reference, reference value). */
    public double at(double height, double alpha) {
        double z = Math.max(FLOOR, Math.min(height, REFERENCE));
        return speed * Math.pow(z / REFERENCE, alpha);
    }

    /** The world's wind now: the same on both sides. */
    public static Wind at(Level level) {
        return at(level.getGameTime());
    }

    /** What smoke and fire near the ground feel: a share of the wind above (est.), one for both, so that a fire spreads where its smoke goes. */
    public Wind low() {
        return new Wind(direction, speed * LOW);
    }

    /** Unit direction x component. */
    public double x() {
        return Math.cos(direction);
    }

    /** Unit direction z component. */
    public double z() {
        return Math.sin(direction);
    }

    private static double angle(long day) {
        return unit(mix(day, 0x9E3779B97F4A7C15L)) * 2 * Math.PI;
    }

    private static double speed(long day) {
        return SLOWEST + SPREAD * unit(mix(day, 0xD1B54A32D192ED03L));
    }

    /** Number 0..1 from the upper 53 bits. */
    private static double unit(long h) {
        return (h >>> 11) * 0x1.0p-53;
    }

    /** SplitMix64 (Steele, Lea, Flood 2014) from day and salt. */
    private static long mix(long day, long salt) {
        long z = day * 0xBF58476D1CE4E5B9L + salt;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
