package ua.zentix.incoming.client;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMapper;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.flash.FlashMarks;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Burnt land is made beside the render thread, which puts it in as it is: only what changed in the chunk meanwhile is written there. */
class BurntChunkTest {
    private static BlockState grass, turf, air, dirt, lamp, plank;
    private static IdMapper<Holder<Biome>> biomes;
    private static Holder<Biome> plains, singed;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
        if (Block.BLOCK_STATE_REGISTRY.size() == 0) {
            for (Block block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) block.getStateDefinition().getPossibleStates().forEach(Block.BLOCK_STATE_REGISTRY::add);
        }
        grass = Blocks.SHORT_GRASS.defaultBlockState();
        turf = Blocks.GRASS_BLOCK.defaultBlockState();
        air = Blocks.AIR.defaultBlockState();
        dirt = Blocks.COARSE_DIRT.defaultBlockState();
        lamp = Blocks.GLOWSTONE.defaultBlockState();
        plank = Blocks.OAK_PLANKS.defaultBlockState();
        biomes = new IdMapper<>();
        biomes.add(plains = Holder.direct(null));
        biomes.add(singed = Holder.direct(null));
    }

    private static PalettedContainer<Holder<Biome>> land(Holder<Biome> of) {
        return new PalettedContainer<>(biomes, of, PalettedContainer.Strategy.SECTION_BIOMES);
    }

    /** Turf with grass on it, by section, and nothing over it. */
    private static LevelChunkSection[] lawn() {
        LevelChunkSection[] out = new LevelChunkSection[3];
        for (int i = 0; i < out.length; i++) {
            out[i] = new LevelChunkSection(new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, air, PalettedContainer.Strategy.SECTION_STATES), land(plains));
            if (i < 2) for (int c = 0; c < 256; c++) {
                out[i].setBlockState(c & 15, 4, c >> 4, turf);
                out[i].setBlockState(c & 15, 5, c >> 4, grass);
            }
        }
        return out;
    }

    private static int cell(int section, int x, int y, int z, int state) {
        return state << 20 | section << 12 | y << 8 | z << 4 | x;
    }

    private static S2C.FlashBurnt packet(int... cells) {
        return new S2C.FlashBurnt(0, cells, List.of(dirt, air, lamp, Blocks.DEAD_BUSH.defaultBlockState()), new byte[0], new int[0], FlashMarks.EMPTY);
    }

    private static BurntChunk made(LevelChunkSection[] of, S2C.FlashBurnt p) {
        PalettedContainerRO<Holder<Biome>>[] from = RuinsAhead.biomes(of.length);
        for (int i = 0; i < from.length; i++) from[i] = of[i].getBiomes();
        return BurntChunk.of(null, EmptyBlockGetter.INSTANCE, 0, 0, 0, of, from, p, null);
    }

    @Tag("regression")
    @Test
    void anUntouchedChunkTakesItsSectionsWhole() {
        LevelChunkSection[] live = lawn(), was = live.clone();
        S2C.FlashBurnt p = packet(cell(0, 3, 4, 7, 0), cell(0, 3, 5, 7, 1), cell(0, 0, 4, 0, 0), cell(1, 8, 4, 8, 0));
        BurntChunk made = made(live, p);
        assertSame(turf, live[0].getBlockState(3, 4, 7), "the client's own is not touched before its time");
        BurntChunk.Put put = made.put(live, p, null);
        assertEquals(0, put.since());
        assertEquals(0, put.left().length);
        assertEquals(4, made.straight());
        assertNotSame(was[0], live[0]);
        assertSame(was[2], live[2]);
        assertSame(dirt, live[0].getBlockState(3, 4, 7));
        assertSame(air, live[0].getBlockState(3, 5, 7));
        assertSame(dirt, live[1].getBlockState(8, 4, 8));
        // a plant less: only the map of all that is no air may fall there; the land is as high as it was
        assertEquals(1, made.heights().length);
        assertEquals(0, made.surface().length);
        assertEquals(SectionMarks.around(4 << 8 | 7 << 4 | 3) | SectionMarks.around(5 << 8 | 7 << 4 | 3) | SectionMarks.around(4 << 8), made.masks()[0]);
        int all = 0;
        for (int c = 0; c < 4096; c++) if (!live[0].getBlockState(c & 15, c >> 8, c >> 4 & 15).isAir()) all++;
        assertEquals(511, all);
    }

    @Test
    void whatChangedSinceIsPutRightAndNoMore() {
        LevelChunkSection[] live = lawn();
        S2C.FlashBurnt p = packet(cell(0, 3, 4, 7, 0), cell(0, 9, 4, 9, 0), cell(2, 1, 1, 1, 1));
        BurntChunk made = made(live, p);
        live[0].setBlockState(3, 4, 7, plank);
        live[0].setBlockState(5, 9, 5, plank);
        // the packet had nothing to do there as it was copied
        live[2].setBlockState(1, 1, 1, plank);
        BurntChunk.Put put = made.put(live, p, null);
        assertEquals(3, put.since());
        // the packet's word is the later one, and is still to be written there
        assertEquals(List.of(p.cells()[0], p.cells()[2]), java.util.Arrays.stream(put.left()).boxed().toList());
        assertSame(plank, live[0].getBlockState(3, 4, 7));
        assertSame(plank, live[0].getBlockState(5, 9, 5));
        assertSame(dirt, live[0].getBlockState(9, 4, 9));
    }

    @Test
    void whatGivesLightGoesTheGamesWay() {
        LevelChunkSection[] live = lawn();
        S2C.FlashBurnt p = packet(cell(0, 3, 5, 7, 2));
        BurntChunk made = made(live, p);
        assertEquals(0, made.straight());
        assertEquals(1, made.put(live, p, null).left().length);
        assertSame(grass, live[0].getBlockState(3, 5, 7));
    }

    @Test
    void coloursThatCameSinceAreNotLost() {
        LevelChunkSection[] live = lawn();
        S2C.FlashBurnt p = packet(cell(0, 3, 4, 7, 0));
        BurntChunk made = made(live, p);
        live[0] = new LevelChunkSection(live[0].getStates(), land(singed));
        made.put(live, p, null);
        assertEquals(BurntChunk.Colour.ANEW, made.colour(live));
        assertSame(singed, live[0].getNoiseBiome(0, 0, 0));
        assertSame(dirt, live[0].getBlockState(3, 4, 7));
    }

    /** Half the houses of a town have fallen when word of the flash comes: their chunks are made beside the render thread like the others, and what pieces took stays gone. */
    @Tag("regression")
    @Test
    void whatPiecesTookDoesNotComeBackBurnt() {
        LevelChunkSection[] live = lawn();
        live[0].setBlockState(3, 5, 7, air);
        S2C.FlashBurnt p = packet(cell(0, 3, 5, 7, 3), cell(0, 9, 4, 9, 0), cell(1, 2, 5, 2, 3));
        live[1].setBlockState(2, 5, 2, air);
        BurntChunk made = made(live, p);
        BurntChunk.Put put = made.put(live, p, (i, cell, now) -> i == 1 || cell == (5 << 8 | 7 << 4 | 3) ? air : now);
        assertSame(air, live[0].getBlockState(3, 5, 7));
        assertSame(dirt, live[0].getBlockState(9, 4, 9));
        assertSame(air, live[1].getBlockState(2, 5, 2));
        assertEquals(SectionMarks.around(4 << 8 | 9 << 4 | 9), put.masks()[0]);
        assertEquals(0, put.masks()[1], "nothing changed there: nothing is drawn anew");
        assertEquals(0, put.left().length);
    }

    @Test
    void theGroundGetsTheColoursMadeForIt() {
        LevelChunkSection[] live = lawn();
        S2C.FlashBurnt p = packet(cell(0, 3, 4, 7, 0));
        @SuppressWarnings("unchecked")
        Holder<Biome>[][] next = (Holder<Biome>[][]) new Holder<?>[3][];
        next[2] = singedCells();
        PalettedContainerRO<Holder<Biome>>[] from = RuinsAhead.biomes(3);
        for (int i = 0; i < 3; i++) from[i] = live[i].getBiomes();
        BurntChunk made = BurntChunk.of(null, EmptyBlockGetter.INSTANCE, 0, 0, 0, live, from, p, new ua.zentix.incoming.nuclear.world.ScorchedBiomes.Colours(next, 64));
        assertEquals(BurntChunk.Colour.DONE, made.colour(live), "whichever way its blocks go");
        assertSame(singed, live[2].getNoiseBiome(1, 2, 3));
        assertSame(plains, live[1].getNoiseBiome(1, 2, 3));
    }

    @SuppressWarnings("unchecked")
    private static Holder<Biome>[] singedCells() {
        Holder<Biome>[] out = (Holder<Biome>[]) new Holder<?>[64];
        java.util.Arrays.fill(out, singed);
        return out;
    }

    /** The render thread gives a palette its new kind before it has room for it: a copy taken then threw as it was put right, and the chunk never burnt. */
    @Tag("regression")
    @Test
    void aCopyTornWhileAKindCameInIsRefused() {
        PalettedContainer<BlockState> of = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, air, PalettedContainer.Strategy.SECTION_STATES);
        for (int i = 1; i < 32; i++) of.set(i & 15, i >> 4, 0, Block.stateById(i));
        assertEquals(32, WaveFalls.own(of).data.palette().getSize());
        // the old palette has the new kind already while the greater container is being filled
        var old = of.data;
        assertEquals(5, old.storage().getBits());
        of.set(0, 9, 0, Block.stateById(40));
        of.data = old;
        assertEquals(33, old.palette().getSize());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> WaveFalls.own(of));
    }

    @Test
    void theBurntChunkIsForeseenBesideTheLiveOne() {
        LevelChunkSection[] live = lawn(), was = live.clone();
        S2C.FlashBurnt p = packet(cell(0, 3, 4, 7, 0));
        BurntChunk made = made(live, p);
        assertEquals(true, made.stands(live));
        LevelChunkSection[] burnt = made.burnt(live, made.recoloured(live));
        assertSame(was[0], live[0]);
        assertSame(turf, live[0].getBlockState(3, 4, 7));
        assertSame(dirt, burnt[0].getBlockState(3, 4, 7));
        assertSame(live[1], burnt[1]);
        // at the flash the world gets the same sections, and nothing in them is other than foreseen
        made.put(live, p, null);
        assertSame(burnt[0], live[0]);
        assertEquals(false, BurntAhead.any(BurntAhead.apart(burnt, live)));
        // what is other is found where it is, with what it touches
        live[1].setBlockState(0, 4, 5, plank);
        LevelChunkSection[] foreseen = lawn();
        foreseen[0] = live[0];
        int[] apart = BurntAhead.apart(foreseen, live);
        assertEquals(0, apart[0]);
        assertEquals(SectionMarks.around(4 << 8 | 5 << 4), apart[1]);
        assertEquals(0, apart[2]);
        // a house that fell sooner fell burnt: what it lacks is no difference, what the flash still changed is
        java.util.BitSet[] fallen = {null, new java.util.BitSet(), null};
        assertEquals(false, BurntAhead.any(BurntAhead.apart(foreseen, live, fallen, new int[3], new int[3])));
        assertEquals(SectionMarks.SELF, BurntAhead.apart(foreseen, live, fallen, new int[] {0, SectionMarks.SELF | SectionMarks.COLOURS, 0}, new int[3])[1]);
    }

    /**
     * Plants foreseen as left to the fire burn away at once where there is no room for more fires. Beside the player the flash is written block by block, into the very sections the foreseen chunk shares
     * with the world: compared with themselves they were as foreseen, and the plants were drawn on.
     */
    @Tag("regression")
    @Test
    void whatIsWrittenIntoASharedSectionIsNotAsForeseen() {
        LevelChunkSection[] live = lawn();
        S2C.FlashBurnt told = packet(cell(0, 3, 4, 7, 0));
        @SuppressWarnings("unchecked")
        Holder<Biome>[][] next = (Holder<Biome>[][]) new Holder<?>[3][];
        next[2] = singedCells();
        PalettedContainerRO<Holder<Biome>>[] from = RuinsAhead.biomes(3);
        for (int i = 0; i < 3; i++) from[i] = live[i].getBiomes();
        BurntChunk made = BurntChunk.of(null, EmptyBlockGetter.INSTANCE, 0, 0, 0, live, from, told, new ua.zentix.incoming.nuclear.world.ScorchedBiomes.Colours(next, 64));
        LevelChunkSection[] burnt = made.burnt(live, made.recoloured(live));
        // section 1 is the world's own, section 2 has its blocks under other colours
        int[] changed = {SectionMarks.around(4 << 8 | 7 << 4 | 3), SectionMarks.around(5 << 8), SectionMarks.around(1 << 8)};
        live[0].setBlockState(3, 4, 7, dirt);
        live[1].setBlockState(0, 5, 0, air);
        live[2].setBlockState(0, 1, 0, plank);
        made.colour(live);
        int[] apart = BurntAhead.apart(burnt, live, null, changed, made.masks());
        assertEquals(0, apart[0], "as foreseen");
        assertEquals(changed[1], apart[1]);
        assertEquals(changed[2], apart[2]);
    }

    @Test
    void aChunkThatChangedIsNoLongerWhatWasCopied() {
        LevelChunkSection[] live = lawn();
        BurntChunk made = made(live, packet(cell(0, 3, 4, 7, 0)));
        live[0].setBlockState(8, 8, 8, plank);
        assertEquals(false, made.stands(live));
    }

    /** Two missiles on their way to one place told of its land in turn, and each word drove out the other's with all that was built from it: the first flash found nothing ready. */
    @Test
    void theLaterMissilesWordWaits() {
        var world = net.minecraft.resources.ResourceLocation.withDefaultNamespace("overworld");
        S2C.BurnAhead first = new S2C.BurnAhead(1, world, packet(cell(0, 3, 4, 7, 0))), later = new S2C.BurnAhead(2, world, packet(cell(0, 3, 4, 7, 1))), again = new S2C.BurnAhead(1, world, packet());
        Map<Long, S2C.BurnAhead> next = new java.util.HashMap<>();
        assertSame(first, BurntAhead.first(first, false, later, next));
        assertSame(later, next.get(0L));
        next.clear();
        assertSame(first, BurntAhead.first(later, false, first, next), "whichever word comes first");
        assertSame(later, next.get(0L));
        assertSame(again, BurntAhead.first(first, false, again, next), "a missile's own newer word");
        assertSame(later, next.get(0L));
        assertSame(later, BurntAhead.first(later, true, first, next), "a burst keeps its land till it is over");
    }

    /** Two bursts of one tick are over in one frame: the word of the second, let go by the first, came back as land that never burns and kept every later missile's out. */
    @Test
    void aWordOfABurstLongOverIsNotTaken() {
        BurntAhead.PAST.add(3);
        try {
            // it does not get so far as to ask the world for the chunk
            assertEquals(true, BurntAhead.put(null, new S2C.BurnAhead(3, net.minecraft.resources.ResourceLocation.withDefaultNamespace("overworld"), packet())));
            assertEquals(false, BurntAhead.any());
        } finally {
            BurntAhead.PAST.clear();
        }
    }

    /** What an earlier flash has shown is no picture of a later one over the same land, and one with land of its own still to burn waits for it. */
    @Tag("regression")
    @Test
    void aSectionIsPassedOverOnlyWhereItShowsThisFlash() {
        assertEquals(BurntAhead.Show.SHOWN, BurntAhead.show(7, 7, false, false, 7));
        assertEquals(BurntAhead.Show.READY, BurntAhead.show(6, 7, false, true, 7), "an earlier strike's");
        assertEquals(BurntAhead.Show.BUILD, BurntAhead.show(6, 7, false, true, 6), "built for another strike");
        assertEquals(BurntAhead.Show.WAITS, BurntAhead.show(6, 7, true, true, 7));
        assertEquals(BurntAhead.Show.BUILD, BurntAhead.show(6, 7, false, false, 7));
    }
}
