package ua.zentix.matter;

import com.mojang.blaze3d.platform.GlStateManager;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;

import java.util.ArrayList;
import java.util.List;

/**
 * What the matter pass changes of the context, as it was before: Minecraft, Sodium, Iris with its pack's buffers and images, and Create's
 * renderer all go on from their own idea of it. Also for others that draw with OpenGL beside the engine. Read from OpenGL, not from the game's cache, which does not know half of it.
 */
public final class GlKeep {
    /** Texture, storage buffer and image units the engine's programs use. */
    static final int UNITS = 13, BUFFERS = 8, IMAGES = 7;
    /** Units {@link GlStateManager} knows ({@code TEXTURE_COUNT}). */
    private static final int GAMES = 12;
    private static final int[] TARGETS = {GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_3D, GL30C.GL_TEXTURE_2D_ARRAY};
    private static final int[] BINDINGS = {GL11C.GL_TEXTURE_BINDING_2D, GL12C.GL_TEXTURE_BINDING_3D, GL30C.GL_TEXTURE_BINDING_2D_ARRAY, GL33C.GL_SAMPLER_BINDING};
    private static final int[] UNPACK = {GL11C.GL_UNPACK_ALIGNMENT, GL11C.GL_UNPACK_ROW_LENGTH, GL11C.GL_UNPACK_SKIP_ROWS, GL11C.GL_UNPACK_SKIP_PIXELS, GL12C.GL_UNPACK_IMAGE_HEIGHT, GL12C.GL_UNPACK_SKIP_IMAGES};
    private static final int[] IMAGE = {GL42C.GL_IMAGE_BINDING_NAME, GL42C.GL_IMAGE_BINDING_LEVEL, GL42C.GL_IMAGE_BINDING_LAYERED, GL42C.GL_IMAGE_BINDING_LAYER, GL42C.GL_IMAGE_BINDING_ACCESS, GL42C.GL_IMAGE_BINDING_FORMAT};
    private static final int[] BLEND = {GL14C.GL_BLEND_SRC_RGB, GL14C.GL_BLEND_DST_RGB, GL14C.GL_BLEND_SRC_ALPHA, GL14C.GL_BLEND_DST_ALPHA};

    private final int active, program, array, unpackBuffer, buffer;
    private final int[] units = new int[UNITS * BINDINGS.length], unpack = new int[UNPACK.length], images = new int[IMAGES * IMAGE.length], blend = new int[4], view = new int[4], mask = new int[4];
    private final long[] buffers = new long[3 * BUFFERS];
    private final boolean blends, tests, writes, culls;

