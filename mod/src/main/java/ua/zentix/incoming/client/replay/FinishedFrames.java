package ua.zentix.incoming.client.replay;

import ua.zentix.incoming.Incoming;

import java.lang.reflect.Field;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Voxy draws a frame only once every far mesh it needs is ready, while a video of recorded far land is exported: else its first pictures show the land the replay stood at before. Voxy has
 * this way of drawing (its {@code FREX} users) and Flashback asks for it when it exports, but through an entry point of Fabric that Roxy looks for in Voxy's own jar only, so on NeoForge
 * the word does not arrive.
 */
final class FinishedFrames {
    private static final String US = "incoming";
    private static boolean on, broken;
    private static volatile long ticked;

    private FinishedFrames() {}

    /** Client tick; {@code patience}: seconds without another after which a frame is taken for one that is never finished (Voxy with no room for meshes left waits for ever). */
    @SuppressWarnings("unchecked")
    static void want(boolean wanted, int patience) {
        ticked = System.nanoTime();
        if (wanted == on || broken) return;
        on = wanted;
        try {
            Field users = Class.forName("me.cortex.voxy.client.VoxyClient").getDeclaredField("FREX");
            users.setAccessible(true);
            Set<String> who = (Set<String>) users.get(null);
            synchronized (FinishedFrames.class) {
                if (!wanted) who.remove(US);
                else if (who.add(US)) watch(who, patience);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            broken = true;
            Incoming.LOG.warn("Voxy: a video's first frames may show far land that is not finished ({})", e.toString());
        }
    }

    /** From a thread of its own: the game's stands in the frame. */
    private static void watch(Set<String> who, int patience) {
        CompletableFuture.delayedExecutor(5, TimeUnit.SECONDS).execute(() -> {
            synchronized (FinishedFrames.class) {
                if (!who.contains(US)) return;
                if (System.nanoTime() - ticked < TimeUnit.SECONDS.toNanos(patience)) {
                    watch(who, patience);
                    return;
                }
                who.remove(US);
            }
            Incoming.LOG.warn("Voxy did not finish a frame in {} s: this video is made without waiting for its far meshes", patience);
        });
    }
}
