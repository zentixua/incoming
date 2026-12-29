package ua.zentix.incoming.client.replay;

import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.fml.ModList;
import ua.zentix.incoming.compat.FlashbackReplay;

/** The far land of a recording and of its replay: kept by {@link FarRecorder}, shown by {@link FarReplay}. Both need Flashback and Voxy; without either nothing of it is loaded. */
public final class FarLand {
    private static boolean on;

    private FarLand() {}

    /** Client setup, before any recording. */
    public static void init() {
        on = ModList.get().isLoaded("voxy") && ModList.get().isLoaded("flashback");
        if (on) FlashbackReplay.register(FarPast.ACTION);
    }

    public static void tick(ClientLevel level) {
        if (!on) return;
        if (Replay.active()) FarReplay.tick(level);
        else FarRecorder.tick(level);
    }

    /** A chunk struck far away goes to Voxy now; any thread. */
    public static void struck(int x, int z) {
        if (on) FarRecorder.struck(x, z);
    }

    public static void reset() {
        if (!on) return;
        FarRecorder.reset();
        FarReplay.reset();
    }
}
