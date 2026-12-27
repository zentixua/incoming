package ua.zentix.incoming.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Right-click menu: rows of a sign and a word; a press anywhere closes it. */
public final class PopupMenu {
    private static final int ROW = 14, PAD = 3;

    /** @param sign drawn in the 12×14 field before the word */
    public record Item(PushButton.Sign sign, Component text, Runnable action) {}

    private final List<Item> items;
    private final int x, y, w, h;

    /** Opens at the pointer, moved to stay inside the screen. */
    public PopupMenu(List<Item> items, int atX, int atY, int screenW, int screenH) {
        Font font = Minecraft.getInstance().font;
        this.items = items;
        w = items.stream().mapToInt(i -> font.width(i.text())).max().orElse(0) + 28;
        h = items.size() * ROW + 2 * PAD;
        x = Math.max(2, Math.min(atX, screenW - w - 2));
        y = Math.max(2, Math.min(atY, screenH - h - 2));
    }

    private int row(double mouseX, double mouseY) {
        if (mouseX < x || mouseX >= x + w || mouseY < y + PAD || mouseY >= y + h - PAD) return -1;
        return (int) ((mouseY - y - PAD) / ROW);
    }

    /** Press at the point: runs the row under it, if any. */
    public void press(double mouseX, double mouseY) {
        int i = row(mouseX, mouseY);
        if (i >= 0) items.get(i).action().run();
    }

    public void render(GuiGraphics g, int mouseX, int mouseY) {
        Font font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        Ui.panel(g, x, y, w, h);
        int on = row(mouseX, mouseY);
        for (int i = 0; i < items.size(); i++) {
            int top = y + PAD + i * ROW;
            if (i == on) g.fill(x + 3, top, x + w - 3, top + ROW, 0xFF7D8084);
            items.get(i).sign().draw(g, x + 5, top);
            g.drawString(font, items.get(i).text(), x + 19, top + 3, Ui.WHITE);
        }
        g.pose().popPose();
    }
}
