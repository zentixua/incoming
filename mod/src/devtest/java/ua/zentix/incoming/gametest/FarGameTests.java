package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.compat.DhUpdates;
import ua.zentix.incoming.gametest.GuestBlocksGameTests.Way;
import ua.zentix.world.WorldLaws;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Far terrain after a burst by each way: the last copy of every chunk that Distant Horizons and Voxy's players were given ({@link DhUpdates}, one queue for both) is the land as it stands now, and the chunk is to be saved, from
 * which LOD Server Support takes its own. Distant Horizons itself does not start in a test server: it asks for a dedicated one.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FarGameTests {
    private static final int Y = 12, FROM = 20, TO = 40, HIGH = 6;

    private FarGameTests() {}

    private static void house(GameTestHelper h, Way way) {
        if (way == Way.CORE && !WorldLaws.ON) {
            h.succeed();
            return;
        }
        GuestBlocksGameTests.way(h, way);
        ServerLevel level = h.getLevel();
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(FROM, Y, FROM), new BlockPos(TO, Y + HIGH, TO))) {
            boolean wall = p.getX() == FROM || p.getX() == TO || p.getZ() == FROM || p.getZ() == TO;
            h.setBlock(p, p.getY() == Y + HIGH ? Blocks.OAK_PLANKS : wall ? Blocks.BRICKS : Blocks.AIR);
        }
        BlockPos middle = h.absolutePos(new BlockPos(30, Y, 30));
        Map<BlockPos, BlockState> was = new HashMap<>(), given = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(h.absolutePos(new BlockPos(0, Y - 4, 0)), h.absolutePos(new BlockPos(63, Y + 20, 63)))) was.put(p.immutable(), level.getBlockState(p));
        given.putAll(was);
        for (BlockPos p : was.keySet()) level.getChunkAt(p).setUnsaved(false);
        int[] sent = {0};
        DhUpdates.testSink(level, (l, chunk) -> {
            sent[0]++;
            ChunkPos at = chunk.getPos();
            for (int x = at.getMinBlockX(); x <= at.getMaxBlockX(); x++) for (int z = at.getMinBlockZ(); z <= at.getMaxBlockZ(); z++) for (int y = middle.getY() - 4; y <= middle.getY() + 20; y++) {
                BlockPos p = new BlockPos(x, y, z);
                given.computeIfPresent(p, (k, s) -> chunk.getBlockState(k));
            }
        });
        // what was written since has the chunk to be saved once more
        Set<ChunkPos> saved = new HashSet<>();
        Consumer<ChunkDataEvent.Save> saves = e -> saved.add(e.getChunk().getPos());
        NeoForge.EVENT_BUS.addListener(ChunkDataEvent.Save.class, saves);
        StrikeGameTests.afterTest(h, () -> {
            DhUpdates.testSink(level, null);
            NeoForge.EVENT_BUS.unregister(saves);
        });
        h.startSequence().thenExecute(() -> way.off(level, middle, 100)).thenIdle(5).thenWaitUntil(() -> {
            if (!way.goes(level, middle)) return;
            StrikeGameTests.pause();
            h.fail("still going on");
        }).thenIdle(200).thenExecute(() -> {
            int gone = 0, stale = 0;
            Set<ChunkPos> unsaved = new HashSet<>();
            for (var e : was.entrySet()) {
                BlockState now = level.getBlockState(e.getKey());
                if (given.get(e.getKey()) != now) stale++;
                if (now == e.getValue()) continue;
                gone++;
                ChunkPos at = new ChunkPos(e.getKey());
                if (!level.getChunkAt(e.getKey()).isUnsaved() && !saved.contains(at)) unsaved.add(at);
            }
            Incoming.LOG.info("FAR {}: {} blocks changed, {} chunks given, {} blocks otherwise in the last copy, {} changed chunks not to be saved", way, gone, sent[0], stale, unsaved.size());
            h.assertTrue(gone > 50, "only " + gone + " blocks changed");
            h.assertTrue(stale == 0 && unsaved.isEmpty(), stale + " blocks are otherwise in far terrain, chunks that are not to be saved: " + unsaved);
        }).thenSucceed();
    }

    @GameTest(template = "range", batch = "far_old", timeoutTicks = 20000)
    public static void farLandSeesABurstByTheOldLaw(GameTestHelper h) {
        house(h, Way.OLD);
    }

    @GameTest(template = "range", batch = "far_new", timeoutTicks = 20000)
    public static void farLandSeesABurstByTheNewLaw(GameTestHelper h) {
        house(h, Way.NEW);
    }

    @GameTest(template = "range", batch = "far_core", timeoutTicks = 20000)
    public static void farLandSeesABurstThroughTheCore(GameTestHelper h) {
        house(h, Way.CORE);
    }
}
