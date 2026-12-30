package ua.zentix.incoming.client;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.DustTop;
import ua.zentix.incoming.client.fx.layer.SolidShapes;

import java.util.Arrays;
import java.util.function.ToIntFunction;

/**
 * Which sections are drawn anew when the server sends a chunk the client already has: those whose blocks, light or colours
 * changed, and the neighbours that a changed block at their side touches (faces, corner shade, light one block over, as for a
 * single block change). A set of sections round one is a mask of 27 bits, {@link #bit}. Render thread.
 */
public final class SectionMarks {
    /** The section itself. */
    static final int SELF = bit(0, 0, 0);
    /** With all its neighbours. */
    public static final int ALL = (1 << 27) - 1;
    /** Its biomes changed: it and its neighbours, where a biome colours something ({@link Coloured}). */
    static final int COLOURS = 1 << 27;

    /** A section's cells, in the order the game stores blocks and light: x, then z, then y. */
    private static final int CELLS = 16 * 16 * 16;
    /** Of each cell, the sections within one block of it. */
    private static final int[] ROUND = new int[CELLS];
    static {
        for (int i = 0; i < CELLS; i++) ROUND[i] = round(side(i & 15), side(i >> 8), side(i >> 4 & 15));
    }
    /** Cells of the two sections compared. */
    private static final int[] OLD = new int[CELLS], NEW = new int[CELLS];
    private static final int UNKNOWN = Integer.MIN_VALUE;

    /** Of each column of a chunk (x, then z), the height over its highest block. */
    private static final int[] TOPS = new int[256];

    /** The held chunk a packet is being read into; null: none ({@code LightSourcesMixin}). */
    @Nullable
    public static LevelChunk reread;

    private SectionMarks() {}

    /** The sections within one block of a cell, by its place in the order above. */
    public static int around(int cell) {
        return ROUND[cell];
    }

    public static int bit(int dx, int dy, int dz) {
        return 1 << (dy + 1) * 9 + (dz + 1) * 3 + dx + 1;
    }

    /** The same chunk before the packet; null: none. */
    @Nullable
    private static Shot before;
    /** What of its surface the packet changed, once asked ({@link #surface}). */
    @Nullable
    private static Surface surface;

    /** Columns whose dust would lie elsewhere, and whether what one sees from above has other heights anywhere: that is the leaves over the ground, not the ground. */
    record Surface(boolean[] columns, boolean higher) {}

    /** A packet is about to be read into this held chunk; null: into a new one, or it was read. */
    public static void reads(@Nullable LevelChunk held, @Nullable Shot shot) {
        reread = held;
        before = shot;
        surface = null;
    }

    /**
     * The columns (x, then z) of a chunk that was just read again whose surface is another: their height, or a block that holds a body, a leaf or a fluid, or of another shape. Null: not known, all of
     * them. A flash sends every chunk of a town again with its lawns burnt, and what keeps heights read them all anew in the very frames of the burst.
     */
    public static boolean @Nullable [] surface(LevelChunk chunk) {
        Surface s = of(chunk);
        return s == null ? null : s.columns;
    }

    /** The land of a chunk that was just read again looks from above as high as before everywhere. */
    public static boolean sameHeights(LevelChunk chunk) {
        Surface s = of(chunk);
        return s != null && !s.higher;
    }

