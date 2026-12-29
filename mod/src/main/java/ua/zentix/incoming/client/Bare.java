package ua.zentix.incoming.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.compat.LodSections;

import java.util.BitSet;

/**
 * A chunk between the blow and the front: what falls has left its place, and nothing that is new in the ruins is there yet, be it a felled trunk, a heap or bare ground where grass
 * was. The pieces of {@link WaveFalls} cover only what goes; shown with the ruins at once, all that is new lay there before the wave that makes it.
 * <p>
 * A wall that turns to rubble in its own place is no new block: the piece covers it till it goes, and a gap in the ground for that moment would be a hole.
 *
 * @param sections from the lowest of the chunk, with their light; the very object of the ruins where nothing in it is new
 * @param goes     what the going touches in each section ({@link SectionMarks#bit})
 * @param comes    what the new blocks touch when they come
 */
record Bare(LodSections.Section[] sections, int[] goes, int[] comes) {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final int CELLS = 4096;

    /** The place of a cell in a section, as the game keeps them. */
    static int cell(int x, int y, int z) {
        return (y & 15) << 8 | (z & 15) << 4 | x & 15;
    }

    /** What stands in a cell once the blow has passed. {@code gone}: a piece takes what stood there. */
    static BlockState after(BlockState stood, BlockState ruin, boolean gone) {
        if (stood == ruin || stood.isAir() && ruin.isAir()) return ruin;
        if (!gone) return stood;
        return !ruin.isAir() && solid(stood) ? ruin : AIR;
    }

    private static boolean solid(BlockState s) {
        return s.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /** Nothing in the ruins is new: they are shown at once. */
    boolean plain() {
        for (int c : comes) if (c != 0) return false;
        return true;
    }

    /**
     * Any thread.
     *
     * @param stands blocks of each section as they stand, the caller's own copies: they are written to; null: only air
     * @param ruins  the ruins with their light; null: only air under the open sky
     * @param gone   by section, the cells ({@link #cell}) whose block a piece takes; null: none
     */
    static Bare of(@Nullable LevelChunkSection[] stands, LodSections.@Nullable Section[] ruins, LevelChunkSection[] blocks, @Nullable BitSet[] gone) {
        int n = blocks.length;
        LodSections.Section[] out = new LodSections.Section[n];
        int[] goes = new int[n], comes = new int[n];
        // light over a place that is not filled yet, by column (z, x), from the top down
        byte[] sky = new byte[256], lamps = new byte[256];
        java.util.Arrays.fill(sky, (byte) 15);
        for (int s = n - 1; s >= 0; s--) {
            LodSections.Section ruin = ruins[s];
            LevelChunkSection then = blocks[s], was = stands[s];
            out[s] = ruin;
            boolean air = was == null || was.hasOnlyAir();
            DataLayer day = ruin == null ? null : ruin.skyLight(), lamp = ruin == null ? null : ruin.blockLight();
            if (!air || !then.hasOnlyAir()) {
                BitSet went = gone[s];
                boolean lit = false;
                for (int c = CELLS - 1; c >= 0; c--) {
                    int x = c & 15, y = c >> 8, z = c >> 4 & 15;
                    BlockState stood = air ? AIR : was.getBlockState(x, y, z), r = then.getBlockState(x, y, z), now = after(stood, r, went != null && went.get(c));
                    if (now != stood && !(now.isAir() && stood.isAir())) {
                        goes[s] |= round(x, y, z);
                        was.setBlockState(x, y, z, now, false);
                    }
                    if (now == r) continue;
                    comes[s] |= round(x, y, z);
                    // in the ruins it is dark inside what is not there yet: the ground under it would show black
                    if (solid(now)) continue;
                    if (!lit) {
                        lit = true;
                        day = own(day, ruin == null ? 15 : 0);
                        lamp = own(lamp, 0);
                    }
                    int column = c & 255;
                    day.set(x, y, z, Math.max(day.get(x, y, z), y == 15 ? sky[column] : day.get(x, y + 1, z)));
                    lamp.set(x, y, z, Math.max(lamp.get(x, y, z), y == 15 ? lamps[column] : lamp.get(x, y + 1, z)));
                }
                if (comes[s] != 0) out[s] = new LodSections.Section(ruin == null ? 0 : ruin.y(), air ? new LevelChunkSection(new net.minecraft.world.level.chunk.PalettedContainer<>(
                        net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY, AIR, net.minecraft.world.level.chunk.PalettedContainer.Strategy.SECTION_STATES), then.getBiomes()) : was, lamp, day);
            }
            for (int column = 0; column < 256; column++) {
                sky[column] = (byte) (day == null ? ruin == null ? 15 : 0 : day.get(column & 15, 0, column >> 4));
                lamps[column] = (byte) (lamp == null ? 0 : lamp.get(column & 15, 0, column >> 4));
            }
        }
        return new Bare(out, goes, comes);
    }

    private static DataLayer own(@Nullable DataLayer of, int none) {
        return of == null ? new DataLayer(none) : of.copy();
    }

    /** The sections within one block of a cell. */
    static int round(int x, int y, int z) {
        int mask = 0;
        for (int dy = y == 0 ? -1 : 0; dy <= (y == 15 ? 1 : 0); dy++) for (int dz = z == 0 ? -1 : 0; dz <= (z == 15 ? 1 : 0); dz++) {
            for (int dx = x == 0 ? -1 : 0; dx <= (x == 15 ? 1 : 0); dx++) mask |= SectionMarks.bit(dx, dy, dz);
        }
        return mask;
    }
}
