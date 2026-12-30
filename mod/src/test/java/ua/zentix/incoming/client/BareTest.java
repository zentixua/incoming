package ua.zentix.incoming.client;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMapper;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.nuclear.flash.FlashChar;
import ua.zentix.incoming.nuclear.flash.FlashMarks;

import java.util.BitSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Between the blow and the front a chunk has lost what falls, and nothing that is new in its ruins is seen. */
class BareTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
        if (Block.BLOCK_STATE_REGISTRY.size() == 0) {
            for (Block block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) block.getStateDefinition().getPossibleStates().forEach(Block.BLOCK_STATE_REGISTRY::add);
        }
    }

    private final BlockState AIR = Blocks.AIR.defaultBlockState(), LOG = Blocks.BIRCH_LOG.defaultBlockState(), GRASS = Blocks.GRASS_BLOCK.defaultBlockState(),
            DIRT = Blocks.COARSE_DIRT.defaultBlockState(), BRICKS = Blocks.BRICKS.defaultBlockState(), RUBBLE = Blocks.COBBLESTONE.defaultBlockState();

    private LevelChunkSection section() {
        IdMapper<Holder<Biome>> none = new IdMapper<>();
        Holder<Biome> biome = Holder.direct(null);
        none.add(biome);
        return new LevelChunkSection(new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, AIR, PalettedContainer.Strategy.SECTION_STATES),
                new PalettedContainer<>(none, biome, PalettedContainer.Strategy.SECTION_BIOMES));
    }

    /** Two sections: ground in the top layer of the lower, a wood or a house in the upper. */
    private final LevelChunkSection[] stands = {section(), section()}, ruins = {section(), section()};
    private final BitSet[] gone = {null, new BitSet()};
    private final DataLayer day = new DataLayer(15);

    private Bare bare() {
        return Bare.of(stands, new LodSections.Section[] {new LodSections.Section(3, ruins[0], null, null), new LodSections.Section(4, ruins[1], null, day)}, ruins, gone);
    }

    private static void set(LevelChunkSection s, int x, int y, int z, BlockState b) {
        s.setBlockState(x, y, z, b, false);
    }

    @Test
    void felledTrunkIsNotThereBeforeTheFront() {
        for (int x = 0; x < 16; x++) {
            set(stands[0], x, 15, 8, GRASS);
            set(ruins[0], x, 15, 8, DIRT);
        }
        for (int y = 0; y < 6; y++) {
            set(stands[1], 4, y, 8, LOG);
            gone[1].set(Bare.cell(4, y, 8));
            set(ruins[1], 5 + y, 0, 8, LOG);
            day.set(5 + y, 0, 8, 0);
        }
        Bare b = bare();
        for (int x = 0; x < 16; x++) {
            assertEquals(AIR, b.sections()[1].blocks().getBlockState(x, 0, 8), "neither the tree nor the trunk, at " + x);
            assertEquals(GRASS, b.sections()[0].blocks().getBlockState(x, 15, 8), "the ground changes with the front, at " + x);
            assertEquals(15, b.sections()[1].skyLight().get(x, 0, 8), "no dark spot where the trunk will lie, at " + x);
        }
        assertEquals(0, day.get(5, 0, 8), "the light of the ruins is theirs");
        assertFalse(b.plain());
        // the ground under the trunk is another section: it too has two pictures
        assertTrue((b.comes()[1] & SectionMarks.bit(0, -1, 0)) != 0);
        assertTrue((b.goes()[1] & SectionMarks.SELF) != 0);
        assertEquals(0, b.goes()[0]);
    }

    @Test
    void rubbleInThePlaceOfAWallIsUnderItsPiece() {
        set(stands[1], 3, 0, 3, BRICKS);
        set(ruins[1], 3, 0, 3, RUBBLE);
        gone[1].set(Bare.cell(3, 0, 3));
        // a heap where there was nothing, and where a pane was
        set(ruins[1], 4, 0, 3, RUBBLE);
        set(stands[1], 5, 0, 3, Blocks.GLASS_PANE.defaultBlockState());
        set(ruins[1], 5, 0, 3, RUBBLE);
        gone[1].set(Bare.cell(5, 0, 3));
        LevelChunkSection b = bare().sections()[1].blocks();
        assertEquals(RUBBLE, b.getBlockState(3, 0, 3));
        assertEquals(AIR, b.getBlockState(4, 0, 3));
        assertEquals(AIR, b.getBlockState(5, 0, 3));
    }

    @Test
    void whatOnlyLosesHasOnePicture() {
        for (int y = 0; y < 16; y++) {
            set(stands[1], 0, y, 0, BRICKS);
            if (y > 3) gone[1].set(Bare.cell(0, y, 0));
            else set(ruins[1], 0, y, 0, BRICKS);
        }
        Bare b = bare();
        assertTrue(b.plain());
        assertSame(ruins[1], b.sections()[1].blocks());
        assertTrue(b.goes()[1] != 0);
    }

    /** The flash burnt a plant after the pieces were cut: it does not come back. */
    @Test
    void burntPlantStaysGone() {
        gone[1].set(Bare.cell(7, 0, 7));
        set(ruins[1], 7, 0, 7, LOG);
        assertEquals(AIR, bare().sections()[1].blocks().getBlockState(7, 0, 7));
    }

    /** The flash sends chunks again whole a second before the wave: those are not the ruins. */
    @Test
    void scorchedChunkIsNotTheRuins() {
        assertFalse(RuinsAhead.ruins(false, true, 1000, 975, false), "the flash's work");
        assertFalse(RuinsAhead.ruins(true, false, 0, 975, false), "before the burst");
        assertTrue(RuinsAhead.ruins(true, true, 1000, 975, false), "as foreseen, on a client whose clock is behind");
        assertTrue(RuinsAhead.ruins(false, true, 1000, 999, false), "planned anew: other ruins, in their time");
        assertFalse(RuinsAhead.ruins(false, true, 1000, 1005, true), "the flash's work on a server that lags: the houses still stand");
    }

    /** A charred face is part of a section's mesh: with new marks it is built again, and the neighbour a mark touches too. */
    @Test
    void marksTouchTheirSections() {
        int mark = FlashChar.mark(FlashChar.key(0, 70, 5, net.minecraft.core.Direction.WEST), 2, 1);
        FlashMarks marks = new FlashMarks(List.of(new FlashMarks.Layer(1, 0, new int[] {mark}, new int[0], new long[0])));
        int[] touched = ua.zentix.incoming.client.nuclear.FlashMarksClient.of(ua.zentix.incoming.client.nuclear.FlashMarksClient.round(marks), -4, 24);
        for (int i = 0; i < 24; i++) assertEquals(i == 8 ? SectionMarks.SELF | SectionMarks.bit(-1, 0, 0) : 0, touched[i]);
    }

    /** The server holds a whole chunk back for its light: what the flash did to it may come with the house standing after its pieces took over, and the house stood again among its rubble. */
    @Test
    void aHouseThatComesAfterTheBlowIsTakenOutAgain() {
        LevelChunkSection[] sent = {section(), section()};
        for (int y = 0; y < 8; y++) for (int x = 2; x < 9; x++) {
            stands[1].setBlockState(x, y, 3, BRICKS, false);
            sent[1].setBlockState(x, y, 3, BRICKS, false);
            gone[1].set(Bare.cell(x, y, 3));
        }
        // rubble in the place of its lowest wall, and what the light did to the ground
        ruins[1].setBlockState(2, 0, 3, RUBBLE, false);
        sent[0].setBlockState(5, 15, 5, DIRT, false);
        assertTrue(RuinsAhead.stands(sent, ruins, gone));
        RuinsAhead.fell(sent, ruins, gone);
        assertFalse(RuinsAhead.stands(sent, ruins, gone), "looked at again it is no house");
        assertSame(AIR, sent[1].getBlockState(4, 5, 3));
        assertSame(RUBBLE, sent[1].getBlockState(2, 0, 3), "no hole where rubble takes a wall's own place");
        assertSame(DIRT, sent[0].getBlockState(5, 15, 5), "the flash's work stays");
        assertFalse(RuinsAhead.stands(ruins, ruins, gone), "the ruins themselves are not taken for it");
        assertFalse(RuinsAhead.stands(sent, ruins, null), "no pieces, nothing to take out");
    }
}
