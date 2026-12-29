package ua.zentix.incoming.client.matter;

import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/**
 * The game's own "Loading terrain" stays a moment longer while the cloud of a detonation is on its way through its past and no ball stands in its place any more: the world is drawn and the engine works under
 * it, and who comes 20 s after a burst sees its mushroom from the first moment, not an empty sky and then a cloud that was never there.
 */
public final class Arrival implements BooleanSupplier {
    /** Longest it stays for that, ms (est.): as long as the server lets nobody hurt who has just come (60 ticks). A card that needs longer shows the sky first, as before. */
    static final long MOST = 3000;

    private final BooleanSupplier level, empty; private final LongSupplier clock;
    /** When the level was there, ms; -1: it is not yet. */
    private long since = -1;

    Arrival(BooleanSupplier level, BooleanSupplier empty, LongSupplier clock) { this.level = level; this.empty = empty; this.clock = clock; }

    /** Whether the player may see the world. */
    @Override
    public boolean getAsBoolean() {
        if (!level.getAsBoolean()) return false;
        long now = clock.getAsLong(); if (since < 0) since = now;
        return !empty.getAsBoolean() || now - since >= MOST;
    }

    public static void opening(ScreenEvent.Opening e) {
        if (e.getNewScreen() instanceof ReceivingLevelScreen s && !(s.levelReceived instanceof Arrival)) s.levelReceived = new Arrival(s.levelReceived, MatterGame::empty, net.minecraft.Util::getMillis);
    }
}
