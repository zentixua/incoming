package ua.zentix.incoming.client.nuclear.moment;

import java.util.List;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Atmosphere.Length;

/**
 * The one clock of a flash's scene, a pure function (no Minecraft, no state): hit, dark, reveal, roar, hush, wave. Every effect of the scene takes its {@link Weights} from here,
 * so that they act together. Times are real seconds of the shown age, for a body and an ear do not scale with the map.
 * <p>
 * The numbers are presentation, set for 15 kt with the wave at 15 s. A nearer wave presses the phases together, then drops them, the last first: hush, roar, deafness, arm; the
 * lids stay longest. Everything is over just before the wave, which is the strongest event of the scene.
 */
public final class SceneClock {
    /** Reveal as a share of the time the ball takes to roll up ({@code MushroomModel.rollUpSeconds}), 4.1 s at 15 kt: the ball is whole to about .37 of it, so the arm has let it free while it still is, and gone by .8. */
    static final double REVEAL = .32;
    /** No later than this however great the yield, s: nobody hides for longer. */
    static final double REVEAL_MOST = 7;
    /** Reveal of a reflex alone, s. */
    static final double REFLEX = 1;
    /** Reveal no later than this share of the way to the wave. */
    static final double REVEAL_BY_WAVE = .4;
    /** The hush, s, and its largest share of the way to the wave. */
    static final double HUSH = 3, HUSH_SHARE = .25;
    /** Hearing and the roar run ahead of the first sight, s, and the roar is whole so soon after it: the ear is led to the ball, and both are there at once. */
    static final double LEAD = .9, WHOLE_AFTER = .4;
    /** The arm and the lids free the view from just before the first sight, s, for so long after it. */
    static final double FREES = .15, FREE = .65;
    /** The lids are a slit through the hold, and slowly open to this from two thirds of the way to the first sight. */
    static final double SLIT = .74, HALF = .40;
    /** The eyes get used to the light so long after the first sight, s. */
    static final double ADAPTS = 1.4;
    /** From the first movement of the arm to out of the picture, s: it comes away as the light becomes bearable (a film reference takes 2.5 to 3), a reflex quicker. */
    static final double LOWERS = 2.6, REFLEX_LOWERS = 1.25;
    /** The ball comes out from under the hand after this share of that ({@code EyeShieldTakes}). */
    static final double SIGHT = .38;
    /** The eyes stay narrow over the ball until the arm is gone. */
    static final double SQUINT = .16;
    /** The roar is over this long after it was whole however late the wave, s. */
    static final double ROAR = 20;
    /** Light at the eye ({@code strength}) from which a person reacts at all, and from which wholly. */
    static final double FELT = .05, WHOLE = .6;
    /** What is left of a flash that is wholly expected. */
    static final double EXPECTED = .35;
    /** A flash is wholly expected for this long after another, s, and new again after this long: a salvo is expected, the next strike is an event of its own. */
    static final double REMEMBERED = 20, FORGOTTEN = 30;
    /** An arm needs this long to go up, s: with less left before it lets go it does not begin. */
    public static final double RAISES = .4;
    /** Flashes this close, s, are one event; from the second number on each is its own. */
    public static final double ONE = 4, APART = 8;

    private SceneClock() {}

    /**
     * One flash as this person has it.
     *
     * @param age      s since the flash
     * @param wave     s from the flash to the front at this camera, the wave met included; infinite: its scene is over for this body, and only what it taught counts
     * @param rollUp   s the ball takes to roll up, on the map's scale
     * @param strength 0..1, the strongest its light has met this eye
     * @param ears     0..1, the light the blow came with ({@link Struck})
     * @param since    s after the flash, when the light first stood before the eyes: the lids and the arm answer from then on, and are done when all are; NaN: it has not
     */
    public record Flash(double age, double wave, double rollUp, double strength, double ears, double since) {
        /** One that was looked at from the first. */
        public Flash(double age, double wave, double rollUp, double strength) { this(age, wave, rollUp, strength, strength, 0); }
    }

    /** How strongly light at the eye takes a person, 0..1. */
    static double felt(double strength) { return smooth(FELT, WHOLE, strength); }

