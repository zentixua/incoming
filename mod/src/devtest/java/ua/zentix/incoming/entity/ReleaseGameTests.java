package ua.zentix.incoming.entity;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.gametest.StrikeGameTests;
import ua.zentix.incoming.gametest.scenario.InstantChunks;
import ua.zentix.incoming.guidance.BombDrop;
import ua.zentix.incoming.net.ClientHooks;
import ua.zentix.incoming.registry.ModEntities;
import ua.zentix.incoming.strike.FarFlights;
import ua.zentix.incoming.strike.VirtualFlights;

import java.lang.reflect.Proxy;
import java.util.Comparator;
import java.util.UUID;

/** What clients are told of a bomb and a spent booster leaving their carriers ({@link Release}); how they are drawn: {@code ReleaseTest}. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ReleaseGameTests {
    private static final TicketType<ChunkPos> HOLD = TicketType.create("incoming_release_test", Comparator.comparingLong(ChunkPos::toLong));

    private ReleaseGameTests() {}

    @GameTest(template = "range", timeoutTicks = 60, batch = "release", skyAccess = true, manualOnly = true)
    public static void bombIsSentWithItsPlaceInTheBay(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Vec3 start = Vec3.atCenterOf(h.absolutePos(new BlockPos(32, 11, 12)));
        BomberEntity plane = ModEntities.BOMBER.get().create(level);
        // inside the release line already: it drops on its first tick
        plane.launch(start, start.add(0, 0, 140), null, null);
        Vec3 before = plane.position();
        level.addFreshEntity(plane);
        BunkerBusterEntity[] bomb = {null};
        h.onEachTick(() -> {
            if (bomb[0] != null) return;
            var found = level.getEntitiesOfClass(BunkerBusterEntity.class, new AABB(before, before).inflate(40));
            if (found.isEmpty()) return;
            BunkerBusterEntity b = bomb[0] = found.getFirst();
            Release r = sent(b);
            h.assertTrue(b.phaseAge() == 0 && r != null && r.carrier() == plane.getId(), "the bomb does not name its B-2: " + r);
            h.assertValueEqual(b.getType().clientTrackingRange(), plane.getType().clientTrackingRange(), "chunks a client gets the bomb and its B-2 within");
            near(h, "the server's drop", before.add(0, -BombDrop.DROP_BELOW, 0), b.position());
            near(h, "the place of the drop", b.position(), r.at());
            near(h, "the B-2 at the drop", before, r.from());
            near(h, "the step after it", plane.position(), before.add(r.velocity()));
            near(h, "its speed from the first moment", r.velocity(), b.velocity());
            near(h, "in the bay", before.add(0, -1.4, 0), r.beside(0));
            near(h, "seen from afar at the same moment", plane.position().add(0, -1.4, 0), b.seenPosition());
        });
        h.succeedWhen(() -> h.assertTrue(bomb[0] != null, "no bomb"));
    }

    /** Dropped off-world where it could come into the world at once: both stay outside it till the bomb is well below, then come in together. */
    @GameTest(template = "range", timeoutTicks = 600, batch = "release_off_world", skyAccess = true, manualOnly = true)
    public static void bombDroppedOffWorldComesInWithItsBomber(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Vec3 start = Vec3.atCenterOf(h.absolutePos(new BlockPos(32, 5, 12)));
        ChunkPos middle = new ChunkPos(BlockPos.containing(start.add(0, 0, 60)));
        level.getChunkSource().addRegionTicket(HOLD, middle, 10, middle);
        StrikeGameTests.afterTest(h, () -> level.getChunkSource().removeRegionTicket(HOLD, middle, 10, middle));
        // in the background these 441 chunks can take longer than the test may last
        InstantChunks.settle(level);
        // unwatched, a B-2 off-world after its drop is removed
        FakePlayer watcher = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "watcher"));
        watcher.setPos(start);
        level.players().add(watcher);
        StrikeGameTests.afterTest(h, () -> level.players().remove(watcher));
        BomberEntity plane = ModEntities.BOMBER.get().create(level);
        StrikeProjectile[] bomb = {null};
        h.onEachTick(() -> {
            for (StrikeProjectile p : FarFlights.flights(level)) {
                if (p instanceof BunkerBusterEntity && !p.isRemoved() && p.position().distanceTo(start) < 400) bomb[0] = p;
            }
            if (bomb[0] != null && bomb[0].phaseAge() < 10) {
                h.assertTrue(plane.isVirtual() == bomb[0].isVirtual(), "the bomb is " + (bomb[0].isVirtual() ? "not " : "") + "in the world, its B-2 the other way, " + bomb[0].phaseAge() + " and " + plane.phaseAge() + " ticks after the drop");
            }
        });
        h.startSequence()
                .thenWaitUntil(() -> {
                    for (int z = 0; z <= 160; z += 16) h.assertTrue(level.isPositionEntityTicking(BlockPos.containing(start.add(0, 0, z))), "the ground ahead is not ticking");
                })
                .thenExecute(() -> {
                    // inside the release line already: it drops on its first tick
                    plane.launch(start, start.add(0, 0, 140), null, null);
                    VirtualFlights.launch(level, plane);
                })
                .thenWaitUntil(() -> {
                    h.assertTrue(bomb[0] != null && !plane.isVirtual(), "not in the world yet");
                    h.assertTrue(plane.getY() - bomb[0].getY() > 20, "in the world with the bomb " + (plane.getY() - bomb[0].getY()) + " blocks below");
                    bomb[0].discard();
                    plane.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = "range", timeoutTicks = 20, batch = "release", skyAccess = true, manualOnly = true)
    public static void boosterIsSentWithItsMissile(GameTestHelper h) {
        boosterIsSent(h, ModEntities.CRUISE_MISSILE.get().create(h.getLevel()));
    }

    @GameTest(template = "range", timeoutTicks = 20, batch = "release", skyAccess = true, manualOnly = true)
    public static void boosterIsSentWithItsJetShahed(GameTestHelper h) {
        boosterIsSent(h, ModEntities.SHAHED_238.get().create(h.getLevel()));
    }

    private static void boosterIsSent(GameTestHelper h, StrikeProjectile carrier) {
        ServerLevel level = h.getLevel();
        Vec3 at = Vec3.atCenterOf(h.absolutePos(new BlockPos(32, 30, 32)));
        carrier.moveTo(at.x, at.y, at.z, 0, 0);
        carrier.xo = at.x;
        carrier.yo = at.y;
        carrier.zo = at.z - 3.5;
        carrier.separate(level);
        var found = level.getEntitiesOfClass(SpentBoosterEntity.class, new AABB(at, at).inflate(10));
        h.assertTrue(found.size() == 1, "boosters: " + found.size());
        SpentBoosterEntity b = found.getFirst();
        Release r = sent(b);
        h.assertTrue(b.weapon() == carrier.weapon(), "a booster of " + b.weapon());
        h.assertTrue(r != null && r.carrier() == carrier.getId(), "the booster does not name its carrier: " + r);
        near(h, "its place", b.position(), r.at());
        near(h, "the carrier's place", at, r.from());
        near(h, "the carrier's step", new Vec3(0, 0, 3.5), r.velocity());
        b.discard();
        h.succeed();
    }

    /** An interceptor that comes back into view goes on from where the far view drew it, three ticks behind the place the server tells ({@code ComeInFlightTest}: how it goes on). */
    @GameTest(template = "range", timeoutTicks = 20, batch = "release", skyAccess = true, manualOnly = true)
    public static void interceptorComesIntoViewWhereItWasDrawn(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Vec3 at = Vec3.atCenterOf(h.absolutePos(new BlockPos(32, 30, 32))), step = new Vec3(0, 2, 9);
        InterceptorEntity sent = ModEntities.INTERCEPTOR.get().create(level), comes = ModEntities.INTERCEPTOR.get().create(level);
        sent.setDeltaMovement(step);
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess(), ConnectionType.NEOFORGE);
        sent.writeSpawnData(buf);
        comes.setPos(at);
        ClientHooks was = ClientHooks.get();
        // asked and answered in this call: nobody else sees them
        ClientHooks.set((ClientHooks) Proxy.newProxyInstance(ClientHooks.class.getClassLoader(), new Class<?>[]{ClientHooks.class}, (proxy, method, args) ->
                method.getName().equals("drawnFlight") ? ArrivalQueue.Way.straight((Vec3) args[1], 0, 0, (Vec3) args[4], at.subtract(step.scale(3))) : null));
        try {
            comes.readSpawnData(buf);
        } finally {
            ClientHooks.set(was);
            buf.release();
        }
        near(h, "where it was drawn", at.subtract(step.scale(3)), comes.position());
        h.succeed();
    }

    /** As the spawn's entity data carries it. */
    @Nullable
    private static Release sent(Entity e) {
        for (SynchedEntityData.DataValue<?> v : e.getEntityData().getNonDefaultValues()) {
            if (v.value() instanceof CompoundTag tag) return Release.load(tag);
        }
        return null;
    }

    private static void near(GameTestHelper h, String what, Vec3 expected, Vec3 is) {
        h.assertTrue(expected.distanceTo(is) < 0.1, what + ": expected " + expected + ", is " + is);
    }
}
