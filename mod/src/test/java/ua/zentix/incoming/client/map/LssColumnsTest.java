package ua.zentix.incoming.client.map;

import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;
import net.minecraft.SharedConstants;
import com.mojang.serialization.Lifecycle;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ua.zentix.base.api.DustTop;
import ua.zentix.incoming.compat.LodSections;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The top of the columns from LSS chunks is like the layer of client chunks ({@link LoadedChunksTerrain}), and their storage. */
class LssColumnsTest {
    @BeforeAll
    static void boot() {
        // like S2CGoldenTest: FML is not in the unit test - loading flags NeoForge empty list of mods
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
    }

    /** Chunk sections with one column (x, z) defined from bottom to top with {@code fromY}; the remaining columns are air. */
    private static LssColumns.Section[] column(int minSection, int sections, int x, int z, int fromY, BlockState... blocks) {
        BlockState[][] states = new BlockState[sections][4096];
        for (int i = 0; i < blocks.length; i++) {
            int y = fromY + i - minSection * 16;
            states[y >> 4][(y & 15) << 8 | z << 4 | x] = blocks[i];
        }
        LssColumns.Section[] out = new LssColumns.Section[sections];
        for (int s = 0; s < sections; s++) {
            BlockState[] st = states[s];
            boolean any = false;
            for (BlockState b : st) any |= b != null;
            if (!any) continue;
            out[s] = new LssColumns.Section() {
                @Override
                public boolean empty() {
                    return false;
                }

                @Override
                public BlockState block(int bx, int by, int bz) {
                    BlockState b = st[by << 8 | bz << 4 | bx];
                    return b == null ? Blocks.AIR.defaultBlockState() : b;
                }
            };
        }
        return out;
    }

    @Nullable
    private static TerrainSource.Column top(LssColumns.Section[] sections, int minSection, int x, int z) {
        return LssColumns.column(LssColumns.summarize(minSection, sections)[z * 16 + x]);
    }

    /** Earth: height - the first air above the top block (like a height map), color - its color on the map. */
    @Test
    void groundTopAndColour() {
        var s = column(-4, 12, 3, 5, 60, Blocks.STONE.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState());
        TerrainSource.Column c = top(s, -4, 3, 5);
        assertEquals(63, c.height());
        assertEquals(MapColor.GRASS, c.color());
        assertEquals(0, c.waterDepth());
        assertNull(top(s, -4, 4, 5), "column without blocks - unknown");
    }

    /** Grass and flowers do not hold the MOTION_BLOCKING height map (the layer of chunks takes it): the top is the block below them; holds foliage. */
    @Test
    void plantsDoNotCountLeavesDo() {
        var grass = column(0, 8, 0, 0, 64, Blocks.DIRT.defaultBlockState(), Blocks.SHORT_GRASS.defaultBlockState());
        assertEquals(65, top(grass, 0, 0, 0).height());
        assertEquals(MapColor.DIRT, top(grass, 0, 0, 0).color());
        var tree = column(0, 8, 0, 0, 64, Blocks.DIRT.defaultBlockState(), Blocks.OAK_LOG.defaultBlockState(), Blocks.OAK_LEAVES.defaultBlockState());
        assertEquals(67, top(tree, 0, 0, 0).height(), "crown - a barrier to rays");
    }

    /**
     * Under a canopy the column knows the ground the dust lies on, as the client chunks give it (DustTop.top): beside the
     * trunk the grass under the crown, through the trunk the log's top; without leaves on top no canopy. LOD tiles without it
     * stood the nuclear dust on a jungle's crowns past the loaded chunks and cut its blanket along their square.
     */
    @Test
    void canopyGroundUnderLeaves() {
        var air = Blocks.AIR.defaultBlockState();
        var leaves = Blocks.OAK_LEAVES.defaultBlockState();
        var beside = column(0, 8, 0, 0, 64, Blocks.DIRT.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState(), air, air, air, air,
                leaves, leaves, leaves);
        TerrainSource.Column c = top(beside, 0, 0, 0);
        assertEquals(73, c.height());
        assertEquals(7, c.canopy());
        assertEquals(66, c.ground(), "the grass under the crown");
        var log = Blocks.OAK_LOG.defaultBlockState();
        var trunk = column(0, 8, 0, 0, 64, Blocks.DIRT.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState(), log, log, log, log,
                leaves, leaves, leaves);
        assertEquals(70, top(trunk, 0, 0, 0).ground(), "the log's top");
        var field = column(0, 8, 0, 0, 64, Blocks.DIRT.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState());
        assertEquals(0, top(field, 0, 0, 0).canopy());
        assertEquals(66, top(field, 0, 0, 0).ground());
        // a column saved before canopies were measured: leaves on top, ground unknown
        int old = LssColumns.pack(73, MapColor.PLANT.id, 0);
        assertTrue(Double.isNaN(LssColumns.column(old).ground()));
        assertEquals(66, LssColumns.column(LssColumns.pack(66, MapColor.GRASS.id, 0)).ground(), "no leaves: the top");
    }

