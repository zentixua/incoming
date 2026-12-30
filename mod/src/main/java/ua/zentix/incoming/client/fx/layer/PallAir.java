package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import ua.zentix.scene.view.OpenAir;

/** {@link OpenAir}'s window to the nuclear light's program. */
final class PallAir {
    /** Custom texture unit (ShaderInstance does not bind 3D textures). */
    static final int UNIT = 13;
    private static final int[] LOW = new int[3];

    private PallAir() {}

    /**
     * This frame's window to shader {@code s} ({@code on} — window valid this frame): texture at unit
     * {@link #UNIT} ({@code PallOpen}), {@code PallOpenAt} — lower corner relative to frame eye (xyz), window present (w),
     * {@code PallOpenWrap} — texture position of that corner. Call before shader drawing: numbers are sent by {@code apply},
     * the sampler's unit too ({@link LayerUnits}). A 3D texture on its own unit does not interfere with other
     * programs: different sampler types are forbidden only on the same unit within one program.
     */
    static void bind(ShaderInstance s, boolean on) {
        Vec3 eye = OpenAir.window(LOW);
        on &= eye != null;
        if (eye == null) eye = Vec3.ZERO;
        s.safeGetUniform("PallOpenAt").set((float) (LOW[0] - eye.x), (float) (LOW[1] - eye.y), (float) (LOW[2] - eye.z), on ? 1f : 0f);
        s.safeGetUniform("PallOpenWrap").set((float) Math.floorMod(LOW[0], OpenAir.SIZE_XZ), (float) Math.floorMod(LOW[1], OpenAir.SIZE_Y), (float) Math.floorMod(LOW[2], OpenAir.SIZE_XZ));
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + UNIT);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, on ? OpenAir.texture() : Empty3D.texture());
        GlStateManager._activeTexture(unit);
    }

    /** Off its unit again, for what the game draws next. */
    static void unbind() {
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + UNIT);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        GlStateManager._activeTexture(unit);
    }
}
