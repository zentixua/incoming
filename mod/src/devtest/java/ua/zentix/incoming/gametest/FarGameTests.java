package ua.zentix.incoming.gametest;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.gametest.GuestBlocksGameTests.Way;
import ua.zentix.world.WorldLaws;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Far terrain beside the real Distant Horizons: after a burst its own data hold the house as it stands now. {@code -PgametestBeside=distanthorizons '-PgametestOnly=far_.*'}, with {@code -Pengine} through the engine too. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FarGameTests {
    private static final int Y = 12, FROM = 20, TO = 40, HIGH = 6;

    private FarGameTests() {}

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> out = new ArrayList<>();
        if (!ModList.get().isLoaded("distanthorizons")) return out;
        for (Way w : Way.values()) if (w != Way.CORE || WorldLaws.ON)
            out.add(new TestFunction("far_" + w, "far." + w, "incoming:range", Rotation.NONE, 20000, 0, true, true, 1, 1, true, h -> Checks.house(h, w)));
        return out;
    }

    /** Loaded only with Distant Horizons there. */
    private static final class Checks {
        private static IDhApiLevelWrapper of(ServerLevel level) {
            for (IDhApiLevelWrapper w : DhApi.Delayed.worldProxy.getAllLoadedLevelWrappers()) if (w.getWrappedMcObject() == level) return w;
            return null;
        }

        /** Top of what it has there; null: it has nothing. */
        private static Integer top(IDhApiLevelWrapper of, int x, int z) {
            var column = DhApi.Delayed.terrainRepo.getColumnDataAtBlockPos(of, x, z, null);
            if (!column.success || column.payload == null) return null;
            int top = Integer.MIN_VALUE;
            for (var p : column.payload) if (p.blockStateWrapper != null && !p.blockStateWrapper.isAir()) top = Math.max(top, p.topYBlockPos);
            return top;
        }

        /** Places where the two disagree, over the house and round it. */
        private static String differs(GameTestHelper h, IDhApiLevelWrapper of) {
            int bad = 0, none = 0;
            String first = "";
            for (int x = FROM - 4; x <= TO + 4; x++) for (int z = FROM - 4; z <= TO + 4; z++) {
                BlockPos p = h.absolutePos(new BlockPos(x, Y + HIGH + 12, z));
                while (h.getLevel().getBlockState(p).isAir()) p = p.below();
                Integer top = top(of, p.getX(), p.getZ());
                if (top == null) none++;
                else if (top != p.getY() + 1) {
                    bad++;
                    if (first.isEmpty()) first = x + " " + z + ": " + top + " there, " + (p.getY() + 1) + " in the world";
                }
            }
            return bad + none == 0 ? "" : bad + " columns otherwise, " + none + " not there; " + first;
        }

        private static void house(GameTestHelper h, Way way) {
            GuestBlocksGameTests.way(h, way);
            ServerLevel level = h.getLevel();
            for (BlockPos p : BlockPos.betweenClosed(new BlockPos(FROM, Y, FROM), new BlockPos(TO, Y + HIGH, TO))) {
                boolean wall = p.getX() == FROM || p.getX() == TO || p.getZ() == FROM || p.getZ() == TO;
                h.setBlock(p, p.getY() == Y + HIGH ? Blocks.OAK_PLANKS : wall ? Blocks.BRICKS : Blocks.AIR);
            }
            BlockPos middle = h.absolutePos(new BlockPos(30, Y, 30));
            for (int x = FROM - 4; x <= TO + 20; x += 16) for (int z = FROM - 4; z <= TO + 20; z += 16)
                ua.zentix.incoming.compat.DhUpdates.mark(level, new net.minecraft.world.level.ChunkPos(h.absolutePos(new BlockPos(x, Y, z))), level.getGameTime());
            Map<BlockPos, BlockState> was = new HashMap<>();
            for (BlockPos p : BlockPos.betweenClosed(h.absolutePos(new BlockPos(FROM, Y, FROM)), h.absolutePos(new BlockPos(TO, Y + HIGH, TO)))) was.put(p.immutable(), level.getBlockState(p));
            IDhApiLevelWrapper[] dh = {null};
            h.startSequence().thenWaitUntil(() -> {
                StrikeGameTests.pause();
                dh[0] = of(level);
                h.assertTrue(dh[0] != null, "Distant Horizons does not know this world");
                String d = differs(h, dh[0]);
                h.assertTrue(d.isEmpty(), "before the burst: " + d);
            }).thenExecute(() -> way.off(level, middle, 100)).thenIdle(5).thenWaitUntil(() -> {
                if (!way.goes(level, middle)) return;
                StrikeGameTests.pause();
                h.fail("still going on");
            }).thenWaitUntil(() -> {
                StrikeGameTests.pause();
                String d = differs(h, dh[0]);
                h.assertTrue(d.isEmpty(), "after the burst: " + d);
            }).thenExecute(() -> {
                long gone = was.entrySet().stream().filter(e -> !e.getValue().isAir() && level.getBlockState(e.getKey()) != e.getValue()).count();
                Incoming.LOG.info("FAR {}: {} blocks of the house gone, every column of Distant Horizons as in the world", way, gone);
                h.assertTrue(gone > 50, "only " + gone + " blocks went");
            }).thenSucceed();
        }
    }
}