    /** The glass holds a height map, but it has no color on the map: the color and height of the first block with the color below it. */
    @Test
    void colourlessTopLooksBelow() {
        var s = column(0, 8, 0, 0, 70, Blocks.STONE.defaultBlockState(), Blocks.GLASS.defaultBlockState());
        TerrainSource.Column c = top(s, 0, 0, 0);
        assertEquals(71, c.height());
        assertEquals(MapColor.STONE, c.color());
    }

    /** Water: depth to the bottom, no more than 16; through the empty section (LSS does not send it) the top is located. */
    @Test
    void waterDepthAndGaps() {
        var pond = column(0, 8, 2, 2, 60, Blocks.SAND.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.WATER.defaultBlockState(),
                Blocks.WATER.defaultBlockState());
        TerrainSource.Column c = top(pond, 0, 2, 2);
        assertEquals(64, c.height());
        assertEquals(MapColor.WATER, c.color());
        assertEquals(3, c.waterDepth());
        BlockState[] sea = new BlockState[30];
        java.util.Arrays.fill(sea, Blocks.WATER.defaultBlockState());
        sea[0] = Blocks.SAND.defaultBlockState();
        assertEquals(LssColumns.MAX_WATER_DEPTH, top(column(0, 8, 0, 0, 30, sea), 0, 0, 0).waterDepth());
        // stone in section 0, section 1 empty (null), foliage in section 2
        var gap = column(0, 4, 1, 1, 5, Blocks.STONE.defaultBlockState());
        var leaves = column(0, 4, 1, 1, 40, Blocks.OAK_LEAVES.defaultBlockState());
        gap[2] = leaves[2];
        assertEquals(41, top(gap, 0, 1, 1).height());
    }

    /** Below zero and high - loss-free packaging; nothing - 0. */
    @Test
    void packing() {
        int p = LssColumns.pack(-63, MapColor.DEEPSLATE.id, 0);
        assertTrue(LssColumns.present(p));
        assertEquals(-63, LssColumns.height(p));
        assertEquals(MapColor.DEEPSLATE.id, LssColumns.color(p));
        p = LssColumns.pack(320, MapColor.WATER.id, 16);
        assertEquals(320, LssColumns.height(p));
        assertEquals(16, LssColumns.waterDepth(p));
        assertFalse(LssColumns.present(0));
        assertNull(LssColumns.column(0));
    }

    private static int[] chunk(int base) {
        int[] c = new int[LssColumns.FULL];
        for (int i = 0; i < c.length; i++) c[i] = LssColumns.pack(base + i, MapColor.STONE.id, 0);
        return c;
    }

