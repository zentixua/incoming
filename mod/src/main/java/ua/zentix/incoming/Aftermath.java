package ua.zentix.incoming;

/** What a strike leaves in this world, as one choice ({@code world.aftermath}): a {@link Preset} over the switches of ruins, fires, blackout and radiation. Players and mobs are hurt alike in all. */
public enum Aftermath {
    FULL(true, true), NO_RADIATION(true, false),
    /** Nothing of a build changes, and no radiation. */
    NO_DESTRUCTION(false, false), CUSTOM(true, true);

    /** Blocks break, burn, fall and go dark; radiation, fallout and black rain. */
    final boolean destruction, radiation;

    Aftermath(boolean destruction, boolean radiation) {
        this.destruction = destruction;
        this.radiation = radiation;
    }
}
