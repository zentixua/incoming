package ua.zentix.incoming.gametest;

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
 * <p>
 * The GameTest server obtains and copies the test list before any mod events ({@code GameTestRegistry.getAllTestFunctions()}
 * in {@code Main}), then assembles batches from that copy in {@code initServer} after {@link ServerAboutToStartEvent}, where
 * the copy is narrowed. Not included in the mod jar (devtest).
 */
@Mod(Incoming.MOD_ID)
public final class GameTestSelection {
    public GameTestSelection() {
        String only = System.getProperty("incoming.gametest.only", "");
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent e) -> select(e, only));
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, BlastLog::onStart);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartingEvent e) -> {
            if (!(e.getServer() instanceof GameTestServer)) return;
            TestScale.realWave();
            // the GameTest server runs doFireTick off: checks count the fire strikes light before it grows or goes out
            ua.zentix.incoming.strike.StrikeRules.lightFrozenFireForTest(true);
        });
    }

    private static void select(ServerAboutToStartEvent e, String only) {
        if (!(e.getServer() instanceof GameTestServer server)) return;
        List<TestFunction> tests = ObfuscationReflectionHelper.getPrivateValue(GameTestServer.class, server, "testFunctions");
        int total = tests.size();
        if (only.isBlank()) {
            tests.removeIf(TestFunction::manualOnly);
            Incoming.LOG.info("GameTest: {} of {} tests, without those marked manualOnly", tests.size(), total);
            return;
        }
        Pattern p = Pattern.compile(only);
        tests.removeIf(t -> !p.matcher(t.batchName()).matches());
        int repeat = Integer.getInteger("incoming.gametest.repeat", 1);
        tests.addAll(repeated(List.copyOf(tests), repeat));
        Incoming.LOG.info("GameTest: only batch “{}” - tests {} from {}, each batch {} time(s)", only, tests.size(), total, repeat);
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
                out.add(new TestFunction(t.batchName() + "#" + k, t.testName(), t.structureName(), t.rotation(), t.maxTicks(), t.setupTicks(),
                        t.required(), t.manualOnly(), t.maxAttempts(), t.requiredSuccesses(), t.skyAccess(), t.function()));
            }
        }
        return out;
    }
}
