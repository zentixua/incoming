package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.renderer.ShaderInstance;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.fx.smoke.HazeFrame;

import java.nio.FloatBuffer;

/**
 * GPU side of the closed-form smooth haze prototype ({@link HazeFrame}): tile lists binned with this frame's matrices, the clump
 * table and the lists uploaded as one RGBA32F texture ({@link HazeFrame#WIDTH} texels a row, one layer), bound for the pall ray
 * ({@code fx_pall}: {@code HazeInfo}). The ray program already holds 16 samplers (GL 3.2's minimum), so the texture is a 3D
 * one read through the smoke grid's own sampler on its unit ({@link SmokePass#UNIT}) while that grid is empty; with a filled grid
 * the haze is not drawn this frame (prototype limit: the production design retires the grid for this matter, E0).
 */
public final class HazePass {
    private static int texture = -1;
    private static boolean failed, active;
    @Nullable
    private static FloatBuffer buffer;
    private static final float[] VP = new float[16];
    private static long nanosUpload;

    private HazePass() {}

    /** Bin and upload the frame's haze ({@code f} may be empty): false — nothing to draw. */
    static boolean prepare(@Nullable HazeFrame f, Matrix4f viewProjection, int w, int h, boolean gridFilled) {
        active = false;
        if (f == null || f.count == 0 || failed || gridFilled || !ensure()) return false;
        viewProjection.get(VP);
        f.bin(VP, w, h);
        long t0 = System.nanoTime();
        int rows = f.tileRow + (f.tilesX * f.tilesY * 4 + HazeFrame.WIDTH - 1) / HazeFrame.WIDTH;
        buffer.clear();
        buffer.put(f.texels, 0, rows * HazeFrame.WIDTH * 4).flip();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL12.glTexSubImage3D(GL12.GL_TEXTURE_3D, 0, 0, 0, 0, HazeFrame.WIDTH, rows, 1, GL11.GL_RGBA, GL11.GL_FLOAT, buffer);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        nanosUpload = System.nanoTime() - t0;
        active = true;
        return true;
    }

    static boolean active() {
        return active;
    }

    /** After {@link SmokePass#bind}: the haze texture on the grid's unit and its numbers (none: count 0). */
    static void bind(ShaderInstance s, @Nullable HazeFrame f) {
        boolean on = active && f != null;
        s.safeGetUniform("HazeInfo").set(on ? f.count : 0f, on ? f.tilesX : 0f, on ? f.tileSize : 16f, on ? f.tileRow : 0f);
        if (!on) return;
        // in place of the empty grid SmokePass.bind left on the unit (the program's SmokeGrid sampler reads it)
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + SmokePass.UNIT);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
        GlStateManager._activeTexture(unit);
    }

    public static String describe() {
        return String.format(java.util.Locale.ROOT, "upload %.2f ms%s", nanosUpload / 1e6, active ? "" : " (inactive)");
    }

    private static boolean ensure() {
        if (texture >= 0) return true;
        if (failed) return false;
        texture = GL11.glGenTextures();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL30.GL_RGBA32F, HazeFrame.WIDTH, HazeFrame.rowsTotal(), 1, 0, GL11.GL_RGBA, GL11.GL_FLOAT,
                (FloatBuffer) null);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        int error = GL11.glGetError();
        if (error != GL11.GL_NO_ERROR) {
            failed = true;
            Incoming.LOG.error("Smooth haze: texture not created (GL error {}), haze not drawn", error);
            return false;
        }
        buffer = MemoryUtil.memAllocFloat(HazeFrame.WIDTH * 4 * HazeFrame.rowsTotal());
        Incoming.LOG.info("Smooth haze: {} x {} RGBA32F table", HazeFrame.WIDTH, HazeFrame.rowsTotal());
        return true;
    }
}
