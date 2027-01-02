package ua.zentix.lab;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import ua.zentix.base.Base;
import ua.zentix.base.inside.EventsCheck;
import ua.zentix.blast.run.Shown;
import ua.zentix.fire.Fires;

/** Who is told of ordinary explosions, and in how many packets: near, far off, and who comes while the smoke stands. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class FarBlastGameTests {
    /** TNT of the game. */
    private static final double TNT = 19.2;

    /** A player the server believes to be there, and what he is told of explosions round a place. */
    private static final class Ear {
        final ServerPlayer player;
        final List<EventsCheck.Told> told = new ArrayList<>();
        /** Told of fires whose blocks he does not see. */
        boolean fires;

        Ear(GameTestHelper t, String name, Vec3 of, Vec3 at) {
            ServerLevel level = t.getLevel();
            var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name), false);
            player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
            Connection line = new Connection(PacketFlow.SERVERBOUND);
            new EmbeddedChannel(new ChannelOutboundHandlerAdapter() {
                @Override
                public void write(ChannelHandlerContext c, Object packet, ChannelPromise done) {
                    var news = EventsCheck.told(level, packet, Shown.TYPE);
                    // another test's smoke still stands within everyone's hearing
                    if (news != null && news.at().distanceTo(of) < 390) told.add(news);
                    fires |= packet instanceof ClientboundCustomPayloadPacket p && p.payload().type().id().equals(Base.id("far_fires"));
                    ReferenceCountUtil.release(packet);
                    done.setSuccess();
                }
            }, line);
            NetworkRegistry.configureMockConnection(line);
            level.getServer().getPlayerList().placeNewPlayer(line, player, cookie);
            player.setGameMode(GameType.SPECTATOR);
            player.teleportTo(at.x, at.y, at.z);
            // spawned at the world's spawn first: what he was told there is not what is asked
            told.clear();
            Own.after(t, this::leave);
        }

        void leave() {
            if (player.server.getPlayerList().getPlayers().contains(player)) player.connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(Component.empty()));
        }

        double kg() {
            return told.stream().mapToDouble(e -> ((Shown.Seen) e.state()).kg()).sum();
        }

        int bytes() {
            return told.stream().mapToInt(EventsCheck.Told::bytes).sum();
        }

        List<Shown.Beat> beats() {
            return told.stream().map(e -> (Shown.Seen) e.state()).flatMap(s -> s.beats().stream()).toList();
        }

        @Override
        public String toString() {
            return String.format(java.util.Locale.ROOT, "%d packets, %d bytes, %.0f kg, %d beats", told.size(), bytes(), kg(), beats().size());
        }
    }

    private static Vec3 place(GameTestHelper t, int n) {
        Vec3 at = new Vec3(1000 + 400 * n, 200, 20_000);
        int x = (int) at.x >> 4, z = (int) at.z >> 4;
        Own.hold(t, x - 2, z - 2, x + 2, z + 2);
        return at;
    }

    private static void tnt(ServerLevel level, Vec3 at) {
        BlastGameTests.on = true;
        level.explode(null, at.x, at.y, at.z, 4, Level.ExplosionInteraction.NONE);
    }

    /** A hundred TNT that light each other within a second and a half: each for who stands by, a few clouds with the beats of their sound for who is far, the same kilograms for all. */
    @GameTest(template = "pad", batch = "far_depot", timeoutTicks = 200)
    public static void aDepotIsAFewPacketsFarOff(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        Vec3 o = place(t, 0);
        Ear near = new Ear(t, "near", o, o.add(100, 0, 0)), edge = new Ear(t, "edge", o, o.add(0, 0, 1000)), far = new Ear(t, "far", o, o.add(-5000, 0, 0)), away = new Ear(t, "away", o, o.add(0, 0, 40_000));
        Random dice = new Random(1);
        for (int i = 0; i < 100; i++) {
            Vec3 at = o.add(dice.nextInt(24) - 12, dice.nextInt(4), dice.nextInt(24) - 12);
            t.runAfterDelay(5 + dice.nextInt(30), () -> tnt(level, at));
        }
        Ear[] later = new Ear[1];
        t.runAfterDelay(80, () -> {
            System.out.println("LAB far depot: near " + near + "; at 1000 m " + edge + "; at 5000 m " + far);
            t.assertTrue(near.told.size() >= 40 && near.beats().isEmpty(), "near: " + near);
            t.assertTrue(edge.told.size() >= 2 && edge.told.size() <= 6, "at 1000 m: " + edge);
            t.assertTrue(far.told.equals(edge.told), "at 5000 m: " + far);
            t.assertTrue(edge.bytes() < 600, "bytes: " + edge);
            for (Ear e : List.of(near, edge)) t.assertTrue(Math.abs(e.kg() - 100 * TNT) < 1, "kilograms: " + e);
            t.assertTrue(edge.beats().size() >= 5 && Math.abs(edge.beats().stream().mapToDouble(Shown.Beat::kg).sum() + TNT - 100 * TNT) < 25, "beats: " + edge.beats());
            t.assertTrue(away.told.isEmpty(), "over the horizon: " + away);
            // who comes while it stands is given the clouds, at their age, and who was there nothing again
            later[0] = new Ear(t, "later", o, o.add(300, 0, 0));
            far.player.teleportTo(o.x + 200, o.y, o.z);
            near.player.teleportTo(o.x + 3000, o.y, o.z);
        });
        t.runAfterDelay(110, () -> {
            t.assertTrue(later[0].told.size() == edge.told.size() && later[0].told.stream().allMatch(e -> e.age() > 30), "who comes later: " + later[0]);
            t.assertTrue(far.told.size() == edge.told.size(), "who comes near: " + far);
            t.assertTrue(Math.abs(near.kg() - 100 * TNT) < 1, "who was there and walked off: " + near);
            near.leave();
            near.told.clear();
        });
        Ear[] back = new Ear[1];
        t.runAfterDelay(115, () -> back[0] = new Ear(t, "near", o, o.add(100, 0, 0)));
        t.runAfterDelay(135, () -> {
            t.assertTrue(back[0].told.size() == edge.told.size(), "who was there and comes back: " + back[0]);
            t.succeed();
        });
    }

    /** What a depot leaves burning is told of as far as its smoke is seen, and not where haze has closed. */
    @GameTest(template = "pad", batch = "far_fire", timeoutTicks = 400)
    public static void aFireIsToldAsFarAsItsSmokeIsSeen(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        Vec3 o = place(t, 4);
        Ear far = new Ear(t, "far", o, o.add(5000, 0, 0)), away = new Ear(t, "away", o, o.add(0, 0, 25_000));
        BlockPos.betweenClosedStream(BlockPos.containing(o), BlockPos.containing(o).offset(2, 2, 2)).map(BlockPos::immutable).toList().forEach(p -> level.setBlock(p, Blocks.OAK_PLANKS.defaultBlockState(), 2));
        Fires.light(level, BlockPos.containing(o), FireGameTests.cause(true));
        t.succeedWhen(() -> {
            t.assertTrue(far.fires, "at 5000 m nobody knows of it");
            t.assertTrue(!away.fires, "told through the haze");
        });
    }

    /** TNT that goes off all the time at one place is two packets a second at most, and one apart from it is its own. */
    @GameTest(template = "pad", batch = "far_farm", timeoutTicks = 300)
    public static void aPlaceThatNeverRestsStaysCalm(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        Vec3 o = place(t, 2);
        Ear far = new Ear(t, "far", o, o.add(2000, 0, 0));
        for (int i = 0; i < 200; i++) {
            int k = i;
            t.runAfterDelay(5 + i, () -> {
                for (int n = 0; n < 3; n++) tnt(level, o.add(8 * n, 0, 0));
                if (k == 100) tnt(level, o.add(0, 0, 300));
            });
        }
        t.runAfterDelay(230, () -> {
            System.out.println("LAB far farm: 600 TNT in ten seconds are " + far);
            var apart = far.told.stream().filter(e -> e.at().z > o.z + 200).toList();
            t.assertTrue(apart.size() == 1 && Math.abs(((Shown.Seen) apart.getFirst().state()).kg() - TNT) < .1, "apart: " + apart);
            t.assertTrue(far.told.size() <= 23 && far.told.size() >= 15, "the farm: " + far);
            t.assertTrue(Math.abs(far.kg() - 601 * TNT) < 2, "kilograms: " + far);
            t.assertTrue(far.told.stream().map(e -> (Shown.Seen) e.state()).max(Comparator.comparingInt(s -> s.beats().size())).orElseThrow().beats().size() <= 4, "beats: " + far);
            t.succeed();
        });
    }
}
