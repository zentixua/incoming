package ua.zentix.incoming.client.nuclear;

import net.minecraft.SharedConstants;
import net.minecraft.core.IdMap;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import ua.zentix.incoming.grid.GridLights;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;

/** Sections with lamps looked for in flight ({@link FlashAftermath.Lamps}): a lamp lit after the look is found at the flash. */
class LampsAheadTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        Bootstrap.bootStrap();
    }

    private static LevelChunkSection section(PalettedContainer<BlockState> states) {
        LevelChunkSection s = Mockito.mock(LevelChunkSection.class);
        Mockito.when(s.getStates()).thenReturn(states);
        return s;
    }

    @Test
    void aLampLitAfterTheLookIsFound() {
        BlockState lamp = Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, true);
        IdMap<BlockState> ids = Block.BLOCK_STATE_REGISTRY;
        // one of a single kind, one of several, one with a lamp already
        var plain = new PalettedContainer<>(ids, Blocks.STONE.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
        var mixed = new PalettedContainer<>(ids, Blocks.STONE.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
        var lit = new PalettedContainer<>(ids, Blocks.STONE.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
        mixed.set(1, 1, 1, Blocks.DIRT.defaultBlockState());
        lit.set(1, 1, 1, lamp);
        LevelChunkSection[] secs = {section(plain), section(mixed), section(lit)};
        try (var lights = Mockito.mockStatic(GridLights.class)) {
            lights.when(() -> GridLights.isLit(any())).thenAnswer(c -> c.getArgument(0) == lamp);
            var looked = new FlashAftermath.Lamps(secs);
            assertFalse(looked.may(secs, 0));
            assertFalse(looked.may(secs, 1));
            assertTrue(looked.may(secs, 2));
            plain.set(3, 3, 3, lamp);
            mixed.set(3, 3, 3, lamp);
            assertTrue(looked.may(secs, 0));
            assertTrue(looked.may(secs, 1));
            // another world's chunk in the same place, with more sections
            LevelChunkSection[] other = {section(lit), secs[1], secs[2], section(lit)};
            assertTrue(looked.may(other, 0));
            assertTrue(looked.may(other, 3));
        }
    }
}
