package ua.zentix.lab;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.api.Detonation;
import ua.zentix.blast.run.Blasts;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.destruction.api.Destruction;

/** What has lost its hold: that nothing of it stays in the air, and that it starts in the tick its last hold goes. What holds is read from the world alone: whatever has a way to the ground over faces and edges. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class HangGameTests {
    /** A charge of a raid: when, ticks; where; kg. */
    private record Charge(int tick, double x, double y, double z, double kg) {}

    /** Brick, floors of stone, a roof of slate, windows; storeys four blocks high, a wall across every eight: the flats of the six scenes. */
    static void flats(ServerLevel l, BlockPos o, int x0, int z0, int w, int d, int storeys) {
        for (int n = 0; n < storeys; n++) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            boolean side = x == 0 || z == 0 || x == w - 1 || z == d - 1, wall = side || x % 8 == 0 && z != d / 2;
            for (int k = 0; k < 3; k++) if (wall) set(l, o.offset(x0 + x, 4 * n + k, z0 + z), side && k == 1 && (x + z) % 4 > 1 && x % 8 != 0 ? Blocks.GLASS : Blocks.BRICKS);
            set(l, o.offset(x0 + x, 4 * n + 3, z0 + z), n == storeys - 1 ? Blocks.DEEPSLATE_TILES : Blocks.SMOOTH_STONE);
        }
    }

    private static void set(ServerLevel l, BlockPos p, Block b) {
        l.setBlock(p, b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** What stands or lies over the ground of a box and has no way to it. */
    static List<BlockPos> hangs(ServerLevel l, BlockPos lo, BlockPos hi) {
        Set<BlockPos> in = new HashSet<>();
        for (BlockPos p : BlockPos.betweenClosed(lo, hi)) if (!l.getBlockState(p).isAir()) in.add(p.immutable());
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        for (BlockPos p : List.copyOf(in)) if (p.getY() == lo.getY() && in.remove(p)) q.add(p);
        while (!q.isEmpty()) {
            BlockPos p = q.poll();
            for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) if (x * x + y * y + z * z < 3) {
                BlockPos n = p.offset(x, y, z);
                if (in.remove(n)) q.add(n);
            }
        }
        List<BlockPos> all = new ArrayList<>(in);
        all.sort(null);
        return all;
    }

    /** One missile of 450 kg into the face of flats of six storeys, at the third. */
    @GameTest(template = "pad", batch = "hang_flats", timeoutTicks = 60000)
    public static void whatHasNoHoldStartsAtOnce(GameTestHelper test) {
        play(test, 260, o -> flats(test.getLevel(), o, 0, 0, 25, 13, 6), List.of(new Charge(0, 10.5, 9.5, -.3, 450)));
    }

    /** Thirty drones in seven seconds on a street of eight small houses; three streets, each with its own draw. */
    @GameTest(template = "pad", batch = "hang_raid", timeoutTicks = 60000)
    public static void nothingHangsAfterARaid1(GameTestHelper test) {
        raid(test, 1);
    }

    @GameTest(template = "pad", batch = "hang_raid", timeoutTicks = 60000)
    public static void nothingHangsAfterARaid2(GameTestHelper test) {
        raid(test, 2);
    }

    private static void raid(GameTestHelper test, int seed) {
        Random dice = new Random(seed);
        List<Charge> all = new ArrayList<>();
        for (int n = 0; n < 30; n++) all.add(new Charge(5 * n, 42 * dice.nextDouble() - 10, -1, 28 * dice.nextDouble() - 4, 50));
        play(test, 261 + seed, o -> {
            for (int x = -12; x <= 32; x += 15) for (int z : new int[]{-2, 15}) flats(test.getLevel(), o, x, z, 9, 9, 2);
        }, all);
    }

    private static void play(GameTestHelper test, int number, java.util.function.Consumer<BlockPos> builds, List<Charge> charges) {
        ServerLevel level = test.getLevel();
        // the other way for comparison: LAB_TODAY=1
        if (System.getenv("LAB_TODAY") == null) RuinGameTests.switched(test);
        Own.paced(test);
        BlockPos o = RuinGameTests.land(test, number), lo = o.offset(-23, 0, -23), hi = o.offset(44, 30, 33);
        builds.accept(o);
        long start = test.getTick() + 20;
        int[] still = {0}, loose = {0}, longest = {0}, had = {0};
        boolean[] over = {false};
        Map<Integer, String> told = new TreeMap<>();
        test.onEachTick(() -> {
            long t = test.getTick() - start;
            if (t < 0 || over[0]) return;
            for (Charge c : charges) if (c.tick == t) {
                double y = c.y;
                // on what is there by now
                if (y < 0) for (y = 20; y > 0 && level.getBlockState(BlockPos.containing(o.getX() + c.x, o.getY() + y - 1, o.getZ() + c.z)).isAir(); ) y--;
                Detonation.of(Vec3.atLowerCornerOf(o).add(c.x, y + (c.y < 0 ? .1 : 0), c.z), c.kg, Cause.of(Base.id("lab_hang"), null, null, WorldRules.ALL)).go(level);
            }
            int hangs = hangs(level, lo, hi).size();
            // how long something at a time has been without a way to the ground
            loose[0] = hangs > 0 ? loose[0] + 1 : 0;
            longest[0] = Math.max(longest[0], loose[0]);
            int[] air = DestructionMod.falls().sizes(level, o.offset(8, 0, 8), 60);
            if (hangs != had[0] || t % 10 == 0) told.put((int) t, String.format(Locale.ROOT, "%d: %d hang, %d fly in %d pieces, the largest %s", t, hangs, IntStream.of(air).sum(), air.length, IntStream.of(air).limit(4).boxed().toList()));
            had[0] = hangs;
        });
        test.succeedWhen(() -> {
            boolean busy = test.getTick() - start < charges.getLast().tick + 20 || Blasts.ALL.bursts(level).busy() || Destruction.falls(level, o.offset(8, 0, 8), 64);
            still[0] = busy ? 0 : still[0] + 1;
            test.assertTrue(still[0] > 60, "still at work");
            if (!over[0]) told.values().forEach(s -> Base.LOG.info("HANG {} {}", number, s));
            over[0] = true;
            List<BlockPos> left = hangs(level, lo, hi);
            Base.LOG.info("HANG {} over after {} ticks, {} ticks at the longest with something loose, at rest {} hang: {}", number, test.getTick() - start, longest[0], left.size(), left.stream().limit(12).map(p -> p.subtract(o).toShortString() + " " + level.getBlockState(p).getBlock().getDescriptionId()).toList());
            test.assertTrue(left.isEmpty(), left.size() + " blocks hang in the air");
        });
    }
}
