package ua.zentix.lab;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.Base;
import ua.zentix.destruction.Destruction;
import ua.zentix.destruction.game.Falls;

/**
 * The game loop's cost of falls: {@code LAB_BENCH=<n> ./gradlew runPartsServer} brings down a corner of {@code n} nine-storey blocks in one
 * tick on a dedicated server at its usual twenty ticks a second, prints and stops.
 */
@Mod(Base.ID)
public final class Bench {
    private static final int COPIES = Integer.getInteger("lab.bench", 0);
    private final double[] ms = new double[4000];
    private long began;
    private int tick, from;

    public Bench() {
        if (COPIES == 0) return;
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (ServerTickEvent.Pre e) -> began = System.nanoTime());
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (ServerTickEvent.Post e) -> after(e.getServer().overworld()));
    }

    private static BlockPos place(ServerLevel l, int i) {
        return new BlockPos(i % 4 * 240, l.getMinBuildHeight() + 4, i / 4 * 240);
    }

    private void after(ServerLevel l) {
        ms[tick] = (System.nanoTime() - began) / 1e6;
        tick++;
        if (tick >= 20 && tick < 20 + COPIES) {
            BlockPos o = place(l, tick - 20);
            for (int x = -7; x <= 9; x++) for (int z = -7; z <= 8; z++) {
                l.setChunkForced((o.getX() >> 4) + x, (o.getZ() >> 4) + z, true);
                l.getChunk((o.getX() >> 4) + x, (o.getZ() >> 4) + z);
            }
            House.flats(l, o, 33, 13, 9);
        }
        if (tick == 20 + COPIES + 200) {
            from = tick;
            for (int i = 0; i < COPIES; i++) {
                BlockPos o = place(l, i);
                long t = System.nanoTime();
                Falls.Event e = Destruction.falls(l).open(l, o, null);
                System.out.printf("BENCH copy of the place %.2f ms%n", (System.nanoTime() - t) / 1e6);
                for (BlockPos p : BlockPos.betweenClosed(o.offset(0, 0, 4), o.offset(11, 6, 12))) e.remove(p.immutable(), new Vec3(-4, 2, 4), p.getX() % 3 == 0);
                e.close();
            }
        }
        if (from == 0 || tick < from + 40) return;
        boolean busy = false;
        for (int i = 0; i < COPIES; i++) busy |= Destruction.falls(l).busy(l, place(l, i), 5);
        if (busy && tick < from + 1500) return;
        double[] run = Arrays.copyOfRange(ms, from, tick), rest = Arrays.copyOfRange(ms, from - 60, from);
        StringBuilder slow = new StringBuilder();
        for (int i = 0; i < run.length; i++) if (run[i] > 25) slow.append(String.format(" %d:%.0f", i, run[i]));
        System.out.println("BENCH ticks over 25 ms, number:ms" + slow);
        Arrays.sort(run);
        System.out.printf("BENCH %d blocks of flats: %.1f s; tick %.2f ms on average, 95%% %.2f, worst %.1f; at rest %.2f%n", COPIES, run.length / 20., Arrays.stream(run).average().orElse(0), run[run.length * 95 / 100], run[run.length - 1],
                Arrays.stream(rest).average().orElse(0));
        System.out.flush();
        Runtime.getRuntime().halt(0);
    }
}
