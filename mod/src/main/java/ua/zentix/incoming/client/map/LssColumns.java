package ua.zentix.incoming.client.map;

import it.unimi.dsi.fastutil.HashCommon;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.util.Terrain;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Predicate;

/**
 * Column tops from chunks sent by the LOD Server Support server (see {@link LssTerrain}): the same data the client
 * chunk layer ({@link LoadedChunksTerrain}) takes from its world: first {@code MOTION_BLOCKING} heightmap block
 * (with canopies and buildings), then first vanilla map-coloured block below, and water depth beneath it. No LSS API:
 * computed and stored here, so covered by unit tests.
 * <p>
 * Column packed in an {@code int}: height + 2048 (12 bits), {@link MapColor} ID (6 bits), water depth 0–16 (5 bits),
 * presence bit, canopy depth 0–63 (6 bits) and its known bit (a column saved before canopies were measured has none:
 * unknown); 0 means nothing known about the column.
 */
final class LssColumns {
    /** Water deeper than this has the same map darkness (as in {@link LoadedChunksTerrain}). */
    static final int MAX_WATER_DEPTH = 16;
    /** Blocks to search below the heightmap top for a coloured block under transparent ones (glass, light). */
    static final int MAX_COLORLESS = 8;
    /** Detailed chunk columns: every column. */
    static final int FULL = 256;
    /** Coarse chunk columns: centre of each 4×4 block cell, the same columns as a level 2 tile. */
    static final int COARSE = 16;
    private static final int PRESENT = 1 << 23;
    /** Canopy depth known (bits 24–29 hold it). */
    private static final int CANOPY = 1 << 30;
    /**
     * Deepest canopy kept, blocks, by every source (6 bits here): deeper reads as unknown, also the bound of a scan down through
     * leaves (chosen: over twice a vanilla jungle or dark-oak crown's height over its floor; a modded giant tree past it is unknown).
     */
    static final int MAX_CANOPY = 63;
    private static final int HEIGHT_BIAS = 2048;
    /** {@code MOTION_BLOCKING} heightmap blocks: block movement or contain fluid. */
    private static final Predicate<BlockState> MOTION_BLOCKING = Heightmap.Types.MOTION_BLOCKING.isOpaque();
    /** Ground under a canopy: what stops the scan down through leaves ({@code Terrain.dustTop}). */
    private static final Predicate<BlockState> GROUND = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES.isOpaque();

    private LssColumns() {}

    static int pack(int height, int color, int waterDepth) {
        return pack(height, color, waterDepth, -1);
    }

    /** As {@link #pack(int, int, int)} with the canopy depth (−1 or over {@link #MAX_CANOPY}: unknown). */
    static int pack(int height, int color, int waterDepth, int canopy) {
        int h = Math.max(0, Math.min(4095, height + HEIGHT_BIAS));
        int c = canopy >= 0 && canopy <= MAX_CANOPY ? CANOPY | canopy << 24 : 0;
        return PRESENT | h | (color & 0x3F) << 12 | Math.min(MAX_WATER_DEPTH, Math.max(0, waterDepth)) << 18 | c;
    }

    static int canopy(int packed) {
        return (packed & CANOPY) != 0 ? packed >>> 24 & 0x3F : -1;
    }

    static boolean present(int packed) {
        return (packed & PRESENT) != 0;
    }

    static int height(int packed) {
        return (packed & 0xFFF) - HEIGHT_BIAS;
    }

    static int color(int packed) {
        return packed >>> 12 & 0x3F;
    }

    static int waterDepth(int packed) {
        return packed >>> 18 & 0x1F;
    }

    @Nullable
    static TerrainSource.Column column(int packed) {
        return present(packed) ? new TerrainSource.Column(height(packed), MapColor.byId(color(packed)), waterDepth(packed), canopy(packed)) : null;
    }

    /** Chunk section: 16³ blocks at local coordinates. */
    interface Section {
        /** Air only: no need to inspect blocks. */
        boolean empty();

        BlockState block(int x, int y, int z);
    }

    /** Adapt a vanilla {@link LevelChunkSection} for {@link #summarize(int, Section[])}. */
    static Section of(LevelChunkSection section) {
        return new Section() {
            @Override
            public boolean empty() {
                return section.hasOnlyAir();
            }

            @Override
            public BlockState block(int x, int y, int z) {
                return section.getBlockState(x, y, z);
            }
        };
    }

    /** Lowest section index in a list of {@link LodSections.Section}s (0 if empty). */
    static int minSection(List<LodSections.Section> sections) {
        int min = Integer.MAX_VALUE;
        for (LodSections.Section s : sections) min = Math.min(min, s.y());
        return min == Integer.MAX_VALUE ? 0 : min;
    }

