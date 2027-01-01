package ua.zentix.incoming.nuclear.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.storage.ChunkStorage;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.util.DiskStatus;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Chunks outside memory read directly from region files without world loading (ruin preparation phase 2,
 * {@link NuclearPrep}): reads on chunk I/O thread ({@code ChunkStorage.read}, same as world loading:
 * unsaved changes supplied from its write queue), data upgrades and parsing on background ruin
 * threads ({@link RuinWorkers#executor}), like vanilla (upgrades/parses chunks in background). Server
 * thread only runs {@link ChunkShot#fromDisk}: palette states into property table.
 * <p>
 * A block or biome of a mod no longer installed is read as the game reads it (air, plains), the rest of its chunk stays.
 * Only final-block chunks accepted ({@link DiskStatus.State#blocksFinal}, including 1.17 chunks with below-zero
 * retrogen); others skipped with reason ({@link Read#skip}), their ruins built after wave. Heightmaps
 * {@link RuinPlan#HEIGHTMAP_TYPES} absent or wrong-sized on disk (editor maps: incomplete
 * maps in Greenfield for 295855 of 295936 chunks, Newisle 23595 of 23644 whole chunks) primed from blocks as
 * vanilla does on load ({@link #prime}).
 */
final class DiskShots {
    private static final Codec<PalettedContainer<BlockState>> BLOCK_STATE_CODEC = PalettedContainer.codecRW(Block.BLOCK_STATE_REGISTRY,
            BlockState.CODEC, PalettedContainer.Strategy.SECTION_STATES, Blocks.AIR.defaultBlockState());
    private DiskShots() {}

    /**
     * Read chunk: sections (null air), first free height by {@link RuinPlan#HEIGHTMAP_TYPES}
     * ({@code kind * 256 + column}); {@code skip} reason invalid (rest empty then).
     */
    record Read(ChunkPos pos, int minY, PalettedContainer<BlockState>[] states, int[] heights, @Nullable String skip, int cured) {
        static Read skipped(ChunkPos pos, String why) {
            return new Read(pos, 0, empty(), new int[0], why, 0);
        }

        /** First air above {@code MOTION_BLOCKING}, for light-pulse shadow ({@link RuinContext#putHeights}). */
        int[] motion() {
            return java.util.Arrays.copyOfRange(heights, MOTION * 256, MOTION * 256 + 256);
        }

        @SuppressWarnings("unchecked")
        private static PalettedContainer<BlockState>[] empty() {
            return (PalettedContainer<BlockState>[]) new PalettedContainer<?>[0];
        }
    }

    /** World data needed for chunk parsing (captured on server thread; parsing itself reads no world). */
    record Format(ChunkMap storage, java.nio.file.Path regions, ResourceKey<Level> dimension, Optional<ResourceKey<MapCodec<? extends ChunkGenerator>>> generator,
                  int minSection, int sections, int minY, int height, Registry<Biome> biomes) {
        static Format of(ServerLevel level) {
            return new Format(level.getChunkSource().chunkMap, ua.zentix.incoming.util.RegionFiles.folder(level), level.dimension(), level.getChunkSource().getGenerator().getTypeNameForDataFixer(),
                    level.getMinSection(), level.getSectionsCount(), level.getMinBuildHeight(), level.getHeight(),
                    level.registryAccess().registryOrThrow(Registries.BIOME));
        }
    }

    /**
     * Read and parse chunk (server thread submits, result on background ruin thread): I/O-thread read,
     * {@link RuinWorkers} parsing at {@code priority}. No chunk on disk: {@code skip}.
     */
    static CompletableFuture<Read> read(Format f, ChunkPos pos, RuinWorkers.Priority priority) {
        long diag = NukeDiag.readStart();
        return ua.zentix.incoming.util.RegionFiles.read(f.storage, f.regions, pos).whenComplete((t, e) -> NukeDiag.readDone(diag)).thenApplyAsync(tag -> tag.map(t -> parse(f, pos, t)).orElseGet(() -> Read.skipped(pos, "not on disk")),
                RuinWorkers.executor(priority)).exceptionally(e -> Read.skipped(pos, "read error: " + e));
    }

    /** Parse chunk data (any thread). */
    static Read parse(ServerLevel level, ChunkPos pos, CompoundTag tag) {
        return parse(Format.of(level), pos, tag);
    }

    static Read parse(Format f, ChunkPos pos, CompoundTag raw) {
        Checked checked = check(f, raw);
        if (checked.skip != null) return Read.skipped(pos, checked.skip);
        int[] heights = new int[RuinPlan.HEIGHTMAP_TYPES.length * 256];
        int absent = heights(f, checked.tag, heights);
        PalettedContainer<BlockState>[] states = blankStates(f);
        ListTag list = checked.tag.getList("sections", Tag.TAG_COMPOUND);
        int failed = decodeStates(f, list, states);
        if (failed >= 0) return Read.skipped(pos, "section " + failed + " not parsed");
        prime(f.minY, states, heights, absent);
        return new Read(pos, f.minY, states, heights, null, cured(f, list, heights));
    }

    private static int decodeStates(Format f, ListTag list, PalettedContainer<BlockState>[] states) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag section = list.getCompound(i);
            int index = section.getByte("Y") - f.minSection;
            if (index < 0 || index >= f.sections || !section.contains("block_states", Tag.TAG_COMPOUND)) continue;
            Optional<PalettedContainer<BlockState>> parsed = BLOCK_STATE_CODEC.parse(NbtOps.INSTANCE, section.getCompound("block_states")).resultOrPartial();
            if (parsed.isEmpty()) return index;
            PalettedContainer<BlockState> c = parsed.get();
            if (c.maybeHas(st -> !st.isAir())) states[index] = c;
        }
        return -1;
    }

    /**
     * Cells whose surface biome cures grass ({@link Kindling#curedCells}), parsing only the biomes of the sections that hold the
     * surface.
     */
    private static int cured(Format f, ListTag list, int[] heights) {
        @SuppressWarnings("unchecked")
        PalettedContainerRO<Holder<Biome>>[] parsed = (PalettedContainerRO<Holder<Biome>>[]) new PalettedContainerRO<?>[f.sections];
        Codec<PalettedContainerRO<Holder<Biome>>> codec = PalettedContainer.codecRO(f.biomes.asHolderIdMap(), f.biomes.holderByNameCodec(),
                PalettedContainer.Strategy.SECTION_BIOMES, f.biomes.getHolderOrThrow(Biomes.PLAINS));
        return Kindling.curedCells(f.minY, c -> heights[MOTION * 256 + c], (lx, y, lz) -> {
            int index = (y - f.minY) >> 4;
            if (index < 0 || index >= f.sections) return null;
            if (parsed[index] == null) {
                for (int i = 0; i < list.size(); i++) {
                    CompoundTag section = list.getCompound(i);
                    if (section.getByte("Y") - f.minSection != index || !section.contains("biomes", Tag.TAG_COMPOUND)) continue;
                    parsed[index] = codec.parse(NbtOps.INSTANCE, section.getCompound("biomes")).resultOrPartial().orElse(null);
                }
                if (parsed[index] == null) return null;
            }
            return parsed[index].get(lx >> 2, (y >> 2) & 3, lz >> 2);
        });
    }

    private static final int MOTION = ChunkShot.type(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING);

    /**
     * Heightmaps the disk lacks ({@code absent}: bit {@code 1 << kind}) from the blocks, as vanilla primes them on load ({@code Heightmap.primeHeightmaps}: down to
     * the first block the map stops at, the world's bottom if none).
     */
    private static void prime(int minY, PalettedContainer<BlockState>[] states, int[] heights, int absent) {
        if (absent == 0) return;
        int types = RuinPlan.HEIGHTMAP_TYPES.length;
        // blocks of a column are nearly always the same one after another (air, water)
        BlockState last = null;
        int opaque = 0;
        for (int c = 0; c < 256; c++) {
            int left = absent;
            for (int t = 0; t < types; t++) if ((left & 1 << t) != 0) heights[t * 256 + c] = minY;
            for (int i = states.length - 1; i >= 0 && left != 0; i--) {
                if (states[i] == null) continue;
                for (int y = 15; y >= 0 && left != 0; y--) {
                    BlockState st = states[i].get(c & 15, y, c >> 4);
                    if (st != last) {
                        last = st;
                        opaque = 0;
                        for (int t = 0; t < types; t++) if (RuinPlan.HEIGHTMAP_TYPES[t].isOpaque().test(st)) opaque |= 1 << t;
                    }
                    int hit = left & opaque;
                    if (hit == 0) continue;
                    for (int t = 0; t < types; t++) if ((hit & 1 << t) != 0) heights[t * 256 + c] = minY + (i << 4) + y + 1;
                    left &= ~hit;
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static PalettedContainer<BlockState>[] blankStates(Format f) {
        return (PalettedContainer<BlockState>[]) new PalettedContainer<?>[f.sections];
    }

    /**
     * Heightmaps: all plan types in native map format (bits per value by world height), into {@code out}; absent
     * or wrong-sized map is primed from blocks ({@link #prime}), like vanilla on load.
     *
     * @return absent maps (bit {@code 1 << kind})
     */
    private static int heights(Format f, CompoundTag tag, int[] out) {
        CompoundTag maps = tag.getCompound("Heightmaps");
        int bits = Mth.ceillog2(f.height + 1), absent = 0;
        for (int t = 0; t < RuinPlan.HEIGHTMAP_TYPES.length; t++) {
            String key = RuinPlan.HEIGHTMAP_TYPES[t].getSerializationKey();
            SimpleBitStorage data = null;
            if (maps.contains(key, Tag.TAG_LONG_ARRAY)) {
                try {
                    data = new SimpleBitStorage(bits, 256, maps.getLongArray(key));
                } catch (SimpleBitStorage.InitializationException e) {
                    // wrong size: vanilla also discards map and computes it from blocks
                }
            }
            if (data == null) {
                absent |= 1 << t;
                continue;
            }
            for (int c = 0; c < 256; c++) out[t * 256 + c] = data.get(c) + f.minY;
        }
        return absent;
    }

    /** Chunk data upgraded to current version, or why chunk invalid ({@code skip}). */
    private record Checked(CompoundTag tag, @Nullable String skip) {}

    private static Checked check(Format f, CompoundTag tag) {
        // as on disk before version upgrade: same rule as header (DiskStatus.scan)
        if (!DiskStatus.of(tag).blocksFinal()) return new Checked(tag, "not fully generated on disk");
        int version = ChunkStorage.getVersion(tag);
        if (version != SharedConstants.getCurrentVersion().getDataVersion().getVersion()) {
            try {
                tag = f.storage.upgradeChunkTag(f.dimension, () -> null, tag, f.generator);
            } catch (RuntimeException e) {
                return new Checked(tag, "data upgrade failed from version " + version);
            }
        }
        return new Checked(tag, null);
    }

    /**
     * Whole chunk: block/biome sections parsed like vanilla ({@code ChunkSerializer.read}) without world:
     * no POI, light or heightmaps. For ruined chunk copies in Distant Horizons LODs ({@link FarLods}). I/O-thread
     * read, {@link RuinWorkers} parsing; {@code skip} explains invalid chunk; {@code scar}: last detonation whose ruins are in it.
     */
    record Sections(ChunkPos pos, LevelChunkSection[] sections, @Nullable String skip, int scar) {
        Sections(ChunkPos pos, LevelChunkSection[] sections, @Nullable String skip) {
            this(pos, sections, skip, 0);
        }
    }

    static CompletableFuture<Sections> readSections(Format f, ChunkPos pos) {
        return readSections(f, pos, ua.zentix.incoming.util.RegionFiles.read(f.storage, f.regions, pos));
    }

    /** The same behind other reads of ours ({@link FarReads}). */
    static CompletableFuture<Sections> readSections(Format f, ChunkPos pos, FarReads line) {
        return readSections(f, pos, line.read(() -> ua.zentix.incoming.util.RegionFiles.read(f.storage, f.regions, pos)));
    }

    private static CompletableFuture<Sections> readSections(Format f, ChunkPos pos, CompletableFuture<Optional<CompoundTag>> read) {
        return read.thenApplyAsync(tag -> tag.map(t -> parseSections(f, pos, t)).orElseGet(() -> new Sections(pos, new LevelChunkSection[0], "not on disk")),
                RuinWorkers.executor(RuinWorkers.Priority.FAR)).exceptionally(e -> new Sections(pos, new LevelChunkSection[0], "read error: " + e));
    }

    static Sections parseSections(Format f, ChunkPos pos, CompoundTag raw) {
        Checked checked = check(f, raw);
        if (checked.skip != null) return new Sections(pos, new LevelChunkSection[0], checked.skip);
        return sections(f, pos, checked.tag);
    }

    /** Chunk sections from data already upgraded to current version ({@link #check}). */
    private static Sections sections(Format f, ChunkPos pos, CompoundTag tag) {
        Codec<PalettedContainerRO<Holder<Biome>>> biomeCodec = PalettedContainer.codecRO(f.biomes.asHolderIdMap(), f.biomes.holderByNameCodec(),
                PalettedContainer.Strategy.SECTION_BIOMES, f.biomes.getHolderOrThrow(Biomes.PLAINS));
        LevelChunkSection[] sections = new LevelChunkSection[f.sections];
        ListTag list = tag.getList("sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag section = list.getCompound(i);
            int index = section.getByte("Y") - f.minSection;
            if (index < 0 || index >= f.sections) continue;
            PalettedContainer<BlockState> states;
            if (section.contains("block_states", Tag.TAG_COMPOUND)) {
                Optional<PalettedContainer<BlockState>> parsed = BLOCK_STATE_CODEC.parse(NbtOps.INSTANCE, section.getCompound("block_states")).resultOrPartial();
                if (parsed.isEmpty()) return new Sections(pos, new LevelChunkSection[0], "section " + index + " not parsed");
                states = parsed.get();
            } else {
                states = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
            }
            PalettedContainerRO<Holder<Biome>> biomes;
            if (section.contains("biomes", Tag.TAG_COMPOUND)) {
                Optional<PalettedContainerRO<Holder<Biome>>> parsed = biomeCodec.parse(NbtOps.INSTANCE, section.getCompound("biomes")).resultOrPartial();
                if (parsed.isEmpty()) return new Sections(pos, new LevelChunkSection[0], "biomes of section " + index + " not parsed");
                biomes = parsed.get();
            } else {
                biomes = new PalettedContainer<>(f.biomes.asHolderIdMap(), f.biomes.getHolderOrThrow(Biomes.PLAINS), PalettedContainer.Strategy.SECTION_BIOMES);
            }
            sections[index] = new LevelChunkSection(states, biomes);
        }
        // sections absent from data absent in world: air with default biome, like vanilla
        for (int i = 0; i < sections.length; i++) if (sections[i] == null) sections[i] = new LevelChunkSection(f.biomes);
        return new Sections(pos, sections, null, tag.getCompound(AttachmentHolder.ATTACHMENTS_NBT_KEY).getInt("incoming:chunk_scar"));
    }

    /**
     * Chunk for distant LOD detonation trace without ruins ({@link FarLods}): copy sections and snapshot share palettes, one
     * read and parse. Snapshot reads copy palettes: trace plan ({@link RuinPlanner#scorch}) built before its positions
     * are written into copy. {@code read.skip} explains invalid chunk (sections then absent too).
     */
    record Scorch(Sections sections, Read read) {}

    static CompletableFuture<Scorch> readScorch(Format f, ChunkPos pos, FarReads line) {
        return line.read(() -> ua.zentix.incoming.util.RegionFiles.read(f.storage, f.regions, pos)).thenApplyAsync(tag -> tag.map(t -> parseScorch(f, pos, t)).orElseGet(() -> skippedScorch(pos, "not on disk")),
                RuinWorkers.executor(RuinWorkers.Priority.FAR)).exceptionally(e -> skippedScorch(pos, "read error: " + e));
    }

    static Scorch parseScorch(Format f, ChunkPos pos, CompoundTag raw) {
        Checked checked = check(f, raw);
        if (checked.skip != null) return skippedScorch(pos, checked.skip);
        Sections sections = sections(f, pos, checked.tag);
        if (sections.skip() != null) return skippedScorch(pos, sections.skip());
        int[] heights = new int[RuinPlan.HEIGHTMAP_TYPES.length * 256];
        int absent = heights(f, checked.tag, heights);
        PalettedContainer<BlockState>[] states = blankStates(f);
        for (int i = 0; i < states.length; i++) {
            PalettedContainer<BlockState> c = sections.sections()[i].getStates();
            if (c.maybeHas(st -> !st.isAir())) states[i] = c;
        }
        prime(f.minY, states, heights, absent);
        LevelChunkSection[] all = sections.sections();
        int cured = Kindling.curedCells(f.minY, c -> heights[MOTION * 256 + c], (lx, y, lz) -> {
            int index = (y - f.minY) >> 4;
            return index < 0 || index >= all.length ? null : all[index].getNoiseBiome(lx >> 2, (y >> 2) & 3, lz >> 2);
        });
        return new Scorch(sections, new Read(pos, f.minY, states, heights, null, cured));
    }

    private static Scorch skippedScorch(ChunkPos pos, String why) {
        return new Scorch(new Sections(pos, new LevelChunkSection[0], why), Read.skipped(pos, why));
    }
}
