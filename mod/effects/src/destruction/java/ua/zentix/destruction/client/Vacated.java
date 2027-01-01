package ua.zentix.destruction.client;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.matter.blocks.ClientGas;

/**
 * Blocks that leave the client's world in one breath. The game sets a block with all that hangs on it: heights, light, the sections round it marked 54 times over; a tower took 330 ms of a frame. Here the
 * chunks are made without them from a copy, on the thread that read of it where that is known in time, and the render thread only puts them in ({@link #go}): the world is the same after it as by the
 * game's own way. The copy is taken while that thread may be writing: a chunk that is not as it was copied is made again there, so a torn copy costs time and never a wrong block.
 */
public final class Vacated {
    /** Is told of a block that went; the place is good for the call only. */
    @FunctionalInterface
    public interface Each {
        void went(BlockPos at, BlockState was, BlockState now);
    }

    private static final List<Function<ClientLevel, @Nullable Each>> HEARD = new ArrayList<>();

    /** For who hears of changed blocks from the game's renderer or from its chunks: these go past them. Asked when blocks have gone, null: of no interest now. Once, at setup. */
    public static void listen(Function<ClientLevel, @Nullable Each> to) {
        HEARD.add(to);
    }

    private static final Heightmap.Types[] HEIGHTS = {Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE};
    /** So many blocks of a section go one by one; for more it is another section. */
    private static final int ONE_BY_ONE = 64;

    private final ClientLevel level;
    private final int[] x, y, z, state;
    /** Of each block the one before it in its chunk, by number. */
    private final int[] before;
    private final boolean[] gone;
    private final List<Made> chunks = new ArrayList<>();

    /** Sections to draw anew: those within a block of what went, as the game marks them. */
    final LongOpenHashSet marks = new LongOpenHashSet();
    /** Sections that look another way without these blocks: their own, and one beside them that shows a face there now. */
    final LongOpenHashSet touched = new LongOpenHashSet();
    /** By chunk, where light may be another now. */
    final List<Relit.Changed> lit = new ArrayList<>();
    int went;

    /** Any thread. Of each block its cell and its look: it goes if it is there. */
    Vacated(ClientLevel level, int[] x, int[] y, int[] z, int[] state) {
        this.level = level;
        this.x = x;
        this.y = y;
        this.z = z;
        this.state = state;
        int n = x.length;
        before = new int[n];
        gone = new boolean[n];
        Long2ObjectOpenHashMap<Made> all = new Long2ObjectOpenHashMap<>();
        long last = Long.MIN_VALUE;
        Made of = null;
        for (int i = 0; i < n; i++) {
            long k = ChunkPos.asLong(x[i] >> 4, z[i] >> 4);
            if (k != last) {
                last = k;
                of = all.get(k);
                LevelChunk chunk = of == null ? level.getChunkSource().getChunk(x[i] >> 4, z[i] >> 4, false) : null;
                if (chunk != null) {
                    all.put(k, of = new Made(chunk));
                    chunks.add(of);
                }
            }
            if (of == null || level.isOutsideBuildHeight(y[i])) continue;
            before[i] = of.last;
            of.last = i;
        }
        // for a few blocks no other thread is worth the wait for it
        Making.now(chunks.size(), n / 10, i -> chunks.get(i).tried());
    }

    /** The code of it all, run on land that stays as it is: for so long, ns, or the first fall would meet it slow. Any thread. */
    static void rehearse(ClientLevel level, BlockPos at, long time) {
        int n = 16 * 16 * 8;
        int[] x = new int[n], y = new int[n], z = new int[n], state = new int[n];
        for (int i = 0; i < n; i++) {
            BlockPos p = at.offset(i & 15, -(i >> 8), i >> 4 & 15);
            x[i] = p.getX();
            y[i] = p.getY();
            z[i] = p.getZ();
            state[i] = Block.getId(level.getBlockState(p));
        }
        for (long until = System.nanoTime() + time; System.nanoTime() < until; ) for (Made m : new Vacated(level, x, y, z, state).chunks) m.stands();
    }

