package ua.zentix.incoming.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.Palette;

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
 * <p>
 * One is good for any number of chunks, one after another, and keeps its arrays: made anew for each of a city's thousands of chunks they were a quarter of all the
 * server allocated under a nuclear wave.
 */
final class CopyLight {
    /** Light at each {@link #cell} of the lower {@link #lit} sections, 0–15; those above are open air. */
    byte[] block = {}, sky = {};
    /** What each cell does to light ({@link #properties}). */
    private byte[] cells = {};
    /** Cells whose light is to be passed on: a ring, its length a power of two, grown as needed. */
    private int[] ring = new int[2048];
    private int head, tail;
    private final int[] ids = new int[4096], palette = new int[256];
    /** By the game's number of a state, −1: not asked yet in this chunk. */
    private int[] many = {};
    private boolean asked;
    private int lit;
    private boolean hasSky;

    /**
     * Chunk section light from bottom to top ({@code sections[i]} — section {@code minSection + i}; null — air), until the next call.
     *
     * @param hasSky whether the dimension has skylight ({@code DimensionType.hasSkyLight}); if not, skylight is 0
     */
    CopyLight of(LevelChunkSection[] sections, boolean hasSky) {
        int top = sections.length;
        while (top > 0 && (sections[top - 1] == null || sections[top - 1].hasOnlyAir())) top--;
        // a lamp reaches fourteen blocks up, into one more section
        begin(Math.min(top + 1, sections.length), hasSky);
        int clear = 0;
        asked = false;
        for (int s = 0; s < top; s++) {
            LevelChunkSection section = sections[s];
            int any = section == null || section.hasOnlyAir() ? 0 : read(section, s << 12);
            if ((any & 15) != 0) clear = s + 1;
            if (any > 15) for (int cell = s << 12, end = cell + 4096; cell < end; cell++) {
                if ((cells[cell] & 0xf0) == 0) continue;
                block[cell] = (byte) (cells[cell] >> 4 & 15);
                queue(cell);
            }
        }
        spread(block);
        if (hasSky) skyLight(clear);
        return this;
    }

    /** For {@code n} sections of clear air. */
    private void begin(int n, boolean sky) {
        lit = n;
        hasSky = sky;
        // a chunk that failed half-way leaves its lamps
        head = tail = 0;
        int size = n << 12;
        if (cells.length < size) {
            cells = new byte[size];
            block = new byte[size];
            this.sky = new byte[size];
        } else {
            Arrays.fill(cells, 0, size, (byte) 0);
            Arrays.fill(block, 0, size, (byte) 0);
            Arrays.fill(this.sky, 0, size, (byte) 0);
        }
    }

    /** The cells of a section from {@code from} on; what all of them have between them. A few dozen states in a section are asked once each and not at each of their positions. */
    private int read(LevelChunkSection section, int from) {
        var data = section.getStates().data;
        Palette<BlockState> states = data.palette();
        int[] of = palette;
        if (data.storage().getBits() > 8) { // the game's own numbers of all its states: asked as they are met
            if (many.length < states.getSize()) many = new int[states.getSize()];
            // another server may number its states otherwise
            if (!asked) Arrays.fill(many, -1);
            asked = true;
            of = many;
        } else {
            for (int i = states.getSize() - 1; i >= 0; i--) of[i] = properties(states.valueFor(i));
        }
        data.storage().unpack(ids);
        int any = 0;
        for (int i = 0; i < 4096; i++) {
            int p = of[ids[i]];
            if (p < 0) of[ids[i]] = p = properties(states.valueFor(ids[i]));
            cells[from + i] = (byte) p;
            any |= p;
        }
        return any;
    }

