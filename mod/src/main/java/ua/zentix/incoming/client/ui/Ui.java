package ua.zentix.incoming.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.hud.Countdown;

/**
 * The mod's interface kit: Minecraft's own widgets on dark bevelled panels. One font size, controls {@link #H} high,
 * {@link #GAP} between them, {@link #MARGIN} from the edges. Red belongs to the launch, yellow to the route, white to
 * the selection. Sprites: {@code tools/gen_ui.py}.
 */
public final class Ui {
    /** Control height, gap between controls, margin of a panel and of the screen, text line. */
    public static final int H = 20, GAP = 4, MARGIN = 8, LINE = 9;
    public static final int WHITE = 0xFFFFFFFF, DIM = 0xFFB4B6B9, BAD = 0xFFFF8A78, RED = 0xFFFF5A48, YELLOW = 0xFFFFD75E, BLUE = 0xFF7CC4FF, BLACK = 0xFF000000;
    private static final ResourceLocation PANEL = Incoming.id("panel");

    private Ui() {}

    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.blitSprite(PANEL, x, y, w, h);
    }

    /** Sunken field: a weapon slot, a number. */
    public static void slot(GuiGraphics g, int x, int y, int w, int h, boolean on) {
        g.fill(x, y, x + w, y + h, 0xFF232426);
        g.fill(x + 1, y + 1, x + w, y + h, 0xFF6C6E71);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, on ? 0xFF7D8084 : 0xFF36383B);
    }

    /** Text over the map, readable on any ground: outlined black, centred at {@code cx}. */
    public static void label(GuiGraphics g, Component text, int cx, int y, int color) {
        Font font = Minecraft.getInstance().font;
        labelAt(g, text, cx - font.width(text) / 2, y, color);
    }

    /** The same from its left edge. */
    public static void labelAt(GuiGraphics g, Component text, int x, int y, int color) {
        g.flush();
        Minecraft.getInstance().font.drawInBatch8xOutline(text.getVisualOrderText(), x, y, color, BLACK, g.pose().last().pose(), g.bufferSource(),
                LightTexture.FULL_BRIGHT);
        g.flush();
    }

    /** "195 m", "3.8 km", "11 km" with the language's own decimal separator. */
    public static Component distance(double blocks) {
        if (blocks < 1000) return Component.translatable("incoming.map.m", Long.toString(Math.round(blocks)));
        double km = blocks / 1000;
        return Component.translatable("incoming.map.km", String.format(Minecraft.getInstance().getLanguageManager().getJavaLocale(), km < 9.95 && km != Math.rint(km) ? "%.1f" : "%.0f", km));
    }

    /** "15 s" under a minute, "3:00" from there. */
    public static Component time(double seconds) {
        return seconds < 60 ? Component.translatable("incoming.ui.seconds", Countdown.seconds(seconds)) : Component.literal(Countdown.clock(seconds));
    }
}
