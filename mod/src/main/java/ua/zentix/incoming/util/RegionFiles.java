package ua.zentix.incoming.util;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Whether a chunk's region file holds data, before asking the chunk I/O worker. Vanilla opens (and so creates) the region
 * file for every read: a 1 Mt zone reads headers of half a million chunks, most of them never generated, and left 516
 * empty {@code .mca} files in a 56-region world; settlement then took the empty files for saved regions and scanned their
 * positions. A chunk of a region without data reads as absent. A region a chunk save went to this session counts as
 * having data at once ({@link #onSave}): its write may still be queued in the I/O worker, which then answers the read.
 */
public final class RegionFiles {
    /** Regions seen with data, by their folder: they never lose it, so only absent answers are checked again. */
    private static final Map<Path, Set<Long>> WITH_DATA = new ConcurrentHashMap<>();

    private RegionFiles() {}

    /** Region folder of the level (any thread). */
    public static Path folder(ServerLevel level) {
        return DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT)).resolve("region");
    }

    /** Region file of the chunk holds data (an empty one is what a read of a never-saved region leaves); a positive answer is remembered. */
    public static boolean present(Path folder, int chunkX, int chunkZ) {
        Set<Long> known = known(folder);
        long region = ChunkPos.asLong(chunkX >> 5, chunkZ >> 5);
        if (known.contains(region)) return true;
        // File.length: 0 for a file that is not there. Files.size throws for it, and a raid over new land asks hundreds of times a second
        if (folder.resolve("r." + (chunkX >> 5) + "." + (chunkZ >> 5) + ".mca").toFile().length() == 0) return false;
        known.add(region);
        return true;
    }

    private static Set<Long> known(Path folder) {
        return WITH_DATA.computeIfAbsent(folder, f -> ConcurrentHashMap.newKeySet());
    }

    /** A chunk saved into a region (queued for writing or written): reads of that region go to the I/O worker. */
    public static void onSave(net.neoforged.neoforge.event.level.ChunkDataEvent.Save e) {
        if (e.getLevel() instanceof ServerLevel level) written(level, e.getChunk().getPos());
    }

    /** Chunk data queued for writing into its region: reads of that region go to the I/O worker from now on. */
    public static void written(ServerLevel level, ChunkPos pos) {
        known(folder(level)).add(ChunkPos.asLong(pos.x >> 5, pos.z >> 5));
    }

    /** Direct chunk write past {@code ChunkMap.save} (which fires the save event), e.g. a test fixture written to disk. */
    public static CompletableFuture<Void> write(ServerLevel level, ChunkPos pos, CompoundTag data) {
        written(level, pos);
        return level.getChunkSource().chunkMap.write(pos, data);
    }

    /** {@code ChunkMap.read} without creating a region file for a chunk that was never saved. */
    public static CompletableFuture<Optional<CompoundTag>> read(ServerLevel level, ChunkPos pos) {
        return read(level.getChunkSource().chunkMap, folder(level), pos);
    }

    /** Same with a captured chunk map and folder (background threads). */
    public static CompletableFuture<Optional<CompoundTag>> read(net.minecraft.server.level.ChunkMap map, Path folder, ChunkPos pos) {
        return present(folder, pos.x, pos.z) ? map.read(pos) : CompletableFuture.completedFuture(Optional.empty());
    }
}
