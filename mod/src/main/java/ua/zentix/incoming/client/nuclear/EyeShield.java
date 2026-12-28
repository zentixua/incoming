package ua.zentix.incoming.client.nuclear;

/**
 * How a player shields the eyes from a nuclear flash: the law of the movement and of who makes it, without Minecraft. One clock for the arm
 * before the player's own eyes ({@link EyeShieldHand}) and for the body others see ({@link EyeShieldPose}). Everything is a function of the
 * detonation's age, so a pause, {@code /tick freeze} and a replay show it right; only a cut ({@link #cut}) is an event.
 *
 * <p>The movement (presentation, measured on a film reference and shortened for play): a reaction, the arm flies up a little too far, holds
 * and trembles, then opens in two stages: first off the brow, still raised, then down.
 */
final class EyeShield {
    /** Light at the eye, noons, where a flinch begins and where it is whole; by night the eye takes {@link #NIGHT} times less (est.). */
    static final double FLINCH = 4, WHOLE = 100, NIGHT = 0.1;
    /** Strength below which nobody moves. */
    static final double LEAST = 0.15;
    /** Up, s. */
    static final double RISE = 0.3;
    /** Off the brow, s; the arm begins to sink so long after the opening began, s; and sinks, s. */
    static final double OPEN = 1.3, SINK_AFTER = 0.85, SINK = 1.65;
    /** No movement lasts longer, s ({@code EyeShieldTest}). */
    static final double LONGEST = 6;
    /** An interrupted arm is gone after this, s; one whose player turned from the light, s. */
    static final double CUT = 0.18, TURNED = 0.7;

    private EyeShield() {}

    /**
     * The arm now. {@code lift} 0..~1.06: hanging to raised; {@code cover} 0..~1.06: raised beside the brow to lying across it;
     * {@code x}, {@code y}, {@code roll} about −1..1: tremble and drift, already faded with the lift.
     */
    record Arm(double lift, double cover, double x, double y, double roll) {
        static final Arm DOWN = new Arm(0, 0, 0, 0, 0);

        boolean down() {
            return lift <= 1e-4;
        }

        Arm times(double k) {
            return k == 1 ? this : new Arm(lift * k, cover * k, x * k, y * k, roll * k);
        }
    }

    /** One flash as this player takes it. {@code phase}: own tremble. */
    record Flinch(double delay, double hold, double lift, double cover, double phase) {
        double ends() {
            return delay + RISE + hold + SINK_AFTER + SINK;
        }

        double lift(double t) {
            double u = t - delay;
            return lift * (rise(u) - smooth((u - RISE - hold - SINK_AFTER) / SINK));
        }

        double cover(double t) {
            double u = t - delay;
            return cover * (rise(u - 0.04) - smooth((u - RISE - hold) / OPEN));
        }
    }

    /**
     * How strongly a player flinches, 0..1.
     *
     * @param noons light of the flash at the eye at its peak, noon white = 1 ({@code FlashLight.Eye.peakLight}: 15 kt gives 1000 at 2 km, 30 at 10 km)
     * @param day   daylight, 0 night .. 1 day: an eye open for the dark takes less
     * @param angle between the gaze and the ball, degrees
     * @param seen  the ball is not behind a wall or a hill
     */
    static double strength(double noons, double day, double angle, boolean seen) {
        if (!seen || !(noons > 0)) return 0;
        double k = Math.pow(NIGHT, 1 - Math.clamp(day, 0, 1));
        double bright = smooth(Math.log(noons / (FLINCH * k)) / Math.log(WHOLE / FLINCH));
        double s = bright * aside(angle);
        return s < LEAST ? 0 : s;
    }

    /** Before the eyes whole; at the edge of sight and a little past it about half; from 105° on nothing. */
    static double aside(double angle) {
        return 1 - 0.45 * smooth((angle - 55) / 15) - 0.55 * smooth((angle - 88) / 17);
    }

    static Flinch flinch(double strength, double angle, double phase) {
        double s = Math.clamp(strength, 0, 1);
        return new Flinch(0.16 + 0.08 * (1 - s) + 0.14 * smooth((angle - 50) / 30), 1.5 + 0.9 * smooth(s),
                Math.min(1, s / 0.6), smooth((s - 0.2) / 0.5), phase);
    }

    /** Up in {@link #RISE}, a twentieth too far, and back. */
    private static double rise(double u) {
        if (u <= 0) return 0;
        double x = Math.min(1, u / RISE), b = Math.clamp((u - 0.55 * RISE) / 0.45, 0, 1), over = Math.sin(Math.PI * b);
        return 1 - Math.pow(1 - Math.pow(x, 1.6), 2.4) + 0.06 * over * over;
    }

    /** What is left of a movement {@code since} s after it was cut, over {@code last} s. */
    static double cut(double since, double last) {
        return 1 - smooth(since / last);
    }

    /** The sum of several flashes: one arm, as high as the highest asks, so a salvo prolongs the movement and never starts it anew. */
    static final class Sum {
        private double lift, cover, x, y, roll, weight;

        /** @param t age of the detonation, s; {@code left}: what a cut left of the movement */
        Sum add(Flinch f, double t, double left) {
            double l = f.lift(t) * left;
            if (l <= 0) return this;
            lift = Math.max(lift, l);
            cover = Math.max(cover, f.cover(t) * left);
            double p = f.phase;
            // a shiver of the muscles over a slow drift: the arm never stands still
            x += l * (0.3 * shiver(t, 6.7, p) + 0.7 * Math.sin(2.3 * t + p) * Math.cos(0.9 * t + 2 * p));
            y += l * (0.3 * shiver(t, 8.1, p + 1.7) + 0.7 * Math.sin(1.7 * t + 3 * p));
            roll += l * (0.25 * shiver(t, 7.3, p + 4.1) + 0.75 * Math.sin(1.3 * t + 5 * p));
            weight += l;
            return this;
        }

        Arm arm() {
            if (lift <= 0) return Arm.DOWN;
            double k = lift / weight;
            return new Arm(lift, Math.min(cover, lift), x * k, y * k, roll * k);
        }
    }

    /** A shiver that swells and dies down, −1..1. */
    private static double shiver(double t, double hertz, double phase) {
        return Math.sin(2 * Math.PI * hertz * t + phase) * (0.65 + 0.35 * Math.sin(3.1 * t + 2.3 * phase));
    }

    static double smooth(double x) {
        double c = Math.clamp(x, 0, 1);
        return c * c * (3 - 2 * c);
    }
}