    @Nullable
    private static Surface of(LevelChunk chunk) {
        if (chunk != reread || before == null || before.heights == null) return null;
        if (surface == null) {
            Heightmap heights = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING);
            surface = before.surface(chunk.getSections(), heights.getRawData(), i -> heights.getFirstAvailable(i & 15, i >> 4) - 1 - chunk.getMinBuildHeight());
        }
        return surface;
    }

    /** The one in the place of the other leaves the land as high as it was, for dust, light and shadow alike. */
    static boolean sameSurface(BlockState a, BlockState b) {
        var stops = Heightmap.Types.MOTION_BLOCKING.isOpaque();
        boolean one = stops.test(a);
        return one == stops.test(b) && (!one || holds(a) == holds(b));
    }

    /** Of {@link #holds}: it is no leaf; it holds a fluid. */
    private static final int BARE = 2, WET = 1;

    /** All of a block that a surface depends on, as one number. */
    private static int holds(BlockState s) {
        return SolidShapes.code(s) << 2 | (DustTop.canopy(s) ? 0 : BARE) | (s.getFluidState().isEmpty() ? 0 : WET);
    }

    /** A held chunk's sections before the packet is read into them; blocks null: only air; {@code heights}: its raw map of what stops motion, null: changed by the client itself since it came. */
    public record Shot(@Nullable PalettedContainer<BlockState>[] blocks, PalettedContainerRO<Holder<Biome>>[] biomes, long @Nullable [] heights) {
        @SuppressWarnings("unchecked")
        public static Shot of(LevelChunk chunk, boolean own) {
            LevelChunkSection[] sections = chunk.getSections();
            Shot shot = new Shot((PalettedContainer<BlockState>[]) new PalettedContainer<?>[sections.length],
                    (PalettedContainerRO<Holder<Biome>>[]) new PalettedContainerRO<?>[sections.length],
                    own ? null : chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING).getRawData().clone());
            for (int i = 0; i < sections.length; i++) {
                if (!sections[i].hasOnlyAir()) shot.blocks[i] = SectionMarks.copy(sections[i].getStates());
                shot.biomes[i] = sections[i].getBiomes();
            }
            return shot;
        }

        /**
         * {@link SectionMarks#surface}: by the map of heights and the one block on top. Under leaves and in water the surface lies deeper: such a column counts as another as soon as any block of the
         * chunk is.
         *
         * @param top of a column now, blocks over the lowest of the chunk; under 0: it is empty
         */
        Surface surface(LevelChunkSection[] sections, long[] now, java.util.function.IntUnaryOperator top) {
            boolean[] out = new boolean[256];
            boolean any = false, higher = false;
            for (int i = 0; !any && i < sections.length; i++) any = blocks[i] == null ? !sections[i].hasOnlyAir() : !sameBits(blocks[i], sections[i].getStates());
            // so many heights to a long, none lies in two
            int each = Math.ceilDiv(256, now.length), holds = 0;
            BlockState last = null;
            for (int i = 0; i < 256; i++) {
                if (heights[i / each] != now[i / each]) {
                    out[i] = higher = true;
                    continue;
                }
                int y = any ? top.applyAsInt(i) : -1;
                if (y < 0) continue;
                BlockState is = sections[y >> 4].getBlockState(i & 15, y & 15, i >> 4), was = blocks[y >> 4] == null ? null : blocks[y >> 4].get(i & 15, y & 15, i >> 4);
                if (is != last) holds = holds(last = is);
                boolean other = was == null || (holds & WET) != 0 || was != is && holds(was) != holds;
                higher |= other;
                out[i] = other || (holds & BARE) == 0;
            }
            return new Surface(out, higher);
        }

        /** The masks of the chunk's sections against this shot. */
        public int[] changed(LevelChunk chunk) {
            LevelChunkSection[] sections = chunk.getSections();
            int[] masks = new int[sections.length];
            for (int i = 0; i < sections.length; i++) {
                LevelChunkSection now = sections[i];
                // air sections differ only by a kind of air
                if (blocks[i] != null) masks[i] |= SectionMarks.blocks(blocks[i], now.getStates());
                else if (!now.hasOnlyAir()) masks[i] |= filled(now.getStates());
                // its block entities are new objects: what is drawn holds the old ones
                if (now.maybeHas(BlockState::hasBlockEntity)) masks[i] |= SELF;
                if (!sameBiomes(biomes[i], now.getBiomes())) masks[i] |= COLOURS;
            }
            return masks;
        }
    }

    /** A copy the next packet does not reach: a section of one block shares its palette with vanilla's own copy, and the packet is read into that palette. */
    static PalettedContainer<BlockState> copy(PalettedContainer<BlockState> states) {
        return states.data.storage().getBits() > 0 ? states.copy()
                : new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, states.get(0, 0, 0), PalettedContainer.Strategy.SECTION_STATES);
    }

    /**
     * Heights over the highest block of each column, x then z, by the blocks themselves: the packet's heightmap is no snapshot, in a game that
     * is its own server it is the live one and may already know a later write. Good until the next call.
     */
    public static int[] tops(LevelChunk chunk) {
        Arrays.fill(TOPS, chunk.getMinBuildHeight());
        int left = TOPS.length;
        for (int s = chunk.getHighestFilledSectionIndex(); s >= 0 && left > 0; s--) {
            LevelChunkSection section = chunk.getSection(s);
            if (section.hasOnlyAir()) continue;
            int bottom = chunk.getMinBuildHeight() + (s << 4);
            section.getStates().data.storage().unpack(NEW);
            int[] solid = names(section.getStates(), state -> state.isAir() ? 0 : 1);
            for (int i = CELLS - 1; i >= 0 && left > 0; i--) {
                if (solid[NEW[i]] == 0 || TOPS[i & 255] > bottom) continue;
                TOPS[i & 255] = bottom + (i >> 8) + 1;
                left--;
            }
        }
        return TOPS;
    }

    /** Each cell whose block is another, by its place in the order above; how many. */
    static int differ(PalettedContainer<BlockState> was, PalettedContainer<BlockState> now, java.util.function.IntConsumer cell) {
        if (sameBits(was, now)) return 0;
        int[] names = both(was, now);
        int n = 0;
        for (int i = 0; i < CELLS; i++) if (OLD[i] != names[NEW[i]]) {
            n++;
            cell.accept(i);
        }
        return n;
    }

    /** What a section's changed blocks touch. */
    static int blocks(PalettedContainer<BlockState> was, PalettedContainer<BlockState> now) {
        return sameBits(was, now) ? 0 : cells(OLD, NEW, both(was, now));
    }

    /** The two sections' cells in {@link #OLD} and {@link #NEW}, and the old one's name for each entry of the new one's palette. */
    private static int[] both(PalettedContainer<BlockState> was, PalettedContainer<BlockState> now) {
        // each cell as its place in a palette: the new one's names are turned into the old one's once, not state by state in 4096 cells
        int[] old = OLD, cells = NEW;
        was.data.storage().unpack(old);
        now.data.storage().unpack(cells);
        var palette = was.data.palette();
        boolean all = was.data.storage().getBits() > 8;
        return names(now, state -> {
            if (all) return Block.BLOCK_STATE_REGISTRY.getId(state);
            for (int i = 0; i < palette.getSize(); i++) if (palette.valueFor(i) == state) return i;
            return -1;
        });
    }

    /** What the blocks of a section that was only air touch. */
    private static int filled(PalettedContainer<BlockState> now) {
        int[] old = OLD, cells = NEW;
        Arrays.fill(old, 0);
        now.data.storage().unpack(cells);
        return cells(old, cells, names(now, state -> state.isAir() ? 0 : -1));
    }

    /** A new name of every entry of a section's palette; its cells lie in {@link #NEW}. */
    private static int[] names(PalettedContainer<BlockState> of, ToIntFunction<BlockState> name) {
        var palette = of.data.palette();
        int[] names = new int[of.data.storage().getBits() > 8 ? Block.BLOCK_STATE_REGISTRY.size() : palette.getSize()];
        if (of.data.storage().getBits() > 8) {
            // only the states that are there: the list of all is long
            Arrays.fill(names, UNKNOWN);
            for (int i = 0; i < NEW.length; i++) if (names[NEW[i]] == UNKNOWN) names[NEW[i]] = name.applyAsInt(palette.valueFor(NEW[i]));
        } else for (int i = 0; i < names.length; i++) names[i] = name.applyAsInt(palette.valueFor(i));
        return names;
    }

    /** Equal bits under equal palettes: an untouched section comes back as it was sent. */
    private static <T> boolean sameBits(PalettedContainer<T> was, PalettedContainer<T> now) {
        var a = was.data.palette();
        var b = now.data.palette();
        int n = a.getSize();
        if (n != b.getSize() || a.getClass() != b.getClass()) return false;
        long[] bits = was.data.storage().getRaw();
        if (!Arrays.equals(bits, now.data.storage().getRaw())) return false;
        // the palette of all states is one for everybody
        if (was.data.storage().getBits() > 8) return true;
        for (int i = 0; i < n; i++) if (a.valueFor(i) != b.valueFor(i)) return false;
        return true;
    }

    /**
     * What a section's changed light touches.
     *
     * @param dark no layer means no light (block light); without it a missing layer takes the light from above
     */
    public static int light(@Nullable DataLayer was, DataLayer now, boolean dark) {
        if (was == null) {
            if (!dark) return ALL;
            was = new DataLayer();
        }
        if (was == now) return 0;
        DataLayer old = was;
        // a layer of one value has no array until it is asked for one, and then keeps it
        boolean flat = old.isDefinitelyHomogenous(), even = now.isDefinitelyHomogenous();
        if (flat && even ? old.get(0, 0, 0) == now.get(0, 0, 0) : !flat && !even && Arrays.equals(old.getData(), now.getData())) return 0;
        // two cells in a byte, along x; most bytes are equal
        byte[] a = flat ? even(old) : old.getData(), b = even ? even(now) : now.getData();
        int mask = 0;
        for (int i = Arrays.mismatch(a, b); i >= 0 && i < a.length; i++) {
            int apart = a[i] ^ b[i];
            if (apart == 0) continue;
            if ((apart & 0x0F) != 0) mask |= ROUND[i << 1];
            if ((apart & 0xF0) != 0) mask |= ROUND[(i << 1) + 1];
        }
        return mask;
    }

    private static byte[] even(DataLayer layer) {
        byte[] all = new byte[DataLayer.SIZE];
        int value = layer.get(0, 0, 0);
        Arrays.fill(all, (byte) (value | value << 4));
        return all;
    }

    static boolean sameBiomes(PalettedContainerRO<Holder<Biome>> was, PalettedContainerRO<Holder<Biome>> now) {
        if (was == now) return true;
        for (int y = 0; y < 4; y++) {
            for (int z = 0; z < 4; z++) for (int x = 0; x < 4; x++) if (was.get(x, y, z) != now.get(x, y, z)) return false;
        }
        return true;
    }

    /** The section and the neighbours within one block of a cell that differs, the new cells under their {@code names}. */
    private static int cells(int[] was, int[] now, int[] names) {
        int mask = 0;
        for (int i = 0; i < CELLS; i++) if (was[i] != names[now[i]]) mask |= ROUND[i];
        return mask;
    }

    private static int side(int c) {
        return c == 0 ? -1 : c == 15 ? 1 : 0;
    }

    private static int round(int sx, int sy, int sz) {
        int mask = 0;
        for (int y = Math.min(sy, 0); y <= Math.max(sy, 0); y++) {
            for (int z = Math.min(sz, 0); z <= Math.max(sz, 0); z++) {
                for (int x = Math.min(sx, 0); x <= Math.max(sx, 0); x++) mask |= bit(x, y, z);
            }
        }
        return mask;
    }

    /** Draw anew the sections of {@code mask} round section {@code x, y, z} (section coordinates). */
    public static void mark(ClientLevel level, int x, int y, int z, int mask) {
        if (mask == 0) return;
        LevelRenderer renderer = Minecraft.getInstance().levelRenderer;
        Coloured coloured = (mask & COLOURS) != 0 ? new Coloured(level) : null;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    boolean own = dx == 0 && dy == 0 && dz == 0;
                    if ((mask & bit(dx, dy, dz)) != 0 || coloured != null && coloured.redrawn(x + dx, y + dy, z + dz, own)) {
                        if (RuinsAhead.later(x + dx, y + dy, z + dz, x, y, z)) continue;
                        renderer.setSectionDirty(x + dx, y + dy, z + dz);
                    }
                }
            }
        }
    }

    /** Which sections round changed biomes are drawn anew, asked of each chunk once. */
    public static final class Coloured {
        private final ClientLevel level;
        /** Of each chunk, the sections that may hold a block or a fluid whose colour is not its texture's (grass, leaves, water), a bit each from the lowest. */
        private final Long2LongOpenHashMap chunks = new Long2LongOpenHashMap();

        public Coloured(ClientLevel level) {
            this.level = level;
        }

        /**
         * A section with something coloured; and of those whose own biomes changed ({@code own}) also one beside such a section: Sodium blends colours over a copy of the
         * neighbours it keeps for some seconds, and only a mark takes the copy away.
         */
        public boolean redrawn(int x, int y, int z, boolean own) {
            int i = level.getSectionIndexFromSectionY(y);
            if (i < 0 || i >= level.getSectionsCount()) return false;
            // worlds higher than the bits of a chunk: as vanilla does
            if (i >= Long.SIZE - 1) return true;
            if (!own) return (chunk(x, z) >>> i & 1) != 0;
            long near = i == 0 ? 3 : 7L << i - 1;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) if ((chunk(x + dx, z + dz) & near) != 0) return true;
            return false;
        }

        private long chunk(int x, int z) {
            return chunks.computeIfAbsent(ChunkPos.asLong(x, z), k -> {
                LevelChunk chunk = level.getChunkSource().getChunk(x, z, false);
                if (chunk == null) return 0;
                var colours = Minecraft.getInstance().getBlockColors().blockColors;
                LevelChunkSection[] sections = chunk.getSections();
                long bits = 0;
                for (int i = 0; i < Math.min(sections.length, Long.SIZE); i++) {
                    if (!sections[i].hasOnlyAir() && sections[i].maybeHas(s -> !s.getFluidState().isEmpty() || colours.containsKey(s.getBlock()))) bits |= 1L << i;
                }
                return bits;
            });
        }
    }
}