    /**
     * Tops of all 256 chunk columns from decoded {@link LodSections.Section}s (from {@code S2C.VoxyChunk}).
     */
    static int[] summarize(List<LodSections.Section> sections) {
        if (sections.isEmpty()) return new int[FULL];
        int min = minSection(sections), max = min - 1;
        for (LodSections.Section s : sections) max = Math.max(max, s.y());
        Section[] out = new Section[max - min + 1];
        for (LodSections.Section s : sections) {
            if (s.blocks() != null) out[s.y() - min] = of(s.blocks());
        }
        return summarize(min, out);
    }

    /**
     * Preserve previously stored columns whose top block lies strictly below {@code minBlockY} when a bottom-trimmed
     * {@link LodSections.DiskCopy} update leaves those columns all air in its upper sections. Columns whose old top
     * was at or above {@code minBlockY} were covered by the update and stay erased if now air.
     */
    static int[] mergePartial(int[] updated, @Nullable int[] existing, int minBlockY) {
        if (existing == null) return updated;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int i = z * 16 + x;
                if (present(updated[i])) continue;
                int old = at(existing, x, z);
                if (present(old) && height(old) <= minBlockY) updated[i] = old;
            }
        }
        return updated;
    }

    /**
     * Tops of all 256 chunk columns (index {@code z·16 + x}). {@code sections[i]} is section {@code minSection + i}
     * (section number = y >> 4); null means absent, all air (LSS sends only nonempty sections).
     */
    static int[] summarize(int minSection, @Nullable Section[] sections) {
        int[] out = new int[FULL];
        int top = sections.length * 16 - 1;
        while (top >= 0 && (sections[top >> 4] == null || sections[top >> 4].empty())) top = (top & ~15) - 1;
        if (top < 0) return out;
        int minY = minSection * 16;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) out[z * 16 + x] = column(sections, top, minY, x, z);
        }
        return out;
    }

    /** Column (x, z) top-down from {@code top} (block index from the first section's bottom). */
    private static int column(@Nullable Section[] sections, int top, int minY, int x, int z) {
        int y = top;
        // MOTION_BLOCKING heightmap top: skip empty sections as a whole.
        for (; y >= 0; y--) {
            Section s = sections[y >> 4];
            if (s == null || s.empty()) {
                y &= ~15;
                continue;
            }
            if (MOTION_BLOCKING.test(s.block(x, y & 15, z))) break;
        }
        if (y < 0) return 0;
        int ground = ground(sections, x, y, z);
        // First map-coloured block below, as in the client chunk layer.
        for (int bottom = Math.max(0, y + 1 - MAX_COLORLESS); y >= bottom; y--) {
            BlockState state = block(sections, x, y, z);
            MapColor color = state == null ? MapColor.NONE : state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (color == MapColor.NONE) continue;
            return pack(minY + y + 1, color.id, water(state.getFluidState()) ? waterDepth(sections, x, y, z) : 0,
                    ground < 0 ? -1 : Math.max(0, y - ground));
        }
        return 0;
    }

    /**
     * The block the dust lies on under the {@code MOTION_BLOCKING} top {@code top} ({@code Terrain.dustTop}): the top itself
     * without leaves on it, else the first block down through leaves and what grows through them; −1 none in the sections.
     */
    private static int ground(@Nullable Section[] sections, int x, int top, int z) {
        BlockState t = block(sections, x, top, z);
        if (t == null || !Terrain.canopy(t)) return top;
        for (int y = top; y >= Math.max(0, top - MAX_CANOPY); y--) {
            BlockState state = block(sections, x, y, z);
            if (state != null && GROUND.test(state)) return y;
        }
        return -1;
    }

    @Nullable
    private static BlockState block(@Nullable Section[] sections, int x, int y, int z) {
        Section s = sections[y >> 4];
        return s == null || s.empty() ? null : s.block(x, y & 15, z);
    }

    private static boolean water(FluidState fluid) {
        return fluid.is(FluidTags.WATER) || fluid.getType().isSame(Fluids.WATER);
    }

    private static int waterDepth(@Nullable Section[] sections, int x, int surface, int z) {
        int depth = 1;
        while (depth < MAX_WATER_DEPTH && surface - depth >= 0) {
            BlockState below = block(sections, x, surface - depth, z);
            if (below == null || !water(below.getFluidState())) break;
            depth++;
        }
        return depth;
    }

    /** Coarse copy of a detailed chunk: centre of each 4×4 cell (columns 2, 6, 10, 14 on each axis). */
    static int[] coarse(int[] full) {
        int[] out = new int[COARSE];
        for (int j = 0; j < 4; j++) {
            for (int i = 0; i < 4; i++) out[j * 4 + i] = full[(4 * j + 2) * 16 + 4 * i + 2];
        }
        return out;
    }

    /** World column (x, z) from its chunk columns (detailed or coarse). */
    static int at(int[] chunk, int x, int z) {
        return chunk.length == FULL ? chunk[(z & 15) * 16 + (x & 15)] : chunk[((z & 15) >> 2) * 4 + ((x & 15) >> 2)];
    }

    /**
     * Columns of one world: chunks in 32×32 regions (only array header per chunk, rather than a map entry). Chunk array
     * is immutable and replaced as a whole: LSS thread writes ({@link #put}), background thread coarsens
     * ({@link #coarsen}), all threads read. Detailed chunks stay within the limit ({@link #coarsen});
     * far from the player, coarse at 64 bytes each.
     */
    static final class Store {
        private static final int FORMAT = 1;
        private static final int MAGIC = 0x494C5353; // ILSS
        private final Map<Long, AtomicReferenceArray<int[]>> regions = new ConcurrentHashMap<>();
        private final AtomicInteger chunks = new AtomicInteger(), full = new AtomicInteger();

        /**
         * Region key, mixed ({@link HashCommon#mix}, a bijection): {@code Long.hashCode} of a packed (x, z) is x ^ z, which
         * puts every region on one diagonal into one bin; the map treeified those bins, and each lookup then compared
         * keys through reflection ({@code ConcurrentHashMap.comparableClassFor}), allocating on every lookup.
         */
        private static long region(int chunkX, int chunkZ) {
            return HashCommon.mix(ChunkPos.asLong(chunkX >> 5, chunkZ >> 5));
        }

        /** Region x and z of a key ({@link #region}). */
        private static int regionX(long key) {
            return ChunkPos.getX(HashCommon.invMix(key));
        }

        private static int regionZ(long key) {
            return ChunkPos.getZ(HashCommon.invMix(key));
        }

        private static int slot(int chunkX, int chunkZ) {
            return (chunkZ & 31) << 5 | chunkX & 31;
        }

        /** Chunk columns received from the server replace the previous ones. */
        void put(int chunkX, int chunkZ, int[] columns) {
            int[] old = regions.computeIfAbsent(region(chunkX, chunkZ), r -> new AtomicReferenceArray<>(1024)).getAndSet(slot(chunkX, chunkZ), columns);
            count(old, columns);
        }

        /**
         * Apply decoded {@link LodSections.Section}s (from {@code S2C.VoxyChunk}) to the stored summary for
         * {@code (chunkX, chunkZ)}, preserving columns strictly below a bottom-trimmed slice when
         * {@code minSection > worldMinSection}. Returns true if the store was updated.
         */
        boolean applySections(int chunkX, int chunkZ, List<LodSections.Section> sections, int worldMinSection) {
            if (sections.isEmpty()) return false;
            int min = minSection(sections);
            int[] columns = summarize(sections);
            if (min > worldMinSection) mergePartial(columns, chunk(chunkX, chunkZ), min * 16);
            put(chunkX, chunkZ, columns);
            return true;
        }

        /** Only if the chunk is absent (disk read does not overwrite data received from the server). */
        boolean putIfAbsent(int chunkX, int chunkZ, int[] columns) {
            boolean set = regions.computeIfAbsent(region(chunkX, chunkZ), r -> new AtomicReferenceArray<>(1024)).compareAndSet(slot(chunkX, chunkZ), null, columns);
            if (set) count(null, columns);
            return set;
        }

        private void count(@Nullable int[] old, int[] now) {
            if (old == null) chunks.incrementAndGet();
            full.addAndGet((now.length == FULL ? 1 : 0) - (old != null && old.length == FULL ? 1 : 0));
        }

        @Nullable
        int[] chunk(int chunkX, int chunkZ) {
            AtomicReferenceArray<int[]> r = regions.get(region(chunkX, chunkZ));
            return r == null ? null : r.get(slot(chunkX, chunkZ));
        }

        /** Column (x, z) packed ({@link LssColumns#pack}); 0 if unknown. */
        int get(int x, int z) {
            int[] c = chunk(x >> 4, z >> 4);
            return c == null ? 0 : at(c, x, z);
        }

        int chunks() {
            return chunks.get();
        }

        int fullChunks() {
            return full.get();
        }

        /**
         * More than {@code limit} detailed chunks: coarsen farthest from block (x, z) until {@code keep} remain detailed.
         * Leave chunks received again in the meantime untouched. Returns number coarsened.
         */
        int coarsen(double x, double z, int limit, int keep) {
            if (full.get() <= limit) return 0;
            List<long[]> found = new ArrayList<>();
            for (Map.Entry<Long, AtomicReferenceArray<int[]>> e : regions.entrySet()) {
                int rx = regionX(e.getKey()), rz = regionZ(e.getKey());
                AtomicReferenceArray<int[]> r = e.getValue();
                for (int i = 0; i < 1024; i++) {
                    int[] c = r.get(i);
                    if (c == null || c.length != FULL) continue;
                    int cx = rx << 5 | i & 31, cz = rz << 5 | i >> 5;
                    double dx = cx * 16 + 8 - x, dz = cz * 16 + 8 - z;
                    found.add(new long[] {ChunkPos.asLong(cx, cz), (long) (dx * dx + dz * dz)});
                }
            }
            found.sort(Comparator.comparingLong((long[] a) -> a[1]).reversed());
            int done = 0;
            for (long[] f : found) {
                if (full.get() <= keep) break;
                int cx = ChunkPos.getX(f[0]), cz = ChunkPos.getZ(f[0]);
                AtomicReferenceArray<int[]> r = regions.get(region(cx, cz));
                int[] c = r.get(slot(cx, cz));
                if (c == null || c.length != FULL) continue;
                int[] small = LssColumns.coarse(c);
                if (r.compareAndSet(slot(cx, cz), c, small)) {
                    count(c, small);
                    done++;
                }
            }
            return done;
        }

        /**
         * More than {@code limit} chunks: remove farthest from block (x, z) until {@code keep} remain.
         * Returns number removed.
         */
        int trim(double x, double z, int limit, int keep) {
            if (chunks.get() <= limit) return 0;
            List<long[]> found = new ArrayList<>();
            for (Map.Entry<Long, AtomicReferenceArray<int[]>> e : regions.entrySet()) {
                int rx = regionX(e.getKey()), rz = regionZ(e.getKey());
                AtomicReferenceArray<int[]> r = e.getValue();
                for (int i = 0; i < 1024; i++) {
                    if (r.get(i) == null) continue;
                    int cx = rx << 5 | i & 31, cz = rz << 5 | i >> 5;
                    double dx = cx * 16 + 8 - x, dz = cz * 16 + 8 - z;
                    found.add(new long[] {ChunkPos.asLong(cx, cz), (long) (dx * dx + dz * dz)});
                }
            }
            found.sort(Comparator.comparingLong((long[] a) -> a[1]).reversed());
            int done = 0;
            for (long[] f : found) {
                if (chunks.get() <= keep) break;
                int cx = ChunkPos.getX(f[0]), cz = ChunkPos.getZ(f[0]);
                AtomicReferenceArray<int[]> r = regions.get(region(cx, cz));
                int[] c = r.get(slot(cx, cz));
                if (c != null && r.compareAndSet(slot(cx, cz), c, null)) {
                    chunks.decrementAndGet();
                    if (c.length == FULL) full.decrementAndGet();
                    done++;
                }
            }
            return done;
        }

        /** Everything to disk: chunks one at a time, terminated by {@code false}. */
        void write(DataOutputStream out) throws IOException {
            out.writeInt(MAGIC);
            out.writeInt(FORMAT);
            for (Map.Entry<Long, AtomicReferenceArray<int[]>> e : regions.entrySet()) {
                int rx = regionX(e.getKey()), rz = regionZ(e.getKey());
                AtomicReferenceArray<int[]> r = e.getValue();
                for (int i = 0; i < 1024; i++) {
                    int[] c = r.get(i);
                    if (c == null) continue;
                    out.writeBoolean(true);
                    out.writeInt(rx << 5 | i & 31);
                    out.writeInt(rz << 5 | i >> 5);
                    out.writeBoolean(c.length == FULL);
                    for (int v : c) out.writeInt(v);
                }
            }
            out.writeBoolean(false);
        }

        /** Read what {@link #write} wrote: only absent chunks; number read. */
        int read(DataInputStream in) throws IOException {
            if (in.readInt() != MAGIC) throw new IOException("not an Incoming LSS terrain file");
            int format = in.readInt();
            if (format != FORMAT) throw new IOException("format " + format + ", expected " + FORMAT);
            int n = 0;
            while (in.readBoolean()) {
                int cx = in.readInt(), cz = in.readInt();
                int[] c = new int[in.readBoolean() ? FULL : COARSE];
                for (int i = 0; i < c.length; i++) c[i] = in.readInt();
                putIfAbsent(cx, cz, c);
                n++;
            }
            return n;
        }
    }
}
