package ua.zentix.incoming.client.map;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.hud.HudDraw;
import ua.zentix.incoming.client.ui.Ui;

import java.util.UUID;

/** Signs of the map: every one has a black edge, so it reads on any ground. */
public final class MapSymbols {
    private static final ResourceLocation ARROW = Incoming.id("map_arrow");

    private MapSymbols() {}

    /** Line with a black edge. */
    public static void line(GuiGraphics g, float x0, float y0, float x1, float y1, int color) {
        HudDraw.line(g, x0, y0, x1, y1, 3, Ui.BLACK);
        HudDraw.line(g, x0, y0, x1, y1, 1, color);
    }

    /** Dashes on a black line: the way of a weapon. */
    public static void path(GuiGraphics g, float x0, float y0, float x1, float y1, int color) {
        HudDraw.line(g, x0, y0, x1, y1, 3, Ui.BLACK);
        float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy), period = Math.max(8, len / 300);
        for (float s = 0; s < len; s += period) {
            float e = Math.min(len, s + period * 5 / 8);
            HudDraw.line(g, x0 + dx * s / len, y0 + dy * s / len, x0 + dx * e / len, y0 + dy * e / len, 1, color);
        }
    }

    public static void ring(GuiGraphics g, float x, float y, float r, int color) {
        circle(g, x, y, r, 3, Ui.BLACK);
        circle(g, x, y, r, 1, color);
    }

    private static void circle(GuiGraphics g, float cx, float cy, float r, int width, int color) {
        int n = (int) Math.max(24, Math.min(240, 2 * Math.PI * r / 5));
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n, b = 2 * Math.PI * (i + 1) / n;
            HudDraw.line(g, cx + (float) (Math.cos(a) * r), cy + (float) (Math.sin(a) * r), cx + (float) (Math.cos(b) * r), cy + (float) (Math.sin(b) * r), width, color);
        }
    }

    /** Aiming cross. */
    public static void cross(GuiGraphics g, int x, int y) {
        cross(g, x, y, Ui.RED);
    }

    static void cross(GuiGraphics g, int x, int y, int color) {
        for (int pass = 0; pass < 2; pass++) {
            int e = 1 - pass, c = pass == 0 ? Ui.BLACK : color;
            g.fill(x - 9 - e, y - e, x - 3 + e, y + 1 + e, c);
            g.fill(x + 4 - e, y - e, x + 10 + e, y + 1 + e, c);
            g.fill(x - e, y - 9 - e, x + 1 + e, y - 3 + e, c);
            g.fill(x - e, y + 4 - e, x + 1 + e, y + 10 + e, c);
            g.fill(x - e, y - e, x + 1 + e, y + 1 + e, c);
        }
    }

    /** The place of a burst. */
    public static void burst(GuiGraphics g, int x, int y) {
        HudDraw.line(g, x - 5, y - 5, x + 5, y + 5, 3, Ui.BLACK);
        HudDraw.line(g, x - 5, y + 5, x + 5, y - 5, 3, Ui.BLACK);
        HudDraw.line(g, x - 5, y - 5, x + 5, y + 5, 1, Ui.WHITE);
        HudDraw.line(g, x - 5, y + 5, x + 5, y - 5, 1, Ui.WHITE);
    }

    /** Arrow of the game's own maps, turned by Minecraft heading {@code yaw} (0 south). */
    public static void arrow(GuiGraphics g, int x, int y, float yaw, int color) {
        g.pose().pushPose();
        g.pose().translate(x + 0.5f, y + 0.5f, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(yaw + 180));
        g.pose().translate(-4.5f, -4.5f, 0);
        g.setColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, 1);
        g.blitSprite(ARROW, 0, 0, 9, 9);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }

    /** Numbered point of the route. */
    public static void point(GuiGraphics g, int x, int y, int number, int color) {
        square(g, x, y, 5, color);
        Component n = Component.literal(Integer.toString(number));
        g.drawString(Minecraft.getInstance().font, n, x - 2, y - 3, 0xFF1B1B1D, false);
    }

    /** Launch place. */
    public static void launch(GuiGraphics g, int x, int y, int color) {
        for (int i = -6; i <= 6; i++) {
            int half = 6 - Math.abs(i);
            g.fill(x - half, y + i, x + half + 1, y + i + 1, Ui.BLACK);
        }
        for (int i = -4; i <= 4; i++) {
            int half = 4 - Math.abs(i);
            g.fill(x - half, y + i, x + half + 1, y + i + 1, color);
        }
    }

    /** Filled square of half-size {@code r}, its black edge included. */
    public static void square(GuiGraphics g, int x, int y, int r, int color) {
        g.fill(x - r, y - r, x + r + 1, y + r + 1, Ui.BLACK);
        g.fill(x - r + 1, y - r + 1, x + r, y + r, color);
    }

    /** A player's face, 8 pixels, in a frame of {@code color}. */
    public static void face(GuiGraphics g, String name, int x, int y, int color) {
        var connection = Minecraft.getInstance().getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(name);
        PlayerSkin skin = info != null ? info.getSkin() : DefaultPlayerSkin.get(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        g.fill(x - 5, y - 5, x + 5, y + 5, color);
        PlayerFaceRenderer.draw(g, skin, x - 4, y - 4, 8);
    }
}
