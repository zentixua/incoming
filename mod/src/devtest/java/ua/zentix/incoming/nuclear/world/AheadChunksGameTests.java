package ua.zentix.incoming.nuclear.world;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.grid.ChunkLights;
import ua.zentix.incoming.nuclear.Detonation;

@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AheadChunksGameTests {
    private AheadChunksGameTests() {}

    /** A chunk is sent ahead as its ruins and the blackout will leave it, whether its lamps are still lit or already out, and not at all once it was rebuilt. */
    @GameTest(template = "range", batch = "nuke_ahead", manualOnly = true)
    public static void sentAheadAsTheWaveLeavesIt(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos pos = new ChunkPos(h.absolutePos(net.minecraft.core.BlockPos.ZERO).offset(40000, 0, 0));
        LevelChunk chunk = RuinSettleScaleGameTests.building(level, pos, 16);
        BlockState lamp = Blocks.SEA_LANTERN.defaultBlockState();
        LevelChunkSection cellar = chunk.getSection(chunk.getSectionIndex(60));
        for (int i = 0; i < 16; i++) cellar.setBlockState(i, 10, 8, lamp, false);
        net.minecraft.world.level.levelgen.Heightmap.primeHeightmaps(chunk, java.util.Set.of(RuinPlan.HEIGHTMAP_TYPES));
        Detonation d = new Detonation(Integer.MAX_VALUE - 7, new Vec3(pos.getMiddleBlockX() - 32, 66, pos.getMiddleBlockZ()), 65, 15, true, level.getGameTime(), 0, 0, 20000, 42, 0.03f, false, 1, 0, false);
        RuinContext ctx = new RuinContext(level, d);
        ctx.putDisk(level, DiskShots.parse(level, pos, ChunkSerializer.write(level, chunk)));
        RuinContext.Grid grid = ctx.cachedGridForTest(level, pos);
        RuinPlan plan = RuinPlanner.finish(grid, Collapse.solve(grid));
        LevelChunkSection[] ruined = plan.testAppliedCopy(level, chunk);
        int[] lamps = ChunkLights.litLamps(ruined);
        h.assertTrue(plan.changedBlocks() > 200 && lamps.length > 0, "nothing to check: " + plan.changedBlocks() + " blocks change, " + lamps.length + " lamps are left");
        check(h, AheadChunks.Copy.of(level, chunk, plan, false), ruined, "lamps lit");
        ChunkLights.darken(ruined, lamps);
        check(h, AheadChunks.Copy.of(level, chunk, plan, true), ruined, "lamps going out before the wave");
        ChunkLights.darken(chunk.getSections(), ChunkLights.litLamps(chunk.getSections()));
        check(h, AheadChunks.Copy.of(level, chunk, plan, true), ruined, "lamps already out");
        for (LevelChunkSection s : chunk.getSections()) if (!s.hasOnlyAir()) for (int i = 0; i < 16; i++) s.setBlockState(i, i, 3, Blocks.GOLD_BLOCK.defaultBlockState(), false);
        h.assertFalse(AheadChunks.Copy.of(level, chunk, plan, true).foresee(), "a rebuilt chunk went ahead with the ruins of the old one");
        h.succeed();
    }

    /** Ore of a mod that was removed does not leave a whole chunk of houses without ruins planned from the disk. */
    @GameTest(template = "range", batch = "nuke_ahead_unknown", manualOnly = true)
    public static void blocksOfARemovedModAreReadAsAir(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos pos = new ChunkPos(h.absolutePos(net.minecraft.core.BlockPos.ZERO).offset(41000, 0, 0));
        LevelChunk chunk = RuinSettleScaleGameTests.building(level, pos, 16);
        int cellar = chunk.getSectionIndex(60);
        chunk.getSection(cellar).setBlockState(3, 10, 8, Blocks.SEA_LANTERN.defaultBlockState(), false);
        chunk.getSection(cellar).setBlockState(4, 10, 8, Blocks.GOLD_BLOCK.defaultBlockState(), false);
        net.minecraft.world.level.levelgen.Heightmap.primeHeightmaps(chunk, java.util.Set.of(RuinPlan.HEIGHTMAP_TYPES));
        var saved = ChunkSerializer.write(level, chunk);
        int renamed = 0;
        for (var section : saved.getList("sections", net.minecraft.nbt.Tag.TAG_COMPOUND))
            for (var state : ((net.minecraft.nbt.CompoundTag) section).getCompound("block_states").getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                var entry = (net.minecraft.nbt.CompoundTag) state;
                if (!entry.getString("Name").equals("minecraft:sea_lantern")) continue;
                entry.putString("Name", "removed_mod:ore");
                renamed++;
            }
        h.assertTrue(renamed == 1, renamed + " palette entries renamed");
        DiskShots.Read read = DiskShots.parse(level, pos, saved.copy());
        h.assertTrue(read.skip() == null, "the chunk is not planned: " + read.skip());
        DiskShots.Sections far = DiskShots.parseSections(DiskShots.Format.of(level), pos, saved);
        h.assertTrue(far.skip() == null, "the chunk is not shown from afar: " + far.skip());
        h.assertTrue(far.sections()[cellar].getBlockState(3, 10, 8).isAir() && far.sections()[cellar].getBlockState(4, 10, 8).is(Blocks.GOLD_BLOCK),
                "read as " + far.sections()[cellar].getBlockState(3, 10, 8) + " and " + far.sections()[cellar].getBlockState(4, 10, 8));
        h.succeed();
    }

    private static final net.minecraft.server.level.TicketType<ChunkPos> HOLD = net.minecraft.server.level.TicketType.create("incoming_left_behind", java.util.Comparator.comparingLong(ChunkPos::toLong));

    /** Round what a player holds some rings stay in memory after they were whole: the houses they have just left are there, and are copied from there for their far picture. */
    @GameTest(template = "range", batch = "nuke_ahead_left", timeoutTicks = 600)
    public static void aChunkLeftBehindIsStillThereToCopy(GameTestHelper h) {
        // chunks are made in wall time, and an idle server runs through all the test's ticks before the first is there
        ua.zentix.incoming.gametest.StrikeGameTests.gameSpeed(h);
        ServerLevel level = h.getLevel();
        ChunkPos left = new ChunkPos(h.absolutePos(net.minecraft.core.BlockPos.ZERO).offset(0, 0, 9000)), held = new ChunkPos(left.x + 3, left.z);
        var chunks = level.getChunkSource();
        chunks.addRegionTicket(HOLD, left, 0, left);
        chunks.addRegionTicket(HOLD, held, 0, held);
        ua.zentix.incoming.gametest.StrikeGameTests.afterTest(h, () -> {
            chunks.removeRegionTicket(HOLD, left, 0, left);
            chunks.removeRegionTicket(HOLD, held, 0, held);
        });
        h.startSequence().thenWaitUntil(() -> h.assertTrue(chunks.getChunkNow(left.x, left.z) != null && chunks.getChunkNow(held.x, held.z) != null, "not loaded yet"))
                .thenExecute(() -> chunks.removeRegionTicket(HOLD, left, 0, left))
                .thenWaitUntil(() -> h.assertTrue(chunks.getChunkNow(left.x, left.z) == null, "not left yet"))
                .thenIdle(40)
                .thenExecute(() -> {
                    LevelChunk chunk = FarAhead.standing(level, left.toLong());
                    h.assertTrue(chunk != null && chunk.getPos().equals(left), "a chunk in memory is taken for one on the disk, or waits for ever");
                }).thenSucceed();
    }

    private static void check(GameTestHelper h, AheadChunks.Copy copy, LevelChunkSection[] expected, String when) {
        h.assertTrue(copy.foresee(), when + ": the chunk is not taken for the one its ruins were planned for");
        for (int s = 0; s < expected.length; s++) for (int i = 0; i < 4096; i++) {
            BlockState is = copy.sections()[s].getBlockState(i & 15, i >> 8, i >> 4 & 15), must = expected[s].getBlockState(i & 15, i >> 8, i >> 4 & 15);
            h.assertTrue(is == must, when + ": section " + s + ", cell " + i + ": sent " + is + ", comes " + must);
        }
    }
}
