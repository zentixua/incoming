package ua.zentix.destruction.client;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.ticks.LevelChunkTicks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.GameRegistries;
import ua.zentix.scene.light.LateLight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Blocks that leave the client's world together leave it as the game would have set them one by one, with the work of a few sections and not of thousands of blocks. */
class VacatedTest {
    private static final int LOW = -64, HIGH = 384, WIDE = 3;

    @BeforeAll
    static void bootstrap() {
        GameRegistries.startWithStateIds();
    }

    /** A client's world of {@link #WIDE} by as many chunks; made without its constructor, which wants a game round it. */
    private static final class World extends ClientLevel {
        LevelChunk[] chunks;
        /** Where the game would have looked for other light. */
        LongOpenHashSet lit;
        int statuses, blocks;
        /** Some of its chunks cannot be read from the side. */
        boolean torn;
        Source source;
        LevelLightEngine light;
        RegistryAccess all;

        private World() {
            super(null, null, null, null, 0, 0, null, null, false, 0);
        }

        static World make() throws ReflectiveOperationException {
            return make(false);
        }

        /** {@code lit}: with the game's own light engine; else what is asked of it is written down. */
        @SuppressWarnings("unchecked")
        static World make(boolean lit) throws ReflectiveOperationException {
            World w = made(World.class);
            var client = Level.class.getDeclaredField("isClientSide");
            client.setAccessible(true);
            client.setBoolean(w, true);
            w.chunks = new LevelChunk[WIDE * WIDE];
            w.lit = new LongOpenHashSet();
            var queue = ClientLevel.class.getDeclaredField("lightUpdateQueue");
            queue.setAccessible(true);
            queue.set(w, new java.util.ArrayDeque<Runnable>());
            w.source = made(Source.class);
            w.source.of = w;
            w.light = lit ? new LevelLightEngine(w.source, true, true) : new LevelLightEngine(w.source, false, false) {
                @Override
                public void checkBlock(BlockPos p) {
                    w.lit.add(p.asLong());
                }

                @Override
                public void updateSectionStatus(SectionPos p, boolean empty) {
                    w.statuses++;
                }
            };
            w.all = mock(RegistryAccess.class);
            when(w.all.registryOrThrow(Registries.BIOME)).thenReturn(mock(Registry.class, RETURNS_DEEP_STUBS));
            for (int i = 0; i < w.chunks.length; i++) {
                LevelChunkSection[] sections = new LevelChunkSection[HIGH / 16];
                for (int k = 0; k < sections.length; k++) sections[k] = new LevelChunkSection(new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES), null);
                w.chunks[i] = new LevelChunk(w, new ChunkPos(i % WIDE, i / WIDE), UpgradeData.EMPTY, new LevelChunkTicks<>(), new LevelChunkTicks<>(), 0, sections, null, null) {
                    @Override
                    public ChunkSkyLightSources getSkyLightSources() {
                        if (w.torn && getPos().x == 1) throw new ArrayIndexOutOfBoundsException("torn");
                        return super.getSkyLightSources();
                    }
                };
            }
            return w;
        }

        @SuppressWarnings("unchecked")
        private static <T> T made(Class<T> of) throws ReflectiveOperationException {
            var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return (T) ((sun.misc.Unsafe) field.get(null)).allocateInstance(of);
        }

        private static final class Source extends ClientChunkCache {
            World of;

            private Source() {
                super(null, 0);
            }

            @Override
            public LevelChunk getChunk(int x, int z, ChunkStatus status, boolean load) {
                return of.chunk(x, z);
            }

            @Override
            public LevelLightEngine getLightEngine() {
                return of.light;
            }

            @Override
            public ClientLevel getLevel() {
                return of;
            }

            @Override
            public LightChunk getChunkForLighting(int x, int z) {
                return of.chunk(x, z);
            }

            @Override
            public void onLightUpdate(LightLayer layer, SectionPos at) {}
        }

        LevelChunk chunk(int x, int z) {
            return x < 0 || z < 0 || x >= WIDE || z >= WIDE ? null : chunks[z * WIDE + x];
        }

        void set(BlockPos p, BlockState s) {
            chunk(p.getX() >> 4, p.getZ() >> 4).setBlockState(p, s, false);
        }

