package ua.zentix.world;

import com.mojang.serialization.MapCodec;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.UnaryOperator;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.storage.ChunkStorage;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;

/**
 * Land that is not in memory, read from its save beside the tick: no chunk is loaded or made for it. A save the game still holds to write is answered from there. What the engine knows to be later
 * than the copy on the disk ({@code forward}) is in the answer already.
 */
final class Away {
    /**
     * @param ground null: the game has not made this land yet, or it cannot be read; then it is not known
     * @param stamp  which save it is ({@link Stamp})
     */
    record Read(ChunkPos at, @Nullable Ground ground, long stamp) {}

    private final Names names;
    private final ChunkMap storage;
    private final Path regions;
    private final ResourceKey<Level> dimension;
    private final Optional<ResourceKey<MapCodec<? extends ChunkGenerator>>> generator;
    private final int low, count;
    private final Executor workers;
    private final UnaryOperator<CompoundTag> forward;
    /** Regions a save of this run went to. */
    private final Set<Long> written = ConcurrentHashMap.newKeySet();

    /** Server thread; reading needs no world after that. */
    Away(ServerLevel level, Names names, Executor workers, UnaryOperator<CompoundTag> forward) {
        this.names = names;
        this.workers = workers;
        this.forward = forward;
        storage = level.getChunkSource().chunkMap;
        regions = DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT)).resolve("region");
        dimension = level.dimension();
        generator = level.getChunkSource().getGenerator().getTypeNameForDataFixer();
        low = level.getMinSection();
        count = level.getSectionsCount();
    }

    /** Any thread. Never fails: what cannot be read is not known, and the log says why. */
    CompletableFuture<Read> read(ChunkPos at) {
        return CompletableFuture.supplyAsync(() -> there(at), workers)
                .thenCompose(is -> is ? storage.read(at) : CompletableFuture.completedFuture(Optional.<CompoundTag>empty()))
                .thenApplyAsync(tag -> tag.map(t -> parse(at, t)).orElseGet(() -> new Read(at, null, 0)), workers)
                .exceptionally(e -> {
                    Base.LOG.warn("The save of chunk {} cannot be read and counts as not known: {}", at, e.toString());
                    return new Read(at, null, 0);
                });
    }

    /** The game has handed this chunk to be written: its region may have no file yet, and is read all the same. */
    void saved(ChunkPos at) {
        written.add(region(at));
    }

    private static long region(ChunkPos at) {
        return ChunkPos.asLong(at.getRegionX(), at.getRegionZ());
    }

    /** The game makes an empty region file for every read of one that is not there. */
    private boolean there(ChunkPos at) {
        // File.length: 0 for a file that is not there
        return written.contains(region(at)) || regions.resolve("r." + at.getRegionX() + "." + at.getRegionZ() + ".mca").toFile().length() > 0;
    }

    private Read parse(ChunkPos at, CompoundTag saved) {
        if (!Made.of(saved).blocksFinal()) return new Read(at, null, 0);
        CompoundTag now = saved;
        if (ChunkStorage.getVersion(saved) != SharedConstants.getCurrentVersion().getDataVersion().getVersion()) now = storage.upgradeChunkTag(dimension, () -> null, saved, generator);
        now = forward.apply(now);
        return new Read(at, Ground.of(names, low, count, now), Stamp.of(now));
    }
}