    /** What is made of one chunk. */
    private final class Made implements BlockGetter {
        final LevelChunk chunk;
        int last = -1;
        /** The blocks of each section as they were copied, null: air; and without what went, null: nothing did. */
        PalettedContainer<BlockState>[] stood, left;
        /** Sections to take the place of the chunk's own. */
        LevelChunkSection[] own;
        /** Of each section the places of blocks that went, y, z, x; null: none. */
        IntArrayList[] cells;
        LongArrayList light, always, held, open;
        /** Of its 256 columns, z, x: in which something went; then, by turns, heights as copied and as they are to be, the sky's reach last. */
        long[] columns;
        int[][] was, now;
        /** The highest place in each where water stays behind, which counts as a leaf in it did not. */
        int[] wet;
        /** It could not be made: its blocks go the game's own way. */
        boolean failed;
        /** Of each section which of its 27 parts, corners, edges, sides and middle, something went out of; and its sides, two an axis, behind which a face shows. */
        int[] parts, shows;

        Made(LevelChunk chunk) {
            this.chunk = chunk;
        }

        void tried() {
            try {
                make();
                failed = false;
            } catch (RuntimeException e) {
                // on another thread: the render thread gave a palette another entry while it was copied, and there it is made again
                DestructionMod.LOG.debug("Destruction: chunk {} is not made without what fell", chunk.getPos(), e);
                failed = true;
            }
        }

        /** From a copy of the chunk as it is now. */
        @SuppressWarnings("unchecked")
        void make() {
            LevelChunkSection[] live = chunk.getSections();
            int n = live.length;
            stood = (PalettedContainer<BlockState>[]) new PalettedContainer<?>[n];
            left = stood.clone();
            own = new LevelChunkSection[n];
            cells = new IntArrayList[n];
            parts = new int[n];
            shows = new int[n];
            light = new LongArrayList();
            always = new LongArrayList();
            held = new LongArrayList();
            columns = new long[4];
            Arrays.fill(wet = new int[256], Integer.MIN_VALUE);
            for (int i = 0; i < n; i++) if (!live[i].hasOnlyAir()) stood[i] = live[i].getStates().copy();
            was = new int[HEIGHTS.length + 1][];
            for (int i = 0; i < was.length; i++) was[i] = heights(i);
            take();
            for (int i = 0; i < n; i++) if (cells[i] != null) {
                if (cells[i].size() > ONE_BY_ONE) own[i] = new LevelChunkSection(left[i], live[i].getBiomes());
                shows(i);
            }
            now = new int[was.length][];
            for (int i = 0; i < was.length; i++) now[i] = was[i].clone();
            columns();
            open = new LongArrayList();
            int sky = HEIGHTS.length;
            light.removeIf(p -> {
                int i = (BlockPos.getZ(p) & 15) << 4 | BlockPos.getX(p) & 15, y = BlockPos.getY(p);
                // a slab the sky shone on already: its column has nothing new to tell, and its sides are open now
                return y >= was[sky][i] ? always.add(p) : y >= now[sky][i] && open.add(p);
            });
        }

        private void take() {
            BlockState last = null, air = null;
            Block block = null;
            int look = -1;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int b = this.last; b >= 0; b = before[b]) {
                int i = chunk.getSectionIndex(y[b]), lx = x[b] & 15, ly = y[b] & 15, lz = z[b] & 15;
                gone[b] = false;
                if (stood[i] == null) continue;
                BlockState is = (left[i] == null ? stood[i] : left[i]).get(lx, ly, lz);
                if (state[b] != look) block = Block.stateById(look = state[b]).getBlock();
                if (is.isAir() || is.getBlock() != block) continue;
                if (is != last) air = (last = is).getFluidState().createLegacyBlock();
                if (air == is) continue;
                if (left[i] == null) {
                    left[i] = own(stood[i]);
                    cells[i] = new IntArrayList();
                }
                left[i].getAndSetUnchecked(lx, ly, lz, air);
                p.set(x[b], y[b], z[b]);
                if (is.getLightEmission(chunk, p) != air.getLightEmission(chunk, p)) always.add(p.asLong());
                else if (LightEngine.hasDifferentLightProperties(chunk, p, is, air)) light.add(p.asLong());
                if (is.hasBlockEntity()) held.add(p.asLong());
                cells[i].add(ly << 8 | lz << 4 | lx);
                columns[lz >> 2] |= 1L << (lz << 4 | lx);
                if (!air.isAir()) wet[lz << 4 | lx] = Math.max(wet[lz << 4 | lx], y[b]);
                parts[i] |= 1 << side(lx) + 3 * side(lz) + 9 * side(ly);
                gone[b] = true;
            }
        }

