package ua.zentix.incoming.client.fx.layer;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL43C;

/**
 * Names of the ball's passes for a tool that looks at the card's work from outside (tools/nsight.sh), under the flag the smoke has for its own: {@code -Dmatter.names=true}. Without it nothing is said to
 * the card. Each {@link #open} has its {@link #close} on every way out; groups may lie in each other.
 */
final class CardNames {
    private CardNames() {}

    private static final boolean ASKED = Boolean.getBoolean("matter.names");

    private static boolean on() { return ASKED && GL.getCapabilities().glPushDebugGroup != 0; }

    /** What the card is given from here on is {@code name}'s. */
    static void open(String name) { if (on()) GL43C.glPushDebugGroup(GL43C.GL_DEBUG_SOURCE_APPLICATION, 0, "ball " + name); }

    static void close() { if (on()) GL43C.glPopDebugGroup(); }
}
