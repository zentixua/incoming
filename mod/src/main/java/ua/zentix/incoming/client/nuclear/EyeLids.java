package ua.zentix.incoming.client.nuclear;

import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.fx.Flash;
import ua.zentix.incoming.client.nuclear.moment.Moment;
import ua.zentix.scene.view.FxViews;

/**
 * The player's own eyes at a nuclear flash, by the scene's clock. {@code eyesShut}: shut, the light comes red through the lids, white-hot at first; then a blurred slit between
 * two soft edges. Never black: what covers the picture is lit skin. {@code glare}: what the eyes see is overexposed and golden, drawn before the hand, so the arm stays dark
 * against it. Presentation. First person only.
 */
public final class EyeLids {
    private static final int COLUMNS = 40, ROWS = 36;
    /** How far a lid's edge fades, share of the screen's height. */
    private static final float SOFT = .40f;

    private EyeLids() {}

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Moment lead = NukeMoment.lead();
        // no flash on the screen at all: no red glow either
        float shut = (float) (NukeMoment.weights().eyesShut() * before(lead) * Math.min(1, 4 * IncomingConfig.CLIENT.flash.get()));
        if (shut <= .002f || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
        float x = lead == null || Double.isNaN(lead.x()) ? .5f : (float) Math.clamp(lead.x(), -.3, 1.3), y = lead == null || Double.isNaN(lead.y()) ? .4f : (float) Math.clamp(lead.y(), -.3, 1.3);
        float glare = Math.max(.34f, EyeShieldHand.glare()), hot = NukeFlash.hot(delta.getGameTimeDeltaPartialTick(false)), bright = Flash.calm() ? .4f : .4f + .6f * IncomingConfig.CLIENT.flash.get().floatValue();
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

    /**
     * How white the light through the lids still is, 0..1: white, amber, then red (presentation: a film holds the white for seconds).
     *
     * @param x how many times brighter than the picture is set for the flash still is ({@code NukeFlash.overexposure}); its logarithm falls evenly, the light itself a hundredfold in
     *          a few frames
     */
    static float hot(double x) {
        double white = 1 - 1 / x;
        return (float) (.62 * white * white + .38 * EyeShield.smooth(Math.log(x) / Math.log(100) / 1.25));
    }

    private static void put(BufferBuilder b, Matrix4f m, int i, int j, int w, int h, float shut, float ballX, float ballY, float wide, float glare, float hot, float bright) {
        float x = i / (float) COLUMNS, y = j / (float) ROWS;
        float dx = (x - ballX) * wide, dy = y - ballY, near = (float) Math.exp(-(dx * dx + dy * dy) / .35f);
        float[] c = colour(near, glare, hot);
        b.addVertex(m, x * w, y * h, 0).setColor(c[0] * bright, c[1] * bright, c[2] * bright, cover(x, y, shut));
    }

    /** The world past the arm, before the hand is drawn: it burns out into gold, most round the ball. */
    public static void glare(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        Moment lead = NukeMoment.lead();
        float k = (float) NukeMoment.weights().glare() * before(lead) * IncomingConfig.CLIENT.flash.get().floatValue() * (Flash.calm() ? .3f : 1);
        if (k <= .004f || FxViews.secondary() || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
        float x = lead == null || Double.isNaN(lead.x()) ? .5f : (float) Math.clamp(lead.x(), -.5, 1.5), y = lead == null || Double.isNaN(lead.y()) ? .4f : (float) Math.clamp(lead.y(), -.5, 1.5);
        var window = Minecraft.getInstance().getWindow();
        float wide = window.getWidth() / (float) Math.max(1, window.getHeight());
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.getModelViewStack().pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        // less of the picture's blue and green, then it all times (1 + gain), then the light scattered in the eye itself; the ball stays the brightest thing in it
        RenderSystem.blendFuncSeparate(SourceFactor.DST_COLOR, DestFactor.ZERO, SourceFactor.ZERO, DestFactor.ONE);
        field(x, y, wide, near -> new float[]{1, 1 - k * (.40f - .04f * near), 1 - k * (.74f - .08f * near)});
        RenderSystem.blendFuncSeparate(SourceFactor.DST_COLOR, DestFactor.ONE, SourceFactor.ZERO, DestFactor.ONE);
        field(x, y, wide, near -> new float[]{k * .50f, k * .42f, k * .30f});
        RenderSystem.blendFuncSeparate(SourceFactor.ONE, DestFactor.ONE, SourceFactor.ZERO, DestFactor.ONE);
        field(x, y, wide, near -> new float[]{k * (.09f + .07f * near), k * (.035f + .035f * near), k * .01f * near});
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
    }

    /** Who has turned from the ball opens the eyes: 1 while it is in view, 0 from a right angle on. */
    private static float before(@Nullable Moment lead) {
        if (lead == null) return 1;
        double angle = Math.toDegrees(Math.acos(Math.cos(Math.toRadians(lead.right())) * Math.cos(Math.toRadians(lead.up()))));
        return 1 - smooth((float) ((angle - 58) / 30));
    }

    private interface Tint { float[] at(float near); }

    /** The whole screen, coloured by how near a place is to the ball's. */
    private static void field(float ballX, float ballY, float wide, Tint tint) {
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int j = 0; j < ROWS; j++) for (int i = 0; i < COLUMNS; i++) for (int c = 0; c < 4; c++) {
            float x = (i + (c == 2 || c == 3 ? 1 : 0)) / (float) COLUMNS, y = (j + (c == 1 || c == 2 ? 1 : 0)) / (float) ROWS;
            float dx = (x - ballX) * wide, dy = y - ballY;
            float[] t = tint.at((float) Math.exp(-(dx * dx + dy * dy) / .16f));
            b.addVertex(2 * x - 1, 1 - 2 * y, 0).setColor(t[0], t[1], t[2], 1);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /** How much of the picture the lids take at this place of the screen (fractions of it, y down), 0..1. */
    static float cover(float x, float y, float shut) {
        float in = Math.min(1, shut * 4);
        // no drawn oval: the two edges bend differently, neither in the middle, and the lashes blur them unevenly
        float u = 2 * x - .86f, l = 2 * x - 1.22f;
        float upper = lid(shut, -.24f, .19f, .50f, 1.02f) + in * (.055f * u * u + .012f * (float) Math.sin(9 * x + 1)), lower = lid(shut, -.24f, .11f, .36f, .84f) + in * (.035f * l * l + .010f * (float) Math.sin(7 * x));
        float soft = SOFT + .05f * (float) Math.sin(5 * x + 2);
        float a = 1 - smooth((y - upper + soft / 2) / soft), c = 1 - smooth((1 - y - lower + soft / 2) / soft);
        return 1 - (1 - a) * (1 - c);
    }

    /** Where the middle of a lid's edge is: open, as the ball is first seen, a slit, shut. */
    private static float lid(float shut, float open, float half, float slit, float closed) {
        return shut < .4f ? open + (half - open) * shut / .4f : shut < .74f ? half + (slit - half) * (shut - .4f) / .34f : slit + (closed - slit) * (shut - .74f) / .26f;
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
