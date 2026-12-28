package ua.zentix.incoming.client.nuclear;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.zentix.incoming.client.nuclear.moment.SceneClock;

/**
 * Who shields the eyes from a nuclear flash and how strongly, without Minecraft; when the arm is up says the scene's clock ({@code SceneClock}), how it moves the motion
 * capture ({@link EyeShieldTakes}). One law for the arm before the player's own eyes ({@link EyeShieldHand}) and for the body others see ({@link EyeShieldPose}). Everything is a
 * function of the detonation's age, so a pause, {@code /tick freeze} and a replay show it right; only a cut ({@link #cut}) is an event.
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

    /** Of so many movements one is made with the other arm, if its hand is empty. */
    static final int RARELY = 6;

    /** How much of the capture there is {@code t} s after the flash: it begins and ends with the actor's arms spread, so the first and the last of the way are blended with where the
     * arm really is. */
    static double captured(double t, double letGo) {
        // no scene any more (its wave went by): the arm is down
        if (Double.isNaN(letGo)) return 0;
        return smooth((t - 0.10) / 0.30) * (1 - smooth((t - letGo - 0.15) / 0.45));
    }

    /** Where the arm is when it is not up, for a right one: under the picture. */
    private static final Vector3f ELBOW = new Vector3f(0.80f, -1.15f, -0.10f), TIP = new Vector3f(0.50f, -0.95f, -0.60f);

    /** Elbow and fingertips before the player's own eyes, blocks (x right, y up, z back): the capture, {@code much} of it, turned by {@code after}. */
    static Vector3f[] forearm(float[] pose, float much, boolean left, Quaternionf after) {
        Vector3f[] ends = {new Vector3f(ELBOW), new Vector3f(TIP)};
        for (int i = 0; i < 2; i++) {
            int c = i == 0 ? EyeShieldTakes.ELBOW : EyeShieldTakes.TIP;
            ends[i].mul(left ? -1 : 1, 1, 1).lerp(after.transform(new Vector3f(pose[c], pose[c + 1], pose[c + 2])), much);
        }
        return ends;
    }

    /** Whether the movement that began {@code t} s ago is over, so that a new flash gets its own; {@code letGo} NaN: there is no scene any more. */
    static boolean over(double t, double letGo) {
        return !(t <= letGo + SceneClock.SINKS);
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

    static double smooth(double x) {
        double c = Math.clamp(x, 0, 1);
        return c * c * (3 - 2 * c);
    }
}