    /** Rough chunk - the middle of the cells 4×4 (columns of the tile level 2): any column of the cell corresponds to its middle. */
    @Test
    void coarseKeepsCellCentres() {
        int[] full = chunk(0), small = LssColumns.coarse(full);
        assertEquals(LssColumns.COARSE, small.length);
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                assertEquals(full[((z & ~3) + 2) * 16 + (x & ~3) + 2], LssColumns.at(small, x, z));
                assertEquals(full[z * 16 + x], LssColumns.at(full, x, z));
            }
        }
    }

    /** Storage: the new one replaces the old one, from the disk - does not overwrite the new one; negative coordinates in place. */
    @Test
    void storeReplacesAndFindsChunks() {
        LssColumns.Store s = new LssColumns.Store();
        s.put(-1, -33, chunk(10));
        assertEquals(LssColumns.at(chunk(10), -1, -513), s.get(-1, -513));
        assertEquals(0, s.get(16, 0), "no chunk - unknown");
        s.put(-1, -33, chunk(20));
        assertFalse(s.putIfAbsent(-1, -33, chunk(30)));
        assertEquals(LssColumns.at(chunk(20), -16, -528), s.get(-16, -528));
        assertEquals(1, s.chunks());
        assertEquals(1, s.fullChunks());
    }

    /** Detailed beyond the limit - coarse are those farthest from the player; the near ones remain detailed. */
    @Test
    void coarsensFarthestFirst() {
        LssColumns.Store s = new LssColumns.Store();
        for (int cx = 0; cx < 10; cx++) s.put(cx, 0, chunk(cx));
        assertEquals(0, s.coarsen(0, 0, 10, 5), "in the limit - nothing");
        assertEquals(5, s.coarsen(0, 0, 8, 5));
        assertEquals(5, s.fullChunks());
        assertEquals(10, s.chunks());
        for (int cx = 0; cx < 5; cx++) assertEquals(LssColumns.FULL, s.chunk(cx, 0).length, "near detailed");
        for (int cx = 5; cx < 10; cx++) assertEquals(LssColumns.COARSE, s.chunk(cx, 0).length, "distant rough");
        s.put(9, 0, chunk(9));
        assertEquals(6, s.fullChunks(), "came again - detailed");
    }

    /** Chunks of everything are beyond the limit - the ones that are farthest from the player go, detailed and rough alike. */
    @Test
    void trimsFarthestChunks() {
        LssColumns.Store s = new LssColumns.Store();
        for (int cx = -5; cx < 5; cx++) s.put(cx, 0, chunk(cx));
        s.coarsen(0, 0, 4, 4);
        assertEquals(0, s.trim(0, 0, 10, 6), "in the limit - nothing");
        assertEquals(4, s.trim(0, 0, 8, 6));
        assertEquals(6, s.chunks());
        for (int cx = -3; cx < 3; cx++) assertTrue(s.chunk(cx, 0) != null, "the neighbor remained");
        assertNull(s.chunk(-5, 0));
        assertNull(s.chunk(4, 0));
        assertEquals(4, s.fullChunks(), "detailed (close) are not touched");
        s.put(4, 0, chunk(4));
        assertEquals(7, s.chunks(), "came again - right there");
    }

    /** File: everything that was (and rough) reads the same; someone else's file is an error, not garbage in the map. */
    @Test
    void fileRoundTrip() throws IOException {
        LssColumns.Store s = new LssColumns.Store();
        s.put(0, 0, chunk(1));
        s.put(-40, 70, chunk(2));
        s.coarsen(0, 0, 1, 1);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        s.write(new DataOutputStream(bytes));
        LssColumns.Store back = new LssColumns.Store();
        assertEquals(2, back.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))));
        assertArrayEquals(s.chunk(0, 0), back.chunk(0, 0));
        assertArrayEquals(s.chunk(-40, 70), back.chunk(-40, 70));
        assertEquals(1, back.fullChunks());
        byte[] junk = new byte[16];
        org.junit.jupiter.api.Assertions.assertThrows(IOException.class, () -> new LssColumns.Store().read(new DataInputStream(new ByteArrayInputStream(junk))));
    }

    private interface Land {
        BlockState at(int x, int y, int z);
    }

    private static LevelChunkSection[] land(Registry<Biome> biomes, Land land) {
        LevelChunkSection[] out = new LevelChunkSection[8];
        for (int i = 0; i < out.length; i++) {
            out[i] = new LevelChunkSection(biomes);
            write(out, i, land);
        }
        return out;
    }

    private static void write(LevelChunkSection[] sections, int i, Land land) {
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            BlockState b = land.at(x, i * 16 + y, z);
            if (b != sections[i].getBlockState(x, y, z)) sections[i].setBlockState(x, y, z, b, false);
        }
    }

    private static int[] summary(LevelChunkSection[] sections) {
        return LssColumns.summarize(0, java.util.Arrays.stream(sections).map(LssColumns.Section::of).toArray(LssColumns.Section[]::new));
    }

    /**
     * Ground at y 63 with a pond 20 deep, a tower from it to y 100 and a bridge on high at y 90 beside it: the strike takes the tower down to {@code left} and the bridge with it.
     */
    private static BlockState town(int x, int y, int z, int left) {
        boolean pond = x < 4 && z < 4, tower = x >= 8 && z >= 8, bridge = x >= 8 && z < 3;
        if (y <= 63) return pond && y >= 44 ? Blocks.WATER.defaultBlockState() : y == 63 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.STONE.defaultBlockState();
        if (tower && y <= left) return Blocks.BRICKS.defaultBlockState();
        return bridge && y == 90 && left >= 100 ? Blocks.WHITE_CONCRETE.defaultBlockState() : Blocks.AIR.defaultBlockState();
    }

    /**
     * #523: the ruins the server sends for a far chunk ({@code S2C.VoxyChunk}: a copy of the disk's chunk from the lowest section they can have changed) give the map the columns of
     * the whole ruined chunk, whatever the copy leaves out. LSS's own column, from the disk, had the city whole.
     */
    @Test
    void ruinsOfAFarChunkReachTheColumns() {
        if (Block.BLOCK_STATE_REGISTRY.size() == 0) {
            for (Block block : BuiltInRegistries.BLOCK) block.getStateDefinition().getPossibleStates().forEach(Block.BLOCK_STATE_REGISTRY::add);
        }
        MappedRegistry<Biome> r = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
        r.register(Biomes.PLAINS, new Biome.BiomeBuilder().hasPrecipitation(false).temperature(.8f).downfall(.4f)
                .specialEffects(new BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0).skyColor(0).build())
                .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build(), RegistrationInfo.BUILT_IN);
        Registry<Biome> biomes = r.freeze();
        // the tower to the ground, to its middle, to where the lowest changed section is far over the ground
        for (int left : new int[]{63, 70, 81}) {
            LevelChunkSection[] sections = land(biomes, (x, y, z) -> town(x, y, z, 100));
            int[] whole = summary(sections);
            long[] disk = LodSections.prints(sections);
            for (int i = 0; i < sections.length; i++) write(sections, i, (x, y, z) -> town(x, y, z, left));
            var copy = new LodSections.DiskCopy(new ChunkPos(5, -2), sections, disk, LevelHeightAccessor.create(0, 128), biomes, 0);
            List<LodSections.Section> sent = LodSections.read(LodSections.ofCopy(copy, true), biomes);
            assertTrue(sent.getFirst().y() > 0, "the copy leaves out what the strike did not reach");
            int[] now = LssColumns.changed(sent.getFirst().y(), sent.stream().map(s -> LssColumns.Section.of(s.blocks())).toArray(LssColumns.Section[]::new), whole);
            int[] truth = summary(sections);
            for (int i = 0; i < truth.length; i++) {
                String at = "left " + left + ", from section " + sent.getFirst().y() + ", column " + (i & 15) + " " + (i >> 4);
                assertEquals(LssColumns.height(truth[i]), LssColumns.height(now[i]), at);
                assertEquals(LssColumns.waterDepth(truth[i]), LssColumns.waterDepth(now[i]), at);
                assertTrue(LssColumns.present(now[i]), at);
                // the ground a bridge hid is not in the copy where it starts right over it: its height is known, its colour is not
                if ((i & 15) < 8 || (i >> 4) >= 3) assertEquals(LssColumns.color(truth[i]), LssColumns.color(now[i]), at);
            }
            assertEquals(101, LssColumns.height(whole[12 * 16 + 12]));
            assertEquals(left + 1, LssColumns.height(now[12 * 16 + 12]));
        }
    }

    /** Coarse far columns and a chunk never heard of take the ruins too. */
    @Test
    void ruinsOverCoarseOrUnknownColumns() {
        var low = column(4, 2, 2, 2, 70, Blocks.COBBLESTONE.defaultBlockState());
        int[] coarse = LssColumns.coarse(chunk(100));
        int[] now = LssColumns.changed(4, low, coarse);
        assertEquals(LssColumns.FULL, now.length);
        assertEquals(71, LssColumns.height(now[2 * 16 + 2]));
        assertEquals(64, LssColumns.height(now[0]), "what stood here is gone down to the sections sent");
        assertFalse(LssColumns.present(LssColumns.changed(4, low, null)[0]));
    }
}
