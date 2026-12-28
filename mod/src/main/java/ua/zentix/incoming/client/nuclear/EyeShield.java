package ua.zentix.incoming.client.nuclear;

/**
 * How a player shields the eyes from a nuclear flash: the gesture and who makes it, without Minecraft; when it is up says the scene's clock ({@code SceneClock}). One law for
 * the arm before the player's own eyes ({@link EyeShieldHand}) and for the body others see ({@link EyeShieldPose}). Everything is a function of the detonation's age, so a
 * pause, {@code /tick freeze} and a replay show it right; only a cut ({@link #cut}) is an event.
 */
final class EyeShield {
    /** Light at the eye, noons, where a flinch begins and where it is whole; by night the eye takes {@link #NIGHT} times less (est.). */
    static final double FLINCH = 4, WHOLE = 100, NIGHT = 0.1;
    /** Strength below which nobody moves. */
    static final double LEAST = 0.15;
    /** No movement lasts longer, s ({@code EyeShieldTest}). */
    static final double LONGEST = 10;
    /** Who first sees a flash so long after it, s, no longer starts. */
    static final double LATE = 1;
    /** An interrupted arm is gone after this, s; one whose player turned from the light, s. */
    static final double CUT = 0.18, TURNED = 0.7;

    private EyeShield() {}

    /**
     * The arm now. {@code lift} 0..~1.06: hanging to raised; {@code cover} 0..~1.06: under the free view to across it;
     * {@code x}, {@code y}, {@code roll} about −1..1: drift, breath and tremble; {@code sag} 0..1: it grows heavy and sinks a little; {@code pull} 0..1: drawn back up and
     * closer to the face. All faded with the lift.
     */
    record Arm(double lift, double cover, double x, double y, double roll, double sag, double pull) {
        static final Arm DOWN = new Arm(0, 0, 0, 0, 0, 0, 0);

        boolean down() {
            return lift <= 1e-4;
        }

        Arm times(double k) {
            return k == 1 ? this : new Arm(lift * k, cover * k, x * k, y * k, roll * k, sag * k, pull * k);
        }
    }

    /**
     * The arm {@code t} s after the flash.
     *
     * @param cover the clock's {@code armUp}
     * @param held  the clock's {@code armHeld}
     * @param phase own to each player and flash, 0..2π: no two move alike
     */
    static Arm arm(double cover, double held, double t, double phase) {
        if (held <= 0) return Arm.DOWN;
        double p = phase, over = Math.sin(Math.PI * Math.clamp((t - 0.28) / 0.34, 0, 1));
        // the flight ends a little too far and comes back
        double k = 1 + 0.06 * over * over;
        // up first, then across: past the face, not through it
        double across = smooth((t - 0.28) / 0.22);
        // a slow drift with the breath under a slight tremble that swells and dies down: the arm never stands still and never shudders
        double x = 0.17 * shiver(t, 5.3, p) + 0.83 * Math.sin(1.7 * t + p) * Math.cos(0.7 * t + 2 * p);
        double y = 0.17 * shiver(t, 6.1, p + 1.7) + 0.83 * Math.sin(1.4 * t + 3 * p);
        double roll = 0.12 * shiver(t, 5.7, p + 4.1) + 0.88 * Math.sin(1.1 * t + 5 * p);
        // once, no loop: heavy, then gathered again
        double tired = 2.35 + 0.15 * Math.sin(p), pull = smooth((t - tired) / 0.55), sag = smooth((t - 0.75) / (tired - 0.75)) * (1 - pull);
        return new Arm(held * k, Math.min(cover, held) * k * across, held * x, held * y, held * roll, held * sag, held * pull);
    }

    /**
     * How the forearm goes before the light, chosen by the situation: first person only. Elbow: the way to it from the hand, for a left arm in the eye's space (x right, y up,
     * z back); {@code past}: blocks from the ball's place on the arm to the hand's end; {@code depth}: from the eye to that place, blocks; {@code turn}: about its own axis.
     */
    enum Gesture {
        /** The forearm at the brow, obliquely across. */
        BROW(-0.80f, -0.46f, 0.36f, 0.46f, 1.10f, 0.35f),
        /** The light on the arm's own side: the forearm stands up against it. */
        STEEP(-0.40f, -0.82f, 0.36f, 0.40f, 1.10f, 0.20f),
        /** The light beyond the other shoulder: the arm reaches over, almost level. */
        OVER(-0.90f, -0.26f, 0.36f, 0.52f, 1.15f, 0.40f),
        /** Too bright: drawn in close, the face behind the arm. */
        CLOSE(-0.84f, -0.40f, 0.36f, 0.50f, 0.92f, 0.45f);

        final float x, y, z, past, depth, turn;

        Gesture(float x, float y, float z, float past, float depth, float turn) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.past = past;
            this.depth = depth;
            this.turn = turn;
        }
    }

    /**
     * @param noons light at the eye ({@link #strength})
     * @param aside degrees from the gaze to the ball, towards the raised arm's side positive
     */
    static Gesture gesture(double noons, double aside) {
        return aside > 14 ? Gesture.STEEP : aside < -20 ? Gesture.OVER : noons > 700 ? Gesture.CLOSE : Gesture.BROW;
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

    /** What is left of a movement {@code since} s after it was cut, over {@code last} s. */
    static double cut(double since, double last) {
        return 1 - smooth(since / last);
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
