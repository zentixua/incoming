package ua.zentix.incoming.compat;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/** A test's player with Voxy, as the server sees one ({@link VoxyLods}). */
public final class FarPicture {
    private FarPicture() {}

    /** The client has said that it has Voxy ({@code C2S.LodMods}). */
    public static void has(ServerPlayer p) {
        VoxyLods.Viewer viewer = VoxyLods.Viewer.of(p);
        viewer.dimension = p.level().dimension();
        VoxyLods.testViewer(p.server, p.getUUID(), viewer);
    }

    /** The same for one without a connection: what is queued for them stays. */
    public static void hasWithoutLine(ServerPlayer p) {
        VoxyLods.Viewer viewer = new VoxyLods.Viewer(null, (packet, listener) -> {});
        viewer.dimension = p.level().dimension();
        VoxyLods.testViewer(p.server, p.getUUID(), viewer);
    }

    /** Whether the chunk went into their far picture's queue. */
    public static boolean got(MinecraftServer server, UUID id, long chunk) {
        return VoxyLods.testHolds(server, id, chunk);
    }

    /** All that waits for them goes out: a test's line takes nothing by itself. */
    public static void sent(ServerPlayer p) {
        VoxyLods.testSent(p.server, p.getUUID());
    }

    public static void forget(MinecraftServer server, UUID id) {
        VoxyLods.testViewer(server, id, null);
    }
}
