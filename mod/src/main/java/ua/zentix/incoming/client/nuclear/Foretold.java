package ua.zentix.incoming.client.nuclear;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.nuclear.IcbmArrival;

/**
 * What the frame of a flash and the second after it need and what is known while the missile still falls (every client is told of it, {@code S2C.NukeApproach}):
 * the wave's dust tables ({@link WaveLayers}), sections with lamps ({@link FlashAftermath}), windows and doors round the ear ({@link TremorSounds}). Made a little
 * each tick; a burst without a flight makes the same at once.
 */
final class Foretold {
    /** So long before the burst panes are looked for: who walks on would look in vain, ticks. */
    private static final int PANES = 200;

    /** The burst nearest in time, and ticks until it; null: none is on its way. */
    @Nullable
    private static IcbmArrival next;
    private static double left;
    private static int prepared = -1;

    private Foretold() {}

    static void tick(ClientLevel level, IcbmApproaches approaches) {
        next = null;
        for (IcbmApproaches.Entry e : approaches.entries()) if (e.head() && (next == null || e.path.end() < next.end())) next = e.path;
        if (next == null) {
            prepared = -1;
            FlashAftermath.forget();
            return;
        }
        left = next.end() - level.getGameTime();
        if (prepared != next.strikeId()) {
            prepared = next.strikeId();
            WaveLayers.foretell(next.geometry(), Util.backgroundExecutor());
        }
        FlashAftermath.foretell(level, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
    }

    /** A burst comes soon enough to look round for what will rattle. */
    static boolean rattles() {
        return next != null && left <= PANES;
    }
}
