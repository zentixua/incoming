package ua.zentix.base.api;

import com.mojang.serialization.Codec;

/**
 * What the world allows an event, taken when the event is ordered and never read again: a rule switched off in the middle must
 * not split it.
 *
 * @param breaks      blocks may be broken
 * @param glass       glass may be broken by the wave
 * @param burns       fires may start
 * @param rubbleStays what lands stays as blocks
 * @param falls       what lost its support falls
 */
public record WorldRules(boolean breaks, boolean glass, boolean burns, boolean rubbleStays, boolean falls) {
    public static final WorldRules ALL = new WorldRules(true, true, true, true, true);
    /** Saved and sent as {@link #bits}: append only. */
    public static final Codec<WorldRules> CODEC = Codec.INT.xmap(WorldRules::of, WorldRules::bits);

    public int bits() {
        return (breaks ? 1 : 0) | (glass ? 2 : 0) | (burns ? 4 : 0) | (rubbleStays ? 8 : 0) | (falls ? 16 : 0);
    }

    public static WorldRules of(int bits) {
        return new WorldRules((bits & 1) != 0, (bits & 2) != 0, (bits & 4) != 0, (bits & 8) != 0, (bits & 16) != 0);
    }
}
