package ua.zentix.incoming.client;

import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A chunk sent again is drawn anew exactly where a cell changed or lies within a block of one that did. */
class SectionMarksTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
        if (Block.BLOCK_STATE_REGISTRY.size() == 0) {
            for (Block block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
                block.getStateDefinition().getPossibleStates().forEach(Block.BLOCK_STATE_REGISTRY::add);
            }
        }
    }

    private static PalettedContainer<BlockState> stone() {
        return new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.STONE.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
    }

    /** Sections with a cell within one block of the changed one, as for a single block change. */
    private static int touched(int x, int y, int z) {
        int mask = 0;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                mask |= SectionMarks.bit(x + dx >> 4, y + dy >> 4, z + dz >> 4);
            }
        }
        return mask;
    }

    @Test
    void whatIsSentAsItWasIsNotDrawnAgain() {
        PalettedContainer<BlockState> was = stone(), now = stone();
        for (int i = 0; i < 60; i++) was.set(i & 15, i >> 4, 3, Block.stateById(1 + i));
        FriendlyByteBuf sent = new FriendlyByteBuf(Unpooled.buffer());
        was.write(sent);
        now.read(sent);
        assertEquals(0, SectionMarks.blocks(was, now));
        // the same blocks under a palette in another order
        PalettedContainer<BlockState> other = stone();
        for (int i = 59; i >= 0; i--) other.set(i & 15, i >> 4, 3, Block.stateById(1 + i));
        assertEquals(0, SectionMarks.blocks(was, other));
    }

    @Test
    void changedBlocksMarkTheirSidesOnly() {
        Random random = new Random(7);
        for (int n = 0; n < 300; n++) {
            PalettedContainer<BlockState> was = stone();
            PalettedContainer<BlockState> now = stone();
            int want = 0;
            for (int k = random.nextInt(3); k >= 0; k--) {
                int x = random.nextInt(16), y = random.nextInt(16), z = random.nextInt(16);
                now.set(x, y, z, Blocks.AIR.defaultBlockState());
                want |= touched(x, y, z);
            }
            assertEquals(want, SectionMarks.blocks(was, now));
        }
        assertEquals(SectionMarks.SELF, touched(5, 5, 5));
    }

    @Test
    void aSectionOfOneBlockSentAsAnotherIsDrawnAgain() {
        PalettedContainer<BlockState> held = stone(), sent = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.WATER.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
        PalettedContainer<BlockState> before = SectionMarks.copy(held);
        FriendlyByteBuf packet = new FriendlyByteBuf(Unpooled.buffer());
        sent.write(packet);
        held.read(packet);
        assertEquals(SectionMarks.ALL, SectionMarks.blocks(before, held));
    }

    @Test
    void lightMarksWhereItChanged() {
        DataLayer was = new DataLayer(15), now = new DataLayer(15);
        assertEquals(0, SectionMarks.light(was, now, false));
        assertEquals(SectionMarks.ALL, SectionMarks.light(was, new DataLayer(14), false));
        assertTrue(was.isDefinitelyHomogenous() && now.isDefinitelyHomogenous(), "no array for a layer of one value");
        now.set(15, 4, 4, 3);
        assertEquals(touched(15, 4, 4), SectionMarks.light(was, now, false));
        // no block light is darkness, no sky light comes from above
        assertEquals(0, SectionMarks.light(null, new DataLayer(), true));
        assertEquals(SectionMarks.ALL, SectionMarks.light(null, new DataLayer(), false));
    }

    /** Every size of palette against every other: one block, few, many, all the game's. */
    @Tag("manual")
    @Test
    void palettesOfAnySizeAreCompared() {
        Random random = new Random(11);
        int[] kinds = {1, 3, 40, 200, 900};
        for (int a : kinds) for (int b : kinds) for (int n = 0; n < 8; n++) {
            PalettedContainer<BlockState> was = stone(), now = stone();
            for (int i = 1; i < a; i++) was.set(random.nextInt(16), random.nextInt(16), random.nextInt(16), Block.stateById(i));
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) now.set(x, y, z, was.get(x, y, z));
            for (int i = 1; i < b; i++) {
                int x = 4 + random.nextInt(8), y = 4 + random.nextInt(8), z = 4 + random.nextInt(8);
                BlockState kept = now.get(x, y, z);
                now.set(x, y, z, Block.stateById(1000 + i));
                now.set(x, y, z, kept);
            }
            int want = 0;
            for (int k = random.nextInt(4); k > 0; k--) {
                int x = random.nextInt(16), y = random.nextInt(16), z = random.nextInt(16);
                now.set(x, y, z, Block.stateById(3000 + k));
                want |= touched(x, y, z);
            }
            assertEquals(want, SectionMarks.blocks(was, now), a + " and " + b);
        }
    }

    @Test
    void anyCellOfLightMarksItsPlace() {
        Random random = new Random(5);
        for (int n = 0; n < 300; n++) {
            DataLayer was = new DataLayer(), now = new DataLayer();
            for (int i = 0; i < 50; i++) {
                int x = random.nextInt(16), y = random.nextInt(16), z = random.nextInt(16), v = 1 + random.nextInt(15);
                was.set(x, y, z, v);
                now.set(x, y, z, v);
            }
            int want = 0;
            for (int k = random.nextInt(3); k >= 0; k--) {
                int x = random.nextInt(16), y = random.nextInt(16), z = random.nextInt(16);
                now.set(x, y, z, was.get(x, y, z) ^ 1);
                if (now.get(x, y, z) != was.get(x, y, z)) want |= touched(x, y, z);
            }
            assertEquals(want, SectionMarks.light(was, now, true));
        }
    }
}
