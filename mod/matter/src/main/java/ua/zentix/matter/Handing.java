package ua.zentix.matter;

import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

/**
 * The order in which the driver gets the programs. One at a time and each waited for, they came some 40 s after the start of a game whose driver knew none of them, and every one held a frame. All at
 * once they would stand before the game's own, which it waits for as it loads: so no more are under way than leave threads to others.
 */
final class Handing {
    /** Programs under way at once: half the processor's threads, for the game loads beside it. */
    static final int ABREAST = Math.clamp(Runtime.getRuntime().availableProcessors() / 2, 2, 8);
    /** A turn gives no more after this, ns: a driver may read the text of a program at once. */
    static final long TURN = 5_000_000;

    private boolean more = true;

    /**
     * One turn. {@code next} gives the driver one more, false: there is none; {@code coming}: how many it is still at; {@code apart}: it does not hold the thread for them, else one is a turn; {@code spent}: of this turn, ns. Whether all are there.
     */
    boolean on(BooleanSupplier next, IntSupplier coming, boolean apart, LongSupplier spent) {
        int n = coming.getAsInt();
        while (more && n < ABREAST) {
            more = next.getAsBoolean(); n = coming.getAsInt();
            if (!apart || spent.getAsLong() > TURN) break;
        }
        return !more && n == 0;
    }
}
