package ua.zentix.incoming.gametest;

import net.minecraft.gametest.framework.GameTestBatch;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import ua.zentix.incoming.Incoming;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Which tests a GameTest run takes. {@code ./gradlew runGameTestServer}, as in CI: all but those marked
 * {@code manualOnly = true} (vanilla's own mark), which take long or look at one part in depth. {@code -PgametestOnly=<regex>}:
 * every test of the batches it names, the marked ones too; {@code .*} is all of them.
 * With {@code >} or {@code @N} in it the value is a chain, run in the order written ({@link #chain}).
 * <p>
 * The GameTest server obtains and copies the test list before any mod events ({@code GameTestRegistry.getAllTestFunctions()}
 * in {@code Main}), then assembles batches from that copy in {@code initServer} after {@link ServerAboutToStartEvent}, where
 * the copy is narrowed. Not included in the mod jar (devtest).
 */
@Mod(Incoming.MOD_ID)
public final class GameTestSelection {
    private static final Pattern CHAIN = Pattern.compile("[>@]"), STEP_COUNT = Pattern.compile("@(\\d+)$");

    public GameTestSelection() {
        String only = System.getProperty("incoming.gametest.only", "");
        List<String> order = new ArrayList<>();
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent e) -> select(e, only, order));
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, BlastLog::onStart);
        // a flat chunk just made is as the generator makes it again: not written to the disk until something changes it (mixin/ChunkMapMixin: the half made)
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.event.level.ChunkEvent.Load e) -> {
            if (e.isNewChunk() && e.getLevel() instanceof net.minecraft.server.level.ServerLevel l && l.getServer() instanceof GameTestServer
                    && l.getChunkSource().getGenerator() instanceof net.minecraft.world.level.levelgen.FlatLevelSource) e.getChunk().setUnsaved(false);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartingEvent e) -> {
            if (!(e.getServer() instanceof GameTestServer)) return;
            if (!order.isEmpty()) arrange(e.getServer(), order);
            TestScale.realWave();
            // the GameTest server runs doFireTick off: checks count the fire strikes light before it grows or goes out
            ua.zentix.incoming.strike.StrikeRules.lightFrozenFireForTest(true);
        });
    }

    private static void select(ServerAboutToStartEvent e, String only, List<String> order) {
        if (!(e.getServer() instanceof GameTestServer server)) return;
        List<TestFunction> tests = ObfuscationReflectionHelper.getPrivateValue(GameTestServer.class, server, "testFunctions");
        int total = tests.size();
        if (only.isBlank()) {
            tests.removeIf(TestFunction::manualOnly);
            Incoming.LOG.info("GameTest: {} of {} tests, without those marked manualOnly", tests.size(), total);
            return;
        }
        int repeat = Integer.getInteger("incoming.gametest.repeat", 1);
        if (CHAIN.matcher(only).find()) {
            List<TestFunction> chain = chain(List.copyOf(tests), only, repeat);
            tests.clear();
            tests.addAll(chain);
            for (TestFunction t : tests) if (!order.contains(t.batchName())) order.add(t.batchName());
            Incoming.LOG.info("GameTest: chain “{}” {} time(s), {} batches in this order", only, repeat, order.size());
            return;
        }
        Pattern p = Pattern.compile(only);
        tests.removeIf(t -> !p.matcher(t.batchName()).matches());
        tests.addAll(repeated(List.copyOf(tests), repeat));
        Incoming.LOG.info("GameTest: only batch “{}” - tests {} from {}, each batch {} time(s)", only, tests.size(), total, repeat);
    }

    /**
     * The tests of a chain {@code first>second@20>third}: each step is a batch regex, {@code @N} runs it N times over. Every
     * step of every round is a batch of its own ({@code b#k}). A step's regex cannot itself use {@code >} or {@code @}.
     */
    static List<TestFunction> chain(List<TestFunction> all, String chain, int rounds) {
        List<TestFunction> out = new ArrayList<>();
        int copy = 0;
        for (int round = 0; round < rounds; round++) {
            for (String step : chain.split(">")) {
                var count = STEP_COUNT.matcher(step);
                boolean counted = count.find();
                Pattern p = Pattern.compile(counted ? step.substring(0, count.start()) : step);
                List<TestFunction> found = all.stream().filter(t -> p.matcher(t.batchName()).matches()).toList();
                if (found.isEmpty()) throw new IllegalArgumentException("no batch matches the step “" + step + "” of -PgametestOnly");
                for (int n = counted ? Integer.parseInt(count.group(1)) : 1; n > 0; n--) {
                    copy++;
                    for (TestFunction t : found) out.add(copy(t, copy));
                }
            }
        }
        return out;
    }

    /** Batches put in the chain's order: the runner itself takes them in the order of a hash map. */
    private static void arrange(net.minecraft.server.MinecraftServer server, List<String> order) {
        List<GameTestBatch> batches = ObfuscationReflectionHelper.getPrivateValue(GameTestServer.class, (GameTestServer) server, "testBatches");
        java.util.Map<String, Integer> place = new java.util.HashMap<>();
        for (int i = 0; i < order.size(); i++) place.put(order.get(i), i);
        // the runner's name of a batch is "<batch>:<part>"
        batches.sort(java.util.Comparator.comparingInt(b -> place.get(b.name().substring(0, b.name().lastIndexOf(':')))));
    }

    /**
     * Copies of the selected batches for {@code -PgametestRepeat=N} (a flake's rate measured in one server): copy k of
     * batch b is batch {@code b#k}, a batch of its own on its own platforms (the runner's batch order is not guaranteed).
     * Tests reaching far from their platform need their own place per copy, else copies meet each other's chunks.
     */
    static List<TestFunction> repeated(List<TestFunction> tests, int times) {
        List<TestFunction> out = new ArrayList<>();
        for (int k = 1; k < times; k++) {
            for (TestFunction t : tests) {
                out.add(copy(t, k));
            }
        }
        return out;
    }

    private static TestFunction copy(TestFunction t, int k) {
        return new TestFunction(t.batchName() + "#" + k, t.testName(), t.structureName(), t.rotation(), t.maxTicks(), t.setupTicks(),
                t.required(), t.manualOnly(), t.maxAttempts(), t.requiredSuccesses(), t.skyAccess(), t.function());
    }
}
