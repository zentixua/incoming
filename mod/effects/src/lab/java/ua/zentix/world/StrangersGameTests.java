package ua.zentix.world;

import anna.HeavyRailMod;
import anna.HeavyRailMod.HeavyRailGame;
import anna.HeavyRailMod.Wagon;
import clara.OldHandsMod;
import clara.OldHandsMod.OldHandsGame;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.DoubleFunction;
import java.util.function.DoublePredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.laws.v1.Place;

/**
 * Mods written by authors who knew the language and nothing of us (docs/design/laws/laws-strangers.md on claude/laws-lead), in a real world. Each stands here as its author left it, under a package of its author's name; but {@code hear}
 * is {@code told} since. What each was asked is from its author's own expectations.
 */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class StrangersGameTests {
    /** Along x; the train itself is a number here, for the mod leaves carrying wagons to the game. */
    private static final class Line implements HeavyRailGame {
        private final DoubleFunction<Place> rail;
        private final DoublePredicate meets;
        private final java.util.function.Supplier<Obstacle> what;
        double at, speed, before;

        /** @param meets whether the front, so many metres along, touches it */
        Line(DoubleFunction<Place> rail, DoublePredicate meets, java.util.function.Supplier<Obstacle> what) {
            this.rail = rail;
            this.meets = meets;
            this.what = what;
        }

        @Override
        public Place rail(UUID line, double metres) {
            return rail.apply(metres);
        }

        @Override
        public void move(UUID wagon, Place to, double[] direction, double v) {
            at = to.x();
            speed = v;
        }

        @Override
        public Obstacle touching(UUID wagon, boolean front) {
            if (meets.test(at + 5.5)) return what.get();
            before = Math.max(before, speed);
            return null;
        }

        @Override
        public boolean raining(Place at) {
            return false;
        }

        @Override
        public List<Ear> ears(UUID line) {
            return List.of();
        }

        @Override
        public void derail(UUID wagon, double[] velocity, double roll) {}

        @Override
        public void clatter(Place at, double loudness) {}

        @Override
        public void wheelSpin(UUID wagon, boolean on) {}

        @Override
        public void railSong(UUID player, double loudness) {}

        @Override
        public void brakeSqueal(UUID wagon, double loudness) {}

        @Override
        public void swing(Place window) {}
    }

    /** An engine of 80 t that has had 45 m to gather speed. */
    private static void go(GameTestHelper t, Line line, double from) {
        HeavyRailMod mod = new HeavyRailMod(LawsOf.level(t.getLevel()), line);
        UUID train = new UUID(42, 72);
        mod.form(train, new UUID(42, 73), from, List.of(new Wagon(new UUID(42, 74), 10, 80_000, null, 0, true)), new UUID(42, 75));
        mod.drive(train, 1);
        t.onEachTick(mod::tick);
    }

    /** Anna's heavy train: a wall of planks on the line is broken and the train goes on. */
    @GameTest(template = "pad", batch = "stranger_wall", timeoutTicks = 60000)
    public static void annasTrainBreaksTheWallOnTheLine(GameTestHelper t) {
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(4, 2, 2), new BlockPos(4, 4, 6))) t.setBlock(p, Blocks.OAK_PLANKS);
        BlockPos wall = new BlockPos(4, 2, 4);
        double x = t.absolutePos(wall).getX();
        Vec3 on = Vec3.atCenterOf(t.absolutePos(wall));
        Line line = new Line(m -> LawsOf.spot(t.getLevel(), new Vec3(m, on.y, on.z)), front -> front >= x && !t.getBlockState(wall).isAir(), () -> new HeavyRailGame.Obstacle(LawsOf.spot(t.getLevel(), on), Double.POSITIVE_INFINITY, new double[3]));
        go(t, line, x - 50);
        t.succeedWhen(() -> {
            t.assertTrue(line.at > x + 30, "the train is at " + (line.at - x) + " of the wall, with " + line.speed + " m/s");
            Base.LOG.info("STRANGER Anna's train: {} m/s into the wall, {} after it", line.before, line.speed);
            t.assertBlockPresent(Blocks.AIR, wall);
            t.assertTrue(!LawsOf.level(t.getLevel()).why(LawsOf.spot(t.getLevel(), t.absolutePos(wall))).isEmpty(), "nobody knows why the wall broke");
        });
    }

    /** And a cow on the line is thrown more than three metres. */
    @GameTest(template = "pad", batch = "stranger_cow", timeoutTicks = 60000)
    public static void annasTrainThrowsTheCow(GameTestHelper t) {
        var cow = t.spawnWithNoFreeWill(EntityType.COW, new BlockPos(1, 2, 4));
        Vec3 stood = cow.position();
        Line line = new Line(m -> LawsOf.spot(t.getLevel(), new Vec3(m, stood.y + .5, stood.z)), front -> Math.abs(front - cow.getX()) < 1,
                () -> new HeavyRailGame.Obstacle(LawsOf.spot(t.getLevel(), cow.position().add(0, .1, 0)), 100, new double[] {cow.getDeltaMovement().x * 20, cow.getDeltaMovement().y * 20, cow.getDeltaMovement().z * 20}));
        go(t, line, stood.x - 50);
        t.succeedWhen(() -> {
            t.assertTrue(cow.getX() > stood.x + 3, "the cow is " + (cow.getX() - stood.x) + " m on, the train at " + (line.at - stood.x));
            Base.LOG.info("STRANGER Anna's train: a cow thrown {} m at {} m/s", cow.getX() - stood.x, line.before);
        });
    }

    /** What Clara's mod needs of the game; looks are not shown here. */
    private record Hall(ServerLevel level) implements OldHandsGame {
        private BlockPos at(int x, int y, int z) {
            return new BlockPos(x, y, z);
        }

        @Override
        public Shape shape(String world, int x, int y, int z) {
            return level.getBlockState(at(x, y, z)).isAir() ? Shape.AIR : Shape.FULL;
        }

        @Override
        public boolean openSky(String world, int x, int y, int z) {
            return level.canSeeSky(at(x, y, z));
        }

        @Override
        public void look(String world, int x, int y, int z, Look look, int stage, String substance) {}

        @Override
        public Object snapshot(String world, int x, int y, int z) {
            return level.getBlockState(at(x, y, z));
        }

        @Override
        public void restore(String world, int x, int y, int z, Object snapshot) {
            level.setBlockAndUpdate(at(x, y, z), (BlockState) snapshot);
        }

        @Override
        public void show(UUID player, String text) {}
    }

    /**
     * Clara's tool that ages a build: a hall of stone with beams and a floor of planks on them, three hundred years on. A beam comes down and over nine tenths of the stone stands; in the corner that is cared for nothing differs; after
     * the undo all is as before, and nothing falls for ten seconds.
     */
    @GameTest(template = "pad", batch = "stranger_years", timeoutTicks = 60000)
    public static void clarasYearsBringTheBeamsDown(GameTestHelper t) {
        // clear of the barriers, which would hold the floor
        Map<BlockPos, BlockState> was = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(0, 2, 0), new BlockPos(6, 6, 6))) {
            boolean edge = p.getX() == 0 || p.getX() == 6 || p.getZ() == 0 || p.getZ() == 6;
            Block b = edge && p.getY() < 6 ? Blocks.STONE_BRICKS : p.getY() == 4 && p.getX() % 2 == 1 ? Blocks.OAK_LOG : p.getY() == 5 ? Blocks.OAK_PLANKS : Blocks.AIR;
            t.setBlock(p, b);
            was.put(p.immutable(), b.defaultBlockState());
        }
        LevelLaws of = WorldLaws.of(t.getLevel());
        OldHandsMod mod = new OldHandsMod(LawsOf.level(t.getLevel()), new Hall(t.getLevel()));
        UUID player = new UUID(42, 41);
        String world = LawsOf.name(t.getLevel());
        BlockPos middle = t.absolutePos(new BlockPos(3, 4, 3)), a = t.absolutePos(new BlockPos(5, 2, 5)), b = t.absolutePos(new BlockPos(6, 6, 6));
        mod.care(player, world, a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ());
        mod.paint(player, world, middle.getX(), middle.getY(), middle.getZ(), 7);
        mod.dial(player, 300);
        boolean[] stop = {false}, undone = {false};
        long[] since = {0};
        t.onEachTick(() -> {
            // here ticks go by faster than the laws can work: the years wait for what falls
            if (!stop[0] && !of.goes()) mod.tick();
            else if (undone[0]) mod.tick();
        });
        t.succeedWhen(() -> {
            LineGameTests.over(t, of);
            if (!undone[0]) {
                t.assertTrue(t.getTick() > 1000, "the years go by");
                int logs = 0, stone = 0, cared = 0, all = 0;
                for (var e : was.entrySet()) {
                    BlockState now = t.getBlockState(e.getKey());
                    if (e.getValue().is(Blocks.OAK_LOG) && now.is(Blocks.OAK_LOG)) logs++;
                    if (e.getValue().is(Blocks.STONE_BRICKS)) all++;
                    if (e.getValue().is(Blocks.STONE_BRICKS) && now.is(Blocks.STONE_BRICKS)) stone++;
                    if (e.getKey().getX() >= 5 && e.getKey().getZ() >= 5 && now.getBlock() != e.getValue().getBlock()) cared++;
                }
                Base.LOG.info("STRANGER Clara's years: {} of 15 blocks of the beams up, {} of {} of the stone, {} of the corner differ", logs, stone, all, cared);
                t.assertTrue(logs < 15 && stone > .9 * all && cared == 0, logs + " logs, " + stone + " of " + all + " stone, " + cared + " differ in the corner");
                mod.undo(player);
                undone[0] = true;
                since[0] = t.getTick();
                t.fail("it is undone now");
            }
            t.assertTrue(t.getTick() > since[0] + 230, "ten seconds after");
            int other = 0;
            for (var e : was.entrySet()) if (t.getBlockState(e.getKey()).getBlock() != e.getValue().getBlock()) other++;
            Base.LOG.info("STRANGER Clara's undo: {} blocks differ", other);
            t.assertTrue(other == 0, other + " blocks are not as before");
        });
    }
}
