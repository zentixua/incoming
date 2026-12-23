package ua.zentix.base.inside;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWindow;

/** Shots of the world by whole sections: copying a section's palette and bits is microseconds, reading its 4096 blocks one by one is not. */
public final class Shots {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    /** A frozen world keeps its game time: copies also go by the real clock, ns. */
    private static final long TICK = 50_000_000;

    /** Copies one tick's askers share. */
    private static final class Copies {
        final Long2ObjectOpenHashMap<Object> sections = new Long2ObjectOpenHashMap<>();
        long tick, taken;
    }

    /** Copies hold no world: they go with the level. */
    private static final Map<Level, Copies> TAKEN = Collections.synchronizedMap(new WeakHashMap<>());

    private Shots() {}

    /** The world's block changed by us: who asks later in this tick must see it. */
    public static void changed(Level level, BlockPos at) {
        Copies c = TAKEN.get(level);
        if (c != null) c.sections.remove(SectionPos.asLong(at));
    }

    /** Somebody else changed the world after this tick's first asker. */
    public static void forget(Level level) {
        Copies c = TAKEN.get(level);
        if (c != null) c.sections.clear();
    }

    /** As {@link #changed}, and the neighbours reacted. */
    public static void changedAround(Level level, BlockPos at) {
        changed(level, at);
        for (Direction d : Direction.values()) changed(level, at.relative(d));
    }

    public static BlockWindow.Shot take(Level level, BoundingBox box) {
        Copies c = TAKEN.computeIfAbsent(level, l -> new Copies());
        long tick = level.getGameTime(), now = System.nanoTime();
        if (c.tick != tick || now - c.taken > TICK) {
            c.sections.clear();
            c.tick = tick;
            c.taken = now;
        }
        int x0 = box.minX() >> 4, y0 = Math.max(box.minY(), level.getMinBuildHeight()) >> 4, z0 = box.minZ() >> 4;
        int nx = (box.maxX() >> 4) - x0 + 1, ny = Math.max(0, (Math.min(box.maxY(), level.getMaxBuildHeight() - 1) >> 4) - y0 + 1), nz = (box.maxZ() >> 4) - z0 + 1;
        Object[] sections = new Object[nx * ny * nz];
        boolean[] chunks = new boolean[nx * nz];
        for (int x = 0; x < nx; x++) for (int z = 0; z < nz; z++) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(x0 + x, z0 + z);
            if (chunk == null) continue;
            chunks[x + nx * z] = true;
            for (int y = 0; y < ny; y++) {
                LevelChunkSection s = chunk.getSection(chunk.getSectionIndexFromSectionY(y0 + y));
                if (s.hasOnlyAir()) continue;
                sections[x + nx * (z + nz * y)] = c.sections.computeIfAbsent(SectionPos.asLong(x0 + x, y0 + y, z0 + z), k -> s.getStates().copy());
            }
        }
        return new Taken(box, x0, y0, z0, nx, ny, nz, level.getMinBuildHeight(), sections, chunks);
    }

    /** @param sections copies of the sections' states; null: air, or no chunk ({@code chunks}) */
    private record Taken(BoundingBox box, int x0, int y0, int z0, int nx, int ny, int nz, int floor, Object[] sections, boolean[] chunks) implements BlockWindow.Shot {
        @Override
        public boolean known(int x, int y, int z) {
            // below the world nothing can be known; above it is air
            return box.isInside(x, y, z) && y >= floor && chunks[(x >> 4) - x0 + nx * ((z >> 4) - z0)];
        }

        @Override
        public boolean empty(int x, int y, int z) {
            int sx = (x >> 4) - x0, sy = (y >> 4) - y0, sz = (z >> 4) - z0;
            if (sx < 0 || sz < 0 || sx >= nx || sz >= nz || y >> 4 < floor >> 4 || !chunks[sx + nx * sz]) return false;
            return sy >= ny || sy >= 0 && sections[sx + nx * (sz + nz * sy)] == null;
        }

        @Override
        @SuppressWarnings("unchecked")
        public BlockState at(int x, int y, int z) {
            if (!known(x, y, z)) return AIR;
            int sy = (y >> 4) - y0;
            if (sy >= ny) return AIR;
            PalettedContainer<BlockState> s = (PalettedContainer<BlockState>) sections[(x >> 4) - x0 + nx * ((z >> 4) - z0 + nz * sy)];
            return s == null ? AIR : s.get(x & 15, y & 15, z & 15);
        }

        @Override
        public boolean current(Level level, int x, int y, int z) {
            @Nullable LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            return chunk != null && known(x, y, z) && chunk.getBlockState(new BlockPos(x, y, z)).is(at(x, y, z).getBlock());
        }
    }
}
