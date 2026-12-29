package ua.zentix.incoming.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Moment;
import ua.zentix.base.inside.Cleared;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.strike.ServerActions;

/** The libraries' {@code /clearsmoke} beside Incoming, and with {@code -PworldMods} beside all three mods that ask for it: who may, who is told, and that {@code /incoming clear} does it too. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ClearSmokeGameTests {
    private ClearSmokeGameTests() {}

    @GameTest(template = "pad", batch = "clear_smoke", manualOnly = true)
    public static void operatorsClearTheAirForEveryoneAndForWhoJoinsLater(GameTestHelper h) throws Exception {
        MinecraftServer server = h.getLevel().getServer();
        var commands = server.getCommands().getDispatcher();
        CommandSourceStack console = server.createCommandSourceStack().withSuppressedOutput();
        long now = server.overworld().getGameTime();
        Player there = new Player(h, true);
        var node = commands.getRoot().getChild(Cleared.COMMAND);
        h.assertTrue(node != null, "no such command");
        h.assertFalse(node.canUse(there.player.createCommandSourceStack()), "a player without rights clears the air");
        h.assertTrue(node.canUse(console), "the console may not");
        h.assertTrue(commands.execute(Cleared.COMMAND, console) == 1, "it did not work");
        h.assertTrue(there.told.equals(List.of(Cleared.AIR.word(now, true))), "the player there was told " + there.told);

        // told at the join, before the list of old strikes is shown
        Player later = new Player(h, false);
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(later.player, h.getLevel().dimension(), h.getLevel().dimension()));
        h.assertTrue(later.told.equals(List.of(Cleared.AIR.word(now, false))), "who came later was told " + later.told);
        h.succeed();
    }

    /** The whole clear of an operator takes ordinary smoke along; one that spares the nuclear, no operator's, leaves the others their smoke. */
    @GameTest(template = "pad", batch = "clear_smoke_incoming", manualOnly = true)
    public static void theClearOfAllStrikesClearsTheAir(GameTestHelper h) {
        Player there = new Player(h, true);
        ServerActions.clearAll(there.player.server, false, "check: ordinary clear");
        h.assertTrue(there.told.isEmpty(), "the smoke went with an ordinary clear");
        ServerActions.clearAll(there.player.server, true, "check: operator's clear");
        h.assertTrue(there.told.size() == 1 && there.told.getFirst().now(), "told " + there.told);
        h.succeed();
    }

    /** What the server says of it to a player who has no client. */
    private static final class Player extends ServerGamePacketListenerImpl {
        final List<Moment.Word> told = new ArrayList<>();

        Player(GameTestHelper h, boolean listed) {
            this(new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "smoke_" + UUID.randomUUID().toString().substring(0, 8)),
                    ClientInformation.createDefault()), new Connection(PacketFlow.SERVERBOUND));
            EmbeddedChannel channel = new EmbeddedChannel(connection);
            List<ServerPlayer> players = ObfuscationReflectionHelper.getPrivateValue(PlayerList.class, player.server.getPlayerList(), "players");
            if (listed) players.add(player);
            StrikeGameTests.afterTest(h, () -> {
                players.remove(player);
                channel.finish();
            });
        }

        private Player(ServerPlayer player, Connection connection) {
            super(player.server, connection, player, CommonListenerCookie.createInitial(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketSendListener listener) {
            if (packet instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof Moment.Word word && word.type() == Cleared.AIR.word(0, false).type()) told.add(word);
        }
    }
}
