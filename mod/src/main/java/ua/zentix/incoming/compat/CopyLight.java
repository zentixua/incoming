package ua.zentix.incoming.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.Palette;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/**
 * Lighting of a chunk copy outside the world (ruins, detonation scorch, district lamps — {@code nuclear/world/FarLods})
 * for Voxy LODs: a copy has no light (the world has not computed it), and Voxy takes voxel light as is — without it LODs
 * are black; with disk lighting, a dark district's old lamps would still glow. Computed by vanilla rules within one chunk
 * (Distant Horizons computes its own LOD light the same way, {@code DhLightingEngine}): block light comes from block
 * emission; skylight travels down through transparent blocks at 15 without loss, then in all six directions losing at
 * least 1 per block, or the opacity of translucent material (water, leaves). Deviations from vanilla: neighboring chunks
 * do not shine inward (neighbor light is absent at chunk edges — fractions of a block at LOD distance); block shape is
 * ignored (an opaque slab attenuates like a full block).
 */
public final class CopyLight {
    /** Light at each {@link #cell}, 0–15. */
    final byte[] block, sky;
    private final int sections;

    CopyLight(int sections) {
        this.sections = sections;
        block = new byte[sections * 4096];
        sky = new byte[sections * 4096];
    }

    /**
     * Chunk section light from bottom to top ({@code sections[i]} — section {@code minSection + i}; null — air).
     *
     * @param hasSky whether the dimension has skylight ({@code DimensionType.hasSkyLight}); if not, skylight is 0
     */
    public static CopyLight of(LevelChunkSection[] sections, boolean hasSky) {
        CopyLight l = new CopyLight(sections.length);
        int cells = sections.length * 4096;
        // opacity (0–15) and emission at each position: a few dozen states in a section, asked once each and not at each of its positions
        byte[] opacity = new byte[cells];
        byte[] emission = new byte[cells];
        boolean[] shines = new boolean[sections.length];
        int[] ids = new int[4096];
        int[] props = new int[256], many = null;
        for (int s = 0; s < sections.length; s++) {
            LevelChunkSection section = sections[s];
            if (section == null || section.hasOnlyAir()) continue;
            var data = section.getStates().data;
            Palette<BlockState> palette = data.palette();
            int[] of = props;
            if (data.storage().getBits() > 8) { // the game's own numbers of all its states: asked as they are met
                if (many == null) Arrays.fill(many = new int[palette.getSize()], -1);
                of = many;
            } else {
                for (int i = palette.getSize() - 1; i >= 0; i--) props[i] = properties(palette.valueFor(i));
            }
            data.storage().unpack(ids);
            int from = s * 4096, lit = 0;
            for (int i = 0; i < 4096; i++) {
                int p = of[ids[i]];
                if (p < 0) of[ids[i]] = p = properties(palette.valueFor(ids[i]));
                opacity[from + i] = (byte) (p & 15);
                emission[from + i] = (byte) (p >> 4);
                lit |= p;
            }
            shines[s] = lit > 15;
        }
        int[] queue = new int[cells];
        if (hasSky) l.skyLight(opacity, queue);
        l.blockLight(opacity, emission, shines, queue);
        return l;
    }