    /** The sky's light over cells of these opacities alone. */
    CopyLight ofOpacity(byte[] opacity) {
        begin(opacity.length >> 12, true);
        System.arraycopy(opacity, 0, cells, 0, opacity.length);
        skyLight(lit);
        return this;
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
    private void skyLight(int clear) {
        int height = lit * 16;
        Arrays.fill(sky, clear << 12, lit << 12, (byte) 15);
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int light = 15;
                open[z << 4 | x] = clear * 16;
                for (int y = clear * 16 - 1; y >= 0; y--) {
                    int cell = cell(x, y, z), o = cells[cell] & 15;
                    // 15 travels down through transparent blocks without loss; lower values lose at least 1 per block
                    light = light == 15 && o == 0 ? 15 : Math.max(0, light - Math.max(1, o));
                    if (light == 0) break;
                    sky[cell] = (byte) light;
                    if (light == 15) open[z << 4 | x] = y;
                    else queue(cell);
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
                for (int y = Math.min(beside, height) - 1; y >= open[z << 4 | x]; y--) queue(cell(x, y, z));
            }
        }
        spread(sky);
    }

    /** Lowest cell of each column under the open sky. */
    private final int[] open = new int[256];

    private void queue(int cell) {
        if (tail - head == ring.length) {
            int[] more = new int[ring.length << 1];
            for (int i = head; i != tail; i++) more[i & more.length - 1] = ring[i & ring.length - 1];
            ring = more;
        }
        ring[tail++ & ring.length - 1] = cell;
    }

    /**
     * Light from queued positions spreads in all six directions within the chunk, losing at least 1 per block (the opacity
     * for translucent material): a position is queued again only when its light increases (at most 15 times).
     */
    private void spread(byte[] layer) {
        int end = lit << 12;
        while (head != tail) {
            int cell = ring[head++ & ring.length - 1], light = layer[cell];
            if (light <= 1) continue;
            int x = cell & 15, z = cell >> 4 & 15;
            if (x < 15) pass(layer, cell + 1, light);
            if (x > 0) pass(layer, cell - 1, light);
            if (cell + 256 < end) pass(layer, cell + 256, light);
            if (cell >= 256) pass(layer, cell - 256, light);
            if (z < 15) pass(layer, cell + 16, light);
            if (z > 0) pass(layer, cell - 16, light);
        }
        head = tail = 0;
    }

    /** Light {@code from} a neighbour reaches cell {@code to}, which passes it on if it got brighter by that. */
    private void pass(byte[] layer, int to, int from) {
        int light = from - Math.max(1, cells[to] & 15);
        if (light <= layer[to]) return;
        layer[to] = (byte) light;
        queue(to);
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
        return y >> 4 < lit ? block[cell(x, y, z)] : 0;
    }

    int sky(int x, int y, int z) {
        return y >> 4 < lit ? sky[cell(x, y, z)] : hasSky ? 15 : 0;
    }

    /** Block light of section {@code i} into {@code layer}, packed as Minecraft's; false: it is dark everywhere. */
    boolean blockLayer(int i, byte[] layer) {
        return i < lit && pack(block, i, layer);
    }

    /** Skylight of section {@code i} the same way; not for one under the {@link #fullSky open sky}. */
    boolean skyLayer(int i, byte[] layer) {
        return i < lit && pack(sky, i, layer);
    }

    /** Section {@code i} has sky light anywhere (false without a sky). */
    boolean skyLit(int i) {
        return i < lit ? !all(sky, i, NONE) : hasSky;
    }

    /** Section {@code i} is entirely under open sky (skylight 15 everywhere). */
    boolean fullSky(int i) {
        return i < lit ? all(sky, i, FULL) : hasSky;
    }

    private static final byte[] NONE = new byte[4096], FULL = new byte[4096];

    static {
        Arrays.fill(FULL, (byte) 15);
    }

    private static boolean all(byte[] cells, int section, byte[] same) {
        return Arrays.equals(cells, section << 12, section + 1 << 12, same, 0, 4096);
    }

    private static boolean pack(byte[] light, int section, byte[] layer) {
        if (all(light, section, NONE)) return false;
        // as DataLayer packs them: the even cell in the low half
        for (int i = 0, from = section << 12; i < 2048; i++) layer[i] = (byte) (light[from + i * 2] | light[from + i * 2 + 1] << 4);
        return true;
    }
}
