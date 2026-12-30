package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.chunk.LevelChunk;
import ua.zentix.base.api.Consequences;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.warhead.Warheads;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.Map;

/** Fires of the shared library in tests. */
public final class Burning {
    private Burning() {}

    /** The GameTest server keeps {@code doFireTick} off, where nothing is lit: on until the test is over; then all that burns goes out. */
    public static void allow(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GameRules.BooleanValue rule = level.getGameRules().getRule(GameRules.RULE_DOFIRETICK);
        boolean was = rule.get();
        rule.set(true, level.getServer());
        StrikeGameTests.afterTest(h, () -> rule.set(was, level.getServer()));
    }

    /**
     * Fires of our strikes light nothing further until the test is over: what burns was lit by the strike itself. A fire passes on by its own law and chance from
     * its first steps, and how many of them there are before a strike is over depends on the machine.
     */
    @SuppressWarnings("unchecked")
    static void onlyWhatWasLit(GameTestHelper h) {
        Map<ResourceLocation, Consequences> all;
        try {
            var field = Class.forName("ua.zentix.base.api.Wiring").getDeclaredField("ALL");
            field.setAccessible(true);
            all = (Map<ResourceLocation, Consequences>) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        Consequences ours = all.get(Warheads.ORIGIN);
        if (ours == null) throw new IllegalStateException("no consequences of " + Warheads.ORIGIN);
        all.put(Warheads.ORIGIN, (Consequences) Proxy.newProxyInstance(Consequences.class.getClassLoader(), new Class<?>[] {Consequences.class}, (self, m, args) -> {
            if (m.getName().equals("spreads")) return false;
            try {
                return m.invoke(ours, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }));
        StrikeGameTests.afterTest(h, () -> all.put(Warheads.ORIGIN, ours));
    }

    /** Burning blocks of a chunk from {@code from} to {@code to}, heights inclusive. */
    public static int in(ServerLevel level, LevelChunk c, int from, int to) {
        return in(level, new BlockPos(c.getPos().getMinBlockX(), from, c.getPos().getMinBlockZ()), new BlockPos(c.getPos().getMaxBlockX(), to, c.getPos().getMaxBlockZ()));
    }

    public static int in(ServerLevel level, BlockPos a, BlockPos b) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(a, b)) if (Fires.burns(level, p)) n++;
        return n;
    }

    /** Puts out all that burns in the chunk. */
    public static void out(ServerLevel level, LevelChunk c) {
        Fires.gust(level, c, p -> false);
    }
}
