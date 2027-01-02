package ua.zentix.air;

import ua.zentix.base.api.StandardAtmosphere;

/**
 * The air masses of a world: where each is, what it is like, and what they make together at a point. A closed function of the seed and the
 * clock: nothing is stored or stepped, any moment can be asked, and whoever has the seed gets the same answer.
 * <p>
 * Each mass is the air of one cell of a lattice that drifts over the world with the steering wind. The masses share space by one
 * rule, a soft choice of the nearest: far from the others a mass is alone, and where two are equally near lies a front. Warm air counts as
 * nearer the higher one looks, so cold air lies under it as a wedge. From the temperatures and centres follows the pressure, from the pressure the wind.
 * <p>
 * Not physical: sizes are the real ones divided by {@link #HASTE}. The game's day is that many times shorter than ours, and a wind of real speed must
 * still bring other weather every day or two; the turning of the planet, which bends the wind along the isobars, is faster by as much.
 */
final class AirMasses {
    /** The game's day against ours: 24 h in 20 min. */
    static final double HASTE = 72;
    /** Distance between the centres of neighbouring masses, m (1150 km / {@link #HASTE}). */
    static final double SIZE = 16_000;
    /** How far a centre stands from the middle of its cell, and how far it wanders about that place, in cells (est.). */
    static final double SCATTER = .3, WANDER = .06;
    /** Softness of the choice of the nearest, m: gives a front some 1100 m wide (80 km / {@link #HASTE}). */
    static final double SOFT = 2_000;
    /** A front leans over the cold air by this much per metre of height and per kelvin between the masses (est.: 1 : 90 at 8 K, {@link #HASTE} times steeper), to this height. */
    static final double LEAN = .1, LEAN_TOP = 6_000;
    /** Temperature of a mass against the usual, at most, K; its dew point below its temperature, least and most, K (est.). */
    static final double WARMEST = 8, DAMPEST = 2, DRIEST = 14;
    /** Pressure at the centre: a cold mass is heavy, Pa/K; the rest is chance, at most, Pa; reach of a centre, m (est.: highs and lows of 5 to 13 hPa). */
    static final double HEAVY = -50, CHANCE = 900, REACH = 6_000;
    /** A front lies in a trough of this depth, Pa per K² between the masses squared and quartered, which fades with height, m (est.: the wind veers by 5 m/s to either side of a front of 10 K). */
    static final double TROUGH = 1.2, TROUGH_TOP = 2_000;
    /** Up there warm masses lie under cold air and cold under warm, so the wind their warmth makes is strongest some 7 km up and gone at twice that, m (est.: the jet stream under the tropopause). */
    static final double WARM_TOP = 11_000;
    /** Wind along the isobars at sea level, m/s per Pa/m: 1/(ρf) at 45 degrees, with f {@link #HASTE} times larger. */
    static final double ALONG = 1 / (StandardAtmosphere.density(0) * 1.03e-4 * HASTE);
    /** Steering wind: its steady part, m/s, and two slow swings of each component, m/s and s (est.). */
    static final double STEADY = 7, SWING = 2.5;
    static final double[] SWINGS = {7_300, 2_900};
    /** A share e^-this of the nearest is none. */
    static final double FAINT = 30;
    static final double G = 9.80665;

    private final long seed;
    private final double steadyX, steadyZ;
    private final double[] phase = new double[2 * SWINGS.length];

    AirMasses(long seed) {
        this.seed = seed;
        // mostly from the west, as between the tropics and the polar circle: within 60 degrees of it
        double to = Math.toRadians(60) * (2 * unit(mix(seed, 1)) - 1);
        steadyX = STEADY * Math.cos(to);
        steadyZ = STEADY * Math.sin(to);
        for (int i = 0; i < phase.length; i++) phase[i] = 2 * Math.PI * unit(mix(seed, 2 + i));
    }

