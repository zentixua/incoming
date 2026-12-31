package ua.zentix.lab;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.regex.Pattern;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import ua.zentix.base.Base;
import ua.zentix.base.inside.Lanes;
import ua.zentix.sandbox.TestClock;

/**
 * Which tests {@code gradlew runPartsTest} takes: {@code -PpartsOnly=<regex>} those whose name matches (none: all), {@code -PpartsRepeat=N} each of them N times in
 * one server, a batch for each copy: how often a test fails. The same as Incoming's {@code -PgametestOnly}, which the libraries do not know. And the clock their server goes by ({@link TestClock}).
 */
@Mod(Base.ID)
public final class Repeats {
    static final int TIMES = Integer.getInteger("lab.repeat", 1);

    public Repeats() {
        NeoForge.EVENT_BUS.addListener(Repeats::select);
        TestClock.keep((ThreadPoolExecutor) Lanes.LAWS);
    }

    private static void select(ServerAboutToStartEvent e) {
        String only = System.getProperty("lab.only", "");
        if (!(e.getServer() instanceof GameTestServer server) || only.isEmpty() && TIMES == 1) return;
        List<TestFunction> tests = ObfuscationReflectionHelper.getPrivateValue(GameTestServer.class, server, "testFunctions");
        Pattern p = Pattern.compile(only, Pattern.CASE_INSENSITIVE);
        if (!only.isEmpty()) tests.removeIf(t -> !p.matcher(t.testName()).find());
        if (tests.isEmpty()) throw new IllegalArgumentException("No test of the parts is named '" + only + "'");
        List<TestFunction> more = new ArrayList<>();
        for (int k = 1; k < TIMES; k++) for (TestFunction t : tests) {
            more.add(new TestFunction(t.batchName() + "#" + k, t.testName(), t.structureName(), t.rotation(), t.maxTicks(), t.setupTicks(), t.required(), t.manualOnly(),
                    t.maxAttempts(), t.requiredSuccesses(), t.skyAccess(), t.function()));
        }
        tests.addAll(more);
        Base.LOG.info("Tests of the parts: {} taken by '{}', each {} times", tests.size(), only, TIMES);
    }
}
