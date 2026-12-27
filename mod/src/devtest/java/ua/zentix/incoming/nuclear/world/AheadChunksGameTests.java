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

    private static void check(GameTestHelper h, AheadChunks.Copy copy, LevelChunkSection[] expected, String when) {
        h.assertTrue(copy.foresee(), when + ": the chunk is not taken for the one its ruins were planned for");
        for (int s = 0; s < expected.length; s++) for (int i = 0; i < 4096; i++) {
            BlockState is = copy.sections()[s].getBlockState(i & 15, i >> 8, i >> 4 & 15), must = expected[s].getBlockState(i & 15, i >> 8, i >> 4 & 15);
            h.assertTrue(is == must, when + ": section " + s + ", cell " + i + ": sent " + is + ", comes " + must);
        }
    }
}