    /** State opacity (bits 0–3) and emission (4–7). */
    private static int properties(BlockState state) {
        int opacity = Math.max(0, Math.min(15, state.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)));
        int emission = Math.max(0, Math.min(15, state.getLightEmission(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)));
        return opacity | emission << 4;
    }

    /**
     * Only a cell that can light a neighbour is queued: in the open air over a town every cell and all its neighbours have 15 already, and passing those hundred thousand cells through
     * the queue was nearly all the work of the background threads while a nuclear wave crossed a city.
     */
    void skyLight(byte[] opacity, int[] queue) {
        int height = sections * 16, tail = 0, clear = sections;
        while (clear > 0 && all(opacity, clear - 1, NONE)) Arrays.fill(sky, --clear << 12, clear + 1 << 12, (byte) 15);
        int[] open = new int[256]; // lowest cell of each column under the open sky
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int light = 15;
                open[z << 4 | x] = clear * 16;
                for (int y = clear * 16 - 1; y >= 0; y--) {
                    int cell = cell(x, y, z), o = opacity[cell];
                    // 15 travels down through transparent blocks without loss; lower values lose at least 1 per block
                    light = light == 15 && o == 0 ? 15 : Math.max(0, light - Math.max(1, o));
                    if (light == 0) break;
                    sky[cell] = (byte) light;
                    if (light == 15) open[z << 4 | x] = y;
                    else queue[tail++] = cell;
                }
            }
        }
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int beside = 0;
                for (int d = 0; d < 6; d++) {
                    int nx = x + DX[d], nz = z + DZ[d];
                    if (DY[d] == 0 && nx >= 0 && nx <= 15 && nz >= 0 && nz <= 15) beside = Math.max(beside, open[nz << 4 | nx]);
                }
                for (int y = Math.min(beside, height) - 1; y >= open[z << 4 | x]; y--) queue[tail++] = cell(x, y, z);
            }
        }
        spread(sky, opacity, queue, tail);
    }

    private void blockLight(byte[] opacity, byte[] emission, boolean[] shines, int[] queue) {
        int tail = 0;
        for (int s = 0; s < sections; s++) {
            if (!shines[s]) continue;
            for (int i = 0; i < 4096; i++) {
                int cell = s << 12 | i;
                if (emission[cell] <= 0) continue;
                block[cell] = emission[cell];
                queue[tail++] = cell;
            }
        }
        spread(block, opacity, queue, tail);
    }

    /**
     * Light from queued positions spreads in all six directions within the chunk, losing at least 1 per block (the opacity
     * for translucent material): a position is queued again only when its light increases (at most 15 times).
     */
    private void spread(byte[] layer, byte[] opacity, int[] seeds, int count) {
        int[] ring = new int[Integer.highestOneBit(Math.max(2048, count)) << 1];
        System.arraycopy(seeds, 0, ring, 0, count);
        int head = 0, tail = count;
        while (head != tail) {
            if (tail - head > ring.length - 6) {
                int[] more = new int[ring.length << 1];
                for (int i = head; i != tail; i++) more[i & more.length - 1] = ring[i & ring.length - 1];
                ring = more;
            }
            int mask = ring.length - 1, cell = ring[head++ & mask], light = layer[cell];
            if (light <= 1) continue;
            int x = cell & 15, z = cell >> 4 & 15;
            if (x < 15 && light(layer, opacity, cell + 1, light)) ring[tail++ & mask] = cell + 1;
            if (x > 0 && light(layer, opacity, cell - 1, light)) ring[tail++ & mask] = cell - 1;
            if (cell + 256 < layer.length && light(layer, opacity, cell + 256, light)) ring[tail++ & mask] = cell + 256;
            if (cell >= 256 && light(layer, opacity, cell - 256, light)) ring[tail++ & mask] = cell - 256;
            if (z < 15 && light(layer, opacity, cell + 16, light)) ring[tail++ & mask] = cell + 16;
            if (z > 0 && light(layer, opacity, cell - 16, light)) ring[tail++ & mask] = cell - 16;
        }
    }

    /** Light {@code from} a neighbour reaches cell {@code to}; true if it got brighter by that. */
    private static boolean light(byte[] layer, byte[] opacity, int to, int from) {
        int lit = from - Math.max(1, opacity[to]);
        if (lit <= layer[to]) return false;
        layer[to] = (byte) lit;
        return true;
    }

    private static final int[] DX = {1, -1, 0, 0, 0, 0}, DY = {0, 0, 1, -1, 0, 0}, DZ = {0, 0, 0, 0, 1, -1};

    /**
     * Position within a chunk: y from the bottom of the first section; index within a section as in {@link DataLayer}
     * and palettes (y·256 + z·16 + x).
     */
    static int cell(int x, int y, int z) {
        return y << 8 | z << 4 | x;
    }

    /** Light at a position (x, y from the bottom of the first section, z). */
    int block(int x, int y, int z) {
        return block[cell(x, y, z)];
    }

    int sky(int x, int y, int z) {
        return sky[cell(x, y, z)];
    }

    /** Block light of section {@code i} as a Minecraft layer; null — dark everywhere. */
    @Nullable
    public DataLayer blockLayer(int i) {
        return layer(block, i);
    }

    /** Skylight of section {@code i}; null — dark everywhere (underground or without a sky). */
    @Nullable
    public DataLayer skyLayer(int i) {
        return layer(sky, i);
    }

    /** Section {@code i} has sky light anywhere (false without a sky). */
    public boolean skyLit(int i) {
        return !all(sky, i, NONE);
    }

    /** Section {@code i} is entirely under open sky (skylight 15 everywhere). */
    public boolean fullSky(int i) {
        return all(sky, i, FULL);
    }

    private static final byte[] NONE = new byte[4096], FULL = new byte[4096];

    static {
        Arrays.fill(FULL, (byte) 15);
    }

    private static boolean all(byte[] cells, int section, byte[] same) {
        return Arrays.equals(cells, section << 12, section + 1 << 12, same, 0, 4096);
    }

    @Nullable
    private static DataLayer layer(byte[] light, int section) {
        if (all(light, section, NONE)) return null;
        byte[] two = new byte[2048]; // as DataLayer packs them: the even cell in the low half
        for (int i = 0, from = section << 12; i < 2048; i++) two[i] = (byte) (light[from + i * 2] | light[from + i * 2 + 1] << 4);
        return new DataLayer(two);
    }
}
