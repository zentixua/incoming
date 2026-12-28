package ua.zentix.incoming.client.nuclear;

import java.util.List;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.nuclear.moment.SceneClock;
import ua.zentix.incoming.client.nuclear.moment.Weights;

/**
 * One movement of an arm for one flash or a salvo, by the scene's clock, without Minecraft: a flash while the arm is up keeps it there longer, one while it comes down brings it
 * up again the way it went, and what comes after gets a movement of its own.
 *
 * @param much  how much of the capture there is now, 0..1
 * @param down  how far it is on the way down, 0..1
 * @param hides how much of the ball it hides, 0..1
 * @param over  it is out of the picture
 */
record EyeShieldPlan(float much, double down, float hides, boolean over) {
    /** From a new flash to the hand on its way back, and the way, s: from just begun, and so much more from all the way down. */
    private static final double REACTS = .12, BACK = .4, FAR = .55;

    /**
     * @param own the flashes of this movement, the first one first
     * @param all these and those the person remembers
     */
    @Nullable
    static EyeShieldPlan of(List<SceneClock.Flash> own, List<SceneClock.Flash> all, SceneClock.Devices on) {
        if (own.isEmpty()) return null;
        double t = own.getFirst().age(), letGo = Double.NaN, gone = Double.NaN, held = 0, rest = 0;
        for (SceneClock.Flash f : own) {
            Weights w = SceneClock.of(f, all, on);
            if (w == null) continue;
            double at = t - f.age(), from = at + w.letGo(), to = at + w.gone();
            // a stronger one lifts further an arm that is up, no quicker than a hand goes
            held = Math.max(held, w.armHeld() * (at > 0 ? EyeShield.smooth(f.age() / .4) : 1));
            if (Double.isNaN(letGo) || at >= letGo) {
                // it was coming down when this flash came: from there up again
                if (!Double.isNaN(letGo)) {
                    double was = Math.max(part(at, letGo, gone), rest);
                    rest = was * (1 - EyeShield.smooth((f.age() - REACTS) / (BACK + FAR * was)));
                }
                letGo = from;
                gone = to;
            } else if (from > letGo) {
                letGo = from;
                gone = to;
            }
        }
        if (Double.isNaN(gone)) return new EyeShieldPlan(0, 1, 0, true);
        double down = Math.max(part(t, letGo, gone), rest), much = held * EyeShield.captured(t, gone);
        return new EyeShieldPlan((float) much, down, (float) (much * (1 - EyeShield.smooth((down - .3) / .2))), t >= gone);
    }

    private static double part(double t, double from, double to) {
        return Math.clamp((t - from) / Math.max(to - from, .1), 0, 1);
    }
}
