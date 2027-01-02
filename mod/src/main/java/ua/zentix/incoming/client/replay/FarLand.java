package ua.zentix.incoming.client.replay;

import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.fml.ModList;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.LeftWorld;
import ua.zentix.incoming.compat.FlashbackReplay;

/** The far land of a recording and of its replay: kept by {@link FarRecorder}, shown by {@link FarReplay}. Both need Flashback and Voxy; without either nothing of it is loaded. */
public final class FarLand {
    static {
        LeftWorld.session(FarLand::reset);
    }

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

    /**
     * What Voxy opened for {@code instance}, in every world ({@code mixin/voxy/VoxyClientInstanceMixin}): in a replay its copy. Asked here and not of {@link FarCopy}: that is a kind of Voxy's own
     * storage, and with another Voxy it does not even load, which would end the entry into any world.
     */
    public static Object opened(Object storage, Object instance) {
        if (!Replay.active()) return storage;
        try {
            return FarCopy.over(storage, instance);
        } catch (LinkageError | RuntimeException e) {
            // Voxy holds a lock here and would keep it
            Incoming.LOG.warn("Replay: Voxy differs from the one the mod knows ({}), far land stays as it is now", e.toString());
            return storage;
        }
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
