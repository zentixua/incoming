package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.registry.ModItems;
import ua.zentix.incoming.strike.Loadout;
import ua.zentix.incoming.strike.PickHints;
import ua.zentix.incoming.strike.ServerActions;
import ua.zentix.incoming.strike.StandDown;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.TargetMode;
import ua.zentix.incoming.strike.Waypoints;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.target.Target;

import java.util.List;
import java.util.Optional;

/** What a changed client may send and an honest one never does: the server gives it no more than the world's settings allow. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ClientPacketGameTests {
    private static final BlockPos SPOT = new BlockPos(8, 2, 8);

    private ClientPacketGameTests() {}

    /** A packet handled after its player was saved and removed orders nothing, or the strike would be paid from an inventory that no longer counts. */
    @GameTest(template = "pad", batch = "client_packets_left", manualOnly = true)
    public static void aPlayerWhoLeftOrdersNothing(GameTestHelper h) {
        MunitionGameTests.Listener p = armed(h, "packet_left");
        p.setRemoved(Entity.RemovalReason.UNLOADED_WITH_PLAYER);
        refusesEverything(h, p, "a player who left");
        h.succeed();
    }

    /** The death screen covers the designator and the map. */
    @GameTest(template = "pad", batch = "client_packets_dead", manualOnly = true)
    public static void aDeadPlayerOrdersNothing(GameTestHelper h) {
        MunitionGameTests.Listener p = armed(h, "packet_dead");
        p.setHealth(0);
        refusesEverything(h, p, "a dead player");
        h.succeed();
    }

    /** The same packets from a living player do order: the refusals above are not for another reason. */
    @GameTest(template = "pad", batch = "client_packets_alive", manualOnly = true)
    public static void aLivingPlayerOrders(GameTestHelper h) {
        MunitionGameTests.Listener p = armed(h, "packet_alive");
        PickHints.pick(new C2S.Pick(p.getX(), p.getZ() + 40), PermissionGameTests.context(p));
        h.assertTrue(p.getData(ModAttachments.PICK_HINT.get()).held() != null, "the picked place is not prepared");
        ServerActions.fire(fire(p), PermissionGameTests.context(p));
        h.assertValueEqual(rounds(p), 0, "munitions left after the order");
        StandDown.recall(p);
        h.succeed();
    }

    private static void refusesEverything(GameTestHelper h, MunitionGameTests.Listener p, String who) {
        ServerActions.fire(fire(p), PermissionGameTests.context(p));
        h.assertValueEqual(rounds(p), 1, "munitions of " + who + " after the packet");
        Vec3 t = p.position().add(0, 0, 40);
        boolean ordered = ServerActions.strike(p, WeaponType.DRONE, 1, 0, new ServerActions.Aim(new Target.Point(t), t, null), Loadout.Nuke.DEFAULT, Waypoints.NONE, null, true);
        h.assertTrue(!ordered && rounds(p) == 1, "the command of " + who + " ordered a strike");
        h.assertValueEqual(StrikeWorld.active(p.server, p.getUUID()), 0, "strikes of " + who);
        PickHints.pick(new C2S.Pick(p.getX(), p.getZ() + 40), PermissionGameTests.context(p));
        h.assertTrue(p.getData(ModAttachments.PICK_HINT.get()).held() == null, "a place picked by " + who + " is loaded");
    }

    /** The same place picked again and again keeps its area: taken anew each time, it would stop loading and start over at every packet. */
    @GameTest(template = "pad", batch = "client_packets_pick", timeoutTicks = 60, manualOnly = true)
    public static void theSamePlacePickedAgainKeepsItsArea(GameTestHelper h) {
        var level = h.getLevel();
        java.util.UUID who = java.util.UUID.randomUUID();
        PickHints.Slot slot = new PickHints.Slot();
        Vec3 at = h.absolutePos(SPOT).getCenter().add(5000, 0, 5000);
        PickHints.pick(level, who, slot, at.x, at.z);
        long taken = slot.takenAt();
        h.onEachTick(() -> PickHints.pick(level, who, slot, at.x + 16, at.z));
        h.runAtTickTime(40, () -> {
            h.assertValueEqual(slot.takenAt(), taken, "when the area was taken");
            h.assertValueEqual(PickHints.areas(level, who), 1, "areas");
            h.assertFalse(StrikeWorld.get(level).areas().describe().contains("until " + (taken + PickHints.LIFESPAN)),
                    "the area is not kept longer: " + StrikeWorld.get(level).areas().describe());
            h.succeed();
        });
    }

    /** With players off the map its answer holds the names for the target menu and nothing of where they are. */
    @GameTest(template = "pad", batch = "client_packets_map", manualOnly = true)
    public static void aMapWithoutPlayersTellsNoPlaces(GameTestHelper h) {
        boolean shown = IncomingConfig.SERVER.mapPlayers.get(), rules = IncomingConfig.SERVER.sightRules.get();
        StrikeGameTests.afterTest(h, () -> {
            IncomingConfig.SERVER.mapPlayers.set(shown);
            IncomingConfig.SERVER.sightRules.set(rules);
        });
        IncomingConfig.SERVER.mapPlayers.set(false);
        IncomingConfig.SERVER.sightRules.set(false);
        MunitionGameTests.Listener viewer = armed(h, "packet_viewer"), other = armed(h, "packet_other");
        S2C.MapPlayers told = ServerActions.mapPlayers(viewer, List.of(viewer, other));
        h.assertTrue(told != null && !told.shown() && told.players().size() == 1, "told: " + told);
        S2C.MapPlayer mark = told.players().getFirst();
        h.assertTrue(mark.name().equals("packet_other") && mark.x() == 0 && mark.z() == 0, "told: " + mark);
        h.succeed();
    }

    /** A command takes any number: a target beyond what block coordinates hold is refused, or its burst stops the server. */
    @GameTest(template = "pad", batch = "client_packets_bounds", manualOnly = true)
    public static void aTargetOutsideTheWorldIsRefused(GameTestHelper h) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        String far = "9".repeat(16), infinite = "9".repeat(400);
        for (String at : new String[]{"~ " + far + " ~40", "~ -" + far + " ~40", "~ " + infinite + " ~40", far + " ~ ~", far + " ~", "~ -" + infinite}) {
            for (int level : new int[]{0, 2}) {
                MunitionGameTests.Listener p = new MunitionGameTests.Listener(h.getLevel(), "packet_far_" + level, level);
                p.moveTo(Vec3.atBottomCenterOf(h.absolutePos(SPOT)));
                p.getInventory().add(new ItemStack(ModItems.SHAHED.get()));
                int n = p.server.getCommands().getDispatcher().execute("incoming drone at " + at, p.createCommandSourceStack());
                h.assertTrue(n == 0 && rounds(p) == 1, "ordered " + n + " with rights " + level + " at " + at.substring(0, Math.min(12, at.length())));
            }
        }
        // the operators' burst without a flight
        MunitionGameTests.Listener op = new MunitionGameTests.Listener(h.getLevel(), "packet_far_now", 2);
        op.moveTo(Vec3.atBottomCenterOf(h.absolutePos(SPOT)));
        int before = NuclearEvents.get(h.getLevel()).nextId();
        for (String at : new String[]{"~ -" + far + " ~", "~ " + infinite + " ~", "~ -" + infinite + " ~", far + " ~ ~"})
            h.assertTrue(op.server.getCommands().getDispatcher().execute("incoming nuke now at " + at + " 1", op.createCommandSourceStack()) == 0, "a burst at " + at.substring(0, Math.min(12, at.length())));
        h.assertTrue(NuclearEvents.get(h.getLevel()).nextId() == before + 1, "something burst");
        h.succeed();
    }

    private static MunitionGameTests.Listener armed(GameTestHelper h, String name) {
        MunitionGameTests.Listener p = new MunitionGameTests.Listener(h.getLevel(), name);
        p.moveTo(Vec3.atBottomCenterOf(h.absolutePos(SPOT)));
        p.getInventory().setItem(p.getInventory().selected, new ItemStack(ModItems.DESIGNATOR.get()));
        p.getInventory().setItem(20, new ItemStack(ModItems.SHAHED.get()));
        return p;
    }

    private static int rounds(ServerPlayer p) {
        return p.getInventory().countItem(ModItems.SHAHED.get());
    }

    private static C2S.Fire fire(ServerPlayer p) {
        Loadout l = new Loadout(WeaponType.DRONE, 1, 0, TargetMode.LOOK, "", Loadout.Nuke.DEFAULT);
        Vec3 t = p.getEyePosition().add(0, 0, 40);
        return new C2S.Fire(l, Optional.of(new C2S.AimHint(C2S.AimHint.POINT, t, -1, Vec3.ZERO)), Optional.empty(), Waypoints.NONE, Optional.empty());
    }
}
