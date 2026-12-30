package ua.zentix.incoming.client.hud;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/**
 * Simple HUD shapes from filled pixels ({@link GuiGraphics} provides only rectangles). Each goes out as one draw call: {@link GuiGraphics#fill} makes one of
 * every rectangle, and a circle has up to 240. {@link #rect}, {@link #segment} and {@link #corners} only fill the buffer; the shape made of them ends with {@link GuiGraphics#flush}.
 */
public final class HudDraw {
    private HudDraw() {}

    /** Segment of thickness {@code width}. */
    public static void line(GuiGraphics g, float x0, float y0, float x1, float y1, int width, int color) {
        segment(g, x0, y0, x1, y1, width, color);
        g.flush();
    }

    /** The same, left in the buffer. */
    public static void segment(GuiGraphics g, float x0, float y0, float x1, float y1, int width, int color) {
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.5f) return;
        // along the segment and across it, whole pixels long and wide
        float ux = dx / len, uy = dy / len, end = Math.round(len), low = -(width / 2), high = width + low;
        Matrix4f m = g.pose().last().pose();
        VertexConsumer to = g.bufferSource().getBuffer(RenderType.gui());
        to.addVertex(m, x0 + ux * end - uy * high, y0 + uy * end + ux * high, 0).setColor(color);
        to.addVertex(m, x0 + ux * end - uy * low, y0 + uy * end + ux * low, 0).setColor(color);
        to.addVertex(m, x0 - uy * low, y0 + ux * low, 0).setColor(color);
        to.addVertex(m, x0 - uy * high, y0 + ux * high, 0).setColor(color);
    }

    /** Rectangle as {@link GuiGraphics#fill}, left in the buffer. */
    public static void rect(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        Matrix4f m = g.pose().last().pose();
        VertexConsumer to = g.bufferSource().getBuffer(RenderType.gui());
        to.addVertex(m, x1, y1, 0).setColor(color);
        to.addVertex(m, x1, y0, 0).setColor(color);
        to.addVertex(m, x0, y0, 0).setColor(color);
        to.addVertex(m, x0, y1, 0).setColor(color);
    }

    /** Circle by a line of thickness {@code width}. */
    public static void circle(GuiGraphics g, float cx, float cy, float r, int width, int color) {
        int n = (int) Math.max(24, Math.min(240, 2 * Math.PI * r / 5));
        float x0 = cx + r, y0 = cy;
        for (int i = 1; i <= n; i++) {
            double a = 2 * Math.PI * i / n;
            float x1 = cx + (float) (Math.cos(a) * r), y1 = cy + (float) (Math.sin(a) * r);
            segment(g, x0, y0, x1, y1, width, color);
            x0 = x1;
            y0 = y1;
        }
        g.flush();
    }

    /** Circle filled with {@code color} (translucency reveals the area below), by rows within the screen. */
    public static void disc(GuiGraphics g, float cx, float cy, float r, int color) {
        int y0 = Math.max(Math.round(cy - r), 0), y1 = Math.min(Math.round(cy + r), g.guiHeight());
        for (int y = y0; y < y1; y++) {
            float dy = y + 0.5f - cy;
            float half = (float) Math.sqrt(Math.max(0, r * r - dy * dy));
            rect(g, Math.round(cx - half), y, Math.round(cx + half), y + 1, color);
        }
        g.flush();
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
                if (a < b) rect(g, a, y, b, y + 1, color);
                continue;
            }
            if (a < Math.min(ia, b)) rect(g, a, y, Math.min(ia, b), y + 1, color);
            if (Math.max(ib, a) < b) rect(g, Math.max(ib, a), y, b, y + 1, color);
        }
        g.flush();
    }

    /** Frame corners (x0, y0)–(x1, y1), outlined black: a quarter of the shorter side, 2 to 9 pixels; left in the buffer. */
    public static void corners(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        int len = Math.clamp(Math.min(x1 - x0, y1 - y0) / 4, 2, 9);
        for (int pass = 0; pass < 2; pass++) {
            int o = 1 - pass, c = pass == 0 ? 0xFF000000 : color;
            for (int k = 0; k < 4; k++) {
                int x = k % 2 == 0 ? x0 : x1 - len, y = k < 2 ? y0 : y1 - 1, vx = k % 2 == 0 ? x0 : x1 - 1, vy = k < 2 ? y0 : y1 - len;
                rect(g, x - o, y - o, x + len + o, y + 1 + o, c);
                rect(g, vx - o, vy - o, vx + 1 + o, vy + len + o, c);
            }
        }
    }
}
