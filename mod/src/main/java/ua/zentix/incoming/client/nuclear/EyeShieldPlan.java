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
        // the movement's own time runs from when its first flash stood before the eyes
        double t = own.getFirst().age(), begun = own.getFirst().since(), held = 0;
        Way way = null;
        int since = 0;
        for (int i = 0; i < own.size(); i++) {
            SceneClock.Flash f = own.get(i);
            double at = t - f.age() + f.since();
            Weights now = SceneClock.of(f, all, on);
            if (now == null) continue;
            // a stronger one lifts further an arm that is up, no quicker than a hand goes
            held = Math.max(held, now.armHeld() * (i > 0 ? EyeShield.smooth((f.age() - f.since()) / .4) : 1));
            // where this flash found the arm say the flashes before it alone; it may bring a nearer wave, and that counts from now on
            double was = way == null ? 0 : way.down(at);
            if (was > 0) since = i;
            List<SceneClock.Flash> known = i == own.size() - 1 ? all : all.stream().filter(g -> g.age() >= f.age()).toList();
            double letGo = Double.NEGATIVE_INFINITY, gone = letGo;
            for (SceneClock.Flash g : own.subList(since, i + 1)) {
                Weights w = SceneClock.of(g, known, on);
                if (w == null || t - g.age() + w.letGo() <= letGo) continue;
                letGo = t - g.age() + w.letGo();
                gone = t - g.age() + w.gone();
            }
            way = new Way(letGo, gone, at, was);
        }
        if (way == null) return new EyeShieldPlan(0, 1, 0, true);
        double down = way.down(t), much = held * EyeShield.captured(t - begun, way.gone - begun);
        return new EyeShieldPlan((float) much, down, (float) (much * (1 - EyeShield.smooth((down - .3) / .2))), t >= way.gone);
    }

    /** The way down from {@code letGo} to {@code gone}, after a flash met at {@code at} found the arm {@code was} of the way down already; s of the movement. */
    private record Way(double letGo, double gone, double at, double was) {
        double down(double t) {
            double sinks = Math.clamp((t - letGo) / Math.max(gone - letGo, .1), 0, 1);
            return was <= 0 ? sinks : Math.max(sinks, was * (1 - EyeShield.smooth((t - at - REACTS) / (BACK + FAR * was))));
        }
    }
}
