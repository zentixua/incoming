package ua.zentix.lab;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.api.Detonation;
import ua.zentix.blast.run.Blasts;
import ua.zentix.blast.run.Bursts;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Ruin;
import ua.zentix.destruction.law.Stuff;

/**
 * Ordinary bursts by the new law in a running game: what leaves the world is what the law has named, block by block, in scenes that have nothing in common. What the law itself is worth is not asked here.
 */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class RuinGameTests {
    /** One scene: what stands on flat ground from its corner on, and what goes off there. */
    private record Scene(String name, Consumer<Put> builds, double[]... charges) {}

    private interface Put {
        void at(int x, int y, int z, Block b);

        default void box(int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) at(x, y, z, b);
        }

        /** Four walls, a floor over them, panes and a door. */
        default void house(int x, int y, int z, int wide, int deep, int storeys, Block wall, Block floor) {
            for (int s = 0; s < storeys; s++) {
                int b = y + 4 * s;
                box(x, b, z, x + wide, b + 2, z + deep, wall);
                box(x + 1, b, z + 1, x + wide - 1, b + 2, z + deep - 1, Blocks.AIR);
                box(x, b + 3, z, x + wide, b + 3, z + deep, floor);
                for (int i = 2; i < wide - 1; i += 3) {
                    at(x + i, b + 1, z, Blocks.GLASS);
                    at(x + i, b + 1, z + deep, Blocks.GLASS);
                }
            }
            box(x + wide / 2, y, z, x + wide / 2, y + 1, z, Blocks.AIR);
        }
    }

    private static final List<Scene> SCENES = List.of(
            new Scene("wooden hut, 4 kg inside", p -> p.house(0, 0, 0, 8, 6, 1, Blocks.OAK_PLANKS, Blocks.OAK_PLANKS), new double[]{3, 0, 3, 4}),
            new Scene("brick house of two storeys, 19 kg upstairs", p -> p.house(0, 0, 0, 10, 8, 2, Blocks.BRICKS, Blocks.SMOOTH_STONE), new double[]{5, 4, 4, 19}),
            new Scene("stone tower, 50 kg at its foot", p -> p.house(0, 0, 0, 5, 5, 6, Blocks.STONE_BRICKS, Blocks.OAK_PLANKS), new double[]{2, 0, -2, 50}),
            new Scene("glass hall, 8 kg outside", p -> {
                p.box(0, 0, 0, 12, 4, 8, Blocks.GLASS);
                p.box(1, 0, 1, 11, 4, 7, Blocks.AIR);
                p.box(0, 5, 0, 12, 5, 8, Blocks.SMOOTH_STONE);
                for (int x : new int[]{0, 6, 12}) for (int z : new int[]{0, 8}) p.box(x, 0, z, x, 4, z, Blocks.STONE_BRICKS);
            }, new double[]{6, 0, -6, 8}),
            new Scene("roof on posts, 4 kg at one of them", p -> {
                for (int x = 0; x <= 12; x += 4) for (int z = 0; z <= 8; z += 4) p.box(x, 0, z, x, 3, z, Blocks.OAK_LOG);
                p.box(0, 4, 0, 12, 4, 8, Blocks.SPRUCE_PLANKS);
            }, new double[]{5, 0, 4, 4}),
            new Scene("a wall alone, 19 kg three off", p -> p.box(0, 0, 0, 14, 4, 0, Blocks.BRICKS), new double[]{7, 0, -3, 19}),
            new Scene("a bridge, 19 kg under it", p -> {
                p.box(0, 0, 0, 1, 5, 3, Blocks.STONE_BRICKS);
                p.box(18, 0, 0, 19, 5, 3, Blocks.STONE_BRICKS);
                p.box(9, 0, 1, 10, 5, 2, Blocks.STONE_BRICKS);
                p.box(0, 6, 0, 19, 6, 3, Blocks.SMOOTH_STONE);
            }, new double[]{8, 0, 1, 19}),
            new Scene("two houses, 19 kg between", p -> {
                p.house(0, 0, 0, 7, 6, 1, Blocks.OAK_PLANKS, Blocks.OAK_PLANKS);
                p.house(12, 0, 0, 7, 6, 1, Blocks.BRICKS, Blocks.OAK_PLANKS);
            }, new double[]{10, 0, 3, 19}),
            new Scene("two charges in two rooms", p -> {
                p.house(0, 0, 0, 14, 7, 1, Blocks.STONE_BRICKS, Blocks.OAK_PLANKS);
                p.box(7, 0, 1, 7, 2, 6, Blocks.BRICKS);
            }, new double[]{3, 0, 3, 4}, new double[]{11, 0, 3, 8}),
            new Scene("a house on a step of land, 19 kg below", p -> {
                p.box(-6, 0, 0, 20, 2, 14, Blocks.DIRT);
                p.house(0, 3, 2, 8, 6, 1, Blocks.OAK_PLANKS, Blocks.OAK_PLANKS);
            }, new double[]{4, 0, -3, 19}),
            new Scene("a cellar with a house on it, 8 kg in it", p -> {
                p.box(-4, 0, -4, 13, 3, 11, Blocks.DIRT);
                p.box(1, 0, 1, 8, 2, 6, Blocks.AIR);
                p.box(1, 3, 1, 8, 3, 6, Blocks.OAK_PLANKS);
                p.house(0, 4, 0, 9, 7, 1, Blocks.BRICKS, Blocks.OAK_PLANKS);
            }, new double[]{4, 0, 3, 8}),
            new Scene("a fence, a lamp, a tree and a shed, 19 kg among them", p -> {
                for (int x = 0; x < 9; x++) p.at(x, 0, 0, Blocks.OAK_FENCE);
                p.box(12, 0, 2, 12, 2, 2, Blocks.OAK_FENCE);
                p.at(12, 3, 2, Blocks.LANTERN);
                p.box(-3, 0, 5, -3, 4, 5, Blocks.OAK_LOG);
                p.box(-5, 3, 3, -1, 5, 7, Blocks.OAK_LEAVES);
                p.house(3, 0, 6, 5, 4, 1, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_PLANKS);
            }, new double[]{5, 0, 2, 19}));

    @GameTest(template = "pad", batch = "ruin_scenes", timeoutTicks = 6000)
    public static void burstTakesWhatTheLawNames(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        switched(test);
        Blasts.ALL.bursts(level).told.clear();
        List<Map<BlockPos, BlockState>> was = new ArrayList<>();
        int n = SCENES.size();
        for (int i = 0; i < n; i++) {
            Scene s = SCENES.get(i);
            BlockPos o = Burst.land(test, 100 + i);
            s.builds.accept((x, y, z, b) -> level.setBlock(o.offset(x, y, z), b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            Map<BlockPos, BlockState> m = new HashMap<>();
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-20, 0, -20), o.offset(40, 31, 34))) if (!level.getBlockState(p).isAir()) m.put(p.immutable(), level.getBlockState(p));
            was.add(m);
        }
        Set<BlockPos> left = new HashSet<>();
        test.runAfterDelay(10, () -> {
            for (int i = 0; i < n; i++) for (double[] c : SCENES.get(i).charges)
                Detonation.of(Vec3.atLowerCornerOf(Burst.land(test, 100 + i)).add(c[0] + .5, c[1] + .5, c[2] + .5), c[3], Cause.of(Base.id("lab_ruin"), null, null, WorldRules.ALL)).go(level);
        });
        // what goes may come to lie where something stood
        test.onEachTick(() -> was.forEach(m -> m.forEach((p, s) -> {
            if (level.getBlockState(p) != s) left.add(p);
        })));
        int[] still = {0};
        boolean[] said = {false};
        test.succeedWhen(() -> {
            Bursts b = Blasts.ALL.bursts(level);
            boolean falls = false;
            for (int i = 0; i < n; i++) falls |= Destruction.falls(level, Burst.land(test, 100 + i), 64);
            if (b.busy() || falls || b.told.size() < n) still[0] = 0;
            test.assertTrue(++still[0] > 60, "still at work: " + b.told.size() + " answers");
            List<String> wrong = new ArrayList<>();
            for (Bursts.Told t : b.told) {
                int i = 0;
                while (Burst.land(test, 100 + i).distManhattan(new BlockPos(t.charges().getFirst().x(), 0, t.charges().getFirst().z())) > 150) i++;
                int gone = 0, more = 0, fewer = 0;
                for (BlockPos p : was.get(i).keySet()) {
                    boolean named = t.taken().contains(p.asLong()), went = left.contains(p), built = t.built().contains(p.asLong());
                    if (built && went) gone++;
                    if (built && went && !named) more++;
                    if (named && !went) fewer++;
                }
                String say = String.format(Locale.ROOT, "%s: %d of %d built blocks named, %d gone, %d too many, %d too few; what stands there known after %.2f s, the last answer %.2f s", SCENES.get(i).name, t.taken().size(), t.built().size(), gone, more, fewer, t.first(), t.last());
                if (!said[0]) Base.LOG.info("RUIN {}", say);
                if (more + fewer > 0) wrong.add(say);
            }
            said[0] = true;
            test.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
        });
    }

    /** Through the game's door the law takes what its authors' own files take: their house of two storeys, one charge in its left room (docs/design/laws/foundation.md, section 6). */
    @GameTest(template = "pad", batch = "ruin_door", timeoutTicks = 2400)
    public static void lawSaysTheSameThroughTheDoor(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        double[] kg = {1, 4, 8, 19};
        int[][] lost = {{172, 508, 763, 854}, {12, 82, 320, 359}};
        List<String> wrong = new ArrayList<>();
        for (int h = 0; h < 2; h++) {
            BlockPos o = Burst.land(test, 120 + h);
            Burst.build(level, o, new Burst.Take(Burst.Place.INSIDE, 1, Burst.Way.LAW, h == 0 ? Set.of() : Set.of("brick")));
            BlockWindow shot = Burst.shot(level, o.offset(4, 1, 5));
            for (int round = 0; round < 3; round++) for (int k = 0; k < kg.length; k++) {
                long t = System.nanoTime();
                Ruin.Land land = new Ruin.Land() {
                    private final Cells in = Destruction.cells(shot);

                    @Override
                    public Stuff at(int x, int y, int z) {
                        return in.at(x, y, z);
                    }

                    @Override
                    public boolean empty(int x, int y, int z) {
                        return shot.empty(x, y, z);
                    }
                };
                List<Ruin.Charge> c = List.of(new Ruin.Charge(o.getX() + 4, o.getY() + 1, o.getZ() + 5, kg[k], List.of()));
                Ruin r = Ruin.of(land, Ruin.built(land, c, new int[]{o.getX() - 30, o.getY(), o.getZ() - 30, o.getX() + 46, o.getY() + 30, o.getZ() + 40}), c);
                long s = System.nanoTime();
                int n = 0;
                for (int i = 0; i < r.events(); i++) n += r.work(i).gone().size();
                Base.LOG.info("RUIN door, {} {} kg: {} blocks; looked at in {} ms, worked in {} ms", h == 0 ? "wood" : "brick", kg[k], n, (s - t) / 1000000, (System.nanoTime() - s) / 1000000);
                if (n != lost[h][k]) wrong.add((h == 0 ? "wood " : "brick ") + kg[k] + " kg: " + n + " for " + lost[h][k]);
            }
        }
        test.assertTrue(wrong.isEmpty(), String.join(", ", wrong));
        test.succeed();
    }

    private static void switched(GameTestHelper test) {
        boolean was = Bursts.on;
        Bursts.on = true;
        Own.after(test, () -> Bursts.on = was);
    }
}
