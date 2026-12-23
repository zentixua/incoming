package ua.zentix.base.inside;

import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.connection.ConnectionType;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Running;

/** For GameTests: an event goes through its packets as to a client, and this level plays the client. */
public final class EventsCheck {
    private EventsCheck() {}

    private static RegistryFriendlyByteBuf wire(ServerLevel level) {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess(), ConnectionType.NEOFORGE);
    }

    public static void began(ServerLevel level, int id, Running.Type<?> type, Cause cause, Vec3 at, long age, Object state) {
        var b = wire(level);
        Events.Began.CODEC.encode(b, new Events.Began(id, type, cause, at, age, state));
        Events.began(level, Events.Began.CODEC.decode(b));
    }

    public static void changed(ServerLevel level, int id, Running.Type<?> type, Object state) {
        var b = wire(level);
        Events.Changed.CODEC.encode(b, new Events.Changed(id, type, state));
        Events.changed(level, Events.Changed.CODEC.decode(b));
    }

    public static void ended(ServerLevel level, int id) {
        Events.ended(level, id);
    }
}
