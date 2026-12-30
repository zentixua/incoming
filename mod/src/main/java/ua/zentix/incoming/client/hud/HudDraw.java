package ua.zentix.incoming.client.hud;

import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;

/** Simple HUD shapes from filled pixels ({@link GuiGraphics} provides only rectangles). */
public final class HudDraw {
    /** Map symbol outline: dark edge that keeps lines readable over any terrain (city, snow, water). */
    public static final int HALO = 0xB0000000;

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

    /** Thin circle without an outline. */
    public static void circle(GuiGraphics g, float cx, float cy, float r, int color) {
        int n = (int) Math.max(24, Math.min(240, 2 * Math.PI * r / 5));
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n, b = 2 * Math.PI * (i + 1) / n;
            line(g, cx + (float) (Math.cos(a) * r), cy + (float) (Math.sin(a) * r), cx + (float) (Math.cos(b) * r), cy + (float) (Math.sin(b) * r), 1, color);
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
