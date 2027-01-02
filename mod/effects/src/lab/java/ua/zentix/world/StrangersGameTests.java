package ua.zentix.world;

import anna.HeavyRailMod;
import anna.HeavyRailMod.HeavyRailGame;
import anna.HeavyRailMod.Wagon;
import java.util.List;
import java.util.UUID;
import java.util.function.DoubleFunction;
import java.util.function.DoublePredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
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
    @GameTest(template = "pad", batch = "stranger_wall", timeoutTicks = 2400)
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
    @GameTest(template = "pad", batch = "stranger_cow", timeoutTicks = 1200)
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
}
