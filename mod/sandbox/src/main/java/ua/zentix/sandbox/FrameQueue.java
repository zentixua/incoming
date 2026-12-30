package ua.zentix.sandbox;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.opengl.GL32C;

/**
 * Where the display presents nothing ({@code VGL_READBACK=none}, tools/soft_gl.sh) nothing holds the game back either, and hundreds of
 * frames pile up before the card: here a frame begins only once the card has finished the one three before it, as a swap chain holds it.
 */
final class FrameQueue {
    private static final long[] FENCES = new long[3];
    private static int next;

    private FrameQueue() {}

    static void hold() {
        if ("none".equals(System.getenv("VGL_READBACK"))) NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderFrameEvent.Pre e) -> begin());
    }

    private static void begin() {
        long oldest = FENCES[next];
        // the fence takes the place of the oldest and closes the frame before this one, its swap included
        FENCES[next] = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        next = (next + 1) % FENCES.length;
        if (oldest == 0) return;
        int state;
        do state = GL32C.glClientWaitSync(oldest, GL32C.GL_SYNC_FLUSH_COMMANDS_BIT, 1_000_000_000L);
        while (state == GL32C.GL_TIMEOUT_EXPIRED);
        GL32C.glDeleteSync(oldest);
    }
}
