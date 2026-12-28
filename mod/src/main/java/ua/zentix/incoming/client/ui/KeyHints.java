package ua.zentix.incoming.client.ui;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** What the keys do, by their pictures, in the lower right corner: a line for each. Shown the first few times only ({@link ua.zentix.incoming.client.hud.FirstUseHints#offers}). */
public final class KeyHints {
    private static final int LINE = 15;

    private KeyHints() {}

    /** Picture of a mouse button or the wheel. */
    public enum Mouse { NONE, LEFT, WHEEL }

    /** @param key name on the cap, null for none; drawn left of the mouse */
    public record Hint(@Nullable Component key, Mouse mouse, Component does) {
        public static Hint of(KeyMapping key, String does) {
            boolean left = key.getKey().getType() == com.mojang.blaze3d.platform.InputConstants.Type.MOUSE && key.getKey().getValue() == GLFW.GLFW_MOUSE_BUTTON_LEFT;
            return left ? click(does) : new Hint(name(key), Mouse.NONE, Component.translatable(does));
        }

        public static Hint click(String does) {
            return new Hint(null, Mouse.LEFT, Component.translatable(does));
        }

        /** @param with key held while the wheel turns, null for the wheel alone */
        public static Hint wheel(@Nullable String with, String does) {
            return new Hint(with == null ? null : Component.literal(with), Mouse.WHEEL, Component.translatable(does));
        }
    }

    /** What is printed on the key: the game's own name, but "Shift", not "Left Shift". */
    public static Component name(KeyMapping key) {
        return switch (key.getKey().getType() == com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM ? key.getKey().getValue() : 0) {
            case GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT -> Component.literal("Shift");
            case GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL -> Component.literal("Ctrl");
            case GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT -> Component.literal("Alt");
            default -> key.getTranslatedKeyMessage();
        };
    }

    public static void draw(GuiGraphics g, Hint... hints) {
        Font font = Minecraft.getInstance().font;
        int right = g.guiWidth() - Ui.MARGIN, y = g.guiHeight() - LINE * hints.length - 1;
        for (Hint h : hints) {
            draw(g, font, h, right - width(font, h), y);
            y += LINE;
        }
    }

    public static int width(Font font, Hint h) {
        return font.width(h.does) + (h.mouse == Mouse.NONE ? 0 : 14) + (h.key == null ? 0 : font.width(h.key) + 5 + (h.mouse == Mouse.NONE ? 7 : 6));
    }

    /** One hint from its left edge. */
    public static void draw(GuiGraphics g, Font font, Hint h, int x, int y) {
        if (h.key != null) {
            cap(g, font, h.key, x, y);
            x += font.width(h.key) + 5 + (h.mouse == Mouse.NONE ? 7 : 6);
        }
        if (h.mouse != Mouse.NONE) {
            mouse(g, x, y - 1, h.mouse == Mouse.WHEEL);
            x += 14;
        }
        g.drawString(font, h.does, x, y, Ui.WHITE);
    }

    private static void cap(GuiGraphics g, Font font, Component name, int x, int y) {
        int r = x + font.width(name) + 5;
        g.fill(x - 1, y - 3, r + 1, y + 10, Ui.BLACK);
        g.fill(x, y - 2, r, y + 9, 0xFF6C6E71);
        g.fill(x + 1, y - 1, r, y + 9, 0xFF4A4C4F);
        g.drawString(font, name, x + 3, y, Ui.WHITE);
    }

    /** The left button or the wheel is lit. */
    private static void mouse(GuiGraphics g, int x, int y, boolean wheel) {
        g.fill(x - 1, y - 1, x + 7, y + 10, Ui.BLACK);
        g.fill(x, y, x + 6, y + 9, 0xFF8E9195);
        if (wheel) g.fill(x + 2, y + 1, x + 4, y + 4, Ui.WHITE);
        else g.fill(x, y, x + 3, y + 4, Ui.WHITE);
    }
}
