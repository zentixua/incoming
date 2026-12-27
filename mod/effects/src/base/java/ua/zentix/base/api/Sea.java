package ua.zentix.base.api;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import ua.zentix.base.inside.SeaLevels;

/** The world's sea level: every height measured above sea level starts here. */
public final class Sea {
    /** Of the vanilla Overworld (water through 62, first air above 63): laws without a level, and a client before the server's word. */
    public static final int VANILLA = 63;

    private Sea() {}

    /**
     * First air above still sea water: the server reads its generator (flat worlds -63, a pack's noise settings their {@code sea_level}), a client what the
     * server told it of its present level. Not {@code Level.getSeaLevel}: always 63 in 1.21.1.
     */
    public static int of(Level level) {
        return level instanceof ServerLevel server ? server.getChunkSource().getGenerator().getSeaLevel() : SeaLevels.told(level);
    }

    /** Client's main thread: the word of the server, where it came by another way than the library's own, as in an old recording of the game. */
    public static void told(Level level, int y) {
        SeaLevels.tell(level, y);
    }
}
