package ua.zentix.incoming.scenario;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;

/** A Vista television tied to a viewfinder without the player's hands (the mod is there only with {@code INCOMING_BESIDE=vista,moonlight}). */
final class VistaFeeds {
    private VistaFeeds() {}

    /** The feed of {@code finder} on {@code tv}, null while the client has not both blocks. */
    @Nullable
    static Object connect(ClientLevel level, BlockPos finder, BlockPos tv) {
        Object vf = level.getBlockEntity(finder), screen = level.getBlockEntity(tv);
        if (vf == null || screen == null) return null;
        try {
            Class<?> sourceClass = Class.forName("net.mehvahdjukaar.vista.client.video_source.LiveFeedVideoSource");
            Object source = sourceClass.getConstructor(vf.getClass()).newInstance(vf);
            Field field = screen.getClass().getDeclaredField("videoSource");
            field.setAccessible(true);
            field.set(screen, source);
            screen.getClass().getMethod("setHasEnergy", boolean.class).invoke(screen, true);
            Class<?> size = Class.forName("net.mehvahdjukaar.moonlight.api.util.math.Vec2i");
            Class<?> manager = Class.forName("net.mehvahdjukaar.vista.client.textures.perspective.LiveFeedTexturesManager");
            Object id = vf.getClass().getMethod("getBroadcastUUID").invoke(vf);
            return manager.getMethod("createHandle", java.util.UUID.class, size).invoke(null, id, size.getConstructor(int.class, int.class).newInstance(12, 12));
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException("Vista fixture API changed", ex); }
    }

    /** Asks for the feed's next picture. */
    static void draw(Object feed) {
        try {
            Method get = Arrays.stream(feed.getClass().getMethods()).filter(m -> m.getName().equals("getTexture") && m.getParameterCount() == 3).findFirst().orElseThrow();
            get.invoke(feed, null, true, false);
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }
}
