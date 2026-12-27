package ua.zentix.incoming.client.hud;

import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;

/** Simple HUD shapes from filled pixels ({@link GuiGraphics} provides only rectangles). */
public final class HudDraw {
    /** Map symbol outline: dark edge that keeps lines readable over any terrain (city, snow, water). */
    public static final int HALO = 0xB0000000;
    /** Dash and gap of a dashed line, pixels. */
    private static final float DASH = 8, GAP = 5;

    private HudDraw() {}

    /** Segment of thickness {@code width}: rectangle rotated along the segment. */
    public static void line(GuiGraphics g, float x0, float y0, float x1, float y1, int width, int color) {
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.5f) return;
        g.pose().pushPose();
        g.pose().translate(x0, y0, 0);
        g.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        int half = width / 2;
        g.fill(0, -half, Math.round(len), width - half, color);
        g.pose().popPose();
    }

    /** Segment with {@link #HALO} outline. */
    public static void haloLine(GuiGraphics g, float x0, float y0, float x1, float y1, int width, int color) {
        line(g, x0, y0, x1, y1, width + 2, HALO);
        line(g, x0, y0, x1, y1, width, color);
    }

    /** Outlined dashed line: remaining track (projectile → target). At most 200 dashes. */
    public static void dashed(GuiGraphics g, float x0, float y0, float x1, float y1, int width, int color) {
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.5f) return;
        float period = Math.max(DASH + GAP, len / 200);
        float ux = dx / len, uy = dy / len;
        for (int pass = 0; pass < 2; pass++) {
            for (float s = 0; s < len; s += period) {
                float e = Math.min(len, s + period * DASH / (DASH + GAP));
                if (pass == 0) line(g, x0 + ux * s, y0 + uy * s, x0 + ux * e, y0 + uy * e, width + 2, HALO);
                else line(g, x0 + ux * s, y0 + uy * s, x0 + ux * e, y0 + uy * e, width, color);
            }
        }
    }

    /** Thin circle without an outline. */
    public static void circle(GuiGraphics g, float cx, float cy, float r, int color) {
        int n = (int) Math.max(24, Math.min(240, 2 * Math.PI * r / 5));
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n, b = 2 * Math.PI * (i + 1) / n;
            line(g, cx + (float) (Math.cos(a) * r), cy + (float) (Math.sin(a) * r), cx + (float) (Math.cos(b) * r), cy + (float) (Math.sin(b) * r), 1, color);
        }
    }

    /** Outlined circle of thickness {@code width}: area boundary (salvo spread, video range). */
    public static void ring(GuiGraphics g, float cx, float cy, float r, int width, int color) {
        if (r < 1) return;
        int steps = (int) Math.max(24, Math.min(360, 2 * Math.PI * r / 6));
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < steps; i++) {
                double a0 = 2 * Math.PI * i / steps, a1 = 2 * Math.PI * (i + 1) / steps;
                float x0 = cx + (float) (Math.cos(a0) * r), y0 = cy + (float) (Math.sin(a0) * r);
                float x1 = cx + (float) (Math.cos(a1) * r), y1 = cy + (float) (Math.sin(a1) * r);
                if (pass == 0) line(g, x0, y0, x1, y1, width + 2, HALO);
                else line(g, x0, y0, x1, y1, width, color);
            }
        }
    }

    /** Circle filled with {@code color} (translucency reveals the area below), by rows within the screen. */
    public static void disc(GuiGraphics g, float cx, float cy, float r, int color) {
        int y0 = Math.max(Math.round(cy - r), 0), y1 = Math.min(Math.round(cy + r), g.guiHeight());
        for (int y = y0; y < y1; y++) {
            float dy = y + 0.5f - cy;
            float half = (float) Math.sqrt(Math.max(0, r * r - dy * dy));
            g.fill(Math.round(cx - half), y, Math.round(cx + half), y + 1, color);
        }
    }

    /** Ring band between radii {@code r0} < {@code r1} filled with {@code color}, by rows within the screen. */
    public static void annulus(GuiGraphics g, float cx, float cy, float r0, float r1, int color) {
        int y0 = Math.max(Math.round(cy - r1), 0), y1 = Math.min(Math.round(cy + r1), g.guiHeight());
        for (int y = y0; y < y1; y++) {
            float dy = y + 0.5f - cy;
            float outer = (float) Math.sqrt(Math.max(0, r1 * r1 - dy * dy));
            float inner = (float) Math.sqrt(Math.max(0, r0 * r0 - dy * dy));
            int a = Math.max(Math.round(cx - outer), 0), b = Math.min(Math.round(cx + outer), g.guiWidth());
            int ia = Math.round(cx - inner), ib = Math.round(cx + inner);
            if (inner <= 0 || ia >= ib) {
                if (a < b) g.fill(a, y, b, y + 1, color);
                continue;
            }
            if (a < Math.min(ia, b)) g.fill(a, y, Math.min(ia, b), y + 1, color);
            if (Math.max(ib, a) < b) g.fill(Math.max(ib, a), y, b, y + 1, color);
        }
    }

    /** Dotted line: one dot every 6 pixels. */
    public static void dotted(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        double dx = x1 - x0, dy = y1 - y0, len = Math.sqrt(dx * dx + dy * dy);
        int steps = (int) Math.min(400, len / 6);
        for (int i = 1; i < steps; i++) {
            int x = x0 + (int) (dx * i / steps), y = y0 + (int) (dy * i / steps);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    /** Dotted circle: one dot per ~6 pixels of arc. */
    public static void dottedCircle(GuiGraphics g, double cx, double cy, double r, int color) {
        int steps = (int) Math.max(24, Math.min(720, 2 * Math.PI * r / 6));
        for (int i = 0; i < steps; i++) {
            double a = 2 * Math.PI * i / steps;
            int x = (int) Math.round(cx + Math.cos(a) * r), y = (int) Math.round(cy + Math.sin(a) * r);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    /** Square target frame with side {@code 2r + 1}. */
    public static void box(GuiGraphics g, int x, int y, int r, int color) {
        g.fill(x - r, y - r, x + r + 1, y - r + 1, color);
        g.fill(x - r, y + r, x + r + 1, y + r + 1, color);
        g.fill(x - r, y - r, x - r + 1, y + r + 1, color);
        g.fill(x + r, y - r, x + r + 1, y + r + 1, color);
    }

    /**
     * Flying object icon on a north-up map: aircraft arrow along Minecraft {@code yaw} (0° south, +Z),
     * with {@link #HALO} outline.
     */
    public static void heading(GuiGraphics g, int x, int y, float yaw, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        // Minecraft heading: 0° toward +Z (down the map), clockwise toward −X; clockwise screen rotation is positive.
        g.pose().mulPose(Axis.ZP.rotationDegrees(yaw + 180));
        g.fill(-2, -8, 2, 7, HALO);
        g.fill(-7, -2, 7, 2, HALO);
        g.fill(-4, 3, 4, 7, HALO);
        g.fill(-1, -7, 1, 6, color);
        g.fill(-6, -1, 6, 1, color);
        g.fill(-3, 4, 3, 6, color);
        g.pose().popPose();
    }

    /** Frame corners (x0, y0)–(x1, y1), outlined black: a quarter of the shorter side, 2 to 9 pixels. */
    public static void corners(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        int len = Math.clamp(Math.min(x1 - x0, y1 - y0) / 4, 2, 9);
        for (int pass = 0; pass < 2; pass++) {
            int o = 1 - pass, c = pass == 0 ? 0xFF000000 : color;
            for (int k = 0; k < 4; k++) {
                int x = k % 2 == 0 ? x0 : x1 - len, y = k < 2 ? y0 : y1 - 1, vx = k % 2 == 0 ? x0 : x1 - 1, vy = k < 2 ? y0 : y1 - len;
                g.fill(x - o, y - o, x + len + o, y + 1 + o, c);
                g.fill(vx - o, vy - o, vx + 1 + o, vy + len + o, c);
            }
        }
    }
}
