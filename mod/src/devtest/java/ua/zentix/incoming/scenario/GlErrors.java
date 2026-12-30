package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.opengl.GLDebugMessageCallback;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.Incoming;

import java.util.stream.Collectors;

/**
 * {@code -Dincoming.gl.errors=true}: every OpenGL error of a development client is told at once with the Java call that made it ({@code GL ERROR n}), in place of the game's own line, which
 * comes later and names no caller. A second line counts them a minute after the world came. In any client: {@code JAVA_TOOL_OPTIONS=-Dincoming.gl.errors=true}.
 */
@Mod(value = Incoming.MOD_ID, dist = Dist.CLIENT)
public final class GlErrors {
    /** Held here: the driver calls it. */
    private static GLDebugMessageCallback callback;
    private static int count;
    private int inWorld;

    public GlErrors() {
        if (Boolean.getBoolean("incoming.gl.errors")) NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void tick(ClientTickEvent.Post e) {
        if (callback == null) listen();
        if (Minecraft.getInstance().level != null && ++inWorld == 1200) Incoming.LOG.info("GL ERRORS in the first minute of the world and before: {}", count);
    }

    private static void listen() {
        GLCapabilities can = GL.getCapabilities();
        callback = GLDebugMessageCallback.create((source, type, id, severity, length, message, user) -> {
            if (type != GL43C.GL_DEBUG_TYPE_ERROR) return;
            String calls = StackWalker.getInstance().walk(s -> s.skip(1).filter(f -> !f.getClassName().startsWith("org.lwjgl")).limit(14)
                    .map(f -> "\n    " + f.getClassName() + "." + f.getMethodName() + ":" + f.getLineNumber()).collect(Collectors.joining()));
            Incoming.LOG.error("GL ERROR {}: {}{}", ++count, MemoryUtil.memUTF8(message, length), calls);
        });
        if (!can.OpenGL43) { Incoming.LOG.warn("GL ERRORS: this context cannot tell them"); return; }
        GL11C.glEnable(GL43C.GL_DEBUG_OUTPUT); GL11C.glEnable(GL43C.GL_DEBUG_OUTPUT_SYNCHRONOUS);
        GL43C.glDebugMessageControl(GL11C.GL_DONT_CARE, GL43C.GL_DEBUG_TYPE_ERROR, GL11C.GL_DONT_CARE, (int[]) null, true);
        GL43C.glDebugMessageCallback(callback, 0);
        Incoming.LOG.info("GL ERRORS: told with their callers from here on");
    }
}
