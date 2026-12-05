package ua.zentix.incoming.gametest;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.LockCode;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.world.StrikeSupport;
import ua.zentix.incoming.warhead.Warheads;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import static ua.zentix.incoming.gametest.CollapseGameTests.GROUND;

@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CollapseRegressionGameTests {
    private static final BlockState BRICKS = Blocks.BRICKS.defaultBlockState();
    private static final BlockPos PILLAR = new BlockPos(31, GROUND + 1, 31);

    private CollapseRegressionGameTests() {}

    private static void set(GameTestHelper h, BlockPos p, BlockState state) {
        h.getLevel().setBlock(h.absolutePos(p), state, Block.UPDATE_CLIENTS);
    }

    private static Warheads.CollapseProbe collapse(GameTestHelper h, BlockPos centre, double reach, List<BlockPos> removed) {
        LongArrayList at = new LongArrayList();
        for (BlockPos p : removed) at.add(h.absolutePos(p).asLong());
        return Warheads.testCollapse(h.getLevel(), h.absoluteVec(Vec3.atCenterOf(centre)), reach,
                at, Collections.nCopies(removed.size(), BRICKS), System::nanoTime);
    }

    private static List<BlockPos> cutPillar(GameTestHelper h) {
        CollapseGameTests.quiet(h);
        CollapseGameTests.ground(h);
        for (int i = 0; i < 5; i++) set(h, PILLAR.above(i), BRICKS);
        List<BlockPos> roof = new ArrayList<>();
        for (int x = 29; x <= 33; x++) for (int z = 29; z <= 33; z++) {
            BlockPos p = new BlockPos(x, GROUND + 6, z);
            roof.add(p);
            set(h, p, BRICKS);
        }
        set(h, PILLAR, Blocks.AIR.defaultBlockState());
        set(h, PILLAR.above(2), Blocks.AIR.defaultBlockState());
        return roof;
    }

    @GameTest(template = "range", batch = "collapse_overlap", timeoutTicks = 2400, skyAccess = true)
    public static void simultaneousHolesInOnePillarDoNotLeaveRoofHanging(GameTestHelper h) {
        List<BlockPos> roof = cutPillar(h);
        Vec3 at = h.absoluteVec(Vec3.atCenterOf(PILLAR));
        var watcher = FuelFireGameTests.Watcher.near(h, at, S2C.Collapse.class);
        Warheads.CollapseProbe a = collapse(h, PILLAR, 23, List.of(PILLAR));
        Warheads.CollapseProbe b = collapse(h, PILLAR.above(2), 23, List.of(PILLAR.above(2)));
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(a.done() && b.done(), "both concurrent collapses must finish"))
                .thenExecute(() -> {
                    long hanging = roof.stream().filter(p -> h.getBlockState(p).is(Blocks.BRICKS)).count();
                    h.assertTrue(hanging == 0 && a.fell() + b.fell() == 28, hanging + "/" + roof.size()
                            + " roof blocks stayed (fell " + a.fell() + " + " + b.fell() + ", expected 28 total)");
                    double volume = watcher.got.stream().filter(p -> p.pos().distanceToSqr(at) < 16 * 16)
                            .mapToDouble(S2C.Collapse::volume).sum();
                    h.assertTrue(Math.abs(volume - StrikeSupport.MATERIAL * 28) < 1e-5, "wrong dust volume for 28 blocks: " + volume);
                }).thenSucceed();
    }

    @GameTest(template = "range", batch = "collapse_overlap", timeoutTicks = 2400, skyAccess = true)
    public static void overlappingHolesKeepBothClaimContexts(GameTestHelper h) {
        CollapseGameTests.quiet(h);
        CollapseGameTests.ground(h);
        // Either timber support is enough for the roof. Only the two cuts together drop it.
        BlockPos left = PILLAR.west(), right = PILLAR.east();
        BlockState timber = Blocks.OAK_PLANKS.defaultBlockState();
        for (int i = 1; i < 5; i++) {
            set(h, left.above(i), timber);
            set(h, right.above(i), timber);
        }
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            set(h, PILLAR.offset(dx, 5, dz), timber);
        }
        BlockPos protectedRoof = h.absolutePos(PILLAR.above(5));
        Vec3 allowed = h.absoluteVec(Vec3.atCenterOf(left));
        Vec3 denied = h.absoluteVec(Vec3.atCenterOf(right));
        boolean[] offered = new boolean[2];
        Consumer<ExplosionEvent.Detonate> claim = e -> {
            if (e.getLevel() != h.getLevel() || e.getExplosion().radius() != 0) return;
            Vec3 center = e.getExplosion().center();
            if (center.equals(allowed) && e.getExplosion().getToBlow().contains(protectedRoof)) offered[0] = true;
            if (center.equals(denied) && e.getExplosion().getToBlow().remove(protectedRoof)) offered[1] = true;
        };
        NeoForge.EVENT_BUS.addListener(claim);
        StrikeGameTests.afterTest(h, () -> NeoForge.EVENT_BUS.unregister(claim));
        Warheads.CollapseProbe a = collapse(h, left, 23, List.of(left));
        Warheads.CollapseProbe b = collapse(h, right, 23, List.of(right));
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(a.done() && b.done(), "both concurrent collapses must finish"))
                .thenExecute(() -> {
                    h.assertTrue(offered[0] && offered[1], "shared roof offered in both impact contexts");
                    for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                        h.assertBlockPresent(Blocks.OAK_PLANKS, PILLAR.offset(dx, 5, dz));
                    }
                }).thenSucceed();
    }

    /** Each adjacent house has its own pillar. Only one of the two cuts is allowed to bring down its house. */
    @GameTest(template = "range", batch = "collapse_overlap", timeoutTicks = 2400, skyAccess = true)
    public static void claimAtOneHouseDoesNotHoldUpTheOther(GameTestHelper h) {
        CollapseGameTests.quiet(h);
        CollapseGameTests.ground(h);
        BlockPos footA = new BlockPos(28, GROUND + 1, 31), footB = footA.east(6);
        buildCutHouse(h, footA);
        List<BlockPos> roofB = buildCutHouse(h, footB);
        BlockPos claimed = h.absolutePos(footA.above());
        Vec3 centerA = h.absoluteVec(Vec3.atCenterOf(footA));
        int[] protectedOffers = new int[1];
        Consumer<ExplosionEvent.Detonate> claim = e -> {
            if (e.getLevel() != h.getLevel() || e.getExplosion().radius() != 0) return;
            if (e.getExplosion().center().equals(centerA) && e.getExplosion().getToBlow().remove(claimed)) protectedOffers[0]++;
        };
        NeoForge.EVENT_BUS.addListener(claim);
        StrikeGameTests.afterTest(h, () -> NeoForge.EVENT_BUS.unregister(claim));
        Warheads.CollapseProbe a = collapse(h, footA, 23, List.of(footA));
        Warheads.CollapseProbe b = collapse(h, footB, 23, List.of(footB));
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(a.done() && b.done(), "both collapses must finish"))
                .thenExecute(() -> {
                    long hanging = roofB.stream().filter(p -> h.getBlockState(p).is(Blocks.BRICKS)).count();
                    h.assertBlockPresent(Blocks.BRICKS, footA.above());
                    h.assertTrue(a.fell() == 0 && protectedOffers[0] > 0, "the claimed house must remain standing");
                    h.assertTrue(hanging == 0 && b.fell() == 13, "unclaimed house B kept " + hanging
                            + "/9 roof blocks hanging and dropped " + b.fell() + " of 13 blocks");
                }).thenSucceed();
    }

    private static List<BlockPos> buildCutHouse(GameTestHelper h, BlockPos foot) {
        for (int i = 1; i < 5; i++) set(h, foot.above(i), BRICKS);
        List<BlockPos> roof = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            BlockPos p = foot.offset(dx, 5, dz);
            roof.add(p);
            set(h, p, BRICKS);
        }
        return roof;
    }

    @GameTest(template = "range", batch = "collapse_storage", timeoutTicks = 2400, skyAccess = true)
    public static void collapseDropsNamedEmptyStorageLikeVanillaBreak(GameTestHelper h) {
        CollapseGameTests.ground(h);
        BlockPos normal = PILLAR.east(3).above();
        BlockPos collapsing = PILLAR.above();
        var level = h.getLevel();
        ItemStack stack = new ItemStack(Blocks.CYAN_SHULKER_BOX);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Emergency supplies"));
        stack.set(DataComponents.LOCK, new LockCode("Emergency key"));
        for (BlockPos p : List.of(normal, collapsing)) {
            set(h, p, Blocks.CYAN_SHULKER_BOX.defaultBlockState());
            level.getBlockEntity(h.absolutePos(p)).applyComponentsFromItemStack(stack);
        }
        level.destroyBlock(h.absolutePos(normal), true);
        AABB control = new AABB(h.absolutePos(normal)).inflate(0.5);
        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, control, e -> e.getItem().is(stack.getItem()));
        h.assertTrue(items.size() == 1, "vanilla break must drop one shulker box");
        ItemStack expected = items.getFirst().getItem().copy();
        h.assertTrue(expected.getHoverName().equals(stack.getHoverName()), "vanilla drop must keep the name");
        h.assertTrue(expected.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
                .equals(ItemContainerContents.EMPTY), "control must be empty");
        h.assertTrue(stack.get(DataComponents.LOCK).equals(expected.get(DataComponents.LOCK)), "vanilla drop must keep the lock");
        items.getFirst().discard();

        Warheads.CollapseProbe probe = collapse(h, PILLAR, 23, List.of(PILLAR));
        AABB area = new AABB(h.absolutePos(collapsing)).inflate(2);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(probe.done(), "collapse unfinished"))
                .thenExecute(() -> {
                    h.assertTrue(probe.fell() == 1, "storage must collapse");
                    h.assertBlockNotPresent(Blocks.CYAN_SHULKER_BOX, collapsing);
                    int dropped = level.getEntitiesOfClass(ItemEntity.class, area,
                            e -> ItemStack.isSameItemSameComponents(expected, e.getItem())).size();
                    h.assertTrue(dropped == 1, "collapse dropped " + dropped + " matching boxes; vanilla break dropped one");
                }).thenSucceed();
    }

    @GameTest(template = "range", batch = "collapse_debris_off", timeoutTicks = 2400, skyAccess = true)
    public static void collapseRemovesStructureButLeavesNoDebrisWhenDisabled(GameTestHelper h) {
        var setting = IncomingConfig.SERVER.debrisStay;
        boolean original = setting.get();
        setting.set(false);
        StrikeGameTests.afterTest(h, () -> setting.set(original));
        CollapseGameTests.ground(h);
        List<BlockPos> removed = new ArrayList<>();
        // The fixture extends beyond the fall area but stays in loaded chunks, exercising both landing paths.
        for (int x = 17; x <= 46; x += 2) for (int z = 17; z <= 46; z += 2) {
            BlockPos foot = new BlockPos(x, GROUND + 1, z);
            set(h, foot.above(), BRICKS);
            removed.add(foot);
        }
        BlockPos storage = new BlockPos(30, GROUND + 2, 30);
        set(h, storage, Blocks.CYAN_SHULKER_BOX.defaultBlockState());
        removed.add(storage.below());
        Warheads.CollapseProbe probe = collapse(h, PILLAR, 10, removed);
        AABB area = new AABB(h.absolutePos(new BlockPos(15, GROUND + 1, 15))).expandTowards(34, 4, 34);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(probe.done(), "collapse unfinished"))
                .thenWaitUntil(() -> h.assertTrue(h.getLevel().getEntitiesOfClass(FallingBlockEntity.class, area).isEmpty(),
                        "live rubble still falling"))
                .thenExecute(() -> {
                    h.assertTrue(probe.fell() == removed.size(), "expected all fixture blocks to fall, got " + probe.fell());
                    h.assertTrue(probe.liveRubble() > 0 && probe.directRubble() > 0,
                            "expected both landing paths, got " + probe.liveRubble() + " live and " + probe.directRubble() + " direct");
                    int debris = 0;
                    for (BlockPos foot : BlockPos.betweenClosed(new BlockPos(15, GROUND + 1, 15), new BlockPos(48, GROUND + 2, 48))) {
                        if (h.getBlockState(foot).is(Blocks.BRICKS)) debris++;
                    }
                    h.assertTrue(debris == 0, debris + " brick rubble blocks landed with debris_stay=false");
                    h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, area,
                            e -> e.getItem().is(Blocks.CYAN_SHULKER_BOX.asItem())).size() == 1, "storage item must still drop");
                }).thenSucceed();
    }

    /**
     * Brick has no flexural span: over a hole the strike made, the bricks inside the 45° triangle over its width fall and
     * the wall above stands as an arch. A 3-wide hole loses the one brick over its middle; an 8-wide one a triangle of
     * 6, 4 and 2 bricks; everything else stands.
     */
    @GameTest(template = "range", batch = "collapse", timeoutTicks = 2400, skyAccess = true)
    public static void brickOverAHoleFallsInsideTheTriangle(GameTestHelper h) {
        CollapseGameTests.quiet(h);
        CollapseGameTests.ground(h);
        for (int x = 18; x <= 45; x++) for (int y = GROUND + 1; y <= GROUND + 8; y++) set(h, new BlockPos(x, y, 31), BRICKS);
        List<BlockPos> removed = new ArrayList<>();
        for (int y = GROUND + 1; y <= GROUND + 2; y++) {
            for (int x = 22; x <= 24; x++) removed.add(new BlockPos(x, y, 31));
            for (int x = 32; x <= 39; x++) removed.add(new BlockPos(x, y, 31));
        }
        for (BlockPos p : removed) set(h, p, Blocks.AIR.defaultBlockState());
        Warheads.CollapseProbe probe = collapse(h, new BlockPos(31, GROUND + 2, 31), 16, removed);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(probe.done(), "collapse unfinished"))
                .thenExecute(() -> {
                    List<BlockPos> fell = new ArrayList<>();
                    for (int x = 18; x <= 45; x++) for (int y = GROUND + 3; y <= GROUND + 8; y++) {
                        BlockPos p = new BlockPos(x, y, 31);
                        if (!h.getBlockState(p).is(Blocks.BRICKS)) fell.add(p);
                    }
                    List<BlockPos> expected = new ArrayList<>();
                    expected.add(new BlockPos(23, GROUND + 3, 31));
                    for (int row = 1; row <= 3; row++) for (int x = 32 + row; x <= 39 - row; x++) expected.add(new BlockPos(x, GROUND + 2 + row, 31));
                    h.assertTrue(fell.size() == expected.size() && fell.containsAll(expected), "fell " + fell + ", expected " + expected);
                }).thenSucceed();
    }
    /**
     * Grad rockets two at a time into four two-storey brick houses, the second 1 to 10 ticks after the first, with rubble
     * on: one strike's rubble lands while other strikes' collapses are open (their windows reach the neighbouring houses).
     * Nobody builds here, so no collapse may replan: a piece in a hole another collapse counts as lost reads to it as a
     * support built back, and after {@code MAX_REPLANS} such pieces it stops with unsupported blocks standing. What stays up
     * is held by the law.
     */
    @GameTest(template = "range", batch = "collapse_rubble_overlap", timeoutTicks = 2400, skyAccess = true)
    public static void rocketPairsIntoHousesLeaveNothingHanging(GameTestHelper h) {
        var debris = IncomingConfig.SERVER.debrisStay;
        var fire = IncomingConfig.SERVER.fire;
        boolean debrisWas = debris.get(), fireWas = fire.get();
        debris.set(true);
        fire.set(false);
        StrikeGameTests.afterTest(h, () -> {
            debris.set(debrisWas);
            fire.set(fireWas);
        });
        CollapseGameTests.ground(h);
        List<String> replans = new java.util.concurrent.CopyOnWriteArrayList<>();
        // on the root logger's configuration: adding it to the mod's logger gives that logger a configuration of its own,
        // and the mod's lines stop reaching the log for the rest of the run
        var context = (org.apache.logging.log4j.core.LoggerContext) org.apache.logging.log4j.LogManager.getContext(false);
        var root = context.getConfiguration().getRootLogger();
        var counter = new org.apache.logging.log4j.core.appender.AbstractAppender("incoming-collapse-replans", null, null, true,
                org.apache.logging.log4j.core.config.Property.EMPTY_ARRAY) {
            @Override
            public void append(org.apache.logging.log4j.core.LogEvent e) {
                if (!Incoming.class.getName().equals(e.getLoggerName())) return;
                String m = e.getMessage().getFormattedMessage();
                if (m.startsWith("Collapse at ") && (m.contains(" replanned: ") || m.contains(" stopped: "))) replans.add(m);
            }
        };
        counter.start();
        root.addAppender(counter, null, null);
        StrikeGameTests.afterTest(h, () -> {
            root.removeAppender(counter.getName());
            counter.stop();
        });
        var level = h.getLevel();
        var rocket = ua.zentix.incoming.strike.WeaponType.ROCKET;
        int[] delays = {1, 3, 6, 10};
        java.util.Map<BlockPos, BlockState> house = new java.util.LinkedHashMap<>();
        for (int i = 0; i < delays.length; i++) {
            int z0 = 4 + i * 15;
            house.putAll(CollapseGameTests.block(h, 20, 35, z0, z0 + 7, 2, true));
            Vec3 first = h.absoluteVec(new Vec3(25.5, GROUND + 2, z0 + 3.5)), second = h.absoluteVec(new Vec3(29.5, GROUND + 5, z0 + 4.5));
            long seed = 0x47524144L + i;
            Warheads.testDetonate(level, rocket, first, CollapseGameTests.striker(level, rocket), seed);
            h.runAfterDelay(delays[i], () -> Warheads.testDetonate(level, rocket, second, CollapseGameTests.striker(level, rocket), seed + 100));
        }
        h.succeedWhen(() -> {
            h.assertTrue(h.getTick() > 10 && ua.zentix.incoming.strike.StrikeWorld.get(level).idle(), "strikes unfinished");
            var gone = CollapseGameTests.gone(h, house);
            List<BlockPos> hanging;
            try {
                hanging = CollapseGameTests.stillHanging(h, gone);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            h.assertTrue(gone.size() > 0, "nothing broke");
            h.assertTrue(replans.isEmpty(), "rubble made collapses replan or stop: " + replans.size() + ", " + replans);
            h.assertTrue(hanging.isEmpty(), "blocks left hanging after overlapping strikes: " + hanging.size() + " of " + gone.size()
                    + " gone, e.g. " + (hanging.isEmpty() ? "" : hanging.getFirst()));
        });
    }
}
