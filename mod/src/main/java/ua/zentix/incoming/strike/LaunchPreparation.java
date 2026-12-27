package ua.zentix.incoming.strike;

import ua.zentix.incoming.IncomingConfig;

/**
 * Pre-launch preparation of an ICBM: time between the order and lift-off, chosen on the order
 * ({@link Loadout.Nuke#prepSeconds}) or automatic by yield. The flight after it is always the world's flight time, so
 * the target gets the same warning at any yield. Ruins are planned from the order on, so a longer preparation also
 * spreads that work.
 * <p>
 * Not physical: a real missile's readiness depends on its type, not on its warhead's yield.
 */
public final class LaunchPreparation {
    /** Yield up to which the automatic preparation is zero, kt. */
    public static final int NONE_UP_TO_KT = 15;
    /** Longest preparation, s. */
    public static final int MAX_SECONDS = 3600;
    /** Default seconds for each tenfold yield above {@link #NONE_UP_TO_KT}: 90 s at 100 kt, 3 min 20 s at 1 Mt. */
    public static final int DEFAULT_PER_DECADE = 110;

    private LaunchPreparation() {}

    /** Automatic preparation, s: {@code perDecade} for each tenfold yield above 15 kt, in steps of 5 s. */
    public static int automatic(int yieldKt, int perDecade) {
        if (yieldKt <= NONE_UP_TO_KT) return 0;
        return (int) Math.min(MAX_SECONDS, 5 * Math.round(perDecade * Math.log10((double) yieldKt / NONE_UP_TO_KT) / 5));
    }

    /** Preparation of {@code nuke}'s ICBM in this world, s. */
    public static int seconds(Loadout.Nuke nuke) {
        return nuke.prepSeconds() == Loadout.Nuke.AUTO ? automatic(nuke.yieldKt(), IncomingConfig.SERVER.nukeLaunchPreparation.get())
                : nuke.prepSeconds();
    }

    /** Same, ticks. */
    public static int ticks(Loadout.Nuke nuke) {
        return seconds(nuke) * 20;
    }
}