    /** One mass: its centre now, m, and how that goes, m/s; warmth against the usual, K; dew point below its temperature, K; pressure at the centre against the usual, Pa. */
    record Mass(double x, double z, double goesX, double goesZ, double warm, double dry, double heavy) {}

    /** The masses at one moment. */
    Now at(double seconds) {
        return new Now(seconds);
    }

    final class Now {
        /** How far the lattice has gone, m, and how fast it goes, m/s. */
        final double goneX, goneZ, steerX, steerZ;
        private final double seconds;
        /** The last ones asked for: whoever asks for many points asks for neighbours. */
        private volatile Around last;

        private Now(double seconds) {
            this.seconds = seconds;
            double gx = steadyX * seconds, gz = steadyZ * seconds, vx = steadyX, vz = steadyZ;
            for (int i = 0; i < SWINGS.length; i++) {
                double w = 2 * Math.PI / SWINGS[i];
                gx += SWING / w * Math.sin(w * seconds + phase[2 * i]);
                gz += SWING / w * Math.sin(w * seconds + phase[2 * i + 1]);
                vx += SWING * Math.cos(w * seconds + phase[2 * i]);
                vz += SWING * Math.cos(w * seconds + phase[2 * i + 1]);
            }
            goneX = gx;
            goneZ = gz;
            steerX = vx;
            steerZ = vz;
        }

        /** The mass of cell (i, j) of the lattice. */
        Mass mass(long i, long j) {
            long h = mix(mix(seed ^ i, 0x589965CC75374CC3L) ^ j, 0x1D8E4E27C47D124FL);
            double round = 2 * Math.PI / (3_000 + 3_000 * unit(mix(h, 2))), turn = 2 * Math.PI * unit(mix(h, 1)) + round * seconds;
            double x = i + .5 + SCATTER * (2 * unit(mix(h, 3)) - 1) + WANDER * Math.cos(turn);
            double z = j + .5 + SCATTER * (2 * unit(mix(h, 4)) - 1) + WANDER * Math.sin(turn);
            double warm = WARMEST * (2 * unit(mix(h, 5)) - 1);
            return new Mass(x * SIZE + goneX, z * SIZE + goneZ,
                    steerX - SIZE * WANDER * round * Math.sin(turn), steerZ + SIZE * WANDER * round * Math.cos(turn), warm, DAMPEST + (DRIEST - DAMPEST) * unit(mix(h, 6)),
                    HEAVY * warm + CHANCE * (2 * unit(mix(h, 7)) - 1));
        }

        /** The masses that matter at a point, from the ground to any height; not to be written to. */
        Mass[] near(double x, double z) {
            long i = (long) Math.floor((x - goneX) / SIZE), j = (long) Math.floor((z - goneZ) / SIZE);
            Around a = last;
            if (a != null && a.i == i && a.j == j) return a.near;
            Mass[] near = new Mass[25];
            for (int k = 0; k < 25; k++) near[k] = mass(i + k / 5 - 2, j + k % 5 - 2);
            last = new Around(i, j, near);
            return near;
        }

