package ua.zentix.incoming.client.far;

import com.mojang.serialization.Lifecycle;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** What {@link GroundChanges#look} tells from a chunk's column tops, and what it logs. */
class GroundChangesTest {
    private static Registry<Biome> biomes;

    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
        if (Block.BLOCK_STATE_REGISTRY.size() == 0)
            for (Block block : BuiltInRegistries.BLOCK) block.getStateDefinition().getPossibleStates().forEach(Block.BLOCK_STATE_REGISTRY::add);
        MappedRegistry<Biome> r = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
        r.register(Biomes.PLAINS, new Biome.BiomeBuilder().hasPrecipitation(false).temperature(0.8f).downfall(0.4f)
                .specialEffects(new BiomeSpecialEffects.Builder().fogColor(0xc0d8ff).waterColor(0x3f76e4).waterFogColor(0x050533).skyColor(0x78a7ff).build())
                .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build(), RegistrationInfo.BUILT_IN);
        biomes = r.freeze();
    }

    private static ProtoChunk flat() {
        ProtoChunk c = new ProtoChunk(new ChunkPos(3, -2), UpgradeData.EMPTY, LevelHeightAccessor.create(0, 64), biomes, null);
        for (int i = 0; i < 256; i++) for (int y = 9; y <= 10; y++) set(c, i & 15, y, i >> 4, Blocks.DIRT.defaultBlockState());
        return c;
    }

    private static void set(ProtoChunk c, int x, int y, int z, BlockState s) {
        c.setBlockState(new BlockPos(c.getPos().getMinBlockX() + x, y, c.getPos().getMinBlockZ() + z), s, false);
        Heightmap.primeHeightmaps(c, EnumSet.of(Heightmap.Types.WORLD_SURFACE, Heightmap.Types.MOTION_BLOCKING));
    }

    /** A hole or a building changes the heights; another block on top only the surface; one below the top neither. */
    @Test
    void heightsAndSurfaceSeeWhatTheSurveysRead() {
        ProtoChunk c = flat();
        long heights = GroundChanges.heights(c), surface = GroundChanges.surface(c);
        set(c, 15, 9, 15, Blocks.STONE.defaultBlockState());
        assertEquals(heights, GroundChanges.heights(c));
        assertEquals(surface, GroundChanges.surface(c), "a block nobody sees");
        set(c, 15, 10, 15, Blocks.COARSE_DIRT.defaultBlockState());
        assertEquals(heights, GroundChanges.heights(c));
        assertNotEquals(surface, GroundChanges.surface(c), "another block on top");
        set(c, 15, 10, 15, Blocks.AIR.defaultBlockState());
        assertNotEquals(heights, GroundChanges.heights(c), "a hole");
        long hole = GroundChanges.heights(c);
        set(c, 0, 11, 0, Blocks.SHORT_GRASS.defaultBlockState());
        assertNotEquals(hole, GroundChanges.heights(c), "a plant");
    }

    /** A change is logged once, in its chunk; a first look only when it asks for it; an unchanged chunk never. */
    @Test
    void aChangeIsLoggedOnce() {
        Long2LongOpenHashMap last = new Long2LongOpenHashMap();
        assertEquals(0, logged(last, 5, false), "the first look at the heights");
        assertEquals(0, logged(last, 5, false), "unchanged");
        assertEquals(1, logged(last, 6, false), "changed");
        last.clear();
        assertEquals(1, logged(last, 0, true), "the first look at the surface");
        assertEquals(0, logged(last, 0, true), "unchanged");
        assertEquals(1, logged(last, 7, true), "changed");
    }

    private static int logged(Long2LongOpenHashMap last, long now, boolean first) {
        GroundChanges.tick();
        long from = GroundChanges.head();
        GroundChanges.seen(last, 3, -2, now, first);
        int[] n = {0};
        GroundChanges.since(from, (x0, z0, x1, z1) -> {
            assertEquals(List.of(48, -32, 63, -17), List.of(x0, z0, x1, z1));
            n[0]++;
        });
        return n[0];
    }
}
