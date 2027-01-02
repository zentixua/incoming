package ua.zentix.lab;

import java.util.Arrays;
import java.util.SplittableRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.Base;
import ua.zentix.blast.api.Detonation;
import ua.zentix.fire.Fires;

/**
 * The game loop's cost of big fires, at its usual twenty ticks a second on a dedicated server with a flat world ({@code level-type=flat}
 * in {@code run/server/server.properties}): {@code LAB_FIRES=wood ./gradlew runPartsServer} burns 200 by 200
 * blocks of trees and grass, {@code LAB_FIRES=town} drops a hundred charges of 50 kg on a hundred wooden houses,
 * {@code LAB_FIRES=houses} lights each of them at one end. Prints a line a minute, in which {@code ours} is what the game's own threads took without compiler and
 * collector, and stops when nothing burns or after {@link #MINUTES}.
 */
@Mod(Base.ID)
public final class FireBench {
    private static final String KIND = System.getProperty("lab.fires", "");
    private static final int SIDE = 200, MINUTES = 25, START = 400, STRIKES = 100;
    private final SplittableRandom rnd = new SplittableRandom(7);
    private final double[] ms = new double[1200];
    private long began, cpu, own;
    private double sum;
    private int tick, before;

    public FireBench() {
        if (KIND.isEmpty()) return;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ServerTickEvent.Pre e) -> {
            began = System.nanoTime();
            if (tick >= START) act(e.getServer().overworld(), tick - START);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Post e) -> after(e.getServer().overworld()));
    }

    private static BlockPos ground(ServerLevel l) {
        // each on ground of its own, for the world stays from run to run
        return new BlockPos(KIND.equals("town") ? 1600 : KIND.equals("houses") ? 3200 : 0, l.getMinBuildHeight() + 4, 0);
    }

    private void act(ServerLevel l, int t) {
        BlockPos o = ground(l);
        if (KIND.equals("wood")) {
            if (t == 0) for (BlockPos p : BlockPos.betweenClosed(o.offset(0, 0, 80), o.offset(6, 9, 120))) if (!l.getBlockState(p).isAir()) Fires.light(l, p.immutable(), FireScene.cause());
        } else if (KIND.equals("houses")) {
            if (t == 0) for (int i = 0; i < 100; i++) for (int z = 0; z < FireScene.WIDE; z++) Fires.light(l, o.offset(i % 10 * 20, 0, i / 10 * 20 + z), FireScene.cause());
        } else if (t % 2 == 0 && t / 2 < STRIKES) {
            int i = t / 2;
            Vec3 at = Vec3.atLowerCornerOf(o.offset(i % 10 * 20 + 3, FireScene.HIGH - 1, i / 10 * 20)).add(rnd.nextDouble(5), 0, .5);
            Detonation.of(at, 50, FireScene.cause()).on(Direction.NORTH, 0).go(l, a -> {});
        }
    }

    private static void wood(ServerLevel l, BlockPos o, int x0, SplittableRandom r) {
        for (int x = x0; x < x0 + 5; x++) for (int z = 0; z < SIDE; z++) if (r.nextInt(5) < 2) l.setBlock(o.offset(x, 0, z), Blocks.SHORT_GRASS.defaultBlockState(), 2);
        for (int z0 = 0; z0 < SIDE; z0 += 5) {
            int x = x0 + r.nextInt(3), z = z0 + r.nextInt(3), h = 5 + r.nextInt(3);
            for (int y = h - 3; y <= h + 1; y++) {
                int w = y > h - 1 ? 1 : 2;
                for (int a = -w; a <= w; a++) for (int b = -w; b <= w; b++) if (Math.abs(a) + Math.abs(b) < 2 * w)
                    l.setBlock(o.offset(x + a, y, z + b), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), 2);
            }
            for (int y = 0; y < h; y++) l.setBlock(o.offset(x, y, z), Blocks.OAK_LOG.defaultBlockState(), 2);
        }
    }

    private static int left(ServerLevel l) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(ground(l), ground(l).offset(SIDE, 14, SIDE))) if (!l.getBlockState(p).isAir()) n++;
        return n;
    }

    private void after(ServerLevel l) {
        double took = (System.nanoTime() - began) / 1e6;
        BlockPos o = ground(l);
        if (tick == 5) for (int x = -3; x <= 15; x++) for (int z = -3; z <= 15; z++) {
            l.setChunkForced((o.getX() >> 4) + x, z, true);
            l.getChunk((o.getX() >> 4) + x, z);
        }
        if (tick >= 20 && tick < 60 && KIND.equals("wood")) wood(l, o, (tick - 20) * 5, rnd);
        if (tick >= 20 && tick < 120 && !KIND.equals("wood")) new FireScene().build(l, o.offset((tick - 20) % 10 * 20, 0, (tick - 20) / 10 * 20));
        if (tick == START - 1) before = left(l);
        int t = tick++ - START;
        if (t == -1) {
            var threads = java.lang.management.ManagementFactory.getThreadMXBean();
            for (long id : threads.getAllThreadIds()) own += Math.max(0, threads.getThreadCpuTime(id));
        }
        if (t < 0) return;
        ms[t % ms.length] = took;
        if ((t + 1) % ms.length != 0) return;
        int burn = 0, over = 0;
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-20, -2, -20), o.offset(SIDE + 20, 16, SIDE + 20))) if (Fires.burns(l, p)) burn++;
        for (double m : ms) if (m > 50) over++;
        Arrays.sort(ms);
        // what works beside the tick is paid for as well
        long now = ((com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean()).getProcessCpuTime();
        double all = (now - cpu) / 1e6 / ms.length;
        cpu = now;
        var threads = java.lang.management.ManagementFactory.getThreadMXBean();
        long java = 0;
        for (long id : threads.getAllThreadIds()) java += Math.max(0, threads.getThreadCpuTime(id));
        double ours = (java - own) / 1e6 / ms.length;
        own = java;
        sum += ours * ms.length / 1e3;
        System.out.printf("FIRES %s minute %d: %d blocks burn, %d of %d left; tick %.2f ms on average, 95%% %.2f, worst %.1f, %d over 50; all threads %.2f ms a tick, ours %.2f, %.1f s since it was lit%n", KIND, (t + 1) / ms.length, burn, left(l), before,
                Arrays.stream(ms).average().orElse(0), ms[ms.length * 95 / 100], ms[ms.length - 1], over, all, ours, sum);
        System.out.flush();
        if (t + 1 >= MINUTES * ms.length || burn == 0) Runtime.getRuntime().halt(0);
    }
}
