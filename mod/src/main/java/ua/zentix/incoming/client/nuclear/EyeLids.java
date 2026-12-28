package ua.zentix.incoming.client.nuclear;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.fx.Flash;
import ua.zentix.incoming.client.nuclear.moment.Moment;

/**
 * The player's own eyelids at a nuclear flash, by {@code eyesShut} of the scene's clock: shut, the light comes red through them, white-hot at first; half open, two soft dark
 * edges round the view. Presentation. Never black: what covers the picture is lit skin. Under the crosshair and the rest of the interface, first person only.
 */
public final class EyeLids {
    private static final int COLUMNS = 40, ROWS = 36;
    /** How far a lid's edge fades, share of the screen's height. */
    private static final float SOFT = .30f;

    private EyeLids() {}

    public static void render(GuiGraphics g, DeltaTracker delta) {
        float shut = (float) NukeMoment.weights().eyesShut();
        if (shut <= .002f || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
        Moment lead = NukeMoment.lead();
        float x = lead == null || Double.isNaN(lead.x()) ? .5f : (float) Math.clamp(lead.x(), -.3, 1.3), y = lead == null || Double.isNaN(lead.y()) ? .4f : (float) Math.clamp(lead.y(), -.3, 1.3);
        float glare = Math.max(.34f, EyeShieldHand.glare()), hot = hot(delta.getGameTimeDeltaPartialTick(false)), bright = Flash.calm() ? .4f : .4f + .6f * IncomingConfig.CLIENT.flash.get().floatValue();
        int w = g.guiWidth(), h = g.guiHeight();
        float wide = w / (float) Math.max(1, h);
        g.flush();
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int j = 0; j < ROWS; j++) for (int i = 0; i < COLUMNS; i++) {
            put(b, m, i, j, w, h, shut, x, y, wide, glare, hot, bright);
            put(b, m, i, j + 1, w, h, shut, x, y, wide, glare, hot, bright);
            put(b, m, i + 1, j + 1, w, h, shut, x, y, wide, glare, hot, bright);
            put(b, m, i + 1, j, w, h, shut, x, y, wide, glare, hot, bright);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.disableBlend();
    }

    /** The flash's own white, and the glow it leaves: white, amber, then red (presentation: a film holds the white for seconds). */
    private static float hot(float partial) {
        float white = NukeFlash.whiteness(partial);
        return Math.max(NukeFlash.cover(partial), .62f * white * white);
    }

    private static void put(BufferBuilder b, Matrix4f m, int i, int j, int w, int h, float shut, float ballX, float ballY, float wide, float glare, float hot, float bright) {
        float x = i / (float) COLUMNS, y = j / (float) ROWS;
        float dx = (x - ballX) * wide, dy = y - ballY, near = (float) Math.exp(-(dx * dx + dy * dy) / .35f);
        float[] c = colour(near, glare, hot);
        b.addVertex(m, x * w, y * h, 0).setColor(c[0] * bright, c[1] * bright, c[2] * bright, cover(x, y, shut));
    }

    /** How much of the picture the lids take at this place of the screen (fractions of it, y down), 0..1. */
    static float cover(float x, float y, float shut) {
        // an eye's slit: the corners close first
        float corner = (2 * x - 1) * (2 * x - 1) * .16f;
        float upper = lid(shut, -.17f, .11f, .95f) + corner * Math.min(1, shut * 4), lower = lid(shut, -.17f, .04f, .75f) + corner * Math.min(1, shut * 4);
        float a = 1 - smooth((y - upper + SOFT / 2) / SOFT), c = 1 - smooth((1 - y - lower + SOFT / 2) / SOFT);
        return 1 - (1 - a) * (1 - c);
    }

    /** Where the middle of a lid's edge is: open, half open, shut. */
    private static float lid(float shut, float open, float half, float closed) {
        return shut < .5f ? open + (half - open) * shut * 2 : half + (closed - half) * (shut - .5f) * 2;
    }

    /** The lit skin: {@code near} 1 before the ball, {@code glare} the ball's share of the light, {@code hot} how white the flash still is. */
    static float[] colour(float near, float glare, float hot) {
        float glow = glare * (.35f + .65f * near);
        float r = .15f + .78f * glow, g = .034f + .27f * glow * (.35f + .65f * near), b = .018f + .06f * glow;
        // through amber: green comes before blue
        float k = smooth(hot * (.7f + .3f * near)), amber = smooth(1.5f * hot * (.7f + .3f * near));
        return new float[]{r + (1 - r) * amber, g + (.90f - g) * (.35f * amber + .65f * k), b + (.74f - b) * k * k};
    }

    private static float smooth(float x) {
        float c = Math.clamp(x, 0, 1);
        return c * c * (3 - 2 * c);
    }
}
