package ua.zentix.incoming.nuclear.model;

import ua.zentix.base.api.BlackBody;
/** Nuclear visible light before camera exposure. No server energy, burn or retinal-injury state. */
public final class FlashLight {
    /** (est.) Sky glare at unit transmitted pulse, inherited screen calibration; no separate shelter shares. */
    private static final double SKY_GLARE = 0.6;

    private FlashLight() {}

    /**
     * Vanilla LightTexture.getBrightness without dimension ambient light: x/(4-3x), x=sky/15.
     * (est.) Aperture throughput from the light engine's falloff; it does not measure aperture solid angle.
     */
    public static double opening(double skyLevel) {
        double x = Math.clamp(skyLevel / 15, 0, 1);
        return x / (4 - 3 * x);
    }

    /**
     * Seen source: existing direct+diffuse transmission. Hidden source: only scattered light through openings.
     * (est.) Angularly unresolved diffuse component, total minus beam, as {@code nukeBallFace} in nuke.glsl; the empirical
     * total-transmission fit can fall below the beam nearby, so the difference cannot be negative.
     */
    public static double transmission(boolean seen, double skyLevel, double total, double beam) {
        return transmission(seen ? 1 : 0, skyLevel, total, beam);
    }

    /**
     * Partly hidden source: the visible share of its disc arrives as seen, the rest only as scattered light through
     * openings. A crown or ridge that covers a few percent of the ball removes a few percent of its direct light.
     */
    public static double transmission(double seenShare, double skyLevel, double total, double beam) {
        double share = Math.clamp(seenShare, 0, 1);
        return share * total + (1 - share) * Math.max(0, total - beam) * opening(skyLevel);
    }

    /** Openings through which a person indoors sees no white sky, and from which on it is the sky itself (est.): mid-room, and by a window. */
    private static final double DIM = 0.2, BRIGHT = 0.5;

    /**
     * How much of the flash finds a person, 0..1 of what it is in the open (presentation): the seen share of the ball, and for the rest the sky and the land it whitens, which no hill
     * and no house takes away from one under the open sky.
     */
    public static double finds(double seenShare, double skyLevel) {
        double share = Math.clamp(seenShare, 0, 1), open = opening(skyLevel), x = Math.clamp((open - DIM) / (BRIGHT - DIM), 0, 1);
        return share + (1 - share) * open * x * x * (3 - 2 * x);
    }

    /** Strength of a pulse on an eye, 0..1: of its energy, cal/cm², and of the sky it lights. */
    private static double strength(double fluence, double transmitted) { return Math.min(1, fluence / 2 + SKY_GLARE * transmitted); }

    /**
     * What of the flash takes a person rather than the picture ({@link #finds}).
     *
     * @param strength  0..1, as {@link Eye#strength}
     * @param peakLight at its peak, noon white = 1
     */
    public record Person(double strength, double peakLight) {
        public static final Person DARK = new Person(0, 0);

        /** {@code fluence}, {@code transmitted} and {@code peakLight}: with the ball in free sight. */
        public static Person of(double finds, double fluence, double transmitted, double peakLight) {
            return new Person(FlashLight.strength(fluence * finds, transmitted * finds), peakLight * finds);
        }
    }

    /** Source-to-eye input shared by flash, afterimage, sky flash and dazzle; fluence remains cal/cm². */
    public record Eye(double light, double peakLight, double fluence, double transmitted, boolean seen, Person person) {
        public static final Eye DARK = new Eye(0, 0, 0, 0, false, Person.DARK);

        public double strength() { return FlashLight.strength(fluence, transmitted); }
        public double peak(double beforeExposure) { return 1 + peakLight * beforeExposure; }
    }

    /** Shared geometric dilution, capped at the emitting surface. */
    public static double dilution(double radius, double distance) {
        return radius * radius / Math.max(distance * distance, radius * radius);
    }

    /**
     * Apparent emitting temperature from the thermal pulse and projected source area (G&D 1977 §§7.83–7.86,
     * fig. 7.84: P proportional to R²T⁴). Peak calibration and timing are the existing fireball's.
     * (est.) Equivalent spherical emitting area for a rolled cap; temperature is escaping brightness temperature,
     * not the mixed outer gas temperature. The empirical pulse already describes escaping power, so do not
     * absorb it through the whole NO2 cap a second time. Beyond 10 t_max the pulse fit is an extrapolation.
     */
    public static double temperature(double t, double yieldKt, boolean surface, double radius) {
        if (t <= 0 || radius <= 0) return FireballModel.AMBIENT_K;
        double tm = FireballModel.secondMaximumSeconds(yieldKt);
        double ratio = FireballModel.brightness(t, yieldKt) / FireballModel.brightness(tm, yieldKt);
        double peakR = FireballModel.maxRadius(yieldKt, surface);
        double k = FireballModel.PEAK_K * Math.pow(ratio * peakR * peakR / (radius * radius), 0.25);
        return Math.clamp(k, FireballModel.AMBIENT_K, FireballModel.HOTTEST_K);
    }

