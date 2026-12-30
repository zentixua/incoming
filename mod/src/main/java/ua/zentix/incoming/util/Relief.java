package ua.zentix.incoming.util;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntBinaryOperator;

/** Surface height at a world column; analytic flight models may also return fractional heights. */
@FunctionalInterface
public interface Relief {
    double at(int x, int z);

    /** One chunk's integer height view, queried with world column coordinates. */
    @FunctionalInterface
    interface Chunks {
        IntBinaryOperator at(int chunkX, int chunkZ);
    }

    /**
     * One synchronous measurement: resolves each chunk once. Never keep it between measurements, even within a tick: blocks and chunk
     * readiness can change.
     */
    final class Survey implements Relief {
        private final Chunks source;
        private final Long2ObjectOpenHashMap<IntBinaryOperator> chunks = new Long2ObjectOpenHashMap<>();
        /** The chunk of the last column: a corridor reads many of one chunk in a row. */
        private long lastKey;
        private @Nullable IntBinaryOperator last;

        public Survey(Chunks source) {
            this.source = source;
        }

        @Override
        public double at(int x, int z) {
            int cx = x >> 4, cz = z >> 4;
            long key = ChunkPos.asLong(cx, cz);
            if (last == null || key != lastKey) {
                last = chunks.get(key);
                if (last == null) chunks.put(key, last = source.at(cx, cz));
                lastKey = key;
            }
            return last.applyAsInt(x, z);
        }
    }
}
