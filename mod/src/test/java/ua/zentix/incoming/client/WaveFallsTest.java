package ua.zentix.incoming.client;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMapper;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.neoforged.fml.loading.LoadingModList;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.net.S2C;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The ruins the client puts into its own chunk take every block the server sends after them. */
class WaveFallsTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
        if (Block.BLOCK_STATE_REGISTRY.size() == 0) {
            for (Block block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) block.getStateDefinition().getPossibleStates().forEach(Block.BLOCK_STATE_REGISTRY::add);
        }
    }

    private static LevelChunkSection section(int kinds) {
        PalettedContainer<BlockState> states = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.STONE.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
        for (int i = 1; i < kinds; i++) states.set(i & 15, i >> 8, i >> 4 & 15, Block.stateById(1 + i));
        IdMapper<Holder<Biome>> none = new IdMapper<>();
        Holder<Biome> biome = Holder.direct(null);
        none.add(biome);
        return new LevelChunkSection(states, new PalettedContainer<>(none, biome, PalettedContainer.Strategy.SECTION_BIOMES));
    }

    /** Palettes grow at 1, 16, 32, 64, 128 and 256 kinds: from each of them, over the next. */
    @Test
    void blocksThatComeLaterFindRoom() {
        for (int kinds : new int[] {1, 2, 15, 16, 17, 32, 64, 128, 256}) {
            LevelChunkSection twin = section(kinds), own = WaveFalls.ruined(twin, section(1).getBiomes());
            for (int i = 0; i < 300; i++) own.setBlockState(i & 15, 8 + (i >> 8), i >> 4 & 15, Block.stateById(2000 + i));
            for (int i = 0; i < 300; i++) {
                assertEquals(Block.stateById(2000 + i), own.getBlockState(i & 15, 8 + (i >> 8), i >> 4 & 15), "from " + kinds);
                assertEquals(Blocks.STONE.defaultBlockState(), twin.getBlockState(i & 15, 8 + (i >> 8), i >> 4 & 15), "the twin, from " + kinds);
            }
            for (int i = 1; i < kinds; i++) assertEquals(Block.stateById(1 + i), own.getBlockState(i & 15, i >> 8, i >> 4 & 15));
        }
    }

    /** A chunk that comes after its blow is asked whether its houses stand in it: they are taken out then, and ruins a little other than foreseen are left as they came. */
    @Test
    void aHouseIsToldFromRuins() {
        LevelChunkSection ruin = section(1), house = section(1), other = section(1);
        for (int i = 0; i < 4096; i++) ruin.setBlockState(i & 15, i >> 8, i >> 4 & 15, (i >> 8 < 4 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
        for (int i = 0; i < 4096; i++) {
            other.setBlockState(i & 15, i >> 8, i >> 4 & 15, (i >> 8 < 4 || i >> 8 == 4 && i % 16 == 0 ? Blocks.COBBLESTONE : Blocks.AIR).defaultBlockState());
            house.setBlockState(i & 15, i >> 8, i >> 4 & 15, (i >> 8 < 4 ? Blocks.STONE : (i & 15) == 0 ? Blocks.BRICKS : Blocks.AIR).defaultBlockState());
        }
        assertTrue(RuinsAhead.houses(new LevelChunkSection[] {house}, new LevelChunkSection[] {ruin}));
        assertFalse(RuinsAhead.houses(new LevelChunkSection[] {other}, new LevelChunkSection[] {ruin}), "a heap a block higher is no house");
        assertFalse(RuinsAhead.houses(new LevelChunkSection[] {ruin}, new LevelChunkSection[] {ruin}));
    }

    /** A copy from the disk begins below what changes: the ground under it is neither a house nor taken away. */
    @Test
    void groundUnderACopyStays() {
        LevelChunkSection deep = section(1), top = section(1), ruin = section(1);
        for (int i = 0; i < 4096; i++) {
            top.setBlockState(i & 15, i >> 8, i >> 4 & 15, (i >> 8 < 4 ? Blocks.STONE : (i & 15) == 0 ? Blocks.BRICKS : Blocks.AIR).defaultBlockState());
            ruin.setBlockState(i & 15, i >> 8, i >> 4 & 15, (i >> 8 < 4 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
        }
        var copy = List.of(new ua.zentix.incoming.compat.LodSections.Section(-3, ruin, null, null));
        LevelChunkSection[] house = {deep, top, section(1)};
        LevelChunkSection[] left = RuinsAhead.left(house, -4, copy);
        assertEquals(deep, left[0]);
        assertEquals(ruin, left[1]);
        assertEquals(null, left[2]);
        assertTrue(RuinsAhead.houses(new LevelChunkSection[] {deep, top}, RuinsAhead.left(new LevelChunkSection[] {deep, top}, -4, copy)));
        assertFalse(RuinsAhead.houses(new LevelChunkSection[] {deep, ruin}, RuinsAhead.left(new LevelChunkSection[] {deep, ruin}, -4, copy)), "stone deep down is no house");
    }

    /** The pictures that went with their walls belong to a world: with two bursts at once they outlived it, and kept all of its chunks in memory. */
    @Test
    void picturesGoWithTheirWorld() {
        for (int strike = 1; strike <= 2; strike++)
            WaveFalls.EVENTS.put(strike, new WaveFalls.Event(new S2C.RuinAhead.Of(strike, Vec3.ZERO, 64, 0)));
        WaveFalls.UNHUNG.put(0L, List.of());
        WaveFalls.clear();
        assertTrue(WaveFalls.UNHUNG.isEmpty());
    }

    /**
     * A chunk made ready in flight, then burnt by the flash in the tick before its blow: only the burnt blocks are done at the blow, and the chunk is as if all of it had been taken down block by
     * block. It was taken down so for every chunk of a town, half of the longest frame.
     */
    @Test
    void onlyWhatTheFlashChangedIsDoneAtTheBlow() {
        LevelChunkSection stood = section(1), ruin = section(1), twice = section(1);
        java.util.BitSet gone = new java.util.BitSet(4096);
        for (int i = 0; i < 4096; i++) {
            int x = i & 15, y = i >> 8, z = i >> 4 & 15;
            BlockState was = (y < 3 ? Blocks.STONE : y == 3 ? Blocks.GRASS_BLOCK : x == 0 || z == 0 ? Blocks.BRICKS : y == 4 && x == 7 ? Blocks.SHORT_GRASS : Blocks.AIR).defaultBlockState();
            BlockState then = (y < 3 ? Blocks.STONE : y == 3 ? Blocks.DIRT : y == 4 && x < 3 ? Blocks.COBBLESTONE : Blocks.AIR).defaultBlockState();
            stood.setBlockState(x, y, z, was, false);
            twice.setBlockState(x, y, z, was, false);
            ruin.setBlockState(x, y, z, then, false);
            if (y > 3 && !was.isAir()) gone.set(i);
        }
        java.util.BitSet[] all = {gone, null};
        LevelChunkSection own = WaveFalls.ruined(stood, stood.getBiomes()), other = section(1);
        PalettedContainer<BlockState> before = WaveFalls.own(stood.getStates());
        LevelChunkSection[] ready = {own, null}, ruins = {ruin, other};
        RuinsAhead.fell(ready, ruins, all);
        // the flash: a lawn burnt bare in part, its grass gone, and a lamp put out that no piece takes
        int burnt = 0;
        for (LevelChunkSection s : new LevelChunkSection[] {stood, twice}) for (int z = 1; z < 9; z++) {
            s.setBlockState(7, 3, z, Blocks.DIRT.defaultBlockState(), false);
            s.setBlockState(7, 4, z, Blocks.AIR.defaultBlockState(), false);
            burnt++;
        }
        LevelChunkSection[] live = {stood, other}, slow = {twice, other};
        @SuppressWarnings("unchecked") PalettedContainer<BlockState>[] made = (PalettedContainer<BlockState>[]) new PalettedContainer<?>[] {before, null};
        RuinsAhead.Blown blown = RuinsAhead.apply(live, ready, made, ruins, all);
        RuinsAhead.fell(slow, ruins, all);
        assertEquals(1, blown.ahead);
        assertEquals(0, blown.atOnce, "nothing block by block");
        assertEquals(burnt, blown.blocks, "the burnt ones alone");
        for (int i = 0; i < 4096; i++) assertEquals(slow[0].getBlockState(i & 15, i >> 8, i >> 4 & 15), live[0].getBlockState(i & 15, i >> 8, i >> 4 & 15), "cell " + i);
        assertEquals(other, live[1], "a section nothing falls in stays as it is");
    }
}
