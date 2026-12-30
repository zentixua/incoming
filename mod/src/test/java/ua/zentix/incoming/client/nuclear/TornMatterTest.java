package ua.zentix.incoming.client.nuclear;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.radiation.Shielding;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** What a torn block is ({@link TornMatter}) is asked once for a kind of block, and is what the law says. */
class TornMatterTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        Bootstrap.bootStrap();
    }

    @Test
    void aKindOfBlockIsAskedOnce() {
        LevelReader level = mock(LevelReader.class);
        for (BlockState s : new BlockState[]{Blocks.STONE_BRICKS.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState(), Blocks.GLASS_PANE.defaultBlockState(),
                Blocks.STONE_SLAB.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState()}) {
            TornMatter first = TornMatter.of(level, BlockPos.ZERO, s);
            assertSame(first, TornMatter.of(level, new BlockPos(5, 70, -3), s), s.toString());
            assertEquals(Shielding.density(level, BlockPos.ZERO, s), first.kg());
            assertEquals(Shielding.window(level, BlockPos.ZERO, s), first.window());
            assertEquals(Shielding.material(level, BlockPos.ZERO, s), first.material());
            assertEquals(NukeDust.ground(s), first.ground());
        }
    }

    @Test
    void otherTagsAreAskedAnew() {
        LevelReader level = mock(LevelReader.class);
        BlockState s = Blocks.BRICKS.defaultBlockState();
        TornMatter before = TornMatter.of(level, BlockPos.ZERO, s);
        ClientNuclear.tagsUpdated();
        assertNotSame(before, TornMatter.of(level, BlockPos.ZERO, s));
    }

    /** Its shape hangs on the place: it is asked for each. */
    @Test
    void whatDependsOnThePlaceIsNotKept() {
        LevelReader level = mock(LevelReader.class);
        BlockState s = Blocks.BAMBOO.defaultBlockState();
        assertNotSame(TornMatter.of(level, BlockPos.ZERO, s), TornMatter.of(level, BlockPos.ZERO, s));
    }
}
