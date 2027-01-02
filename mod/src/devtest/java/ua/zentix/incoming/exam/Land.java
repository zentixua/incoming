package ua.zentix.incoming.exam;

import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.Arrays;
import java.util.BitSet;

/** Every block of a box at one moment, by the number of its state. */
final class Land {
    final BlockPos from;
    final int w, h, d;
    final int[] ids;

    Land(BlockPos from, int w, int h, int d) {
        this(from, w, h, d, new int[w * h * d]);
    }

    Land(BlockPos from, int w, int h, int d, int[] ids) {
        this.from = from;
        this.w = w;
        this.h = h;
        this.d = d;
        this.ids = ids;
    }

    Land like() {
        return new Land(from, w, h, d);
    }

    int at(int x, int y, int z) {
        return (y * d + z) * w + x;
    }

    int at(BlockPos p) {
        int x = p.getX() - from.getX(), y = p.getY() - from.getY(), z = p.getZ() - from.getZ();
        return x < 0 || y < 0 || z < 0 || x >= w || y >= h || z >= d ? -1 : at(x, y, z);
    }

    BlockPos pos(int i) {
        return from.offset(i % w, i / w / d, i / w % d);
    }

    /** From memory alone; a chunk that is not there keeps what was read before. */
    void read(ServerLevel l) {
        for (int cx = from.getX() >> 4; cx <= from.getX() + w - 1 >> 4; cx++) for (int cz = from.getZ() >> 4; cz <= from.getZ() + d - 1 >> 4; cz++) {
            LevelChunk c = l.getChunkSource().getChunkNow(cx, cz);
            if (c == null) continue;
            int x0 = Math.max(from.getX(), cx << 4), x1 = Math.min(from.getX() + w, (cx << 4) + 16), z0 = Math.max(from.getZ(), cz << 4), z1 = Math.min(from.getZ() + d, (cz << 4) + 16);
            for (int y = from.getY(); y < from.getY() + h; y++) {
                LevelChunkSection s = c.getSection(c.getSectionIndex(y));
                boolean empty = s.hasOnlyAir();
                for (int z = z0; z < z1; z++) {
                    int i = at(x0 - from.getX(), y - from.getY(), z - from.getZ());
                    for (int x = x0; x < x1; x++, i++) ids[i] = empty ? 0 : Block.getId(s.getBlockState(x & 15, SectionPos.sectionRelative(y), z & 15));
                }
            }
        }
    }

    static BlockState state(int id) {
        return id == 0 ? Blocks.AIR.defaultBlockState() : Block.stateById(id);
    }

    /** Matter: no air, flame or liquid, nothing that only grows or lies on a block, and no leaves the game is about to take by itself. */
    static boolean matter(int id) {
        if (id == 0) return false;
        BlockState s = Block.stateById(id);
        if (s.hasProperty(LeavesBlock.DISTANCE) && s.getValue(LeavesBlock.DISTANCE) == LeavesBlock.DECAY_DISTANCE && !s.getValue(LeavesBlock.PERSISTENT)) return false;
        return !s.isAir() && !(s.getBlock() instanceof BaseFireBlock) && !(s.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) && !s.canBeReplaced() && !(s.getBlock() instanceof net.minecraft.world.level.block.BushBlock);
    }

    /** Matter that nothing joins, face to face, to the rim of the box, its lowest layer, or to what hung there before and still does. */
    BitSet hanging(BitSet before) {
        BitSet free = new BitSet(ids.length);
        byte[] known = new byte[16];
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] >= known.length) known = Arrays.copyOf(known, ids[i] * 2);
            if (known[ids[i]] == 0) known[ids[i]] = (byte) (matter(ids[i]) ? 1 : 2);
            if (known[ids[i]] == 1) free.set(i);
        }
        IntArrayFIFOQueue next = new IntArrayFIFOQueue();
        for (int y = 0; y < h; y++) for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) if (y == 0 || x == 0 || z == 0 || x == w - 1 || z == d - 1) reach(free, next, at(x, y, z));
        for (int i = before.nextSetBit(0); i >= 0; i = before.nextSetBit(i + 1)) reach(free, next, i);
        while (!next.isEmpty()) {
            int i = next.dequeueInt(), x = i % w, z = i / w % d, y = i / w / d;
            if (x > 0) reach(free, next, i - 1);
            if (x < w - 1) reach(free, next, i + 1);
            if (z > 0) reach(free, next, i - w);
            if (z < d - 1) reach(free, next, i + w);
            if (y > 0) reach(free, next, i - w * d);
            if (y < h - 1) reach(free, next, i + w * d);
        }
        return free;
    }

    private static void reach(BitSet free, IntArrayFIFOQueue next, int i) {
        if (!free.get(i)) return;
        free.clear(i);
        next.enqueue(i);
    }
}
