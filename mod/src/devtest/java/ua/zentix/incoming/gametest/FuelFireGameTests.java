package ua.zentix.incoming.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.nuclear.model.FuelPool;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.Warheads;

/** The fuel a strike brings runs into its crater and, once that is full, over its edge: it burns on as many places as its law says; how it burns there is the fires library's ({@code FireTest}). */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FuelFireGameTests {
    /** The middle of the platform "range": the first air above its grass. */
    private static final BlockPos CENTER = new BlockPos(32, 12, 32);

    private FuelFireGameTests() {}

    /** Burning places of air within the strike's crater and round it. */
    static List<BlockPos> pool(ServerLevel level, Vec3 at) {
        List<BlockPos> out = new ArrayList<>();
        BlockPos c = BlockPos.containing(at);
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-8, -8, -8), c.offset(8, 4, 8)))
            if (level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p).getFluidState().isEmpty() && level.getBlockState(p).isAir() && Fires.burns(level, p)) out.add(p.immutable());
        return out;
    }

    private static void ground(GameTestHelper h, WeaponType weapon) {
        ServerLevel level = h.getLevel();
        // clods on the fuel would put it out: so it is in the game, but it is not what this is about
        BlastGameTests.withoutRubble(h);
        BlastGameTests.fireTicks(h);
        level.setWeatherParameters(24000, 0, false, false);
        Vec3 at = Vec3.atBottomCenterOf(h.absolutePos(CENTER));
        FuelPool law = weapon.spec().pool();
        Warheads.detonate(level, weapon, at, null, null);
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(level).impacts().isEmpty(), "the strike is still working");
            List<BlockPos> burns = pool(level, at);
            String got = String.format(Locale.ROOT, "%s: %d places burn, law %d", weapon, burns.size(), law.cells());
            Incoming.LOG.info("FUELFIRE {}", got);
            h.assertTrue(burns.size() == law.cells(), got);
            for (BlockPos p : burns)
                h.assertTrue(!level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty(), "fuel burns in the air: " + p.toShortString());
            h.assertTrue(burns.stream().anyMatch(p -> p.getY() < Math.floor(at.y)), "nothing burns in the crater itself");
        });
    }

    @GameTest(template = "range", timeoutTicks = 300, batch = "fuel_fire_drone", skyAccess = true, manualOnly = true)
    public static void droneFuelBurnsInItsCrater(GameTestHelper h) {
        ground(h, WeaponType.DRONE);
    }

    @GameTest(template = "range", timeoutTicks = 300, batch = "fuel_fire_missile", skyAccess = true, manualOnly = true)
    public static void missileFuelBurnsInItsCrater(GameTestHelper h) {
        ground(h, WeaponType.MISSILE);
    }

    /** On water the fuel spreads into a film that does not burn. */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "fuel_fire_water", skyAccess = true, manualOnly = true)
    public static void fuelOnWaterDoesNotBurn(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlastGameTests.fireTicks(h);
        BlockPos c = h.absolutePos(CENTER);
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-6, -3, -6), c.offset(6, -1, 6))) level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);
        Vec3 at = new Vec3(c.getX() + .5, c.getY() - .1, c.getZ() + .5);
        Warheads.detonate(level, WeaponType.DRONE, at, null, null);
        h.runAfterDelay(100, () -> {
            h.assertTrue(pool(level, at).isEmpty(), "fuel burns on the water: " + pool(level, at));
            h.succeed();
        });
    }

    /**
     * Records one custom payload type sent to a nearby player. The player is on the server list consulted by
     * {@code PacketDistributor.sendToPlayersNear}, without joining the level or receiving chunks and entities.
     */
    static final class Watcher<T extends CustomPacketPayload> extends ServerGamePacketListenerImpl {
        final List<T> got = new ArrayList<>();
        private final Class<T> payloadType;

        private Watcher(ServerPlayer player, Connection connection, Class<T> payloadType) {
            super(player.server, connection, player, CommonListenerCookie.createInitial(player.getGameProfile(), false));
            this.payloadType = payloadType;
        }

        static <T extends CustomPacketPayload> Watcher<T> near(GameTestHelper h, Vec3 pos, Class<T> payloadType) {
            return in(h, h.getLevel(), pos, payloadType);
        }

        /** A watcher at {@code pos} in {@code level} (any dimension). */
        static <T extends CustomPacketPayload> Watcher<T> in(GameTestHelper h, ServerLevel level, Vec3 pos, Class<T> payloadType) {
            FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "fuel-fire-watcher"));
            player.setPos(pos);
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            new EmbeddedChannel(connection);
            Watcher<T> watcher = new Watcher<>(player, connection, payloadType);
            // the list of players NeoForge is read-only: the list itself is a field
            List<ServerPlayer> players = ObfuscationReflectionHelper.getPrivateValue(PlayerList.class, level.getServer().getPlayerList(), "players");
            players.add(player);
            StrikeGameTests.afterTest(h, () -> players.remove(player));
            return watcher;
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketSendListener listener) {
            if (packet instanceof ClientboundCustomPayloadPacket custom && payloadType.isInstance(custom.payload())) {
                got.add(payloadType.cast(custom.payload()));
            }
        }
    }
}
