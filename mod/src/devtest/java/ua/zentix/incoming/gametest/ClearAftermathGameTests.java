package ua.zentix.incoming.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.nuclear.world.NuclearWorld;
import ua.zentix.incoming.strike.ServerActions;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The guide promises (commands.md, nuke.md "Ending the aftermath", faq.md) that the host's or an operator's
 * {@code /incoming clear} ends a past nuclear detonation — its cloud, smoke, fallout and black rain — for every player,
 * while an ordinary player's clear leaves it. Clients draw all of these from the detonations in {@link S2C.NukeSync}
 * ({@code ClientNuclear.sync}), and the server derives radiation and further ruins from {@link NuclearEvents}; so the
 * check is that a nuclear clear forgets the detonation on the server and sends a sync without it to the dimension's
 * players. Own batch: the clear is world-wide.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ClearAftermathGameTests {
    private static final BlockPos GROUND = new BlockPos(32, 11, 32);

    private ClearAftermathGameTests() {}

    @GameTest(template = "range", timeoutTicks = 20, batch = "clear_aftermath", skyAccess = true, manualOnly = true)
    public static void hostClearEndsPastDetonationForEveryone(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        StrikeGameTests.afterTest(h, () -> NuclearStrikes.resetForTest(level));
        BlockPos g = h.absolutePos(GROUND);
        // a 1 kt ground burst with fallout; added and cleared within this call, before any world tick works on it
        Detonation d = new Detonation(NuclearGameTests.nextId(level), Vec3.atBottomCenterOf(g), g.getY(), 1, true,
                level.getGameTime(), 0, 3, 20_000, 7, 1, true, Detonation.OLD_WAVE);
        NuclearEvents events = NuclearEvents.get(level);
        events.add(d, level);
        Watcher watcher = Watcher.in(level);
        try {
            ServerActions.clearAll(level.getServer(), false, "check: ordinary clear");
            h.assertTrue(events.detonations().contains(d), "an ordinary clear forgot the nuclear detonation");
            h.assertTrue(watcher.syncs.isEmpty(), "an ordinary clear resent the nuclear state");

            ServerActions.clearAll(level.getServer(), true, "check: host clear");
            h.assertTrue(events.detonations().isEmpty() && events.past().isEmpty(),
                    "host clear left detonations: " + events.detonations().size() + " active, " + events.past().size() + " past");
            h.assertTrue(events.cleared(d.id()) != null, "host clear forgot the ruins the blast had already caused");
            h.assertValueEqual(watcher.syncs.size(), 1, "nuclear syncs sent to a player in the dimension");
            h.assertTrue(watcher.syncs.getFirst().detonations().isEmpty(), "the player's client still gets the detonation: "
                    + watcher.syncs.getFirst().detonations());
        } finally {
            watcher.leave();
        }
        h.succeed();
    }

    /**
     * A {@link FakePlayer} in this dimension's player list (what {@code NuclearStrikes.sync(level)} sends to) and the
     * server's, recording {@link S2C.NukeSync} and swallowing other packets; no login, no world presence, removed before
     * the next tick.
     */
    private static final class Watcher extends ServerGamePacketListenerImpl {
        final List<S2C.NukeSync> syncs = new ArrayList<>();
        private final ServerLevel level;
        private final ServerPlayer player;

        private Watcher(ServerLevel level, ServerPlayer player, Connection connection) {
            super(level.getServer(), connection, player, CommonListenerCookie.createInitial(player.getGameProfile(), false));
            this.level = level;
            this.player = player;
        }

        static Watcher in(ServerLevel level) {
            FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "clear-watcher"));
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            new EmbeddedChannel(connection);
            Watcher watcher = new Watcher(level, player, connection);
            level.players().add(player);
            return watcher;
        }

        void leave() {
            level.players().remove(player);
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketSendListener listener) {
            if (packet instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof S2C.NukeSync sync) syncs.add(sync);
        }
    }

    /**
     * What the blast already did still happens after an operator's clear: a mob the front reached before the clear, whose
     * hit still waited for the budget (held here), is hit after the clear; the front travels no farther. Own batch: the
     * clear is world-wide.
     */
    @GameTest(template = "range", timeoutTicks = 600, batch = "nuke_clear_hits", skyAccess = true, manualOnly = true)
    public static void clearKeepsHitsTheFrontAlreadyCaused(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        NuclearWorld w = NuclearWorld.get(level);
        StrikeGameTests.afterTest(h, () -> {
            w.holdFrontHitsForTest(false);
            NuclearStrikes.resetForTest(level);
        });
        Vec3 at = Vec3.atBottomCenterOf(h.absolutePos(GROUND));
        net.minecraft.world.entity.animal.Cow cow = h.spawn(net.minecraft.world.entity.EntityType.COW, GROUND);
        // a small burst to the west whose front crosses the cow a few ticks from now at three times the hit minimum, and a
        // second cow farther east, still inside the hit range, that the front would cross at least a tick later (arrival
        // a whole tick apart falls on a later tick; the clear comes on the tick the near cow's hit is queued, and the check
        // below refuses a setup where the far cow was already reached)
        Detonation plan = new Detonation(0, at, at.y, 0.1, true, 0, 0, 0, 20_000, 0, 0.1f, false, 0.35f);
        double radius = plan.groundRange(3 * Detonation.HIT_KPA);
        Vec3 origin = at.add(-radius, 0, 0);
        int gap = 2;
        while (plan.arrivalTicks(radius + gap) - plan.arrivalTicks(radius) < 1) gap++;
        h.assertTrue(radius + gap + 1 < plan.groundRange(Detonation.HIT_KPA) && gap <= 30, "no place for the far cow inside the hit range: gap " + gap);
        net.minecraft.world.entity.animal.Cow beyond = h.spawn(net.minecraft.world.entity.EntityType.COW, GROUND.east(gap));
        double farAt = radius + gap + 1;
        w.holdFrontHitsForTest(true);
        Detonation d = new Detonation(NuclearGameTests.nextId(level), origin, origin.y, plan.yieldKt(), true, level.getGameTime(), 0, 0,
                20_000, 0, plan.scale(), false, plan.wave());
        NuclearEvents.get(level).add(d, level);
        boolean[] cleared = {false};
        h.succeedWhen(() -> {
            if (!cleared[0]) {
                if (w.queuedFrontHitsForTest(d.id()) == 0) h.fail("waiting for the front to reach the cow");
                h.assertFalse(blasted(cow, d), "the held hit was worked before the clear");
                h.assertTrue(w.queuedFrontHitsForTest(d.id()) == 1, "the front reached the far cow before the clear: not a check of the reach");
                ServerActions.clearAll(level.getServer(), true, "check: clear with queued front hits");
                h.assertTrue(w.queuedFrontHitsForTest(d.id()) > 0, "the clear dropped the queued front hit");
                cleared[0] = true;
                w.holdFrontHitsForTest(false);
                h.fail("cleared; waiting for the hit");
            }
            h.assertTrue(blasted(cow, d), "the cow the front reached before the clear was never hit");
            // judge the far cow only once an unstopped front would have reached it
            if (level.getGameTime() < d.gameTime() + (long) Math.ceil(d.arrivalTicks(farAt)) + 2) h.fail("waiting past the far cow's arrival");
            h.assertTrue(w.queuedFrontHitsForTest(d.id()) == 0, "hits still queued");
            h.assertFalse(blasted(beyond, d), "the front kept travelling after the clear");
        });
    }

    private static boolean blasted(net.minecraft.world.entity.LivingEntity e, Detonation d) {
        return e.getData(ua.zentix.incoming.registry.ModAttachments.NUKE_SEEN).blasted(d.id());
    }

    /** Craft the front caught keep their queued explosion through the clear, as bodies do (craft need Aeronautics: the queue alone). */
    @GameTest(template = "range", timeoutTicks = 20, batch = "nuke_clear_hits", skyAccess = true, manualOnly = true)
    public static void clearKeepsQueuedCraftBlasts(GameTestHelper h) throws ReflectiveOperationException {
        ServerLevel level = h.getLevel();
        Vec3 at = Vec3.atBottomCenterOf(h.absolutePos(GROUND));
        Detonation d = new Detonation(-7, at, at.y, 0.1, true, level.getGameTime(), 0, 0, 20_000, 0, 0.1f, false, 0.35f);
        Class<?> type = Class.forName("ua.zentix.incoming.nuclear.world.BlastFront");
        var make = type.getDeclaredConstructor();
        make.setAccessible(true);
        Object front = make.newInstance();
        var hit = Class.forName("ua.zentix.incoming.nuclear.world.BlastFront$AircraftHit").getDeclaredConstructor(Detonation.class, Vec3.class, float.class);
        hit.setAccessible(true);
        var queue = type.getDeclaredField("aircraft");
        queue.setAccessible(true);
        @SuppressWarnings("unchecked")
        java.util.ArrayDeque<Object> aircraft = (java.util.ArrayDeque<Object>) queue.get(front);
        aircraft.add(hit.newInstance(d, at.add(0, 20, 0), 12f));
        var stop = type.getDeclaredMethod("stopFronts");
        stop.setAccessible(true);
        stop.invoke(front);
        var queued = type.getDeclaredMethod("queued", int.class);
        queued.setAccessible(true);
        h.assertTrue((int) queued.invoke(front, d.id()) == 1, "the clear dropped the craft's queued blast");
        h.succeed();
    }
}
