package ua.zentix.base.api;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import ua.zentix.base.inside.Cleared;

/**
 * All smoke and dust of a server taken away at once, for every player. It ends nothing: what burns, flies or falls goes on and smokes from then on; who joins
 * later is not shown what was taken away. Only the picture: the harm of smoke in a burning room is the fire's and stays.
 */
public final class CleanAir {
    private CleanAir() {}

    /**
     * Gives the server the command {@code /clearsmoke}. The library has no command until a mod asks for it here, in its constructor; however many ask, there is one.
     */
    public static void command() {
        Cleared.AIR.command();
    }

    /** Takes it all away in every world of the server. Server thread. */
    public static void clear(MinecraftServer server) {
        Cleared.AIR.done(server);
    }

    /** Client: seconds since it was last done, by what the server told; infinite: never, or later than the moment a replay shows. */
    public static double ago(Level level) {
        return Cleared.AIR.ago(level);
    }

    /** Client: called on the main thread when it is done, at setup. */
    public static void watch(Runnable cleared) {
        Cleared.AIR.watch(cleared);
    }
}
