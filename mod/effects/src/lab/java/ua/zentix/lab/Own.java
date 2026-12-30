package ua.zentix.lab;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockWriter;

/** What a test changes for all others is its own only while it runs: put back however it ends. */
final class Own {
    private static final List<BlockWriter.Log> LOGS = new ArrayList<>();
    private static final List<BiConsumer<ServerLevel, List<BlockPos>>> WATCHERS = new ArrayList<>();
    private static boolean logs, watches;

    private Own() {}

    static void after(GameTestHelper t, Runnable cleanup) {
        t.testInfo.addListener(new GameTestListener() {
            @Override public void testStructureLoaded(GameTestInfo info) {}
            @Override public void testPassed(GameTestInfo info, GameTestRunner runner) { cleanup.run(); }
            @Override public void testFailed(GameTestInfo info, GameTestRunner runner) { cleanup.run(); }
            @Override public void testAddedForRerun(GameTestInfo old, GameTestInfo rerun, GameTestRunner runner) {}
        });
    }

    static <E extends Event> void listen(GameTestHelper t, Class<E> event, Consumer<E> by) {
        NeoForge.EVENT_BUS.addListener(event, by);
        after(t, () -> NeoForge.EVENT_BUS.unregister(by));
    }

    /** The writer takes logs for good, at setup: one of ours stands there for all tests. */
    static void log(GameTestHelper t, BlockWriter.Log log) {
        if (!logs) BlockWriter.log((level, at, was, now, held, cause) -> List.copyOf(LOGS).forEach(l -> l.changed(level, at, was, now, held, cause)));
        logs = true;
        LOGS.add(log);
        after(t, () -> LOGS.remove(log));
    }

    /** As {@link #log}. */
    static void watch(GameTestHelper t, BiConsumer<ServerLevel, List<BlockPos>> told) {
        if (!watches) BlockWriter.watch((level, places) -> List.copyOf(WATCHERS).forEach(w -> w.accept(level, places)));
        watches = true;
        WATCHERS.add(told);
        after(t, () -> WATCHERS.remove(told));
    }

    /** By chunk of the tests' one world, how many tests hold it: places of two may share some, and the game counts none. */
    private static final Map<Long, Integer> HELD = new HashMap<>();

    /** Keeps the chunks of a square loaded and ticking until the test is over. */
    static void hold(GameTestHelper t, int x0, int z0, int x1, int z1) {
        force(t.getLevel(), x0, z0, x1, z1, true);
        after(t, () -> force(t.getLevel(), x0, z0, x1, z1, false));
    }

    private static void force(ServerLevel level, int x0, int z0, int x1, int z1, boolean on) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            int holds = HELD.merge(ChunkPos.asLong(x, z), on ? 1 : -1, Integer::sum);
            if (holds == (on ? 1 : 0)) level.setChunkForced(x, z, on);
        }
    }

    /** Without Sable a test of craft has nothing to look at: it passes, and the log says that it saw nothing. */
    static boolean noCraft(GameTestHelper t) {
        if (ModList.get().isLoaded("sable")) return false;
        Base.LOG.warn("PASSED OVER, not run: {} needs Sable (-PwithSable)", t.testInfo.getTestName());
        t.succeed();
        return true;
    }
}
