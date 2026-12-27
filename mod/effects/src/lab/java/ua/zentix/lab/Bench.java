package ua.zentix.lab;

import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.blast.api.Detonation;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.destruction.api.Destruction;

/**
 * The game loop's cost of falls: {@code LAB_BENCH=<n> ./gradlew runPartsServer} brings down a corner of {@code n} nine-storey blocks in one
 * tick on a dedicated server at its usual twenty ticks a second, prints and stops. With {@code LAB_HITS=<m>} instead {@code m} charges of 50 kg fly at the front of each
 * house, one every other tick: each goes off on the first block in its way. {@code LAB_BUILDS}, {@code LAB_BUILD}: a building of people in place of the flats
 * ({@link Builds}). How far the laws were behind the ticks is in the line "Fall ... late".
 */
@Mod(Base.ID)
public final class Bench {
    private static final int COPIES = Integer.getInteger("lab.bench", 0), HITS = Integer.getInteger("lab.hits", 0);
    private final SplittableRandom rnd = new SplittableRandom(7);
    private int hit, through, stood;
    private @Nullable Vec3i size;
    private final double[] ms = new double[2000 + 2 * HITS + 300];
    private long began;
    private int tick, from;

    public Bench() {
        if (COPIES == 0) return;
        org.apache.logging.log4j.core.config.Configurator.setLevel(DestructionMod.LOG.getName(), org.apache.logging.log4j.Level.DEBUG);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (ServerTickEvent.Pre e) -> {
            began = System.nanoTime();
            strikes(e.getServer().overworld());
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (ServerTickEvent.Post e) -> after(e.getServer().overworld()));
    }

    private static BlockPos place(ServerLevel l, int i) {
        return new BlockPos(i % 4 * 240, l.getMinBuildHeight() + 4, i / 4 * 240);
    }

    private static int blocks(ServerLevel l, BlockPos o) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(32, 35, 12))) if (!l.getBlockState(p).isAir()) n++;
        return n;
    }

    private void strike(ServerLevel l, BlockPos o) {
        Vec3 from = Vec3.atLowerCornerOf(o).add(rnd.nextDouble(33), rnd.nextDouble(36), 40);
        BlockHitResult at = l.clip(new ClipContext(from, from.add(0, -4, -60), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        if (at.getType() == HitResult.Type.MISS) through++;
        else Detonation.of(at.getLocation(), 50, House.cause()).on(at.getDirection().getOpposite(), 0).flying(new Vec3(0, 0, -1), List.of()).go(l, a -> {});
    }

    private void strikes(ServerLevel l) {
        if (from == 0 || hit >= HITS || tick % 2 != 0) return;
        hit++;
        for (int i = 0; i < COPIES; i++) {
            if (size == null) strike(l, place(l, i));
            else Builds.strike(l, place(l, i), size, hit - 1, () -> {});
        }
    }

    private void after(ServerLevel l) {
        ms[tick] = (System.nanoTime() - began) / 1e6;
        tick++;
        if (tick >= 20 && tick < 20 + COPIES) {
            BlockPos o = place(l, tick - 20);
            if (!l.getBlockState(o.above(40)).isAir()) throw new IllegalStateException("the bench needs a flat world: here its houses would stand inside rock");
            for (int x = -7; x <= 9; x++) for (int z = -7; z <= 8; z++) {
                l.setChunkForced((o.getX() >> 4) + x, (o.getZ() >> 4) + z, true);
                l.getChunk((o.getX() >> 4) + x, (o.getZ() >> 4) + z);
            }
            if (Builds.all().isEmpty()) House.flats(l, o, 33, 13, 9);
            else size = Builds.build(l, Builds.chosen(), o);
        }
        if (tick == 20 + COPIES + 200) {
            from = tick;
            if (size == null) stood = blocks(l, place(l, 0));
            for (int i = 0; i < COPIES && HITS == 0; i++) {
                BlockPos o = place(l, i);
                long t = System.nanoTime();
                Destruction.Event e = Destruction.open(l, o, House.cause());
                System.out.printf("BENCH copy of the place %.2f ms%n", (System.nanoTime() - t) / 1e6);
                for (BlockPos p : BlockPos.betweenClosed(o.offset(0, 0, 4), o.offset(11, 6, 12))) e.remove(p.immutable(), new Vec3(-4, 2, 4), p.getX() % 3 == 0);
                e.close();
            }
        }
        if (from == 0 || tick < from + 40 || hit < HITS) return;
        boolean busy = false;
        for (int i = 0; i < COPIES; i++) busy |= Destruction.falls(l, place(l, i), size == null ? 5 : 90);
        if (busy && tick < from + 2 * HITS + 1500) return;
        double[] run = Arrays.copyOfRange(ms, from, tick), rest = Arrays.copyOfRange(ms, from - 60, from);
        StringBuilder slow = new StringBuilder();
        for (int i = 0; i < run.length; i++) if (run[i] > 25) slow.append(String.format(" %d:%.0f", i, run[i]));
        System.out.println("BENCH ticks over 25 ms, number:ms" + slow);
        Arrays.sort(run);
        System.out.printf("BENCH %d blocks of flats: %.1f s; tick %.2f ms on average, 95%% %.2f, worst %.1f; at rest %.2f%n", COPIES, run.length / 20., Arrays.stream(run).average().orElse(0), run[run.length * 95 / 100], run[run.length - 1],
                Arrays.stream(rest).average().orElse(0));
        for (int i = 0; HITS > 0 && size == null && i < COPIES; i++) {
            BlockPos o = place(l, i);
            System.out.println("BENCH house " + i + ": " + blocks(l, o) + " blocks of " + stood + " in its place after " + HITS + " charges, " + FallGameTests.hanging(l, o, 33, 36, 13) + " hang");
        }
        if (HITS > 0) System.out.println("BENCH " + through + " charges flew through all houses");
        System.out.flush();
        Runtime.getRuntime().halt(0);
    }
}
