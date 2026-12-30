package ua.zentix.incoming.util;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Line of sight between two points over terrain: blocked by ground and buildings — columns whose tops exceed the line
 * where it crosses them. Only ready chunks known (heightmap {@link Heightmap.Types#MOTION_BLOCKING_NO_LEAVES}): a column
 * in an unready chunk does not block — do not load chunks ({@code CLAUDE.md}). Leaves do not block: leafless heightmap.
 * An overhang (arch, canopy) counts as solid to its top.
 */
public final class LineOfSight {
    private LineOfSight() {}

    /** Column top unknown: chunk not ready. */
    public static final int UNKNOWN = Integer.MIN_VALUE;

    /** First air above column (x, z), or {@link #UNKNOWN}. */
    @FunctionalInterface
    public interface Columns {
        int top(int x, int z);
    }

    /**
     * No known column blocks {@code from → to}: every intersected column (grid traversal, no clipped-corner gaps —
     * {@link GridWalk}) is below the line along the whole segment above it.
     */
    public static boolean clear(Vec3 from, Vec3 to, Columns columns) {
        double dy = to.y - from.y;
        return GridWalk.walk(from.x, from.z, to.x, to.z, 1, (GridWalk.SpanVisitor) (x, z, t0, t1) -> {
            int top = columns.top(x, z);
            // line over a column is a segment, lowest at one endpoint
            return top == UNKNOWN || Math.min(from.y + dy * t0, from.y + dy * t1) >= top;
        }) >= 1;
    }

    /** A chunk's columns; null: not ready. */
    @FunctionalInterface
    interface Chunks {
        @Nullable
        Columns at(int chunkX, int chunkZ);
    }

    /** {@link #clear(Vec3, Vec3, Columns)} walked chunk by chunk: a radar's line runs for thousands of blocks, nearly all of them over chunks that are not ready. */
    static boolean clearByChunks(Vec3 from, Vec3 to, Chunks chunks) {
        return GridWalk.walk(from.x, from.z, to.x, to.z, 16, (GridWalk.SpanVisitor) (cx, cz, t0, t1) -> {
            Columns columns = chunks.at(cx, cz);
            // the ends of its part lie on the chunk's border: the column beyond is the neighbour's
            return columns == null || clear(from.lerp(to, t0), from.lerp(to, t1), (x, z) -> x >> 4 == cx && z >> 4 == cz ? columns.top(x, z) : UNKNOWN);
        }) >= 1;
    }

    /** {@link #clear(Vec3, Vec3, Columns)} using ready world chunk heightmaps. */
    public static boolean clear(ServerLevel level, Vec3 from, Vec3 to) {
        return clearByChunks(from, to, (cx, cz) -> {
            LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
            return chunk == null ? null : (x, z) -> chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
        });
    }
}