        private static int side(int in) {
            return in == 0 ? 0 : in == 15 ? 2 : 1;
        }

        /** Of the chunk as it is now: one of {@link #HEIGHTS}, or the sky's reach. */
        private int[] heights(int which) {
            int[] out = new int[256];
            if (which == HEIGHTS.length) for (int i = 0; i < 256; i++) out[i] = chunk.getSkyLightSources().getLowestSourceY(i & 15, i >> 4);
            else {
                Heightmap h = chunk.getOrCreateHeightmapUnprimed(HEIGHTS[which]);
                for (int i = 0; i < 256; i++) out[i] = h.getFirstAvailable(i & 15, i >> 4);
            }
            return out;
        }

        /** What lies on top of a column only comes down: it is looked for again from where it was. */
        private void columns() {
            int low = level.getMinBuildHeight(), sky = HEIGHTS.length;
            ChunkSkyLightSources reach = new ChunkSkyLightSources(level);
            for (int i = 0; i < 256; i++) {
                if ((columns[i >> 6] >>> i & 1) == 0) continue;
                int x = i & 15, z = i >> 4, top = low;
                for (int[] h : now) top = Math.max(top, h[i]);
                // over the highest block there is only air, which stops nothing: the game goes through it cell by cell five times
                for (top = Math.min(top, level.getMaxBuildHeight()); top > low; top--) {
                    PalettedContainer<BlockState> s = section(chunk.getSectionIndex(top - 1));
                    if (s == null) top = (top - 1 & ~15) + 1;
                    else if (!s.get(x, top - 1 & 15, z).isAir()) break;
                }
                for (int k = 0; k < sky; k++) {
                    int y = Math.min(now[k][i], top);
                    while (y > low && !HEIGHTS[k].isOpaque().test(at(x, y - 1, z))) y--;
                    now[k][i] = wet[i] >= y && HEIGHTS[k].isOpaque().test(at(x, wet[i], z)) ? wet[i] + 1 : Math.max(y, low);
                }
                if (now[sky][i] < low) continue;
                // a column of nothing but air is lit to under the world
                int from = now[sky][i] <= top ? now[sky][i] : top == low ? low - 1 : top;
                reach.set(i, from);
                if (from > low) reach.update(this, x, from - 1, z);
                now[sky][i] = reach.getLowestSourceY(x, z);
            }
        }

        @Nullable
        private PalettedContainer<BlockState> section(int i) {
            return left[i] != null ? left[i] : stood[i];
        }

        private BlockState at(int x, int y, int z) {
            if (level.isOutsideBuildHeight(y)) return Blocks.VOID_AIR.defaultBlockState();
            PalettedContainer<BlockState> s = section(chunk.getSectionIndex(y));
            return s == null ? Blocks.AIR.defaultBlockState() : s.get(x & 15, y & 15, z & 15);
        }

