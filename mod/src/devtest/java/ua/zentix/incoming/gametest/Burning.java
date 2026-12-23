package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.chunk.LevelChunk;
import ua.zentix.fire.Fires;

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
