package ua.zentix.incoming.compat;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.world.FarLods;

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

    /** Of the copy of this chunk that waits for them, the blocks of the section at {@code sectionY}; null: no copy waits, or without it. */
    @Nullable
    public static LevelChunkSection waiting(ServerPlayer p, long chunk, int sectionY) {
        VoxyLods.Viewer viewer = VoxyLods.testViewerOf(p.server, p.getUUID());
        S2C.VoxyChunk copy = viewer == null ? null : viewer.queue.get(chunk);
        if (copy == null) return null;
        for (LodSections.Section s : LodSections.read(copy.sections(), p.server.registryAccess().registryOrThrow(Registries.BIOME))) if (s.y() == sectionY) return s.blocks();
        return null;
    }

    /** LOD Server Support wrote the chunk into their far picture as it lies on the disk, and the client says so ({@link VoxyLods#stale}); what goes in answer waits at once. */
    public static void overwritten(ServerPlayer p, long chunk) {
        VoxyLods.testViewerOf(p.server, p.getUUID()).forget(chunk);
        FarLods.refresh(p.serverLevel(), chunk, p.getUUID());
        VoxyLods.testBuilt(p.server);
    }

    /** All that waits for them goes out: a test's line takes nothing by itself. */
    public static void sent(ServerPlayer p) {
        VoxyLods.testSent(p.server, p.getUUID());
    }

    public static void forget(MinecraftServer server, UUID id) {
        VoxyLods.testViewer(server, id, null);
    }
}
