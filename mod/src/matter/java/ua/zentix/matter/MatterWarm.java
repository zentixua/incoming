package ua.zentix.matter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;
import ua.zentix.matter.source.Unevenness;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * What the render thread computes for new bricks and for a wave's ground, run before the first event: Java compiles a method only after many runs,
 * and until then a brick takes 1 to 7 ms instead of 0.1, so the first event of a session would stop the picture. {@link #run} touches neither the world nor the card.
 */
final class MatterWarm {
    private MatterWarm() {}

    private static boolean begun;
    /** Bricks of each level; as many as make the compiler take the methods whole. */
    private static final int ROUNDS = 400;

    /** Starts it once a session, behind everything else. */
    static void begin() {
        if (begun) return;
        begun = true; Thread t = new Thread(() -> run(ROUNDS), "matter warm-up"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); t.start();
    }

    /** A wide wave over some ground: it asks many points of a cell. */
    static final Front WAVE = new Front(new double[]{0, 100}, new double[]{0, 1}, new double[]{1, 1}, new double[]{9, 9}, java.util.List.of(Dust.SAND), new double[][]{{1, 1}}, new double[][]{{1, 1}}, new double[][]{{0, 0}}, new double[]{0, 0}, 1);

    /** Ticks still to be used, and what they read with. */
    private static int ticks = 60;
    private static final GameBlocks GROUND = new GameBlocks(false);

    /** Client tick: a little ground at the eye, for the first few ticks in a world. It is the game's own code too, which only this thread may run. */
    static void tick(@Nullable ClientLevel level) {
        if (ticks == 0) return;
        if (level == null) { GROUND.leave(); return; }
        BlockPos p = Minecraft.getInstance().gameRenderer.getMainCamera().getBlockPosition(); if (level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null) return;
        GROUND.warm(level, p); if (--ticks == 0) GROUND.leave();
    }

    /** Some sum, so that nothing is left out as unused. */
    static double run(int rounds) {
        ByteBuffer cells = ByteBuffer.allocateDirect(18 * 18 * 18 * 4).order(ByteOrder.nativeOrder()); int[] words = new int[MatterGrid.WORDS]; double sum = 0;
        for (int i = 0; i < rounds; i++) {
            int seed = i;
            for (int l = 0; l < MatterGrid.LEVELS; l++) {
                Brick b = new Brick(0, l, i, 0, -i, i);
                GameBlocks.estimate(l, i, 0, -i, (x, z) -> 3 + (x * 31 + z * 17 + seed & 7), (i & 7) == 0 ? (x, y, z) -> (x + y + z & 3) == 0 : null, cells);
                MatterGrid.read(b, true, cells); b.walls = MatterEngine.walls(cells); b.clear = MatterEngine.clear(b, cells); b.write(words, 0, 0, 0, 0); sum += words[7] + b.clear;
            }
            for (int k = 0; k < 64; k++) sum += Unevenness.ground(.6, seed, k * 3.7, i * 1.3);
        }
        return sum;
    }
}
