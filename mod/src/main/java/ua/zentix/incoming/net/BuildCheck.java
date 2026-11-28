package ua.zentix.incoming.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import ua.zentix.incoming.Incoming;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Client and server compare their Incoming builds on join. A candidate jar and its release share version and
 * {@link IncomingNetwork#PROTOCOL}, so NeoForge lets them connect; only the build id (git tree of {@code mod/}, written by
 * build.gradle into {@code assets/incoming/build.properties}) tells them apart. A player whose build differs gets one
 * chat line naming both builds; the server logs it. The payload is optional: clients without it (any release up to
 * 3.14.0) still join, and the server tells them their build is older.
 */
public final class BuildCheck {
    private BuildCheck() {}

    /** Build of a jar: release version and source id ({@code unknown} outside git). */
    public record Build(String version, String id) {
        public static final StreamCodec<ByteBuf, Build> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(64), Build::version, ByteBufCodecs.stringUtf8(64), Build::id, Build::new);

        /** Different builds, as far as both ids are known: a build without git (unknown) compares by version only. */
        public boolean differs(Build other) {
            if (!version.equals(other.version)) return true;
            return known() && other.known() && !id.equals(other.id);
        }

        boolean known() {
            return !id.isEmpty() && !id.equals("unknown");
        }

        @Override public String toString() {
            return known() ? version + " (" + id + ")" : version;
        }

        static Build read(InputStream in) throws IOException {
            Properties p = new Properties();
            p.load(in);
            return new Build(p.getProperty("version", "unknown"), p.getProperty("build", "unknown"));
        }
    }

    /** Client → server once after joining: the client's build. */
    public record Hello(Build build) implements CustomPacketPayload {
        public static final Type<Hello> TYPE = new Type<>(Incoming.id("build"));
        public static final StreamCodec<ByteBuf, Hello> CODEC = Build.CODEC.map(Hello::new, Hello::build);
        @Override public Type<Hello> type() { return TYPE; }
    }

    private static Build own;

    /** This jar's build. */
    public static Build own() {
        if (own == null) {
            try (InputStream in = BuildCheck.class.getResourceAsStream("/assets/incoming/build.properties")) {
                own = in == null ? new Build("unknown", "unknown") : Build.read(in);
            } catch (IOException e) {
                own = new Build("unknown", "unknown");
            }
        }
        return own;
    }

    /** Server: the client told its build. */
    public static void hello(Hello p, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer player && p.build().differs(own())) warn(player, p.build().toString());
    }

    /** Server: a client without this payload is a release older than this check. */
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer player && !player.connection.hasChannel(Hello.TYPE)) warn(player, null);
    }

    private static void warn(ServerPlayer player, String client) {
        String server = own().toString();
        Incoming.LOG.warn("Incoming build mismatch: {} has {}, server {}", player.getGameProfile().getName(),
                client == null ? "an older build" : client, server);
        // Fallback text: a client older than this check has no lang key
        Component line = client == null
                ? Component.translatableWithFallback("incoming.build.older",
                        "Your Incoming is older than this server's (server: %s). Update the mod to the server's version.", server)
                : Component.translatableWithFallback("incoming.build.mismatch",
                        "Your Incoming build differs from this server's (server: %s, you: %s). Install the server's build: strikes may look and sound different.",
                        server, client);
        player.sendSystemMessage(line.copy().withStyle(ChatFormatting.YELLOW));
    }
}