    /**
     * Emitting profile: isothermal ball, then a warmer interior. Inverting the gas edge-mixing share alone
     * would reheat the core during rollup: enforce cooling by its running minimum, reconstructed from age.
     * (est.) Piecewise-linear minimum over 64 rollup intervals; convergence test bounds temperature error
     * below 0.1%, with no frame history, new heating source or per-pixel work.
     */
    public static double coreTemperature(MushroomModel.Shape s, double yieldKt, boolean surface) {
        double tr = MushroomModel.rollUpSeconds(yieldKt, surface), start = tr * 0.25;
        double limb = temperature(s.t(), yieldKt, surface, s.capR());
        if (s.t() <= start) return limb;
        int intervals = 64;
        double step = (tr - start) / intervals;
        double position = Math.min(intervals, (s.t() - start) / step);
        double minimum = profileCore(start, yieldKt, surface), previous = minimum;
        for (int i = 1; i <= Math.ceil(position); i++) {
            previous = minimum;
            minimum = Math.min(minimum, profileCore(start + i * step, yieldKt, surface));
        }
        double core = position == Math.floor(position) ? minimum
                : previous + (minimum - previous) * (position - Math.floor(position));
        if (s.t() > tr) core = Math.min(core, FireballModel.AMBIENT_K
                + (limb - FireballModel.AMBIENT_K) / MushroomModel.EDGE_HEAT);
        return Math.max(limb, core);
    }

    private static double profileCore(double t, double yieldKt, boolean surface) {
        // Cap radius is independent of burst height and stem dust; avoid constructing the dust table.
        MushroomModel.Shape s = MushroomModel.shape(t, yieldKt, 0, surface);
        return FireballModel.AMBIENT_K + (temperature(t, yieldKt, surface, s.capR()) - FireballModel.AMBIENT_K)
                / MushroomModel.edgeShare(t, yieldKt, surface);
    }

    /** Edge chosen from the same escaping temperature after constraining the interior to cool. */
    public static double edgeShare(MushroomModel.Shape s, double yieldKt, boolean surface, double core) {
        double excess = core - FireballModel.AMBIENT_K;
        return excess <= 0 ? 1 : (temperature(s.t(), yieldKt, surface, s.capR()) - FireballModel.AMBIENT_K) / excess;
    }

    /** Escaping RGB and photopic luminance, noon white = 1. Cooling changes the spectrum, not only its amplitude. */
    public static void source(MushroomModel.Shape s, double yieldKt, boolean surface, double[] into) {
        BlackBody.light(temperature(s.t(), yieldKt, surface, s.capR()), into);
    }

    /**
     * presentation: temperature the light on the world does not fall below, K, over the cloud's own roll-up time. By the law the skin's light is lost beside the sun two seconds after 15 kt,
     * while its fire is plainly seen for ten: on film of a burst by day the field is lit as long as the fire burns. So the light goes with the seen fire: whole to about a third of the roll-up
     * (4.5 s of 15 kt), a tenth of that at a half, nothing at three quarters. A megaton's own light is over this all its life.
     */
    private static final double HELD = 3050, HELD_END = 800, HELD_FOR = .58, HELD_FALL = 2.2;
    /** How sharply the held light takes over from the law's: high, so that before it nothing changes. */
    private static final double HELD_JOIN = 10;

    /** Temperature of the light the ball throws on the world and into the eye, K: {@link #temperature}, held as above. One function for the land, bodies, the hand and the frame's exposure. */
    public static double worldTemperature(double t, double yieldKt, boolean surface, double radius) {
        double k = temperature(t, yieldKt, surface, radius);
        if (t <= FireballModel.secondMaximumSeconds(yieldKt)) return k;
        double held = HELD_END + (HELD - HELD_END) * Math.exp(-Math.pow(t / MushroomModel.rollUpSeconds(yieldKt, surface) / HELD_FOR, HELD_FALL));
        return Math.pow(Math.pow(k, HELD_JOIN) + Math.pow(held, HELD_JOIN), 1 / HELD_JOIN);
    }

    /** {@link #source} of that light. */
    public static void world(MushroomModel.Shape s, double yieldKt, boolean surface, double[] into) {
        BlackBody.light(worldTemperature(s.t(), yieldKt, surface, s.capR()), into);
    }

    /** Log-space camera follow. dt and lag are game seconds; repeated/paused samples do not advance it. */
    public static double follow(double previous, double target, double dt, double lag) {
        if (dt <= 0) return previous;
        return Math.exp(Math.log(target) + (Math.log(previous) - Math.log(target)) * Math.exp(-dt / lag));
    }
}