        private void shows(int i) {
            int x0 = chunk.getPos().getMinBlockX(), y0 = chunk.getSectionYFromSectionIndex(i) << 4, z0 = chunk.getPos().getMinBlockZ();
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int k = 0; k < cells[i].size(); k++) {
                int c = cells[i].getInt(k);
                for (int axis = 0; axis < 3; axis++) {
                    int in = axis == 0 ? c & 15 : axis == 1 ? c >> 8 : c >> 4 & 15, to = axis * 2 + (in == 15 ? 1 : 0);
                    if (in != 0 && in != 15 || (shows[i] >> to & 1) != 0) continue;
                    p.set(x0 + (c & 15) + way(to, 0), y0 + (c >> 8) + way(to, 1), z0 + (c >> 4 & 15) + way(to, 2));
                    // in the chunk beside it as it is: what goes there as well has its own section touched
                    if (!(axis == 1 ? at(p.getX(), p.getY(), p.getZ()) : level.getBlockState(p)).isAir()) shows[i] |= 1 << to;
                }
            }
        }

        // ---- on the render thread ----

        /** Whether the chunk is still as it was copied, heights and all. */
        boolean stands() {
            if (failed || level.getChunkSource().getChunk(chunk.getPos().x, chunk.getPos().z, false) != chunk) return false;
            LevelChunkSection[] live = chunk.getSections();
            for (int i = 0; i < live.length; i++) if (stood[i] == null ? !live[i].hasOnlyAir() : !same(stood[i], live[i].getStates())) return false;
            for (int i = 0; i < was.length; i++) if (!Arrays.equals(was[i], heights(i))) return false;
            return true;
        }

        void put() {
            if (failed) {
                one();
                return;
            }
            LevelChunkSection[] live = chunk.getSections();
            var engine = level.getChunkSource().getLightEngine();
            for (int i = 0; i < live.length; i++) {
                if (cells[i] == null) continue;
                int sy = chunk.getSectionYFromSectionIndex(i);
                boolean empty = live[i].hasOnlyAir();
                if (own[i] != null && own[i].getBiomes() == live[i].getBiomes()) live[i] = own[i];
                else for (int k = 0; k < cells[i].size(); k++) {
                    int c = cells[i].getInt(k);
                    live[i].setBlockState(c & 15, c >> 8, c >> 4 & 15, left[i].get(c & 15, c >> 8, c >> 4 & 15), false);
                }
                if (empty != live[i].hasOnlyAir()) engine.updateSectionStatus(SectionPos.of(chunk.getPos(), sy), live[i].hasOnlyAir());
                went += cells[i].size();
                int sx = chunk.getPos().x, sz = chunk.getPos().z;
                marks(sx, sy, sz, parts[i]);
                touched.add(SectionPos.asLong(sx, sy, sz));
                for (int k = 0; k < 6; k++) if ((shows[i] >> k & 1) != 0) touched.add(SectionPos.asLong(sx + way(k, 0), sy + way(k, 1), sz + way(k, 2)));
            }
            LongArrayList lowest = new LongArrayList(), deeper = new LongArrayList();
            int reach = HEIGHTS.length;
            for (int i = 0; i < 256; i++) if (now[reach][i] != was[reach][i]) {
                int y = Math.max(now[reach][i], level.getMinBuildHeight());
                lowest.add(BlockPos.asLong(chunk.getPos().getBlockX(i & 15), y, chunk.getPos().getBlockZ(i >> 4)));
                deeper.add(was[reach][i] - y);
            }
            lit.add(new Relit.Changed(light, open, always, lowest, deeper));
            for (int i = 0; i < held.size(); i++) chunk.removeBlockEntity(BlockPos.of(held.getLong(i)));
            int sky = HEIGHTS.length;
            for (int k = 0; k < sky; k++) {
                Heightmap h = chunk.getOrCreateHeightmapUnprimed(HEIGHTS[k]);
                for (int i = 0; i < 256; i++) if (now[k][i] != was[k][i]) h.setHeight(i & 15, i >> 4, now[k][i]);
            }
            for (int i = 0; i < 256; i++) if (now[sky][i] != was[sky][i]) chunk.getSkyLightSources().set(i, Math.max(now[sky][i], level.getMinBuildHeight() - 1));
        }

        void tell(Each to, BlockPos.MutableBlockPos at) {
            for (int i = 0; i < cells.length; i++) if (cells[i] != null) {
                int y0 = chunk.getSectionYFromSectionIndex(i) << 4;
                for (int k = 0; k < cells[i].size(); k++) {
                    int c = cells[i].getInt(k), lx = c & 15, ly = c >> 8, lz = c >> 4 & 15;
                    to.went(at.set(chunk.getPos().getBlockX(lx), y0 + ly, chunk.getPos().getBlockZ(lz)), stood[i].get(lx, ly, lz), chunk.getSection(i).getBlockState(lx, ly, lz));
                }
            }
        }

        /** Block by block, as the game sets them. */
        private void one() {
            for (int b = last; b >= 0; b = before[b]) {
                BlockPos p = new BlockPos(x[b], y[b], z[b]);
                BlockState is = chunk.getBlockState(p);
                gone[b] = !is.isAir() && is.getBlock() == Block.stateById(state[b]).getBlock() && level.setBlock(p, is.getFluidState().createLegacyBlock(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                if (!gone[b]) continue;
                went++;
                touched.add(SectionPos.asLong(p));
            }
        }

        private void marks(int sx, int sy, int sz, int parts) {
            for (int part = 0; part < 27; part++) if ((parts >> part & 1) != 0) {
                int dx = part % 3 - 1, dy = part / 9 - 1, dz = part / 3 % 3 - 1;
                for (int y = Math.min(dy, 0); y <= Math.max(dy, 0); y++) for (int z = Math.min(dz, 0); z <= Math.max(dz, 0); z++) for (int x = Math.min(dx, 0); x <= Math.max(dx, 0); x++)
                    marks.add(SectionPos.asLong(sx + x, sy + y, sz + z));
            }
        }

        // the sky's reach asks for blocks by their place in the chunk
        @Override
        public BlockState getBlockState(BlockPos p) {
            return at(p.getX(), p.getY(), p.getZ());
        }

        @Override
        public FluidState getFluidState(BlockPos p) {
            return getBlockState(p).getFluidState();
        }

        @Nullable
        @Override
        public BlockEntity getBlockEntity(BlockPos p) {
            return null;
        }

        @Override
        public int getHeight() {
            return level.getHeight();
        }

        @Override
        public int getMinBuildHeight() {
            return level.getMinBuildHeight();
        }
    }

    /**
     * The same blocks in a container that lives by itself. The game's {@code copy} keeps the palette of the one it was made from: when a 17th look comes that one grows, or a section of a single look changes
     * there and not here.
     */
    private static PalettedContainer<BlockState> own(PalettedContainer<BlockState> of) {
        var data = of.data;
        List<BlockState> looks = new ArrayList<>();
        // the palette of all looks is one for everybody
        if (data.storage().getBits() <= 8) for (int i = 0; i < data.palette().getSize(); i++) looks.add(data.palette().valueFor(i));
        return new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, PalettedContainer.Strategy.SECTION_STATES, data.configuration(), data.storage().copy(), looks);
    }

    /** Equal bits under equal palettes. */
    static boolean same(PalettedContainer<BlockState> was, PalettedContainer<BlockState> now) {
        var a = was.data.palette();
        var b = now.data.palette();
        int n = a.getSize();
        if (n != b.getSize() || a.getClass() != b.getClass() || !Arrays.equals(was.data.storage().getRaw(), now.data.storage().getRaw())) return false;
        // the palette of all looks is one for everybody
        if (was.data.storage().getBits() > 8) return true;
        for (int i = 0; i < n; i++) if (a.valueFor(i) != b.valueFor(i)) return false;
        return true;
    }

    /** Of side {@code i}, x, y, z by turns, down first: the step along an axis. */
    private static int way(int i, int axis) {
        return i >> 1 == axis ? (i & 1) * 2 - 1 : 0;
    }

    /** Render thread, before {@link #go}: what is made is of the world as it is now. How many chunks had to be made again. */
    int fit() {
        List<Made> again = new ArrayList<>();
        for (Made m : chunks) if (!m.stands()) again.add(m);
        for (Made m : again) m.tried();
        return again.size();
    }

    /** The block that stood in this cell before; null: this knows nothing of its chunk. */
    @Nullable
    BlockState stood(int px, int py, int pz) {
        for (Made m : chunks) if (!m.failed && m.chunk.getPos().x == px >> 4 && m.chunk.getPos().z == pz >> 4) {
            if (level.isOutsideBuildHeight(py)) return Blocks.VOID_AIR.defaultBlockState();
            var s = m.stood[m.chunk.getSectionIndex(py)];
            return s == null ? Blocks.AIR.defaultBlockState() : s.get(px & 15, py & 15, pz & 15);
        }
        return null;
    }

    Iterable<LevelChunk> chunks() {
        return () -> chunks.stream().map(m -> m.chunk).iterator();
    }

    /** Render thread: they go, and the world round them is put right. Its light, its picture and its air are for the caller: {@link #lit}, {@link #marks}, {@link #open}. */
    void go() {
        for (Made m : chunks) m.put();
        if (HEARD.isEmpty()) return;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (var h : HEARD) {
            Each each = h.apply(level);
            if (each != null) for (Made m : chunks) if (!m.failed) m.tell(each, at);
        }
    }

    boolean of(ClientLevel level) {
        return this.level == level;
    }

    /** Whether block {@code i} was there and went. */
    boolean gone(int i) {
        return gone[i];
    }

    boolean all() {
        return went == gone.length;
    }

    /** Smoke may come in where they stood. */
    void open() {
        for (Made m : chunks) if (!m.failed) for (int i = 0; i < m.cells.length; i++) if (m.cells[i] != null) ClientGas.sectionChanged(level, m.chunk.getPos().x, m.chunk.getSectionYFromSectionIndex(i), m.chunk.getPos().z, m.columns);
    }
}
