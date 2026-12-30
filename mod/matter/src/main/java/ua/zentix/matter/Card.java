package ua.zentix.matter;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;

import java.util.regex.Pattern;

/**
 * What the driver says of itself, and whether programs of ours that compute may be given to it at all: the one answer for the smoke, the flames and the pieces of breaking houses,
 * had before the first of them is compiled.
 *
 * @param gl43 it has OpenGL 4.3
 */
public record Card(boolean gl43, String vendor, String renderer, String version) {
    /**
     * The open driver nouveau of old NVIDIA cards has OpenGL 4.3 and cannot carry the smoke: on an NVC1 (Mesa 25.2.8) its programs took 252 s to compile, each first run 300 ms, and then the game crashed
     * inside the driver in {@code glDispatchCompute}. It calls the card by its chip alone, "NV%02X" ({@code nouveau_screen_init} in Mesa's {@code nouveau_screen.c}, for nv50 and nvc0 alike), and its vendor is "Mesa", "nouveau" in
     * older versions. NVIDIA's own driver, and NVK through Zink ("zink Vulkan 1.4(NVIDIA … (MESA_NVK))"), give other names and are not meant.
     */
    private static final Pattern NOUVEAU = Pattern.compile("NV[0-9A-F]{2,3}");

    /** The driver of this game; null: nobody has asked yet. */
    static @Nullable Card here;

    /** The driver of this game. Render thread. */
    public static Card here() {
        if (here == null) here = new Card(GL.getCapabilities().OpenGL43, said(GL11C.GL_VENDOR), said(GL11C.GL_RENDERER), said(GL11C.GL_VERSION));
        return here;
    }

    private static String said(int what) { String s = GL11C.glGetString(what); return s == null ? "" : s.trim(); }

    /** Whether it is the open driver nouveau. */
    boolean nouveau() { return (vendor.equals("Mesa") || vendor.equals("nouveau")) && NOUVEAU.matcher(renderer).matches(); }

    /** Whether it can compute for us; if not, all goes as without OpenGL 4.3. */
    public boolean able() { return gl43 && !nouveau(); }

    /** Why it cannot, for the log. */
    String why() { return gl43 ? "the open driver nouveau (" + renderer + ", " + version + ") cannot carry it" : "needs OpenGL 4.3, this driver has " + version; }
}