    /** Reads it all. */
    public GlKeep() {
        active = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE); program = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM); array = GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING);
        unpackBuffer = GL11C.glGetInteger(GL21C.GL_PIXEL_UNPACK_BUFFER_BINDING); buffer = GL11C.glGetInteger(GL43C.GL_SHADER_STORAGE_BUFFER_BINDING);
        for (int u = 0; u < UNITS; u++) { GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + u); for (int k = 0; k < BINDINGS.length; k++) units[u * BINDINGS.length + k] = GL11C.glGetInteger(BINDINGS[k]); }
        GL13C.glActiveTexture(active);
        for (int i = 0; i < unpack.length; i++) unpack[i] = GL11C.glGetInteger(UNPACK[i]);
        for (int i = 0; i < BUFFERS; i++) {
            buffers[3 * i] = GL30C.glGetIntegeri(GL43C.GL_SHADER_STORAGE_BUFFER_BINDING, i);
            if (buffers[3 * i] != 0) { buffers[3 * i + 1] = GL32C.glGetInteger64i(GL43C.GL_SHADER_STORAGE_BUFFER_START, i); buffers[3 * i + 2] = GL32C.glGetInteger64i(GL43C.GL_SHADER_STORAGE_BUFFER_SIZE, i); }
        }
        for (int i = 0; i < IMAGES; i++) for (int k = 0; k < IMAGE.length; k++) images[i * IMAGE.length + k] = GL30C.glGetIntegeri(IMAGE[k], i);
        for (int i = 0; i < 4; i++) blend[i] = GL11C.glGetInteger(BLEND[i]);
        GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, view); GL11C.glGetIntegerv(GL11C.GL_COLOR_WRITEMASK, mask);
        blends = GL11C.glIsEnabled(GL11C.GL_BLEND); tests = GL11C.glIsEnabled(GL11C.GL_DEPTH_TEST); writes = GL11C.glGetBoolean(GL11C.GL_DEPTH_WRITEMASK); culls = GL11C.glIsEnabled(GL11C.GL_CULL_FACE);
    }

    /** The engine's start: a sampler object left on a unit would filter its volumes, a bound buffer would feed its uploads. */
    public void clear() {
        for (int u = 0; u < UNITS; u++) GL33C.glBindSampler(u, 0);
        for (int i = 1; i < UNPACK.length; i++) GL11C.glPixelStorei(UNPACK[i], 0);
        GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, 0);
    }

    public void restore() {
        MatterGl.named(null);
        for (int u = 0; u < UNITS; u++) {
            // the game's cache ends with its twelfth unit: those past it are OpenGL's alone
            if (u < GAMES) { unit(GL13C.GL_TEXTURE0 + u); GlStateManager._bindTexture(units[u * BINDINGS.length]); } else GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + u);
            for (int k = 0; k < TARGETS.length; k++) GL11C.glBindTexture(TARGETS[k], units[u * BINDINGS.length + k]);
            GL33C.glBindSampler(u, units[u * BINDINGS.length + TARGETS.length]);
        }
        unit(active);
        for (int i = 0; i < unpack.length; i++) GL11C.glPixelStorei(UNPACK[i], unpack[i]);
        GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, unpackBuffer);
        for (int i = 0; i < BUFFERS; i++) {
            int b = (int) buffers[3 * i]; long size = buffers[3 * i + 2];
            if (size > 0) GL30C.glBindBufferRange(GL43C.GL_SHADER_STORAGE_BUFFER, i, b, buffers[3 * i + 1], size); else GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, i, b);
        }
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, buffer);
        for (int i = 0; i < IMAGES; i++) { int k = i * IMAGE.length; GL42C.glBindImageTexture(i, images[k], images[k + 1], images[k + 2] != 0, images[k + 3], images[k + 4], images[k + 5]); }
        GL20C.glUseProgram(program); GlStateManager._glBindVertexArray(array);
        if (blends) GlStateManager._enableBlend(); else GlStateManager._disableBlend();
        if (tests) GlStateManager._enableDepthTest(); else GlStateManager._disableDepthTest();
        if (culls) GlStateManager._enableCull(); else GlStateManager._disableCull();
        GlStateManager._depthMask(writes); GlStateManager._blendFuncSeparate(blend[0], blend[1], blend[2], blend[3]);
        GlStateManager._colorMask(mask[0] != 0, mask[1] != 0, mask[2] != 0, mask[3] != 0); GlStateManager._viewport(view[0], view[1], view[2], view[3]);
    }

    /**
     * To OpenGL and to the game's cache alike. Whoever drew may have moved only one of them: a cache that takes another unit for the active one
     * skips the next switch, and the game binds its texture to a unit nobody reads (seen with Sodium: cracks beside a fire came out in a foreign texture).
     */
    private static void unit(int unit) { GlStateManager._activeTexture(unit); GL13C.glActiveTexture(unit); }

    /** What differs from another reading, in words; empty: nothing. */
    List<String> differs(GlKeep o) {
        List<String> out = new ArrayList<>();
        int[] a = {active, program, array, unpackBuffer, buffer}, b = {o.active, o.program, o.array, o.unpackBuffer, o.buffer}; String[] n = {"active unit", "program", "vertex array", "unpack buffer", "storage buffer"};
        for (int i = 0; i < n.length; i++) if (a[i] != b[i]) out.add(n[i] + " " + a[i] + " -> " + b[i]);
        name(out, "texture binding", units, o.units); name(out, "unpack", unpack, o.unpack); name(out, "image", images, o.images); name(out, "blend", blend, o.blend); name(out, "viewport", view, o.view); name(out, "colour mask", mask, o.mask);
        for (int i = 0; i < buffers.length; i++) if (buffers[i] != o.buffers[i]) out.add("storage buffer " + i / 3 + ": " + buffers[i] + " -> " + o.buffers[i]);
        if (blends != o.blends || tests != o.tests || writes != o.writes || culls != o.culls) out.add("switches");
        return out;
    }

    private static void name(List<String> out, String what, int[] a, int[] b) { for (int i = 0; i < a.length; i++) if (a[i] != b[i]) out.add(what + " " + i + ": " + a[i] + " -> " + b[i]); }
}
