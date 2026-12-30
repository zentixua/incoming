package ua.zentix.incoming.client.map;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.SectionMarks;
import ua.zentix.incoming.client.far.GroundChanges;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.base.api.DustTop;

import java.util.HashSet;
import java.util.Set;

/**
 * Terrain from chunks present on the client (render distance): like a vanilla map, the top block from
 * {@code MOTION_BLOCKING} heightmap (no others arrive on the client) and water depth. Read client world only on the game thread.
 */
final class LoadedChunksTerrain implements TerrainSource {
    /**
     * Chunks ({@link ChunkPos#asLong}) received since last tick and their world: a tile built beforehand has holes
     * and must be reread, without waiting for the incomplete-tile timer (chunks arrive over seconds after login).
     * Written and read by the game thread.
     */
    private static final Set<Long> arrived = new HashSet<>();
    @Nullable
    private static ClientLevel arrivedIn;

    /** Chunk received by client (NeoForge event from {@code ClientChunkCache.replaceWithPacketData}). */
    static void onChunkLoad(ChunkEvent.Load e) {
        if (!(e.getLevel() instanceof ClientLevel level)) return;
        if (level != arrivedIn) {
            arrived.clear();
            arrivedIn = level;
        }
        arrived.add(e.getChunk().getPos().toLong());
        // the chunk's columns are known now, or changed (a resent chunk)
        if (e.getChunk() instanceof LevelChunk chunk && SectionMarks.sameHeights(chunk)) GroundChanges.sameHeights(e.getChunk().getPos().x, e.getChunk().getPos().z);
        else GroundChanges.chunk(e.getChunk().getPos().x, e.getChunk().getPos().z);
    }

    /** World exit: do not retain it. */
    static void clearArrivals() {
        arrived.clear();
        arrivedIn = null;
    }

    @Override
    public boolean offThread() {
        return false;
    }

    /** Client chunks change visibly (explosions): reread a visible tile every 30 s. */
    @Override
    public long refreshNanos() {
        return 30_000_000_000L;
    }

    @Override
    public void changes(ClientLevel level, ChunkSink sink) {
        if (arrived.isEmpty()) return;
        if (level == arrivedIn) {
            for (long c : arrived) sink.changed(ChunkPos.getX(c), ChunkPos.getZ(c));
        }
        arrived.clear();
    }

    @Override
    public boolean arrivals() {
        return true;
    }

    @Override
    public Reader open(ClientLevel level) {
        return new Reader() {
            private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            /** The chunk of the last column: a tile is read along its rows. */
            @Nullable
            private LevelChunk chunk;
            private long at = ChunkPos.INVALID_CHUNK_POS;

            @Override
            public int column(int x, int z) {
                long now = ChunkPos.asLong(x >> 4, z >> 4);
                if (now != at) {
                    at = now;
                    chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, false);
                }
                if (chunk == null) return 0;
                int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15) + 1;
                int bottom = Math.max(level.getMinBuildHeight(), top - Column.MAX_COLORLESS);
                for (int y = top - 1; y >= bottom; y--) {
                    BlockState state = chunk.getBlockState(pos.set(x, y, z));
                    MapColor color = state.getMapColor(level, pos);
                    if (color == MapColor.NONE) continue;
                    // where dust lies under a canopy, as FarTerrain.dust reads the chunk
                    int canopy = Math.max(0, y - DustTop.top(chunk, x, z));
                    return Column.pack(y + 1, color.id, state.getFluidState().is(FluidTags.WATER) ? waterDepth(chunk, x, y, z) : 0, canopy);
                }
                return 0;
            }

            private int waterDepth(LevelChunk chunk, int x, int surface, int z) {
                int depth = 1;
                while (depth < Column.MAX_WATER_DEPTH && chunk.getFluidState(pos.set(x, surface - depth, z)).is(FluidTags.WATER)) depth++;
                return depth;
            }

            @Override
            public void close() {}
        };
    }
}
