package ua.zentix.incoming.nuclear.world;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.LevelChunk;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.util.Terrain;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * How high each chunk of a city stands in the saved world, and when the wave of the burst nearest to it gets there: what the far pictures of tools/line.py are compared with.
 */
public final class CityTops {
    private CityTops() {}

    /** Rows {@code x z top due}; {@code due}: ticks after the burst, -1 without one. The file is there once it is whole. */
    public static void write(ServerLevel level, ChunkPos at, int radius, Path to) {
        Detonation burst = null;
        for (List<Detonation> all : List.of(NuclearEvents.get(level).past(), NuclearEvents.get(level).detonations())) for (Detonation d : all)
            if (Math.hypot(d.burst().x - at.getMiddleBlockX(), d.burst().z - at.getMiddleBlockZ()) < 1000) burst = d;
        List<CompletableFuture<String>> rows = new ArrayList<>();
        for (int x = at.x - radius; x <= at.x + radius; x++) for (int z = at.z - radius; z <= at.z + radius; z++) {
            ChunkPos pos = new ChunkPos(x, z);
            long due = burst == null ? -1 : ScarQueue.due(burst, pos) - burst.gameTime();
            LevelChunk live = Terrain.inMemory(level, pos.toLong());
            CompletableFuture<? extends ChunkAccess> chunk = live != null ? CompletableFuture.completedFuture(live) : FarLods.savedCopy(level, pos.toLong());
            rows.add(chunk.thenApply(c -> c == null ? "" : String.format(Locale.ROOT, "%d %d %d %d%n", pos.x, pos.z, top(c), due)));
        }
        CompletableFuture.allOf(rows.toArray(CompletableFuture[]::new)).thenRun(() -> {
            try {
                Path part = to.resolveSibling(to.getFileName() + ".part");
                Files.write(part, rows.stream().map(r -> r.join().strip()).filter(r -> !r.isEmpty()).toList());
                Files.move(part, to);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    /** No burst has ruins still to be written to the world or the disk. */
    public static boolean settled(ServerLevel level) {
        return NuclearWorld.get(level).settling(level).isEmpty();
    }

    private static int top(ChunkAccess chunk) {
        for (int i = chunk.getSectionsCount() - 1; i >= 0; i--) {
            LevelChunkSection s = chunk.getSection(i);
            if (s.hasOnlyAir()) continue;
            for (int y = 15; y >= 0; y--) for (int n = 0; n < 256; n++)
                if (!s.getBlockState(n & 15, y, n >> 4).isAir()) return chunk.getMinBuildHeight() + 16 * i + y + 1;
        }
        return chunk.getMinBuildHeight();
    }
}
