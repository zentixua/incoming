package ua.zentix.world;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.laws.core.At;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;

/** The thinnest line through all of it: a charge is given, a whole house answers, the world is written, and it is over. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class LineGameTests {
    static final BlockPos CHEST = new BlockPos(3, 2, 3), CHARGE = new BlockPos(5, 2, 5);

    /** The stand-in for the burst has a front and no gas: it takes so much to break a wall of boards. */
    static final double KG = 200;

    /** Five by five inside, a roof over it, a chest with seven diamonds. */
    static int house(GameTestHelper t) {
        // what the test before has left on the next platform would be counted with this one's, and goes with that platform
        for (ItemEntity e : t.getLevel().getEntitiesOfClass(ItemEntity.class, around(t))) e.discard();
        for (BlockPos p : BlockPos.betweenClosed(t.absolutePos(new BlockPos(-100, -2, -100)), t.absolutePos(new BlockPos(110, 14, 110))))
            if (t.getLevel().hasChunk(p.getX() >> 4, p.getZ() >> 4) && t.getLevel().getBlockEntity(p) instanceof Container c) c.clearContent();
        int n = 0;
        for (int x = 2; x <= 8; x++) for (int z = 2; z <= 8; z++) for (int y = 2; y <= 5; y++)
            if (x == 2 || x == 8 || z == 2 || z == 8 || y == 5) {
                t.setBlock(new BlockPos(x, y, z), Blocks.OAK_PLANKS);
                n++;
            }
        t.setBlock(CHEST, Blocks.CHEST);
        ((Container) t.getBlockEntity(CHEST)).setItem(0, new ItemStack(Items.DIAMOND, 7));
        return n;
    }

    static Cause cause(WorldRules may) {
        return Cause.of(Base.id("test"), null, null, may);
    }

    /** A charge of TNT of one of our own causes, in so many ticks. */
    static Deed give(ServerLevel level, BlockPos at, double kg, Cause cause, int in) {
        return LawsOf.level(level).give(Gift.at(LawsOf.spot(level, at), 0, LawsOf.cause(level, cause)).put("tnt", kg), in / 20.);
    }

    private static AABB around(GameTestHelper t) {
        return new AABB(t.absolutePos(new BlockPos(5, 3, 5))).inflate(120, 30, 120);
    }

    /** In every chest and lying about. */
    static int diamonds(GameTestHelper t) {
        int n = 0;
        for (ItemEntity e : t.getLevel().getEntitiesOfClass(ItemEntity.class, around(t))) if (e.getItem().is(Items.DIAMOND)) n += e.getItem().getCount();
        for (BlockPos p : BlockPos.betweenClosed(t.absolutePos(new BlockPos(-100, -2, -100)), t.absolutePos(new BlockPos(110, 14, 110))))
            if (t.getLevel().hasChunk(p.getX() >> 4, p.getZ() >> 4) && t.getLevel().getBlockEntity(p) instanceof Container c) n += c.countItem(Items.DIAMOND);
        return n;
    }

    static int boards(GameTestHelper t) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(2, 2, 2), new BlockPos(8, 5, 8))) if (t.getBlockState(p).is(Blocks.OAK_PLANKS)) n++;
        return n;
    }

    /** The workers have the time a tick of the game would leave them. */
    static void nap() {
        try {
            Thread.sleep(20);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Over, or not yet: here ticks go by as fast as they can, and the laws work beside them in a time of their own, so each tick that waits for them lasts as one of the game's may. */
    static void over(GameTestHelper t, LevelLaws laws) {
        if (!laws.goes()) return;
        nap();
        String doing = laws.doing();
        t.fail("still under way: " + doing.substring(0, Math.min(3000, doing.length())));
    }

    @GameTest(template = "pad", batch = "line_one", timeoutTicks = 60000)
    public static void oneChargeOneHouse(GameTestHelper t) {
        int stood = house(t), had = diamonds(t);
        LevelLaws laws = WorldLaws.of(t.getLevel());
        t.assertFalse(laws.goes(), "something is under way before anything was given");
        give(t.getLevel(), t.absolutePos(CHARGE), KG, cause(WorldRules.ALL), 0);
        long began = System.nanoTime();
        int[] far = {-1};
        t.succeedWhen(() -> {
            over(t, laws);
            // what flew further than the game has land in memory waits for it, and the engine rests meanwhile
            if (far[0] < 0) {
                Set<Long> owed = laws.engine.owed();
                far[0] = owed.size();
                Base.LOG.info("LINE one house: {} steps, {} in vain, {} ticks, {} ms, {} chunks far off are owed something", laws.engine.steps, laws.engine.vain, t.getTick(), (System.nanoTime() - began) / 1_000_000, far[0]);
                for (long c : owed) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) t.getLevel().setChunkForced(At.cx(c) + x, At.cz(c) + z, true);
            }
            t.assertTrue(laws.engine.idle(), "land is there and what is owed to it is not: " + laws.engine.owed().stream().limit(3).map(laws::waits).toList() + " goes " + laws.goes() + " " + laws.engine.doing().lines().findFirst().orElse(""));
            int left = boards(t), have = diamonds(t);
            Base.LOG.info("LINE one house: {} of {} boards left, {} diamonds, off {}", left, stood, have, List.of(Arrays.stream(laws.engine.audit()).boxed().toArray()));
            t.assertTrue(left < stood, "nothing broke");
            t.assertTrue(have == had, have + " diamonds of " + had);
            for (long off : laws.engine.audit()) t.assertTrue(off == 0, "the sum does not close");
        });
    }

    /** Glass that may not be broken stands, and where rubble may not stay what comes down lies there as things. */
    @GameTest(template = "pad", batch = "line_rules", timeoutTicks = 60000)
    public static void theWorldsRulesHold(GameTestHelper t) {
        int stood = house(t);
        BlockPos glass = new BlockPos(5, 3, 2);
        t.setBlock(glass, Blocks.GLASS);
        LevelLaws laws = WorldLaws.of(t.getLevel());
        Cause cause = cause(new WorldRules(true, false, true, false, true));
        int[] laid = {0};
        var ear = laws.voice.told("laid", n -> {
            if (n.cause().id().equals(cause.event())) laid[0]++;
        });
        give(t.getLevel(), t.absolutePos(CHARGE), KG, cause, 0);
        t.succeedWhen(() -> {
            over(t, laws);
            t.assertBlockPresent(Blocks.GLASS, glass);
            t.assertTrue(boards(t) < stood - 1, "nothing broke");
            t.assertTrue(laid[0] == 0, laid[0] + " boards were laid down as blocks");
            ear.close();
        });
    }

    /** What is the game's own stays so: sand that loses its floor falls by the game and is there once, water stays where a block in it goes, and none comes with a block that is laid down. */
    @GameTest(template = "pad", batch = "line_loose", timeoutTicks = 60000)
    public static void sandAndWater(GameTestHelper t) {
        int stood = house(t), sand = 0;
        for (int x = 3; x <= 7; x++) for (int z = 3; z <= 7; z++, sand++) t.setBlock(new BlockPos(x, 6, z), Blocks.SAND);
        BlockPos wet = new BlockPos(8, 2, 5);
        t.setBlock(wet, Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
        int all = sand;
        LevelLaws laws = WorldLaws.of(t.getLevel());
        give(t.getLevel(), t.absolutePos(CHARGE), KG, cause(WorldRules.ALL), 0);
        int[] still = {0};
        t.succeedWhen(() -> {
            over(t, laws);
            AABB near = around(t);
            t.assertTrue(t.getLevel().getEntitiesOfClass(FallingBlockEntity.class, near).isEmpty() && ++still[0] > 20, "sand is still falling");
            int lies = 0, springs = 0;
            for (ItemEntity e : t.getLevel().getEntitiesOfClass(ItemEntity.class, near)) if (e.getItem().is(Items.SAND)) lies += e.getItem().getCount();
            for (BlockPos p : BlockPos.betweenClosed(new BlockPos(-60, 1, -60), new BlockPos(70, 14, 70))) {
                if (!t.getLevel().hasChunk(t.absolutePos(p).getX() >> 4, t.absolutePos(p).getZ() >> 4)) continue;
                if (t.getBlockState(p).is(Blocks.SAND)) lies++;
                if (t.getBlockState(p).getFluidState().isSource()) springs++;
            }
            Base.LOG.info("LINE sand {} of {}, springs {}, {} of {} boards", lies, all, springs, boards(t), stood);
            t.assertFalse(t.getBlockState(wet).is(Blocks.OAK_STAIRS), "the stairs stand: nothing is tried here");
            // on the roof over the charge: a burst takes of what lies there what the game's own would
            t.assertTrue(lies <= all && lies > all / 2, "sand " + lies + " of " + all);
            t.assertTrue(springs == 1 && t.getBlockState(wet).getFluidState().isSource(), springs + " springs");
            for (long off : laws.engine.audit()) t.assertTrue(off == 0, "the sum does not close");
        });
    }

    /** TNT in a wall lights by the game's own rule when the wall goes, and its burst is one more. */
    @GameTest(template = "pad", batch = "line_lit", timeoutTicks = 60000)
    public static void dynamiteInAWallIsLit(GameTestHelper t) {
        // whoever lights it is the blast part, and today's way knows nothing of what the engine is given
        if (!ua.zentix.blast.run.Bursts.on) {
            t.succeed();
            return;
        }
        house(t);
        BlockPos tnt = new BlockPos(8, 2, 5);
        t.setBlock(tnt, Blocks.TNT);
        LevelLaws laws = WorldLaws.of(t.getLevel());
        boolean[] lit = {false};
        t.onEachTick(() -> lit[0] |= !t.getLevel().getEntitiesOfClass(PrimedTnt.class, around(t)).isEmpty());
        give(t.getLevel(), t.absolutePos(CHARGE), KG, cause(WorldRules.ALL), 0);
        t.succeedWhen(() -> {
            over(t, laws);
            t.assertFalse(t.getBlockState(tnt).is(Blocks.TNT), "TNT stands");
            t.assertTrue(lit[0], "it was never lit");
            t.assertTrue(t.getLevel().getEntitiesOfClass(PrimedTnt.class, around(t)).isEmpty(), "the fuse burns");
        });
    }

    /** A burst said ahead and called off has never been; said again in the same name it comes when it is said to. */
    @GameTest(template = "pad", batch = "line_off", timeoutTicks = 60000)
    public static void whatIsCalledOffHasNeverBeen(GameTestHelper t) {
        int stood = house(t);
        LevelLaws laws = WorldLaws.of(t.getLevel());
        Cause cause = cause(WorldRules.ALL);
        Deed said = give(t.getLevel(), t.absolutePos(CHARGE), KG, cause, 60);
        t.runAfterDelay(30, said::end);
        t.runAfterDelay(100, () -> {
            t.assertTrue(boards(t) == stood && !laws.goes(), "it went off, or is waited for");
            give(t.getLevel(), t.absolutePos(CHARGE), KG, cause, 5);
        });
        t.runAfterDelay(101, () -> t.succeedWhen(() -> {
            over(t, laws);
            t.assertTrue(boards(t) < stood, "nothing broke");
        }));
    }

    /** While the laws are late a player empties the chest and mends the wall: he has what he took, the mended place is his and stands, and nothing is there twice. */
    @GameTest(template = "pad", batch = "line_meddled", timeoutTicks = 60000)
    public static void whatAPlayerDoesMeanwhileIsHis(GameTestHelper t) {
        house(t);
        int had = diamonds(t);
        LevelLaws laws = WorldLaws.of(t.getLevel());
        give(t.getLevel(), t.absolutePos(CHARGE), KG, cause(WorldRules.ALL), 0);
        BlockPos wall = new BlockPos(5, 3, 2);
        int[] took = {0};
        t.runAfterDelay(4, () -> {
            t.assertTrue(laws.engine.behind() > 2 && t.getBlockState(wall).is(Blocks.OAK_PLANKS), "the laws are not late: nothing is tried here");
            took[0] = ((Container) t.getBlockEntity(CHEST)).removeItem(0, 3).getCount();
            t.setBlock(wall, Blocks.STONE_BRICKS);
            t.setBlock(wall.above(), Blocks.AIR);
        });
        t.succeedWhen(() -> {
            t.assertTrue(took[0] == 3, "nobody has come yet");
            over(t, laws);
            t.assertTrue(t.getBlockState(wall).is(Blocks.STONE_BRICKS), "the mended place is " + t.getBlockState(wall));
            t.assertTrue(diamonds(t) == had - 3, diamonds(t) + " diamonds of " + (had - 3));
            for (long off : laws.engine.audit()) t.assertTrue(off == 0, "the sum does not close");
        });
    }

    /** Who may not break blocks breaks none, and nobody is asked twice. */
    @GameTest(template = "pad", batch = "line_kept", timeoutTicks = 60000)
    public static void whatTheWorldKeepsStands(GameTestHelper t) {
        int stood = house(t), had = diamonds(t);
        LevelLaws laws = WorldLaws.of(t.getLevel());
        give(t.getLevel(), t.absolutePos(CHARGE), KG, cause(new WorldRules(false, true, true, true, true)), 0);
        t.succeedWhen(() -> {
            over(t, laws);
            t.assertTrue(boards(t) == stood && diamonds(t) == had, boards(t) + " of " + stood + " boards left");
        });
    }

    /** What was done to land that has left memory since is remembered until its save is sure, and no longer: else the engine would keep a copy of every place where anything ever happened. */
    @GameTest(template = "pad", batch = "line_away", timeoutTicks = 60000)
    public static void landThatWentAwayIsLetGo(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        LevelLaws laws = WorldLaws.of(level);
        BlockPos o = t.absolutePos(new BlockPos(1500, 2, 5));
        long at = At.chunk(o.getX() >> 4, o.getZ() >> 4);
        Cut.house(level, o);
        int[] step = {0, 0};
        t.succeedWhen(() -> {
            if (step[0] == 0) {
                give(level, o.offset(3, 0, 3), KG, cause(WorldRules.ALL), 0);
                step[0]++;
            }
            over(t, laws);
            if (step[0] == 1) {
                t.assertTrue(laws.journal.unsaved.concerns(at), "nothing is remembered of it");
                for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.setChunkForced(At.cx(at) + x, At.cz(at) + z, false);
                step[0]++;
            }
            t.assertTrue(level.getChunkSource().getChunkNow(At.cx(at), At.cz(at)) == null, "it is still there");
            // not each tick: to be sure of the disk goes before what is to be written to it
            if (step[1]++ % 50 == 0) level.save(null, false, false);
            // where something has still to come down all is remembered until it has
            Set<Long> owed = laws.engine.owed();
            List<Long> left = laws.journal.unsaved.chunks().stream().filter(c -> !owed.contains(c) && Math.abs(At.cx(c) - At.cx(at)) < 20 && Math.abs(At.cz(c) - At.cz(at)) < 20).toList();
            t.assertTrue(left.isEmpty(), left.size() + " chunks that are saved and gone are still remembered: " + left.stream().limit(3).map(laws::waits).toList());
        });
    }

    /** Which copy of a chunk is on the disk is known for as long as it may be asked: for one that came back, one where nothing lies and the game reads no second time, and one at the edge that is read and not there yet. */
    @GameTest(template = "pad", batch = "line_marks", timeoutTicks = 4000)
    public static void whichCopyIsOnTheDiskIsKnown(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        LevelLaws laws = WorldLaws.of(level);
        BlockPos o = t.absolutePos(new BlockPos(3000, 2, 5));
        int cx = o.getX() >> 4, cz = o.getZ() >> 4;
        Cut.house(level, o);
        int[] step = {0, 0};
        t.succeedWhen(() -> {
            if (step[0] == 0) {
                // all its land is saved while something goes on, and has our mark
                give(level, o.offset(3, 0, 3), KG, cause(WorldRules.ALL), 5);
                level.save(null, true, false);
                step[0]++;
            }
            over(t, laws);
            switch (step[0]) {
                case 1 -> {
                    for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.setChunkForced(cx + x, cz + z, false);
                    step[0]++;
                }
                case 2 -> {
                    t.assertTrue(level.getChunkSource().getChunkNow(cx, cz) == null && !level.areEntitiesLoaded(ChunkPos.asLong(cx, cz)) && ++step[1] > 60, "it is still there");
                    // its land is read for what is there, and is not there itself
                    level.setChunkForced(cx + 3, cz, true);
                    step[1] = 0;
                    step[0]++;
                }
                case 3 -> {
                    t.assertTrue(level.getChunkSource().getChunkNow(cx + 3, cz) != null && level.getChunkSource().getChunkNow(cx, cz) == null && ++step[1] > 40, "the edge is not there yet");
                    level.save(null, false, false);
                    for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.setChunkForced(cx + x, cz + z, true);
                    step[0]++;
                }
                default -> {}
            }
            t.assertTrue(step[0] == 4, "not yet");
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) t.assertTrue(level.areEntitiesLoaded(ChunkPos.asLong(cx + x, cz + z)) && level.getChunkSource().getChunkNow(cx + x, cz + z) != null, "it is not back yet");
            StringBuilder wrong = new StringBuilder();
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (boolean things : new boolean[]{false, true}) {
                ChunkPos at = new ChunkPos(cx + x, cz + z);
                long is = (things ? laws.storage().read(at) : level.getChunkSource().chunkMap.read(at)).join().map(Stamp::of).orElse(0L), known = laws.mark(LevelLaws.chunk(at), things);
                // the game's own time of saving says nothing of what lies about
                if (things ? Math.max(0, is) != Math.max(0, known) : is != known) wrong.append(x).append(' ').append(z).append(things ? " things " : " blocks ").append(is).append(" known as ").append(known).append("; ");
            }
            t.assertTrue(wrong.isEmpty(), "" + wrong);
        });
    }
}
