package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.entity.IcbmEntity;
import ua.zentix.incoming.gametest.MunitionGameTests.Listener;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.registry.ModItems;
import ua.zentix.incoming.strike.Loadout;
import ua.zentix.incoming.strike.Munitions;
import ua.zentix.incoming.strike.NuclearKeys;
import ua.zentix.incoming.strike.ServerActions;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.TargetMode;
import ua.zentix.incoming.strike.VirtualFlights;
import ua.zentix.incoming.strike.Waypoints;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.target.Target;

import java.util.List;

import static ua.zentix.incoming.gametest.MunitionGameTests.give;
import static ua.zentix.incoming.gametest.MunitionGameTests.held;

/**
 * ICBM preparation before lift-off ({@code strike.LaunchPreparation}): the strike is on the schedule from the order, the
 * missile leaves when preparation ends and flies its usual time, and its owner can stand it down until then. Own batches:
 * the schedule is world-wide.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LaunchPreparationGameTests {
    private static final BlockPos LAUNCHER = new BlockPos(16, 4, 60), TARGET = new BlockPos(16, 3, 200);

    private LaunchPreparationGameTests() {}

    @GameTest(template = "runway", batch = "launch_preparation", skyAccess = true, timeoutTicks = 200, manualOnly = true)
    public static void missileLeavesAfterPreparationAndFliesItsUsualTime(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        setUp(h);
        Listener owner = at(h, "prep_owner", LAUNCHER), other = at(h, "prep_other", LAUNCHER.east(20));
        long now = level.getGameTime();
        order(h, owner, 2);
        NuclearEvents.ScheduledStrike s = only(level);
        h.assertTrue(s.preparation().isPresent(), "not in preparation");
        h.assertValueEqual(s.launchTime() - now, 40L, "lift-off time");
        h.assertValueEqual(s.detonateTime() - s.launchTime(), (long) NuclearKeys.MIN_WARNING, "flight time");
        h.assertValueEqual(icbms(level), 0, "missiles before lift-off");
        h.assertTrue(NuclearStrikes.warns(s, owner) && !NuclearStrikes.warns(s, other), "only the owner knows before lift-off");
        h.assertValueEqual(StrikeWorld.active(level.getServer(), owner.getUUID()), 1, "active strikes");
        h.runAfterDelay(30, () -> h.assertValueEqual(icbms(level), 0, "missiles still in preparation"));
        h.runAfterDelay(45, () -> {
            NuclearEvents.ScheduledStrike flying = only(level);
            h.assertTrue(flying.preparation().isEmpty(), "still in preparation after its end");
            h.assertValueEqual(flying.detonateTime(), s.detonateTime(), "burst time moved");
            h.assertValueEqual(icbms(level), 1, "missiles after lift-off");
            h.assertTrue(NuclearStrikes.warns(flying, other), "nobody warned after lift-off");
            h.assertValueEqual(NuclearStrikes.standDown(level, owner.getUUID(), null, List.of(owner)), 0, "stood down in flight");
            h.succeed();
        });
    }

    @GameTest(template = "runway", batch = "launch_preparation_cancel", skyAccess = true, manualOnly = true)
    public static void ownerStandsDownBeforeLiftOffAndGetsTheMissileBack(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        setUp(h);
        Listener owner = at(h, "prep_cancel", LAUNCHER), other = at(h, "prep_cancel_other", LAUNCHER.east(20));
        Item icbm = ModItems.ICBM.get();
        order(h, owner, 60);
        h.assertValueEqual(held(owner, icbm), 0, "missiles left after payment");
        h.assertValueEqual(NuclearStrikes.standDown(level, other.getUUID(), null, List.of(owner, other)), 0, "another player's strike stood down");
        h.assertValueEqual(NuclearStrikes.standDown(level, owner.getUUID(), null, List.of(owner, other)), 1, "stood down");
        h.assertValueEqual(held(owner, icbm), 1, "missiles returned");
        h.assertTrue(NuclearEvents.get(level).scheduled().isEmpty(), "strike still scheduled");
        h.succeed();
    }

    /** Nuclear weapons switched off while a paid missile waits: it stays for its absent owner, and leaves with a full flight once allowed again. */
    @GameTest(template = "runway", batch = "launch_preparation_off", skyAccess = true, timeoutTicks = 200, manualOnly = true)
    public static void switchedOffKeepsPaidMissileForAbsentOwner(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        setUp(h);
        order(h, at(h, "prep_off", LAUNCHER), 1);
        boolean enabled = IncomingConfig.SERVER.nukeEnabled.get();
        StrikeGameTests.afterTest(h, () -> IncomingConfig.SERVER.nukeEnabled.set(enabled));
        IncomingConfig.SERVER.nukeEnabled.set(false);
        h.runAfterDelay(40, () -> {
            h.assertTrue(only(level).preparation().isPresent(), "left or lost while switched off");
            IncomingConfig.SERVER.nukeEnabled.set(true);
        });
        h.runAfterDelay(45, () -> {
            NuclearEvents.ScheduledStrike s = only(level);
            h.assertTrue(s.preparation().isEmpty(), "did not leave once allowed");
            h.assertTrue(s.detonateTime() - level.getGameTime() > NuclearKeys.MIN_WARNING - 10, "flight shortened by the wait");
            h.succeed();
        });
    }

    /** Another mod's handler throws as the missile joins the world: the server goes on, and the paid missile keeps waiting for its absent owner. */
    @GameTest(template = "runway", batch = "launch_preparation_refused", skyAccess = true, timeoutTicks = 100, manualOnly = true)
    public static void refusedMissileWaitsForAbsentOwner(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        setUp(h);
        order(h, at(h, "prep_refused", LAUNCHER), 1);
        long planned = only(level).launchTime();
        java.util.concurrent.atomic.AtomicInteger thrown = new java.util.concurrent.atomic.AtomicInteger();
        java.util.function.Consumer<net.neoforged.neoforge.event.entity.EntityJoinLevelEvent> refuse = e -> {
            if (!(e.getEntity() instanceof IcbmEntity) || e.getLevel() != level) return;
            thrown.incrementAndGet();
            throw new IllegalStateException("test: another mod's handler");
        };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent.class, refuse);
        StrikeGameTests.afterTest(h, () -> net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(refuse));
        h.runAfterDelay(40, () -> {
            NuclearEvents.ScheduledStrike s = only(level);
            h.assertValueEqual(thrown.get(), 1, "tries to lift off");
            h.assertTrue(s.preparation().isPresent() && s.launchTime() > planned, "the refused missile does not wait for its next try");
            h.assertValueEqual(icbms(level), 0, "missiles in the world");
            h.succeed();
        });
    }

    /** The waiting state is saved: after a restart the missile still leaves, and its payment can still be returned. */
    @GameTest(template = "runway", batch = "launch_preparation_save", skyAccess = true, manualOnly = true)
    public static void preparationIsSaved(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        setUp(h);
        order(h, at(h, "prep_save", LAUNCHER), 60);
        NuclearEvents.ScheduledStrike s = only(level);
        h.assertTrue(s.preparation().orElseThrow().paid() && s.preparation().get().detected().isPresent(), "payment or announcement not noted");
        var ops = net.minecraft.nbt.NbtOps.INSTANCE;
        var tag = NuclearEvents.ScheduledStrike.CODEC.encodeStart(ops, s).getOrThrow();
        h.assertValueEqual(NuclearEvents.ScheduledStrike.CODEC.parse(ops, tag).getOrThrow(), s, "strike read back");
        h.succeed();
    }

    private static void setUp(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        IncomingConfig.Server c = IncomingConfig.SERVER;
        boolean opsOnly = c.nukeOpsOnly.get(), warning = c.earlyWarning.get();
        StrikeGameTests.afterTest(h, () -> {
            NuclearKeys.cancelAll(level.getServer(), List.of(), null, "check completed");
            NuclearStrikes.resetForTest(level);
            VirtualFlights.get(level).clear(level, p -> p instanceof IcbmEntity);
            level.getEntities(EntityTypeTest.forClass(IcbmEntity.class), e -> true).forEach(Entity::discard);
            c.nukeOpsOnly.set(opsOnly);
            c.earlyWarning.set(warning);
        });
        c.nukeOpsOnly.set(false);
        c.earlyWarning.set(true);
    }

    private static Listener at(GameTestHelper h, String name, BlockPos pos) {
        Listener p = MunitionGameTests.player(h, name);
        p.moveTo(Vec3.atBottomCenterOf(h.absolutePos(pos)), 0, 0);
        return p;
    }

    /** A paid order of a lone player without operator rights: it needs no second key. */
    private static void order(GameTestHelper h, Listener owner, int prepSeconds) {
        give(owner, ModItems.ICBM.get(), 1);
        Loadout l = ServerActions.clamp(new Loadout(WeaponType.NUKE, 1, 0, TargetMode.LOOK, "", new Loadout.Nuke(15, true).withPreparation(prepSeconds)));
        Munitions.Bill bill = Munitions.Bill.of(l);
        if (!Munitions.pay(owner, bill)) throw new GameTestAssertException("not paid");
        Vec3 point = Vec3.atCenterOf(h.absolutePos(TARGET)).add(0, 0.5, 0);
        h.assertTrue(NuclearKeys.order(owner, List.of(owner), l, new ServerActions.Aim(new Target.Point(point), point, null), Waypoints.NONE, bill), "order refused");
    }

    private static NuclearEvents.ScheduledStrike only(ServerLevel level) {
        List<NuclearEvents.ScheduledStrike> all = NuclearEvents.get(level).scheduled();
        if (all.size() != 1) throw new GameTestAssertException("scheduled strikes: " + all.size());
        return all.getFirst();
    }

    private static int icbms(ServerLevel level) {
        return level.getEntities(EntityTypeTest.forClass(IcbmEntity.class), e -> true).size()
                + (int) VirtualFlights.get(level).flights().stream().filter(p -> p instanceof IcbmEntity).count();
    }
}
