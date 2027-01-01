package ua.zentix.incoming.util;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntBinaryOperator;

/** Surface height at a world column; analytic flight models may also return fractional heights. */
@FunctionalInterface
public interface Relief {
    double at(int x, int z);

    /** No column of this chunk is higher; infinite where that is not known without looking at each. */
    default double top(int chunkX, int chunkZ) {
        return Double.POSITIVE_INFINITY;
    }

    /** {@link #top} of a chunk this measurement has asked for already; infinite otherwise. Asks for nothing by itself. */
    default double topAsked(int chunkX, int chunkZ) {
        return Double.POSITIVE_INFINITY;
    }

    /** One chunk's integer heights, queried with world column coordinates. */
    @FunctionalInterface
    interface Chunk extends IntBinaryOperator {
        /** As {@link Relief#top}. */
        default int top() {
            return Integer.MAX_VALUE;
        }
    }

    /** One chunk's integer height view. */
    @FunctionalInterface
    interface Chunks {
        Chunk at(int chunkX, int chunkZ);
    }

    /**
     * One synchronous measurement: resolves each chunk once. Never keep it between measurements, even within a tick: blocks and chunk
     * readiness can change.
     */
    final class Survey implements Relief {
        private final Chunks source;
        private final Long2ObjectOpenHashMap<Chunk> chunks = new Long2ObjectOpenHashMap<>();
        /** The chunk of the last column: a corridor reads many of one chunk in a row. */
        private long lastKey;
        private @Nullable Chunk last;

        public Survey(Chunks source) {
            this.source = source;
        }

        @Override
        public double at(int x, int z) {
            return chunk(x >> 4, z >> 4).applyAsInt(x, z);
        }

        @Override
        public double top(int chunkX, int chunkZ) {
            return top(chunk(chunkX, chunkZ));
        }

        @Override
        public double topAsked(int chunkX, int chunkZ) {
            long key = ChunkPos.asLong(chunkX, chunkZ);
            return top(last != null && key == lastKey ? last : chunks.get(key));
        }

        private static double top(@Nullable Chunk chunk) {
            return chunk == null || chunk.top() == Integer.MAX_VALUE ? Double.POSITIVE_INFINITY : chunk.top();
        }

        private Chunk chunk(int cx, int cz) {
            long key = ChunkPos.asLong(cx, cz);
            if (last == null || key != lastKey) {
                last = chunks.get(key);
                if (last == null) chunks.put(key, last = source.at(cx, cz));
                lastKey = key;
            }
            return last;
        }
    }
}