    /** How new a flash is {@code gap} s after another one as strong: {@link #EXPECTED} to 1. */
    static double fresh(double gap) { return EXPECTED + (1 - EXPECTED) * smooth(REMEMBERED, FORGOTTEN, gap); }

    /** The switches as the present preset has them. */
    public record Devices(Length eyes, Length hand, boolean deafness, boolean roar) {
        /** Something waits for the late reveal. */
        boolean film() { return eyes == Length.LONG || hand == Length.LONG || deafness || roar; }
    }

    /** The scene now: one row, however many flashes there are. */
    public static Weights at(List<Flash> flashes, Devices on) {
        double power = 0, ears = 0, eyes = 0, glare = 0, arm = 0, held = 0, cut = 0, roar = 0, hush = 0, letGo = Double.NaN, gone = Double.NaN, reveal = Double.NaN;
        for (Flash f : flashes) {
            Weights w = of(f, flashes, on);
            if (w == null) continue;
            double joined = 0;
            for (Flash g : flashes) if (g.age > f.age) joined = Math.max(joined, Math.min(1, g.strength / f.strength) * (1 - smooth(ONE, APART, g.age - f.age)));
            // a later flash of the same salvo shuts the eyes again, and starts nothing else anew
            double own = 1 - joined;
            if (Double.isNaN(reveal) || w.power() * own > power) reveal = w.reveal();
            power = Math.max(power, w.power()); ears = Math.max(ears, w.ears()); eyes = Math.max(eyes, w.eyesShut()); glare = Math.max(glare, w.glare() * own); arm = Math.max(arm, w.armUp() * own);
            if (Double.isNaN(letGo) || w.armHeld() * own > held) { letGo = w.letGo(); gone = w.gone(); }
            held = Math.max(held, w.armHeld() * own);
            cut = Math.max(cut, w.cutOff() * own); roar = Math.max(roar, w.roar() * own); hush = Math.max(hush, w.hush() * own);
        }
        return Double.isNaN(reveal) ? Weights.QUIET : new Weights(power, ears, eyes, glare, arm, held, cut, roar * (1 - hush), hush, letGo, gone, reveal);
    }

    /** What {@code f} alone asks, among the others: they make it expected, and the first wave of a salvo ends it. Null: it has no scene. */
    @Nullable
    public static Weights of(Flash f, List<Flash> flashes, Devices on) {
        // one without a wave to come (seen before a respawn) is only remembered
        if (f.age < 0 || f.strength <= 0 || Double.isInfinite(f.wave)) return null;
        double wave = f.wave, expected = 0;
        for (Flash g : flashes) {
            double gap = g.age - f.age; if (g == f) continue;
            // of a salvo the first wave ends the scene of all
            if (Math.abs(gap) < APART && g.strength >= .5 * f.strength && g.wave - gap > 0) wave = Math.min(wave, g.wave - gap);
            if (gap > 0) expected = Math.max(expected, g.strength * (1 - smooth(REMEMBERED, FORGOTTEN, gap)));
        }
        double fresh = 1 - (1 - EXPECTED) * Math.min(1, expected);
        return one(f.age, wave, f.rollUp, felt(f.strength), felt(f.ears), f.since, fresh, on);
    }

    /** The instant of the reveal, s after the flash. {@code fresh}: 1 a flash out of the blue, less for an expected one. */
    static double reveal(double wave, double rollUp, double fresh, Devices on) {
        double shorter = .45 + .55 * fresh;
        return Math.min(REVEAL_BY_WAVE * wave, shorter * (on.film() ? Math.min(REVEAL * rollUp, REVEAL_MOST) : REFLEX));
    }

