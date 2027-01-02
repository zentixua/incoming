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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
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
import ua.zentix.destruction.law.Blown;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Ruin;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.world.WorldLaws;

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

    /** All of them in one tick: what the law names of each by itself has gone; what falling pieces have broken besides, and how late all was, stands in the log. */
    @GameTest(template = "pad", batch = "ruin_core", timeoutTicks = 60000)
    public static void theEngineTakesWhatTheLawNames(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        switched(test);
        int n = SCENES.size();
        List<Map<BlockPos, BlockState>> was = new ArrayList<>();
        List<Set<BlockPos>> named = new ArrayList<>(), left = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            BlockPos o = land(test, 170 + i);
            SCENES.get(i).builds.accept((x, y, z, b) -> level.setBlock(o.offset(x, y, z), b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            Map<BlockPos, BlockState> m = new HashMap<>();
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-20, 0, -20), o.offset(40, 31, 34))) if (!level.getBlockState(p).isAir()) m.put(p.immutable(), level.getBlockState(p));
            was.add(m);
            left.add(new HashSet<>());
            named.add(new HashSet<>());
            Cells in = Destruction.cells(BlockWindow.shot(level, new BoundingBox(o.getX() - 70, o.getY() - 4, o.getZ() - 70, o.getX() + 90, o.getY() + 70, o.getZ() + 90)));
            Map<Stuff, Stuff> even = new HashMap<>();
            Ruin.Land land = new Ruin.Land() {
                @Override
                public Stuff at(int x, int y, int z) {
                    return even.computeIfAbsent(in.at(x, y, z), Stuff::even);
                }

                @Override
                public boolean empty(int x, int y, int z) {
                    return false;
                }
            };
            List<Ruin.Charge> c = new ArrayList<>();
            for (double[] q : SCENES.get(i).charges) c.add(new Ruin.Charge(o.getX() + (int) q[0], o.getY() + (int) q[1], o.getZ() + (int) q[2], q[3], List.of()));
            Ruin r = Ruin.of(land, Ruin.built(land, c, new int[]{o.getX() - 60, o.getY() - 3, o.getZ() - 60, o.getX() + 80, o.getY() + 40, o.getZ() + 80}, Set.of()), c);
            for (Ruin.Answer a : r.work()) for (Ruin.Gone g : a.gone()) named.get(i).add(new BlockPos(g.x(), g.y(), g.z()));
        }
        long[] began = {0}, last = new long[n];
        test.runAfterDelay(10, () -> {
            began[0] = System.nanoTime();
            for (int i = 0; i < n; i++) for (double[] c : SCENES.get(i).charges)
                Detonation.of(Vec3.atLowerCornerOf(land(test, 170 + i)).add(c[0] + .5, c[1] + .5, c[2] + .5), c[3], Cause.of(Base.id("lab_ruin"), null, null, WorldRules.ALL)).go(level);
        });
        test.onEachTick(() -> {
            for (int i = 0; i < n; i++) for (Map.Entry<BlockPos, BlockState> e : was.get(i).entrySet())
                if (level.getBlockState(e.getKey()) != e.getValue() && left.get(i).add(e.getKey()) && named.get(i).contains(e.getKey())) last[i] = System.nanoTime();
        });
        int[] still = {0};
        boolean[] said = {false};
        test.succeedWhen(() -> {
            boolean falls = began[0] == 0 || Blasts.ALL.bursts(level).busy();
            for (int i = 0; i < n; i++) falls |= Destruction.falls(level, land(test, 170 + i), 64);
            if (falls) still[0] = 0;
            test.assertTrue(++still[0] > 60, "still at work");
            List<String> wrong = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                Set<BlockPos> stands = new HashSet<>(named.get(i)), more = new HashSet<>(left.get(i));
                stands.removeAll(left.get(i));
                more.removeAll(named.get(i));
                String say = String.format(Locale.ROOT, "%s: %d named, %d of them stand, %d more have gone; the last named one after %.2f s", SCENES.get(i).name, named.get(i).size(), stands.size(), more.size(), last[i] == 0 ? 0 : (last[i] - began[0]) / 1e9);
                if (!said[0]) Base.LOG.info("CORE {}", say);
                // the law asked by itself works several houses at once and knows nothing of what the burst digs: a block may be a close thing
                if (stands.size() > 1 + named.get(i).size() / 30) wrong.add(say);
            }
            said[0] = true;
            test.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
        });
    }

    /**
     * Through the game's door the law takes what it takes when asked by itself: the house of its authors' own measures, one charge in its left room (docs/design/laws/foundation.md, section 6), block by block. There it stands at
     * the world's middle with nothing round it but ground.
     */
    @GameTest(template = "pad", batch = "ruin_door", timeoutTicks = 60000)
    public static void lawSaysTheSameThroughTheDoor(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        double[] kg = {1, 4, 8, 19};
        List<String> wrong = new ArrayList<>();
        for (int h = 0; h < 2; h++) {
            BlockPos o = land(test, 120 + h);
            boolean brick = h == 1;
            List<int[]> blocks = new ArrayList<>();
            home(brick, (x, y, z, b) -> {
                level.setBlock(o.offset(x, y, z), b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                if (b != Blocks.AIR) blocks.add(new int[]{x, y, z});
            });
            BlockWindow shot = BlockWindow.shot(level, new BoundingBox(o.getX() - 64, o.getY() - 4, o.getZ() - 64, o.getX() + 80, o.getY() + 64, o.getZ() + 74));
            Cells in = Destruction.cells(shot);
            Map<Stuff, Stuff> even = new HashMap<>();
            Cells alone = (x, y, z) -> even.computeIfAbsent(in.at(x + o.getX(), y + o.getY(), z + o.getZ()), Stuff::even);
            Ruin.Land land = new Ruin.Land() {
                @Override
                public Stuff at(int x, int y, int z) {
                    return even.computeIfAbsent(in.at(x, y, z), Stuff::even);
                }

                @Override
                public boolean empty(int x, int y, int z) {
                    return shot.empty(x, y, z);
                }
            };
            for (double w : kg) {
                Set<BlockPos> itself = new HashSet<>(), door = new HashSet<>();
                for (Blown.Gone g : Blown.burst(alone, blocks, 4, 1, 5, w)) itself.add(new BlockPos(g.x(), g.y(), g.z()));
                List<Ruin.Charge> c = List.of(new Ruin.Charge(o.getX() + 4, o.getY() + 1, o.getZ() + 5, w, List.of()));
                Ruin r = Ruin.of(land, Ruin.built(land, c, new int[]{o.getX() - 30, o.getY(), o.getZ() - 30, o.getX() + 46, o.getY() + 30, o.getZ() + 40}, Set.of()), c);
                long s = System.nanoTime();
                for (Ruin.Answer a : r.work()) for (Ruin.Gone g : a.gone()) door.add(new BlockPos(g.x(), g.y(), g.z()).subtract(o));
                Base.LOG.info("RUIN door, {} {} kg: {} blocks, by itself {}; {} ms", brick ? "brick" : "wood", w, door.size(), itself.size(), (System.nanoTime() - s) / 1000000);
                if (itself.isEmpty() || !door.equals(itself)) wrong.add((brick ? "brick " : "wood ") + w + " kg: " + door.size() + " for " + itself.size());
            }
        }
        test.assertTrue(wrong.isEmpty(), String.join(", ", wrong));
        test.succeed();
    }

    /** Two storeys, 17 by 11, two rooms a floor: 854 blocks. */
    private static void home(boolean brick, Put put) {
        Block w = brick ? Blocks.BRICKS : Blocks.OAK_PLANKS, post = brick ? Blocks.BRICKS : Blocks.OAK_LOG, floor = brick ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.OAK_PLANKS;
        for (int s = 0; s < 2; s++) for (int x = 0; x <= 16; x++) for (int z = 0; z <= 10; z++) {
            int y = 5 * s;
            boolean side = x == 0 || x == 16 || z == 0 || z == 10, corner = (x == 0 || x == 8 || x == 16) && (z == 0 || z == 10);
            for (int k = 0; k < 4; k++) {
                boolean pane = k == 2 && (z % 10 == 0 && (x == 3 || x == 5 || x == 11 || x == 13) || x % 16 == 0 && (z == 3 || z == 7)), door = s == 0 && x == 4 && z == 0 && k < 2;
                put.at(x, y + k, z, door ? Blocks.AIR : pane ? Blocks.GLASS : corner ? post : side || x == 8 && !(z == 5 && k < 2) ? w : Blocks.AIR);
            }
            put.at(x, y + 4, z, s == 0 && x == 14 && (z == 8 || z == 9) ? Blocks.AIR : floor);
        }
    }

    /**
     * A hundred charges of 1 to 19 kg in one tick over a village of sixty houses round a player, six in ten of them in rooms: how late the blocks near the player and all others are, and what the longest tick is. In the log; what is
     * asked here is that it comes to its end.
     */
    @GameTest(template = "pad", batch = "ruin_hundred", timeoutTicks = 60000)
    public static void hundredBurstsInAVillage(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        switched(test);
        Own.paced(test);
        int wide = 8, deep = 8, step = 20;
        BlockPos o = new BlockPos(-20_000, 0, 20_000);
        Own.hold(test, (o.getX() >> 4) - 6, (o.getZ() >> 4) - 6, (o.getX() + wide * step >> 4) + 6, (o.getZ() + deep * step >> 4) + 6);
        for (int x = -96; x <= wide * step + 96; x += 16) for (int z = -96; z <= deep * step + 96; z += 16) level.getChunk(o.getX() + x >> 4, o.getZ() + z >> 4);
        Put put = (x, y, z, b) -> level.setBlock(o.offset(x, y, z), b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        put.box(-10, -3, -10, wide * step + 10, -1, deep * step + 10, Blocks.DIRT);
        Block[][] of = {{Blocks.OAK_PLANKS, Blocks.OAK_PLANKS}, {Blocks.BRICKS, Blocks.SMOOTH_STONE}, {Blocks.STONE_BRICKS, Blocks.OAK_PLANKS}};
        for (int i = 0; i < wide; i++) for (int k = 0; k < deep; k++) if ((i != 4 || k != 4)) {
            Block[] b = of[(i * 7 + k * 3) % 3];
            put.house(i * step, 0, k * step, 10, 8, 2, b[0], b[1]);
        }
        var player = City.player(level, o.offset(4 * step + 5, 0, 4 * step + 4), 9);
        Own.after(test, () -> level.getServer().getPlayerList().remove(player));
        java.util.Random dice = new java.util.Random(5);
        long[] most = {0}, began = {0};
        int[] still = {0};
        boolean[] fired = {false};
        List<double[]> late = new ArrayList<>();
        Set<BlockPos> village = new HashSet<>();
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(wide * step, 8, deep * step))) if (!level.getBlockState(p).isAir()) village.add(p.immutable());
        Own.watch(test, (l, places) -> {
            // each of the village's own blocks once, as it goes
            for (BlockPos p : places) if (began[0] != 0 && p.getY() >= 0 && village.remove(p)) late.add(new double[]{Math.sqrt(p.distToCenterSqr(player.position())), (System.nanoTime() - began[0]) / 1e9});
        });
        test.runAfterDelay(60, () -> {
            began[0] = System.nanoTime();
            fired[0] = true;
            for (int n = 0; n < 100; n++) {
                int i = dice.nextInt(wide), k = dice.nextInt(deep);
                boolean in = n % 10 < 6;
                BlockPos at = o.offset(i * step + (in ? 1 + dice.nextInt(9) : 12 + dice.nextInt(7)), in ? 4 * dice.nextInt(2) : 0, k * step + (in ? 1 + dice.nextInt(7) : dice.nextInt(18)));
                Detonation.of(Vec3.atBottomCenterOf(at).add(0, .5, 0), Math.pow(19, dice.nextDouble()), Cause.of(Base.id("lab_ruin"), null, null, WorldRules.ALL)).go(level);
            }
        });
        test.onEachTick(() -> {
            City.unread();
            if (test.getTick() > 61) most[0] = Math.max(most[0], level.getServer().getTickTimesNanos()[(level.getServer().getTickCount() - 1) % 100]);
        });
        test.succeedWhen(() -> {
            if (!fired[0] || late.isEmpty() || Blasts.ALL.bursts(level).busy() || Destruction.falls(level, o.offset(80, 0, 80), 250)) still[0] = 0;
            test.assertTrue(++still[0] > 20, "still at work");
            Base.LOG.info("RUIN hundred: near the player {}; all {}; the longest tick {} ms", after(late.stream().filter(l -> l[0] <= 64).toList()), after(late), most[0] / 1_000_000);
        });
    }

    /**
     * Charges of a block of TNT beside a brick house, one a tick, or as many a tick as all go off in ten seconds: how late the last block goes, and the longest tick. In the log; what is asked here is that it comes to its end. {@code LAB_HEAP="5000 old"}: how many, and by
     * today's way; only when asked for by that.
     */
    @GameTest(template = "pad", batch = "ruin_heap", timeoutTicks = 60000)
    public static void heapBesideAHouse(GameTestHelper test) {
        String said = System.getenv("LAB_HEAP");
        String[] ask = said == null ? new String[]{"60"} : said.split(" ");
        ServerLevel level = test.getLevel();
        switched(test);
        if (ask.length > 1) Bursts.on = ask[1].equals("new");
        Own.paced(test);
        int many = Integer.parseInt(ask[0]), side = (int) Math.ceil(Math.cbrt(many)), ticks = Math.min(many, 200);
        BlockPos o = new BlockPos(-24_000, 0, 24_000);
        Own.hold(test, (o.getX() >> 4) - 6, (o.getZ() >> 4) - 6, (o.getX() >> 4) + 8, (o.getZ() >> 4) + 8);
        for (int x = -6; x <= 8; x++) for (int z = -6; z <= 8; z++) level.getChunk((o.getX() >> 4) + x, (o.getZ() >> 4) + z);
        Put put = (x, y, z, b) -> level.setBlock(o.offset(x, y, z), b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        put.box(-60, -3, -60, 80, -1, 80, Blocks.STONE);
        put.house(0, 0, 0, 10, 8, 2, Blocks.BRICKS, Blocks.OAK_PLANKS);
        Set<BlockPos> house = new HashSet<>();
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(12, 8, 10))) if (!level.getBlockState(p).isAir()) house.add(p.immutable());
        int all = house.size();
        long[] began = {0}, ended = {0}, most = {0}, last = {0};
        double[] spent = {0};
        int[] still = {0};
        Own.watch(test, (l, places) -> {
            for (BlockPos p : places) if (began[0] != 0 && house.remove(p)) last[0] = System.nanoTime();
        });
        for (int t = 0; t < ticks; t++) {
            int tick = t;
            test.runAfterDelay(60 + t, () -> {
                if (tick == 0) began[0] = System.nanoTime();
                for (int i = (int) ((long) tick * many / ticks); i < (long) (tick + 1) * many / ticks; i++)
                    Detonation.of(Vec3.atBottomCenterOf(o.offset(14 + i % side, i / side / side, i / side % side)).add(0, .5, 0), 19, Cause.of(Base.id("lab_ruin"), null, null, WorldRules.ALL)).go(level);
                if (tick == ticks - 1) ended[0] = System.nanoTime();
            });
        }
        test.onEachTick(() -> {
            if (test.getTick() <= 61) return;
            long took = level.getServer().getTickTimesNanos()[(level.getServer().getTickCount() - 1) % 100];
            most[0] = Math.max(most[0], took);
            spent[0] += took / 1e9;
            if (test.getTick() % 100 == 0) Base.LOG.info("RUIN heap: {} ticks, {} of {} blocks left, {} ticks behind", test.getTick() - 60, house.size(), all, WorldLaws.behind(level));
        });
        test.succeedWhen(() -> {
            if (ended[0] == 0 || Blasts.ALL.bursts(level).busy() || WorldLaws.goes(level) || Destruction.falls(level, o.offset(5, 0, 5), 60)) still[0] = 0;
            test.assertTrue(++still[0] > 20, "still at work");
            Base.LOG.info("RUIN heap of {}, {}: {} of {} blocks gone, the last {} s after the last charge; over {} s after it; the longest tick {} ms, all ticks {} s", many, Bursts.on ? "new" : "old", all - house.size(), all, String.format(Locale.ROOT, "%.1f", (last[0] - ended[0]) / 1e9),
                String.format(Locale.ROOT, "%.1f", (System.nanoTime() - ended[0]) / 1e9 - 1), most[0] / 1_000_000, String.format(Locale.ROOT, "%.1f", spent[0]));
        });
    }

    /** A chain, a charge a tick along a street: how late its last block is, and that its account closes. In the log: how often the law had to work. */
    @GameTest(template = "pad", batch = "ruin_chain", timeoutTicks = 60000)
    public static void chainComesToItsEnd(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        switched(test);
        Own.paced(test);
        long[] worked = {0}, last = {0}, began = {0};
        BlockPos o = land(test, 150);
        Put put = (x, y, z, b) -> level.setBlock(o.offset(x, y, z), b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        put.house(0, 0, 0, 10, 8, 2, Blocks.BRICKS, Blocks.OAK_PLANKS);
        put.house(16, 0, 0, 10, 8, 2, Blocks.OAK_PLANKS, Blocks.OAK_PLANKS);
        Map<BlockPos, BlockState> was = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(26, 8, 8))) if (!level.getBlockState(p).isAir()) was.put(p.immutable(), level.getBlockState(p));
        Set<BlockPos> left = new HashSet<>();
        test.onEachTick(() -> was.forEach((p, s) -> {
            if (level.getBlockState(p) != s && left.add(p)) last[0] = test.getTick();
        }));
        boolean[] fired = {false};
        for (int i = 0; i < 24; i++) {
            int k = i;
            test.runAfterDelay(20 + i, () -> {
                if (k == 0) worked[0] = WorldLaws.worked()[0];
                if (k == 0) began[0] = System.nanoTime();
                fired[0] = true;
                Detonation.of(Vec3.atBottomCenterOf(o.offset(1 + k, 0, -3)).add(0, .5, 0), 4, Cause.of(Base.id("lab_ruin"), null, null, WorldRules.ALL)).go(level);
            });
        }
        int[] still = {0};
        test.succeedWhen(() -> {
            if (!fired[0] || test.getTick() < 50 || Blasts.ALL.bursts(level).busy() || Destruction.falls(level, o, 64)) still[0] = 0;
            test.assertTrue(++still[0] > 40, "still at work");
            if (still[0] == 41) Base.LOG.info("RUIN chain: {} of {} blocks gone, the last {} ticks after the last charge; the law worked {} times; over {} s after the first", left.size(), was.size(), last[0] - 43, WorldLaws.worked()[0] - worked[0], (System.nanoTime() - began[0]) / 1e9);
            test.assertTrue(left.size() > 20, left.size() + " gone");
        });
    }

    /**
     * The game's own bursts, known by their fuse: TNT lit on the floor of a house and a creeper that swells in one are asked ahead, and the blocks go as the fuse ends. A house that somebody changes meanwhile is asked anew, and
     * goes by what it is at the burst; so does TNT that has other TNT beside it, a heap.
     */
    @GameTest(template = "pad", batch = "ruin_fuses", timeoutTicks = 60000)
    public static void fusesAreAskedAhead(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        switched(test);
        Own.paced(test);
        boolean ours = BlastGameTests.on;
        BlastGameTests.on = true;
        Own.after(test, () -> BlastGameTests.on = ours);
        String[] name = {"tnt", "creeper", "tnt, the house changed", "a heap of four"};
        BlockPos[] o = new BlockPos[name.length];
        List<Map<BlockPos, BlockState>> was = new ArrayList<>();
        for (int i = 0; i < o.length; i++) {
            o[i] = land(test, 130 + i);
            BlockPos at = o[i];
            Put put = (x, y, z, b) -> level.setBlock(at.offset(x, y, z), b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            put.house(0, 0, 0, 10, 8, 2, Blocks.BRICKS, Blocks.OAK_PLANKS);
            if (i == 3) put.box(4, 0, 3, 5, 0, 4, Blocks.TNT);
            if (i == 3) put.at(4, 0, 3, Blocks.AIR);
            Map<BlockPos, BlockState> m = new HashMap<>();
            for (BlockPos p : BlockPos.betweenClosed(at, at.offset(10, 8, 8))) if (!level.getBlockState(p).isAir()) m.put(p.immutable(), level.getBlockState(p));
            was.add(m);
        }
        Entity[] charge = new Entity[o.length];
        test.runAfterDelay(20, () -> {
            for (int i = 0; i < o.length; i++) {
                if (i == 1) {
                    Creeper c = new Creeper(EntityType.CREEPER, level);
                    c.setPos(Vec3.atBottomCenterOf(o[i].offset(4, 0, 3)));
                    c.setNoAi(true);
                    c.ignite();
                    level.addFreshEntity(charge[i] = c);
                } else {
                    PrimedTnt t = new PrimedTnt(level, o[i].getX() + 4.5, o[i].getY(), o[i].getZ() + 3.5, null);
                    t.setDeltaMovement(Vec3.ZERO);
                    level.addFreshEntity(charge[i] = t);
                }
            }
        });
        // while the fuse burns
        test.runAfterDelay(70, () -> {
            level.setBlockAndUpdate(o[2].offset(0, 1, 4), Blocks.AIR.defaultBlockState());
            was.get(2).remove(o[2].offset(0, 1, 4));
        });
        int[] still = {0};
        long[] off = new long[o.length];
        List<List<Double>> late = new ArrayList<>();
        for (int i = 0; i < o.length; i++) late.add(new ArrayList<>());
        List<Set<BlockPos>> left = new ArrayList<>();
        for (int i = 0; i < o.length; i++) left.add(new HashSet<>());
        test.onEachTick(() -> {
            for (int i = 0; i < o.length; i++) {
                if (charge[i] != null && charge[i].isRemoved() && off[i] == 0) off[i] = test.getTick();
                for (var e : was.get(i).entrySet()) if (level.getBlockState(e.getKey()) != e.getValue() && left.get(i).add(e.getKey())) late.get(i).add((double) (test.getTick() - off[i]));
            }
        });
        test.succeedWhen(() -> {
            boolean falls = false;
            for (BlockPos p : o) falls |= Destruction.falls(level, p, 64);
            for (long t : off) falls |= t == 0;
            if (falls || Blasts.ALL.bursts(level).busy()) still[0] = 0;
            test.assertTrue(++still[0] > 40, "still at work");
            List<String> wrong = new ArrayList<>();
            for (int i = 0; i < o.length; i++) {
                double[] l = late.get(i).stream().mapToDouble(d -> d).sorted().toArray();
                String say = l.length == 0 ? name[i] + ": nothing gone" : String.format(Locale.ROOT, "%s: %d gone, ticks after the burst: the first %.0f, half %.0f, the last %.0f", name[i], l.length, l[0], l[l.length / 2], l[l.length - 1]);
                if (still[0] == 41) Base.LOG.info("RUIN fuses: {}", say);
                if (l.length < 10 || i < 2 && l[0] > 7) wrong.add(say);
            }
            test.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
        });
    }

    /** Where nothing is built a burst is what it was: the same crater to the block. A tree that loses its trunk comes down with its crown, also beside a house. */
    @GameTest(template = "pad", batch = "ruin_open", timeoutTicks = 60000)
    public static void openLandIsAsItWas(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        boolean was = Bursts.on;
        Own.after(test, () -> Bursts.on = was);
        BlockPos[] o = new BlockPos[4];
        for (int i = 0; i < 4; i++) {
            BlockPos at = o[i] = land(test, 140 + i);
            Put put = (x, y, z, b) -> level.setBlock(at.offset(x, y, z), b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            if (i < 2) continue;
            put.box(0, 0, 0, 0, 4, 0, Blocks.OAK_LOG);
            put.box(-2, 3, -2, 2, 5, 2, Blocks.OAK_LEAVES);
            put.box(0, 3, 0, 0, 4, 0, Blocks.OAK_LOG);
            if (i == 3) put.house(14, 0, 0, 8, 6, 1, Blocks.BRICKS, Blocks.OAK_PLANKS);
        }
        List<Set<BlockPos>> dug = List.of(new HashSet<>(), new HashSet<>());
        // a block that falls back in the tick it left never shows as gone: the writer is asked. One place for both ways: today's ground is not as hard everywhere
        int[] way = {0};
        Own.watch(test, (l, places) -> {
            for (BlockPos p : places) if (p.getY() < 0 && p.distManhattan(o[0]) < 24) dug.get(way[0]).add(p.subtract(o[0]));
        });
        Runnable[] go = new Runnable[4];
        for (int i = 0; i < 4; i++) {
            BlockPos at = o[i];
            go[i] = () -> Detonation.of(Vec3.atBottomCenterOf(at.offset(1, 0, 0)).add(0, .1, 0), 19.2, Cause.of(Base.id("lab_ruin"), null, null, WorldRules.ALL)).go(level);
        }
        test.runAfterDelay(5, () -> {
            Bursts.on = false;
            go[0].run();
        });
        test.runAfterDelay(200, () -> {
            for (BlockPos p : BlockPos.betweenClosed(o[0].offset(-24, -3, -24), o[0].offset(24, 8, 24))) level.setBlock(p, (p.getY() < 0 ? Blocks.DIRT : Blocks.AIR).defaultBlockState(), 2);
            way[0] = 1;
            Bursts.on = true;
            for (int i : new int[]{0, 2, 3}) go[i].run();
        });
        // the engine works by the clock, and the ticks go by as fast as they can
        test.runAfterDelay(500, () -> test.succeedWhen(() -> {
            boolean falls = false;
            for (BlockPos p : o) falls |= Destruction.falls(level, p, 64);
            test.assertTrue(!falls && !Blasts.ALL.bursts(level).busy(), "still at work");
            Set<BlockPos> apart = new HashSet<>(dug.get(0));
            apart.removeAll(dug.get(1));
            dug.get(1).stream().filter(p -> !dug.get(0).contains(p)).forEach(apart::add);
            int crown = 0;
            for (int i = 2; i < 4; i++) for (BlockPos p : BlockPos.betweenClosed(o[i].offset(-2, 3, -2), o[i].offset(2, 5, 2))) if (!level.getBlockState(p).isAir()) crown++;
            Base.LOG.info("RUIN open land: {} blocks dug in today's way, {} otherwise by the new; of two crowns {} blocks still hang", dug.get(0).size(), apart.size(), crown);
            test.assertTrue(dug.get(0).size() > 3 && apart.isEmpty() && crown == 0, dug + " dug, " + crown + " of the crowns hang");
        }));
    }

    /** A house is no one with its lawn and the hedge behind it; a fence at its lowest corner is its own and is answered once; a charge in a block on its floor lights by the game's rule. */
    @GameTest(template = "pad", batch = "ruin_lawn", timeoutTicks = 60000)
    public static void aHouseOnItsLawn(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        switched(test);
        BlockPos o = land(test, 165);
        Put put = (x, y, z, b) -> level.setBlock(o.offset(x, y, z), b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        put.house(0, 0, 0, 10, 8, 1, Blocks.OAK_PLANKS, Blocks.OAK_PLANKS);
        for (int x = -12; x <= 30; x++) for (int z = -12; z <= 24; z++) if (level.getBlockState(o.offset(x, 0, z)).isAir() && (x < 0 || x > 10 || z < 0 || z > 8)) put.at(x, 0, z, Blocks.SHORT_GRASS);
        put.box(11, 0, 0, 38, 3, 3, Blocks.OAK_LEAVES);
        put.box(-3, 0, 0, -1, 0, 0, Blocks.OAK_FENCE);
        put.at(5, 0, 2, Blocks.TNT);
        int[] lit = {0};
        Own.listen(test, net.neoforged.neoforge.event.entity.EntityJoinLevelEvent.class, e -> {
            if (e.getEntity() instanceof PrimedTnt t && t.blockPosition().distManhattan(o) < 60) lit[0]++;
        });
        boolean[] off = {false};
        test.runAfterDelay(10, () -> Detonation.of(Vec3.atCenterOf(o.offset(2, 0, 2)), 8, Cause.of(Base.id("lab_ruin"), null, null, WorldRules.ALL)).go(level, a -> off[0] = true));
        int[] still = {0};
        test.succeedWhen(() -> {
            if (!off[0] || Blasts.ALL.bursts(level).busy() || Destruction.falls(level, o, 64)) still[0] = 0;
            test.assertTrue(++still[0] > 40, "still at work");
            int boards = 0, leaves = 0;
            for (BlockPos p : BlockPos.betweenClosed(o, o.offset(10, 3, 8))) if (level.getBlockState(p).is(Blocks.OAK_PLANKS)) boards++;
            for (BlockPos p : BlockPos.betweenClosed(o.offset(25, 0, 0), o.offset(38, 3, 3))) if (level.getBlockState(p).is(Blocks.OAK_LEAVES)) leaves++;
            test.assertTrue(boards < 120 && leaves == 224 && lit[0] == 1, boards + " boards left, " + leaves + " of 224 leaves far off, " + lit[0] + " charges lit");
            test.assertFalse(level.getBlockState(o.offset(-1, 0, 0)).is(Blocks.OAK_FENCE), "the fence at the corner stands");
        });
    }

    private static final Set<Integer> MADE = new HashSet<>();

    /** Flat land of its own, far from every other test's. */
    static BlockPos land(GameTestHelper test, int number) {
        BlockPos at = new BlockPos(-60_000 + 320 * number, 0, 60_000);
        if (!MADE.add(number)) return at;
        Own.after(test, () -> MADE.remove(number));
        ServerLevel level = test.getLevel();
        int cx = at.getX() >> 4, cz = at.getZ() >> 4;
        Own.hold(test, cx - 7, cz - 7, cx + 9, cz + 9);
        for (int x = -7; x <= 9; x++) for (int z = -7; z <= 9; z++) level.getChunk(cx + x, cz + z);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-24, -3, -24), at.offset(40, -1, 34))) level.setBlock(p, Blocks.DIRT.defaultBlockState(), 2);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-24, 0, -24), at.offset(40, 31, 34))) if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        return at;
    }

    /** @param l how far from the player, and s after the burst */
    private static String after(List<double[]> l) {
        double[] s = l.stream().mapToDouble(d -> d[1]).sorted().toArray();
        return s.length == 0 ? "nothing lost" : String.format(Locale.ROOT, "%d blocks, after %.2f s in the middle, %.2f nine in ten, %.2f the last", s.length, s[s.length / 2], s[s.length * 9 / 10], s[s.length - 1]);
    }

    private static void switched(GameTestHelper test) {
        boolean was = Bursts.on;
        Bursts.on = true;
        Own.after(test, () -> Bursts.on = was);
    }
}