        @Override
        public BlockState getBlockState(BlockPos p) {
            LevelChunk of = chunk(p.getX() >> 4, p.getZ() >> 4);
            return of == null ? Blocks.AIR.defaultBlockState() : of.getBlockState(p);
        }

        @Override
        public boolean setBlock(BlockPos p, BlockState s, int flags, int deep) {
            blocks++;
            return chunk(p.getX() >> 4, p.getZ() >> 4).setBlockState(p, s, false) != null;
        }

        @Override
        public ClientChunkCache getChunkSource() {
            return source;
        }

        @Override
        public RegistryAccess registryAccess() {
            return all;
        }

        @Override
        public ProfilerFiller getProfiler() {
            return InactiveProfiler.INSTANCE;
        }

        @Override
        public int getMinBuildHeight() {
            return LOW;
        }

        @Override
        public int getHeight() {
            return HIGH;
        }
    }

    /** Floors, walls, glass, slabs, leaves in water and lamps on solid ground, {@code storeys} high. */
    private static BlockState house(int x, int y, int z, Random random) {
        if (y < 0) return Blocks.STONE.defaultBlockState();
        boolean wall = x % 8 == 0 || z % 8 == 0;
        int dice = random.nextInt(100);
        if (y % 4 == 3) return dice < 20 ? Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, dice < 10 ? SlabType.TOP : SlabType.BOTTOM) : Blocks.SMOOTH_STONE.defaultBlockState();
        if (wall) return dice < 30 ? Blocks.GLASS.defaultBlockState() : Blocks.BRICKS.defaultBlockState();
        if (dice == 0) return Blocks.GLOWSTONE.defaultBlockState();
        if (dice == 1) return Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.WATERLOGGED, true);
        return Blocks.AIR.defaultBlockState();
    }

    private static void build(World w, int top) {
        build(w, top, true, 7);
    }

    private static void build(World w, int top, boolean lamps, int seed) {
        Random random = new Random(seed);
        for (BlockPos p : BlockPos.betweenClosed(4, -8, 4, WIDE * 16 - 5, top, WIDE * 16 - 5)) {
            BlockState s = house(p.getX(), p.getY(), p.getZ(), random);
            if (!s.isAir() && (lamps || !s.is(Blocks.GLOWSTONE))) w.set(p.immutable(), s);
        }
        w.lit.clear();
        w.statuses = w.blocks = 0;
    }

    /** What goes: all over the ground, or that with holes in it. */
    private static int[][] falls(World w, int top, int stays) {
        Random random = new Random(stays);
        var out = new java.util.ArrayList<int[]>();
        for (BlockPos p : BlockPos.betweenClosed(4, 0, 4, WIDE * 16 - 5, top, WIDE * 16 - 5)) {
            BlockState s = w.getBlockState(p);
            if (!s.isAir() && random.nextInt(100) >= stays) out.add(new int[]{p.getX(), p.getY(), p.getZ(), Block.getId(s)});
        }
        int[][] by = new int[4][out.size()];
        for (int i = 0; i < out.size(); i++) for (int k = 0; k < 4; k++) by[k][i] = out.get(i)[k];
        return by;
    }

    private static void same(World ours, World its) {
        for (int i = 0; i < ours.chunks.length; i++) {
            LevelChunk a = ours.chunks[i], b = its.chunks[i];
            for (int k = 0; k < a.getSectionsCount(); k++) {
                LevelChunkSection s = a.getSection(k), t = b.getSection(k);
                assertEquals(t.hasOnlyAir(), s.hasOnlyAir());
                if (!t.hasOnlyAir()) for (int c = 0; c < 4096; c++) if (s.getBlockState(c & 15, c >> 8, c >> 4 & 15) != t.getBlockState(c & 15, c >> 8, c >> 4 & 15)) throw new AssertionError("chunk " + i + " section " + k + " cell " + c);
            }
            for (int c = 0; c < 256; c++) {
                for (Heightmap.Types h : new Heightmap.Types[]{Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE})
                    assertEquals(b.getHeight(h, c & 15, c >> 4), a.getHeight(h, c & 15, c >> 4), h + " at " + c + " of chunk " + i);
                assertEquals(b.getSkyLightSources().getLowestSourceY(c & 15, c >> 4), a.getSkyLightSources().getLowestSourceY(c & 15, c >> 4), "the sky at " + c + " of chunk " + i);
            }
        }
    }

    private static List<BlockState> looks(int n) {
        List<BlockState> out = new ArrayList<>();
        for (int i = 1; out.size() < n; i++) {
            BlockState s = Block.stateById(i);
            if (!s.isAir() && s.getFluidState().isEmpty() && !s.hasBlockEntity()) out.add(s);
        }
        return out;
    }

    private static Vacated leaves(World w, int[][] what) {
        return new Vacated(w, what[0], what[1], what[2], what[3]);
    }

    @Test
    void theWorldIsAsByTheGamesOwnWay() throws ReflectiveOperationException {
        for (int stays : new int[]{0, 3, 60}) {
            World ours = World.make(), its = World.make();
            build(ours, 60);
            build(its, 60);
            int[][] what = falls(ours, 60, stays);
            for (int i = 0; i < what[0].length; i++) its.set(new BlockPos(what[0][i], what[1][i], what[2][i]), its.getBlockState(new BlockPos(what[0][i], what[1][i], what[2][i])).getFluidState().createLegacyBlock());
            Vacated out = leaves(ours, what);
            assertEquals(0, out.fit(), "nothing has changed since");
            out.go();
            same(ours, its);
            assertEquals(what[0].length, out.went);
            assertTrue(out.all());
            LongOpenHashSet lit = new LongOpenHashSet();
            for (Relit.Changed c : out.lit) for (var l : List.of(c.under(), c.open(), c.always())) lit.addAll(l);
            assertEquals(its.lit, lit, "places with other light");
            // and it goes on: many a new look is set where it stood
            List<BlockState> looks = looks(300);
            for (int n = 0; n < 300; n++) for (World w : new World[]{ours, its}) w.set(new BlockPos(17 + n % 14, 17 + n / 14 % 14, 17 + n / 196), looks.get(n));
            same(ours, its);
        }
    }

    /** Counted, not timed: a tower asks for as much as its sections, whatever it is made of. By the game's way each block marked sections 54 times and was looked at for its light. */
    @Test
    void theWorkIsOfSectionsNotOfBlocks() throws ReflectiveOperationException {
        World w = World.make();
        build(w, 150);
        int[][] what = falls(w, 150, 0);
        assertTrue(what[0].length > 50_000, what[0].length + " blocks");
        Vacated out = leaves(w, what);
        out.fit();
        out.go();
        int sections = WIDE * WIDE * 10;
        assertEquals(0, w.blocks, "blocks set the game's way");
        assertTrue(w.statuses <= sections, w.statuses + " sections told empty");
        assertTrue(w.lit.isEmpty(), "light is for who asked");
        assertTrue(out.marks.size() <= 5 * 5 * 12, out.marks.size() + " sections to draw");
        assertTrue(out.touched.size() <= out.marks.size());
    }

    /** A section of a single look, and one whose list of looks is full and has no air in it: no section beside the one put in changes. */
    @Test
    void aSolidSectionAndAFullOne() throws ReflectiveOperationException {
        for (int looks : new int[]{1, 16, 256}) {
            World ours = World.make(), its = World.make();
            List<BlockState> many = looks(600), of = many.subList(0, looks);
            for (World w : new World[]{ours, its}) {
                var all = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, of.getFirst(), PalettedContainer.Strategy.SECTION_STATES);
                for (int c = 0; c < 4096; c++) all.getAndSetUnchecked(c & 15, c >> 8, c >> 4 & 15, of.get(c % looks));
                w.chunk(1, 1).getSections()[4] = new LevelChunkSection(all, null);
            }
            LevelChunkSection stood = ours.chunk(1, 1).getSection(4);
            int[][] what = new int[4][300];
            for (int i = 0; i < 300; i++) {
                BlockPos p = new BlockPos(16 + i % 16, i / 128, 16 + i / 16 % 8);
                what[0][i] = p.getX();
                what[1][i] = p.getY();
                what[2][i] = p.getZ();
                what[3][i] = Block.getId(ours.getBlockState(p));
                its.set(p, Blocks.AIR.defaultBlockState());
            }
            Vacated out = leaves(ours, what);
            assertEquals(0, out.fit());
            for (int c = 0; c < 4096; c++) assertEquals(of.get(c % looks), stood.getBlockState(c & 15, c >> 8, c >> 4 & 15), "the one that stands is only read");
            out.go();
            assertTrue(out.all());
            for (int i = 0; i < 300; i++) for (World w : new World[]{ours, its}) w.set(new BlockPos(16 + i % 16, 8 + i / 256, 16 + i / 16 % 16), many.get(300 + i));
            same(ours, its);
        }
    }

    /** Light is the same wherever the engine is told of a few places, some in each frame, as where it has looked at every block. */
    @Test
    void lightIsAsIfTheEngineHadLookedAtEveryBlock() throws ReflectiveOperationException {
        light(true, 3, 7);
    }

    @Tag("manual")
    @Test
    void lightIsSoInAnyHouse() throws ReflectiveOperationException {
        for (boolean lamps : new boolean[]{true, false}) for (int stays : new int[]{0, 1, 3, 20, 40, 60, 90}) for (int seed = 1; seed < 3; seed++) light(lamps, stays, seed);
    }

    private static void lit(World w) {
        for (LevelChunk c : w.chunks) {
            for (int i = 0; i < c.getSectionsCount(); i++) w.light.updateSectionStatus(SectionPos.of(c.getPos(), c.getSectionYFromSectionIndex(i)), c.getSection(i).hasOnlyAir());
            w.light.setLightEnabled(c.getPos(), true);
        }
        for (LevelChunk c : w.chunks) w.light.propagateLightSources(c.getPos());
        w.light.runLightUpdates();
    }

    /** What a chunk's packet brings: its light as it is now, put in when the queue has come to it. */
    private static void sent(World w, LevelChunk c) {
        List<Runnable> all = new ArrayList<>();
        for (LightLayer l : LightLayer.values()) for (int y = LOW / 16 - 1; y <= (LOW + HIGH) / 16; y++) {
            SectionPos at = SectionPos.of(c.getPos(), y);
            var data = w.light.getLayerListener(l).getDataLayerData(at);
            if (data == null) continue;
            var copy = data.copy();
            all.add(() -> w.light.queueSectionData(l, at, copy));
        }
        LateLight.queued();
        w.queueLightUpdate(() -> all.forEach(Runnable::run));
    }

    /** As the game does it: what has come is put in after the engine has looked at what changed. */
    private static void frame(World w) {
        LateLight.frame(w);
        w.pollLightUpdates();
        w.light.runLightUpdates();
    }

    /** A raid's or a wave's chunks come by the hundred, and their light ten a frame: blocks that go meanwhile, one by one or a house at once, leave no dark places. */
    @Test
    void lightThatCameBeforeIsNotLaidOverWhatWent() throws ReflectiveOperationException {
        World ours = World.make(true), its = World.make(true);
        for (World w : new World[]{ours, its}) {
            build(w, 60, true, 7);
            lit(w);
        }
        for (LevelChunk c : ours.chunks) sent(ours, c);
        int[][] what = falls(ours, 60, 20);
        for (int i = 0; i < what[0].length; i++) {
            BlockPos p = new BlockPos(what[0][i], what[1][i], what[2][i]);
            its.set(p, its.getBlockState(p).getFluidState().createLegacyBlock());
        }
        its.light.runLightUpdates();
        Vacated out = leaves(ours, what);
        out.fit();
        out.go();
        // one block by the game's own way
        for (World w : new World[]{ours, its}) {
            BlockPos p = new BlockPos(20, -1, 20);
            w.set(p, Blocks.AIR.defaultBlockState());
            if (w == ours) LateLight.looked(w, p);
        }
        its.light.runLightUpdates();
        FallsShown falls = new FallsShown();
        falls.relit(ours, out.lit).finish();
        for (int i = 0; falls.late(ours) || i < 5; i++) frame(ours);
        alike(ours, its, "light came late");
    }

    private static void light(boolean lamps, int stays, int seed) throws ReflectiveOperationException {
        World ours = World.make(true), its = World.make(true);
        for (World w : new World[]{ours, its}) {
            build(w, 60, lamps, seed);
            lit(w);
        }
        int[][] what = falls(ours, 60, stays);
        for (int i = 0; i < what[0].length; i++) {
            BlockPos p = new BlockPos(what[0][i], what[1][i], what[2][i]);
            its.set(p, its.getBlockState(p).getFluidState().createLegacyBlock());
        }
        its.light.runLightUpdates();
        Vacated out = leaves(ours, what);
        out.fit();
        out.go();
        Relit light = new Relit(ours, out.lit);
        int frames = 0;
        while (!light.step()) {
            ours.light.runLightUpdates();
            frames++;
        }
        assertTrue(frames > 1);
        // in a house full of lamps light and darkness meet at every wall
        assertTrue(light.told() < what[0].length / (lamps || stays > 10 ? 1 : stays > 0 ? 2 : 5), light.told() + " places told of " + what[0].length + " blocks, " + stays + " % stay");
        alike(ours, its, stays + " % stay");
    }

    private static void alike(World ours, World its, String what) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (LightLayer l : LightLayer.values()) for (int x = 0; x < WIDE * 16; x++) for (int z = 0; z < WIDE * 16; z++) for (int y = -10; y < 80; y++) {
            int a = ours.getBrightness(l, p.set(x, y, z)), b = its.getBrightness(l, p);
            if (a != b) throw new AssertionError(l + " at " + p.toShortString() + " is " + a + ", not " + b + ", " + ours.getBlockState(p) + ", " + what);
        }
    }

    /** A chunk that cannot be made, on whichever thread, goes the game's own way, and the others as ever: no half of one is put in. */
    @Test
    void aChunkThatCannotBeMadeGoesTheGamesWay() throws ReflectiveOperationException {
        World ours = World.make(), its = World.make();
        build(ours, 60);
        build(its, 60);
        int[][] what = falls(ours, 60, 3);
        ours.torn = true;
        Vacated out = leaves(ours, what);
        assertEquals(WIDE, out.fit());
        out.go();
        ours.torn = false;
        for (int i = 0; i < what[0].length; i++) {
            BlockPos p = new BlockPos(what[0][i], what[1][i], what[2][i]);
            its.set(p, its.getBlockState(p).getFluidState().createLegacyBlock());
        }
        same(ours, its);
        assertTrue(out.all());
        assertTrue(ours.blocks > 1000 && ours.blocks < what[0].length, ours.blocks + " the game's way");
        // and the same when the trouble is over by the time of the frame
        ours = World.make();
        build(ours, 60);
        ours.torn = true;
        out = leaves(ours, what);
        ours.torn = false;
        assertEquals(WIDE, out.fit());
        out.go();
        same(ours, its);
        assertEquals(0, ours.blocks);
    }

    @Test
    void whatAHelperMeetsIsToldToWhoAsked() {
        for (int bad = 0; bad < 8; bad++) {
            int at = bad;
            assertThrows(IllegalStateException.class, () -> Making.now(8, 100_000, i -> {
                if (i == at) throw new IllegalStateException("here");
            }));
        }
    }

    /** The server's word came between the copy and the frame: another block there stays, and what is round it is right. */
    @Test
    void whatChangedMeanwhileIsNotWrittenOver() throws ReflectiveOperationException {
        World ours = World.make(), its = World.make();
        build(ours, 30);
        build(its, 30);
        int[][] what = falls(ours, 30, 0);
        Vacated out = leaves(ours, what);
        BlockPos kept = new BlockPos(what[0][500], what[1][500], what[2][500]), put = new BlockPos(20, 40, 20);
        for (World w : new World[]{ours, its}) {
            w.set(kept, Blocks.OBSIDIAN.defaultBlockState());
            w.set(put, Blocks.OAK_PLANKS.defaultBlockState());
        }
        for (int i = 0; i < what[0].length; i++) {
            BlockPos p = new BlockPos(what[0][i], what[1][i], what[2][i]);
            if (!p.equals(kept)) its.set(p, its.getBlockState(p).getFluidState().createLegacyBlock());
        }
        assertTrue(out.fit() > 0);
        out.go();
        same(ours, its);
        assertEquals(what[0].length - 1, out.went);
        assertTrue(!out.gone(500) && out.gone(499));
    }
}
