package ua.zentix.incoming.gametest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.api.Furnishing;
import ua.zentix.incoming.Aftermath;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.entity.DebrisEntity;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.nuclear.NuclearWarhead;
import ua.zentix.incoming.nuclear.flash.FlashSync;
import ua.zentix.incoming.nuclear.world.NuclearWorld;
import ua.zentix.incoming.nuclear.world.RuinPlans;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.Warheads;

/**
 * "No destruction" ({@code world.aftermath}): a small house with its garden, pond and lamps is the same block for block after bombs beside it and after a nuke, while a pig
 * beside them dies. Under FULL the same strikes change it. What a conventional strike of every weapon leaves with its rules off: {@link RuleGameTests}.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AftermathGameTests {
    private static final BlockPos HOUSE = new BlockPos(32, 12, 32), BLAST = new BlockPos(24, 12, 32);

    private AftermathGameTests() {}

    @GameTest(template = "range", timeoutTicks = 20000, batch = "aftermath_bomb", skyAccess = true)
    public static void noDestructionUnderBombs(GameTestHelper h) { bombs(h, Aftermath.NO_DESTRUCTION); }

    @GameTest(template = "range", timeoutTicks = 20000, batch = "aftermath_bomb_full", skyAccess = true, manualOnly = true)
    public static void fullUnderBombs(GameTestHelper h) { bombs(h, Aftermath.FULL); }

    @GameTest(template = "range", timeoutTicks = 20000, batch = "aftermath_nuke", skyAccess = true)
    public static void noDestructionUnderANuke(GameTestHelper h) { nuke(h, Aftermath.NO_DESTRUCTION); }

    @GameTest(template = "range", timeoutTicks = 20000, batch = "aftermath_nuke_full", skyAccess = true, manualOnly = true)
    public static void fullUnderANuke(GameTestHelper h) { nuke(h, Aftermath.FULL); }

    private static void bombs(GameTestHelper h, Aftermath a) {
        ServerLevel level = h.getLevel();
        choose(h, a);
        garden(h);
        Pig pig = h.spawn(EntityType.PIG, BLAST.offset(2, 0, 2));
        Map<BlockPos, BlockState> was = RuleGameTests.snapshot(h);
        Vec3 at = Vec3.atBottomCenterOf(h.absolutePos(BLAST));
        for (WeaponType w : new WeaponType[]{WeaponType.MISSILE, WeaponType.DRONE, WeaponType.ROCKET}) Warheads.detonate(level, w, at, null, null);
        Warheads.bunker(level, at.add(0, -4, 0), at, null, null);
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(level).idle(), "the strikes are not over");
            h.assertTrue(level.getEntitiesOfClass(DebrisEntity.class, RuleGameTests.overPlatform(h), d -> !d.lying()).isEmpty(), "debris still falling");
            compare(h, a, was, pig);
        });
    }

    private static void nuke(GameTestHelper h, Aftermath a) {
        ServerLevel level = h.getLevel();
        choose(h, a);
        StrikeGameTests.afterTest(h, () -> NuclearStrikes.resetForTest(level));
        garden(h);
        Pig pig = h.spawn(EntityType.PIG, BLAST.offset(2, 0, 2));
        Map<BlockPos, BlockState> was = RuleGameTests.snapshot(h);
        Detonation d = NuclearWarhead.detonate(level, Vec3.atBottomCenterOf(h.absolutePos(BLAST)), 1, false, null, .05f);
        double over = d.arrivalTicks(64) + 200;
        var house = new net.minecraft.world.level.ChunkPos(h.absolutePos(HOUSE));
        // ruins are planned on background threads in wall time, and this server does not wait for them by itself
        h.onEachTick(() -> BackgroundSettle.settle(level));
        h.startSequence().thenIdle((int) Math.ceil(over))
                .thenWaitUntil(() -> h.assertFalse(NuclearWorld.get(level).scars().ruinsPendingAround(d.id(), house, 2), "ruins are still to come"))
                .thenExecute(() -> {
                    // else nothing of this burst has come to the house, and that it stands says nothing
                    h.assertTrue(level.getChunk(house.x, house.z).getExistingData(ModAttachments.CHUNK_SCAR).orElse(0) >= d.id(), "the wave's work has not been at the house");
                    compare(h, a, was, pig);
                }).thenSucceed();
    }

    /** Switched to FULL after the nuke, the world stays whole: a chunk planned anew is given nothing. */
    @GameTest(template = "range", timeoutTicks = 200, batch = "aftermath_later", skyAccess = true, manualOnly = true)
    public static void aSparedPlaceStaysSparedUnderFull(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        choose(h, Aftermath.NO_DESTRUCTION);
        StrikeGameTests.afterTest(h, () -> NuclearStrikes.resetForTest(level));
        garden(h);
        Detonation d = NuclearWarhead.detonate(level, Vec3.atBottomCenterOf(h.absolutePos(BLAST)), 1, false, null, .05f);
        IncomingConfig.SERVER.leaves.choose(Aftermath.FULL, AftermathGameTests::put);
        var chunk = level.getChunkAt(h.absolutePos(HOUSE));
        h.assertTrue(ua.zentix.incoming.nuclear.world.RuinPlans.planFresh(level, d, chunk, false) == ua.zentix.incoming.nuclear.world.RuinPlan.EMPTY, "ruins for a spared place");
        h.assertTrue(ua.zentix.incoming.nuclear.NuclearEvents.readBackForTest(level).spared(d.id()), "forgotten by a save");
        Detonation next = NuclearWarhead.detonate(level, Vec3.atBottomCenterOf(h.absolutePos(BLAST)), 1, false, null, .05f);
        h.assertFalse(ua.zentix.incoming.nuclear.world.RuinPlans.planFresh(level, next, chunk, false) == ua.zentix.incoming.nuclear.world.RuinPlan.EMPTY, "no ruins under FULL");
        h.succeed();
    }

    /** The switch while an ICBM flies: the ruins built ahead for it are not used. */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "aftermath_flight", skyAccess = true, manualOnly = true)
    public static void ruinsBuiltAheadAreDropped(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        choose(h, Aftermath.FULL);
        double scale = IncomingConfig.SERVER.nukeEffectsScale.get();
        IncomingConfig.SERVER.nukeEffectsScale.set(.05);
        StrikeGameTests.afterTest(h, () -> {
            IncomingConfig.SERVER.nukeEffectsScale.set(scale);
            NuclearStrikes.resetForTest(level);
        });
        garden(h);
        Pig pig = h.spawn(EntityType.PIG, BLAST.offset(2, 0, 2));
        Map<BlockPos, BlockState> was = RuleGameTests.snapshot(h);
        Vec3 target = Vec3.atBottomCenterOf(h.absolutePos(BLAST));
        var events = ua.zentix.incoming.nuclear.NuclearEvents.get(level);
        long now = level.getGameTime();
        int strike = events.nextId();
        var viewer = HiddenLaunchGameTests.Watcher.at(h, "aftermath_flight", target.add(20, 2, 0));
        events.schedule(new ua.zentix.incoming.nuclear.NuclearEvents.ScheduledStrike(strike, target, 1, false, now, now + 300, target, java.util.Optional.empty(), false));
        h.startSequence().thenIdle(250).thenExecute(() -> IncomingConfig.SERVER.leaves.choose(Aftermath.NO_DESTRUCTION, AftermathGameTests::put))
                .thenWaitUntil(() -> h.assertTrue(events.detonations().stream().anyMatch(d -> d.burst().distanceTo(target) < 400), "not burst yet"))
                .thenExecute(() -> {
                    // the clients drop what they were given ahead before the burst starts the wave over it
                    var told = java.util.List.copyOf(viewer.got).stream().filter(p -> p instanceof S2C.NukeCancelled c && c.strikes().contains(strike)
                            || p instanceof S2C.NukeDetonation d && d.strikeId() == strike).map(p -> p.getClass().getSimpleName()).toList();
                    h.assertValueEqual(told, List.of("NukeCancelled", "NukeDetonation"), "what the viewer is told of the strike");
                })
                .thenIdle(400).thenExecute(() -> compare(h, Aftermath.NO_DESTRUCTION, was, pig)).thenSucceed();
    }

    /** A round that breaks up before it is armed: the pictures on the wall beside it stay. */
    @GameTest(template = "range", timeoutTicks = 200, batch = "aftermath_crash", skyAccess = true, manualOnly = true)
    public static void aCrashSparesThePictures(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        choose(h, Aftermath.NO_DESTRUCTION);
        garden(h);
        var drone = ua.zentix.incoming.registry.ModEntities.DRONE.get().create(level);
        h.assertTrue(drone != null, "no drone");
        drone.moveTo(Vec3.atCenterOf(h.absolutePos(HOUSE.offset(-5, 1, 1))));
        level.addFreshEntity(drone);
        drone.recall(level);
        h.startSequence().thenIdle(20).thenExecute(() -> {
            h.assertTrue(drone.isRemoved(), "the drone flies on");
            h.assertValueEqual(level.getEntitiesOfClass(Entity.class, RuleGameTests.overPlatform(h), Furnishing::is).size(), 3, "frames and the stand that are left");
        }).thenSucceed();
    }

    private static void compare(GameTestHelper h, Aftermath a, Map<BlockPos, BlockState> was, Pig pig) {
        List<String> changed = RuleGameTests.changes(h, was);
        int marked = 0;
        for (int x = 0; x < 64; x += 8) for (int z = 0; z < 64; z += 8) marked += FlashSync.of(h.getLevel().getChunkAt(h.absolutePos(new BlockPos(x, 12, z)))).layers().size();
        if (a == Aftermath.NO_DESTRUCTION) {
            h.assertTrue(changed.isEmpty(), changed.size() + " blocks changed, " + changed.stream().limit(5).toList());
            h.assertTrue(marked == 0, "the flash has marked walls");
        } else h.assertTrue(changed.stream().anyMatch(c -> c.contains("glass")), "the house stands whole under FULL, " + changed.size() + " changes");
        h.assertFalse(pig.isAlive(), "the strike hurts nobody");
        long kept = h.getLevel().getEntitiesOfClass(Entity.class, RuleGameTests.overPlatform(h), Furnishing::is).size();
        if (a == Aftermath.NO_DESTRUCTION) h.assertValueEqual(kept, 3L, "frames and the stand that are left");
    }

    /** The preset as a player's choice sets it; every setting back afterwards. */
    private static void choose(GameTestHelper h, Aftermath a) {
        Map<ModConfigSpec.ConfigValue<?>, Object> was = new HashMap<>();
        var leaves = IncomingConfig.SERVER.leaves;
        for (ModConfigSpec.ConfigValue<?> v : leaves.parts()) was.put(v, v.get());
        was.put(leaves.choice, leaves.choice.get());
        StrikeGameTests.afterTest(h, () -> was.forEach(AftermathGameTests::put));
        leaves.choose(a, AftermathGameTests::put);
    }

    @SuppressWarnings("unchecked")
    private static void put(ModConfigSpec.ConfigValue<?> v, Object to) { ((ModConfigSpec.ConfigValue<Object>) v).set(to); }

    /** A house of planks and glass with a lamp, a picture and a stand; grass, flowers, snow, sand, water and a tree round it. */
    private static void garden(GameTestHelper h) {
        for (int x = 14; x < 50; x++) for (int z = 14; z < 50; z++) h.setBlock(new BlockPos(x, 11, z), Blocks.GRASS_BLOCK);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int y = 0; y <= 4; y++) {
            boolean wall = Math.abs(x) == 3 || Math.abs(z) == 3;
            Block b = y == 4 ? Blocks.OAK_PLANKS : !wall ? Blocks.AIR : y == 1 && (x == 0 || z == 0) ? Blocks.GLASS : y == 2 && Math.abs(x) == 1 ? Blocks.GLASS_PANE : Blocks.BRICKS;
            h.setBlock(HOUSE.offset(x, y, z), b);
        }
        h.setBlock(HOUSE.above(5), Blocks.SNOW);
        h.setBlock(HOUSE, Blocks.LANTERN);
        h.setBlock(HOUSE.offset(1, 0, 1), Blocks.WHITE_WOOL);
        for (int k = 0; k < 8; k++) {
            h.setBlock(BLAST.offset(-2, 0, k - 4), k % 2 == 0 ? Blocks.SHORT_GRASS : Blocks.POPPY);
            h.setBlock(BLAST.offset(3, 0, k - 4), k % 2 == 0 ? Blocks.SNOW : Blocks.OAK_LEAVES);
            h.setBlock(BLAST.offset(-4, -1, k - 4), k % 2 == 0 ? Blocks.SAND : Blocks.WATER);
        }
        h.spawn(EntityType.ARMOR_STAND, HOUSE.offset(-1, 0, -1));
        ServerLevel level = h.getLevel();
        level.addFreshEntity(new net.minecraft.world.entity.decoration.ItemFrame(level, h.absolutePos(HOUSE.offset(-4, 1, 1)), Direction.WEST));
        level.addFreshEntity(new net.minecraft.world.entity.decoration.ItemFrame(level, h.absolutePos(HOUSE.offset(2, 1, 1)), Direction.WEST));
    }
}