    private static Weights one(double t, double wave, double rollUp, double felt, double struck, double since, double fresh, Devices on) {
        // a flash one expects takes less, but the gestures are whole, only shorter: half an arm hides nothing
        double power = fresh * felt, ears = fresh * struck;
        double r = reveal(wave, rollUp, fresh, on);
        // over just before the wave
        double end = wave - Math.min(.15, .1 * wave), before = 1 - smooth(end - Math.min(.5, .25 * wave), end, t);
        double k = Math.min(1, r / 4), from = r - FREES * k, free = r + Math.min(FREE, .4 * (wave - r));

        // the arm: up until the light can be borne, then slowly away, so that the ball is met at the reveal; a near wave begins it earlier and shortens it evenly
        double reflex = Math.min(r, REFLEX), sight = r, lowers = Math.min(Math.min(LOWERS, (r - .8) / SIGHT), .8 * (wave - r) / (1 - SIGHT));
        if (on.hand == Length.SHORT) lowers = Math.min(REFLEX_LOWERS, .8 * (wave - reflex));
        lowers = Math.max(lowers, .5);
        double letGo = on.hand == Length.SHORT ? reflex : r - SIGHT * lowers, gone = letGo + lowers;
        if (on.hand == Length.SHORT) sight = letGo + SIGHT * lowers;

        // the eyes answer from when the light stands before them, in the time that is left till the reveal; without that they have nothing to answer
        boolean seen = !Double.isNaN(since);
        double late = seen ? since : 0, own = t - late, left = r - late, open = late + .68 * left;
        double first = late + Math.min(1.1, .25 * left), shut = seen ? smooth(.03, .11, own) * (late > 0 ? smooth(.2, .6, left) : 1) : 0, eyes = switch (on.eyes) {
            case OFF -> 0;
            case SHORT -> shut * (1 - smooth(.25, .5, own));
            case LONG -> shut * (1 - (1 - SLIT) * smooth(first, first + .17 * left, t) - (SLIT - HALF) * smooth(open, late > 0 ? Math.max(from, open + .1) : from, t) - (HALF - SQUINT) * smooth(from, free, t)
                    - SQUINT * smooth(free, Math.max(free + .3, r + (1 - SIGHT) * LOWERS * k), t)
                    + k * (.05 * flutter(t, late + .50 * left) + .06 * flutter(t, late + .86 * left)));
        } * smooth(.1, .6, wave - late);
        double glare = on.eyes == Length.LONG && seen ? smooth(.1, .3, own) * (1 - smooth(r, r + Math.min(ADAPTS, .5 * (wave - r)), t)) * smooth(.5, 2, wave) : 0;

        double held = on.hand == Length.OFF || !seen ? 0 : smooth(.8, 2.5, wave - late) * smooth(0, .12, own);
        double arm = held * smooth(.12, .5, own) * (on.hand == Length.SHORT ? 1 - smooth(sight - .1 * k, sight + .4 * k, t) : 1 - smooth(from, free, t));

        double cut = on.deafness ? smooth(.03, .25, t) * (1 - smooth(r - LEAD * k, r + WHOLE_AFTER * k, t)) * smooth(1, 3, wave) : 0;

        double roar = 0, hush = 0;
        if (on.roar) {
            double quiet = Math.min(HUSH, HUSH_SHARE * wave), over = wave - quiet;
            double full = r + WHOLE_AFTER * k, quieted = Math.min(over, full + ROAR);
            roar = smooth(r - LEAD * k, full, t) * (1 - smooth(full + .25 * (quieted - full), quieted, t)) * smooth(2, 5, wave);
            hush = smooth(over - .35 * quiet, over, t) * (1 - smooth(wave - .1, wave, t)) * smooth(2.5, 6, wave);
        }
        return new Weights(power * (1 - smooth(end, wave, t)), ears * (1 - smooth(end, wave, t)), felt * eyes * before, felt * glare * before, felt * arm * before, felt * held * before, ears * cut * before, power * roar, power * hush, letGo, gone, r);
    }

    /** The lids give way for a moment: up and back within a sixth of a second. */
    private static double flutter(double t, double at) { return smooth(at - .09, at, t) * (1 - smooth(at, at + .09, t)); }

    /** 0 below {@code a}, 1 above {@code b}, smooth between. */
    static double smooth(double a, double b, double x) {
        double s = Math.clamp((x - a) / Math.max(b - a, 1e-9), 0, 1);
        return s * s * (3 - 2 * s);
    }
}