        /** What the masses {@code near} make at a point {@code altitude} m above sea level. */
        Blend blend(Mass[] near, double x, double altitude, double z) {
            double high = Math.max(0, altitude), up = SIZE * LEAN * Math.min(high, LEAN_TOP) / (SOFT * SOFT);
            double best = Double.NEGATIVE_INFINITY;
            double[] pull = new double[near.length];
            for (int k = 0; k < near.length; k++) {
                double dx = x - near[k].x, dz = z - near[k].z;
                pull[k] = -(dx * dx + dz * dz) / (2 * SOFT * SOFT) + up * near[k].warm;
                best = Math.max(best, pull[k]);
            }
            // the shares, and means over them: of warmth, its square and dryness; then their products with the slope of the pull and with its growth in time
            double all = 0, t = 0, tt = 0, d = 0, ex = 0, ez = 0, tx = 0, tz = 0, ttx = 0, ttz = 0, ew = 0, tw = 0;
            // pressure at sea level and warmth of whole columns, smooth over a centre's reach, with their gradients
            double p = 0, px = 0, pz = 0, c = 0, cx = 0, cz = 0;
            for (int k = 0; k < near.length; k++) {
                Mass m = near[k];
                double dx = x - m.x, dz = z - m.z;
                if (pull[k] > best - FAINT) {
                    double w = Math.exp(pull[k] - best), gx = -dx / (SOFT * SOFT), gz = -dz / (SOFT * SOFT);
                    double grows = -(gx * m.goesX + gz * m.goesZ);
                    all += w;
                    ew += w * grows;
                    tw += w * m.warm * grows;
                    t += w * m.warm;
                    tt += w * m.warm * m.warm;
                    d += w * m.dry;
                    ex += w * gx;
                    ez += w * gz;
                    tx += w * m.warm * gx;
                    tz += w * m.warm * gz;
                    ttx += w * m.warm * m.warm * gx;
                    ttz += w * m.warm * m.warm * gz;
                }
                double r = Math.exp(-(dx * dx + dz * dz) / (2 * REACH * REACH)), rx = -dx / (REACH * REACH) * r, rz = -dz / (REACH * REACH) * r;
                p += m.heavy * r;
                px += m.heavy * rx;
                pz += m.heavy * rz;
                c += m.warm * r;
                cx += m.warm * rx;
                cz += m.warm * rz;
            }
            t /= all;
            tt /= all;
            ex /= all;
            ez /= all;
            double warmX = tx / all - t * ex, warmZ = tz / all - t * ez;
            // the spread of temperatures among the shares: 0 inside a mass, a quarter of the difference squared in the middle of a front
            double spread = Math.max(0, tt - t * t);
            double spreadX = ttx / all - tt * ex - 2 * t * warmX, spreadZ = ttz / all - tt * ez - 2 * t * warmZ;
            // a warm column is taller: its pressure falls more slowly with height (hydrostatics)
            double usual = StandardAtmosphere.pressure(high), kelvin = StandardAtmosphere.temperature(high);
            double thin = usual / StandardAtmosphere.P0, tall = usual * G * high * Math.exp(-Math.pow(high / WARM_TOP, 3)) / (StandardAtmosphere.R_AIR * kelvin * kelvin);
            double trough = -TROUGH * Math.exp(-high / TROUGH_TOP);
            double along = ALONG * StandardAtmosphere.density(0) / StandardAtmosphere.density(high);
            double slopeX = thin * px + tall * cx + trough * spreadX, slopeZ = thin * pz + tall * cz + trough * spreadZ;
            // north is −z: with the low on the left, as in the northern half of the world
            return new Blend(t, d / all, 2 * Math.sqrt(spread), 60 * (tw - t * ew) / all, thin * p + tall * c + trough * spread,
                    steerX + along * slopeZ, steerZ - along * slopeX);
        }
    }

    /** The masses that matter in cell (i, j) of the lattice. */
    private record Around(long i, long j, Mass[] near) {}

    /**
     * The masses at a point, over an open plain, above the layer that rubs against the ground.
     *
     * @param warm    warmth against the usual, K
     * @param dry     dew point below the temperature, K
     * @param front   difference between the masses that meet here, K
     * @param warming what their passing does to the temperature, K/min
     * @param pascal  pressure against the usual at this height, Pa, without the slope that drives the steering wind
     * @param windX   wind along x, m/s
     * @param windZ   wind along z, m/s
     */
    record Blend(double warm, double dry, double front, double warming, double pascal, double windX, double windZ) {}

    /** Number 0..1 from the upper 53 bits. */
    private static double unit(long h) {
        return (h >>> 11) * 0x1.0p-53;
    }

    /** SplitMix64 (Steele, Lea, Flood 2014), as the wind of the world has it. */
    private static long mix(long value, long salt) {
        long z = value * 0xBF58476D1CE4E5B9L + salt * 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
