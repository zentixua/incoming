package ua.zentix.incoming.client.map;

import com.mojang.serialization.Lifecycle;
import me.cortex.voxy.common.world.WorldEngine;
import me.cortex.voxy.common.world.other.Mapper;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.fml.loading.LoadingModList;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.lod.LodRefreshHints;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.net.C2S;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression tests for LSS-backed targeting map consistency with Incoming's distant ruin/scorch
 * {@code S2C.VoxyChunk} updates and LSS-overwrite repair (#523).
 */
class LssVoxySyncTest {
    private static Registry<Biome> biomes;
    private WorldEngine voxyEngine;

    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
        if (Block.BLOCK_STATE_REGISTRY.size() == 0) {
            for (Block block : BuiltInRegistries.BLOCK) {
                block.getStateDefinition().getPossibleStates().forEach(Block.BLOCK_STATE_REGISTRY::add);
            }
        }
        MappedRegistry<Biome> r = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
        r.register(Biomes.PLAINS, new Biome.BiomeBuilder().hasPrecipitation(false).temperature(0.8f).downfall(0.4f)
                .specialEffects(new BiomeSpecialEffects.Builder().fogColor(0xc0d8ff).waterColor(0x3f76e4)
                        .waterFogColor(0x050533).skyColor(0x78a7ff).build())
                .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build(),
                RegistrationInfo.BUILT_IN);
        biomes = r.freeze();
    }

    @BeforeEach
    void setupVoxy() {
        voxyEngine = new WorldEngine();
        WorldEngine.current = voxyEngine;
        assertTrue(VoxyTerrain.init(LssVoxySyncTest.class.getClassLoader()));
    }

    @AfterEach
    void tearDownVoxy() {
        WorldEngine.current = null;
    }

    private interface Fill {
        BlockState at(int x, int y, int z);
    }

    private static LevelChunkSection[] makeSections(int count, Fill fill) {
        LevelChunkSection[] out = new LevelChunkSection[count];
        for (int i = 0; i < count; i++) {
            out[i] = new LevelChunkSection(biomes);
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState b = fill.at(x, i * 16 + y, z);
                        if (!b.isAir()) out[i].setBlockState(x, y, z, b, false);
                    }
                }
            }
        }
        return out;
    }

    private static List<LodSections.Section> encodeDecodeDiskCopy(ChunkPos pos, Fill disk, Fill ruined) {
        LevelChunkSection[] s = makeSections(4, disk);
        long[] diskPrints = LodSections.prints(s);
        for (int i = 0; i < s.length; i++) {
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        s[i].setBlockState(x, y, z, ruined.at(x, i * 16 + y, z), false);
                    }
                }
            }
        }
        LodSections.DiskCopy copy = new LodSections.DiskCopy(pos, s, diskPrints, LevelHeightAccessor.create(0, 64), biomes);
        return LodSections.read(LodSections.ofCopy(copy, true), biomes);
    }

    /** Mirror decoded sections into the fake Voxy engine at level 0. */
    private void ingestIntoVoxy(int chunkX, int chunkZ, List<LodSections.Section> sections) {
        for (LodSections.Section s : sections) {
            int baseX = chunkX * 16, baseY = s.y() * 16, baseZ = chunkZ * 16;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState state = s.blocks().getBlockState(x, y, z);
                        int wx = baseX + x, wy = baseY + y, wz = baseZ + z;
                        long[] arr = voxyEngine.sections.computeIfAbsent(
                                WorldEngine.key(0, wx >> 5, wy >> 5, wz >> 5), k -> new long[VoxyColumns.VOLUME]);
                        int id = state.isAir() ? 0 : voxyEngine.mapper.id(state);
                        arr[(wy & 31) << 10 | (wz & 31) << 5 | wx & 31] = Mapper.voxel(id);
                    }
                }
            }
        }
    }

    private static TerrainSource storeSource(LssColumns.Store store, Set<Long> changed) {
        return new TerrainSource() {
            @Override
            public boolean offThread() {
                return true;
            }

            @Override
            public boolean active() {
                return true;
            }

            @Override
            public long refreshNanos() {
                return Long.MAX_VALUE;
            }

            @Override
            public Reader open(net.minecraft.client.multiplayer.ClientLevel level) {
                return new Reader() {
                    @Nullable
                    @Override
                    public Column column(int x, int z) {
                        return LssColumns.column(store.get(x, z));
                    }

                    @Override
                    public void close() {}
                };
            }

            @Nullable
            @Override
            public Column peek(int x, int z) {
                return LssColumns.column(store.get(x, z));
            }

            @Override
            public void changes(net.minecraft.client.multiplayer.ClientLevel level, ChunkSink sink) {
                for (var it = changed.iterator(); it.hasNext(); ) {
                    long key = it.next();
                    it.remove();
                    sink.changed(ChunkPos.getX(key), ChunkPos.getZ(key));
                }
            }
        };
    }

    private static TerrainTiles.Columns buildTile(TerrainTiles.Layer layer, TerrainTiles.Key key) {
        TerrainTiles.Tile tile = layer.create(key);
        tile.stale = false;
        TerrainTiles.buildOffThread(layer, key, 1, layer.source.open(null), () -> false);
        TerrainTiles.Built built = layer.done.poll();
        assertNotNull(built);
        assertNotNull(built.columns());
        tile.columns = built.columns();
        tile.builtAt = 1;
        return tile.columns;
    }

    /**
     * Case 1: An unloaded grass chunk with active LSS receives an Incoming ruined/scorched-copy update;
     * draining changes and rebuilding the targeting-map tile makes LSS map terrain and Voxy terrain agree.
     */
    @Test
    void incomingRuinUpdateUpdatesLssMapTileToMatchVoxy() {
        int cx = 220, cz = -13; // mirrors the 3520, -208 coordinates in #523
        Fill intact = (x, y, z) -> y < 40 ? Blocks.STONE.defaultBlockState()
                : y == 40 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState();
        Fill scorched = (x, y, z) -> {
            if (x == 4 && z == 4) return y < 37 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
            return y < 40 ? Blocks.STONE.defaultBlockState()
                    : y == 40 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState();
        };

        LssColumns.Store store = new LssColumns.Store();
        Set<Long> changed = ConcurrentHashMap.newKeySet();
        TerrainSource lss = storeSource(store, changed);
        TerrainTiles.Layer layer = new TerrainTiles.Layer("lss", lss, true);
        TerrainTiles.Key tileKey = new TerrainTiles.Key(0, Math.floorDiv(cx * 16, TerrainTiles.SIZE),
                Math.floorDiv(cz * 16, TerrainTiles.SIZE));

        // Initial intact LSS column (grass at y=40 -> height 41)
        LevelChunkSection[] intactSections = makeSections(4, intact);
        LssColumns.Section[] adapted = new LssColumns.Section[intactSections.length];
        for (int i = 0; i < intactSections.length; i++) adapted[i] = LssColumns.of(intactSections[i]);
        store.put(cx, cz, LssColumns.summarize(0, adapted));
        ingestIntoVoxy(cx, cz, List.of(
                new LodSections.Section(0, intactSections[0], null, null),
                new LodSections.Section(1, intactSections[1], null, null),
                new LodSections.Section(2, intactSections[2], null, null),
                new LodSections.Section(3, intactSections[3], null, null)));

        TerrainTiles.Columns before = buildTile(layer, tileKey);
        int localIdx = Math.floorMod(cz * 16 + 2, TerrainTiles.SIZE) * TerrainTiles.SIZE + Math.floorMod(cx * 16 + 2, TerrainTiles.SIZE);
        assertEquals(MapColor.GRASS.id, before.color[localIdx]);
        assertEquals(41, before.height[localIdx]);

        // Deliver Incoming ruined/scorched DiskCopy (same wire format as S2C.VoxyChunk)
        List<LodSections.Section> decoded = encodeDecodeDiskCopy(new ChunkPos(cx, cz), intact, scorched);
        ingestIntoVoxy(cx, cz, decoded);
        assertTrue(store.applySections(cx, cz, decoded, 0));
        changed.add(ChunkPos.asLong(cx, cz));

        // Drain changes -> tile becomes stale -> rebuild tile
        lss.changes(null, (x, z) -> TerrainTiles.changed(layer, x, z));
        assertTrue(layer.tiles.get(tileKey).stale, "targeting-map tile must be marked stale after distant ruin update");
        TerrainTiles.Columns after = buildTile(layer, tileKey);

        // Compare rebuilt LSS-backed map tile against VoxyTerrain
        VoxyTerrain voxy = new VoxyTerrain(null, 0, 64);
        assertTrue(voxy.active());
        TerrainSource.Reader voxyReader = voxy.open(null, 0);
        assertNotNull(voxyReader);
        for (int lz : new int[]{2, 4}) {
            for (int lx : new int[]{2, 4}) {
                int wx = cx * 16 + lx, wz = cz * 16 + lz;
                int idx = Math.floorMod(wz, TerrainTiles.SIZE) * TerrainTiles.SIZE + Math.floorMod(wx, TerrainTiles.SIZE);
                TerrainSource.Column voxyCol = voxyReader.column(wx, wz);
                assertNotNull(voxyCol);
                assertEquals(voxyCol.height(), after.height[idx], "height mismatch at (" + wx + ", " + wz + ")");
                assertEquals(voxyCol.color().id, after.color[idx], "color mismatch at (" + wx + ", " + wz + ")");
            }
        }
        assertEquals(MapColor.DIRT.id, after.color[localIdx], "scorched coarse dirt should replace grass on map");
        int craterIdx = Math.floorMod(cz * 16 + 4, TerrainTiles.SIZE) * TerrainTiles.SIZE + Math.floorMod(cx * 16 + 4, TerrainTiles.SIZE);
        assertEquals(37, after.height[craterIdx]);
        assertEquals(MapColor.STONE.id, after.color[craterIdx]);
    }

    /**
     * Case 2: A later intact LSS column overwrites the chunk; LssVoxyWatch's refresh hint requests a resend,
     * and the resent Incoming ruin update restores agreement in both Voxy and the LSS-backed targeting map.
     */
    @Test
    void laterIntactLssColumnRepairsBothVoxyAndLssMap() {
        int cx = 10, cz = -5;
        long chunkKey = ChunkPos.asLong(cx, cz);
        Object session = new Object();
        LodRefreshHints hints = new LodRefreshHints(C2S.VoxyStale.REMEMBERED, 64);
        hints.begin(session);

        Fill intact = (x, y, z) -> y < 40 ? Blocks.STONE.defaultBlockState()
                : y == 40 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState();
        Fill scorched = (x, y, z) -> y < 40 ? Blocks.STONE.defaultBlockState()
                : y == 40 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState();

        LssColumns.Store store = new LssColumns.Store();
        Set<Long> changed = ConcurrentHashMap.newKeySet();
        TerrainSource lss = storeSource(store, changed);
        TerrainTiles.Layer layer = new TerrainTiles.Layer("lss", lss, true);
        TerrainTiles.Key tileKey = new TerrainTiles.Key(0, Math.floorDiv(cx * 16, TerrainTiles.SIZE),
                Math.floorDiv(cz * 16, TerrainTiles.SIZE));

        // 1. Incoming delivers scorched chunk -> Voxy + LSS store + hints remember
        List<LodSections.Section> scorchedDecoded = encodeDecodeDiskCopy(new ChunkPos(cx, cz), intact, scorched);
        ingestIntoVoxy(cx, cz, scorchedDecoded);
        store.applySections(cx, cz, scorchedDecoded, 0);
        hints.remember(session, chunkKey);
        buildTile(layer, tileKey);

        // 2. Later intact LSS column arrives and overwrites both Voxy and LSS store; LssVoxyWatch flags overwrite
        LevelChunkSection[] intactSections = makeSections(4, intact);
        LssColumns.Section[] adapted = new LssColumns.Section[intactSections.length];
        for (int i = 0; i < intactSections.length; i++) adapted[i] = LssColumns.of(intactSections[i]);
        store.put(cx, cz, LssColumns.summarize(0, adapted));
        changed.add(chunkKey);
        ingestIntoVoxy(cx, cz, List.of(
                new LodSections.Section(0, intactSections[0], null, null),
                new LodSections.Section(1, intactSections[1], null, null),
                new LodSections.Section(2, intactSections[2], null, null),
                new LodSections.Section(3, intactSections[3], null, null)));
        hints.overwritten(session, chunkKey);

        // 3. Client tick drains VoxyStale request for the overwritten chunk
        long[] staleBatch = hints.take(session, C2S.VoxyStale.PER_TICK);
        assertArrayEquals(new long[]{chunkKey}, staleBatch, "overwritten chunk must be scheduled for repair");

        // 4. Server resends scorched S2C.VoxyChunk -> both Voxy and LSS store/map converge back to scorched
        ingestIntoVoxy(cx, cz, scorchedDecoded);
        assertTrue(store.applySections(cx, cz, scorchedDecoded, 0));
        changed.add(chunkKey);
        lss.changes(null, (x, z) -> TerrainTiles.changed(layer, x, z));
        assertTrue(layer.tiles.get(tileKey).stale);
        TerrainTiles.Columns repaired = buildTile(layer, tileKey);

        VoxyTerrain voxy = new VoxyTerrain(null, 0, 64);
        assertTrue(voxy.active());
        TerrainSource.Column voxyCol = voxy.open(null, 0).column(cx * 16 + 3, cz * 16 + 3);
        assertNotNull(voxyCol);
        int idx = Math.floorMod(cz * 16 + 3, TerrainTiles.SIZE) * TerrainTiles.SIZE + Math.floorMod(cx * 16 + 3, TerrainTiles.SIZE);
        assertEquals(MapColor.DIRT.id, repaired.color[idx]);
        assertEquals(voxyCol.color().id, repaired.color[idx]);
        assertEquals(voxyCol.height(), repaired.height[idx]);
    }

    /**
     * Bottom-trimmed DiskCopy slices (minSection > worldMinSection) preserve columns whose previous surface
     * sits strictly below minSection * 16, while erasing columns whose previous surface was inside the updated slice.
     */
    @Test
    void partialSlicePreservesLowerColumnsAndErasesClearedUpperColumns() {
        LssColumns.Store store = new LssColumns.Store();
        int[] initial = new int[LssColumns.FULL];
        // Column (1, 1): stone at y=10 (height 11 <= 16, strictly below section 1)
        initial[1 * 16 + 1] = LssColumns.pack(11, MapColor.STONE.id, 0, 0);
        // Column (2, 2): tower top at y=20 (height 21 > 16, inside section 1)
        initial[2 * 16 + 2] = LssColumns.pack(21, MapColor.COLOR_GRAY.id, 0, 0);
        // Column (3, 3): grass at y=30 (height 31 > 16, inside section 1)
        initial[3 * 16 + 3] = LssColumns.pack(31, MapColor.GRASS.id, 0, 0);
        store.put(0, 0, initial);

        // Partial update starting at section 1 (y 16..31): (1,1) air, (2,2) erased to air, (3,3) scorched to coarse dirt
        LevelChunkSection sec1 = new LevelChunkSection(biomes);
        sec1.setBlockState(3, 14, 3, Blocks.COARSE_DIRT.defaultBlockState(), false); // y = 16 + 14 = 30
        assertTrue(store.applySections(0, 0, List.of(new LodSections.Section(1, sec1, null, null)), 0));

        TerrainSource.Column low = LssColumns.column(store.get(1, 1));
        assertNotNull(low, "column strictly below the partial slice must be preserved");
        assertEquals(11, low.height());
        assertEquals(MapColor.STONE, low.color());

        assertNull(LssColumns.column(store.get(2, 2)), "erased column inside the partial slice must not keep stale height");

        TerrainSource.Column scorched = LssColumns.column(store.get(3, 3));
        assertNotNull(scorched);
        assertEquals(31, scorched.height());
        assertEquals(MapColor.DIRT, scorched.color());
        assertFalse(store.applySections(0, 0, List.of(), 0));
    }
}
