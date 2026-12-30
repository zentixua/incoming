package ua.zentix.incoming.client.nuclear;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import ua.zentix.incoming.nuclear.IcbmArrival;

/**
 * What the frame of a flash and the second after it need and what is known while the missile still falls (every client is told of it, {@code S2C.NukeApproach}):
 * the wave's dust tables ({@link WaveLayers}), sections with lamps ({@link FlashAftermath}). Made a little
 * each tick; a burst without a flight makes the same at once.
 */
final class Foretold {
    /** The strike whose tables are asked for; -1: none. */
    private static int prepared = -1;

    private Foretold() {}

    static void tick(ClientLevel level, IcbmApproaches approaches) {
        IcbmArrival next = null;
        for (IcbmApproaches.Entry e : approaches.entries()) if (e.head() && (next == null || e.path.end() < next.end())) next = e.path;
        if (next == null) {
            reset();
            return;
        }
        if (prepared != next.strikeId()) {
            prepared = next.strikeId();
            WaveLayers.foretell(next.geometry(), Util.backgroundExecutor());
        }
        FlashAftermath.foretell(level, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
    }

    /** Nothing is on its way, or another world, or another place of a recording. */
    static void reset() {
        prepared = -1;
        FlashAftermath.forget();
    }
}
