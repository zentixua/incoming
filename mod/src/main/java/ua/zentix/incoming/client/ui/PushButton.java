package ua.zentix.incoming.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;

/**
 * The game's button with what the console needs over it: one of a pair (the chosen one lit, the other dimmed), the red
 * launch button, which fills while it is held, and a drawn sign in place of a word.
 */
public class PushButton extends AbstractButton {
    private static final ResourceLocation LAUNCH = Incoming.id("launch"), LAUNCH_ON = Incoming.id("launch_highlighted"), LAUNCH_EMPTY = Incoming.id("launch_empty");
    private static final ResourceLocation OFF = ResourceLocation.withDefaultNamespace("widget/button_disabled");

    /** A sign drawn in the button, from its top left corner. */
    @FunctionalInterface
    public interface Sign {
        void draw(GuiGraphics g, int x, int y);
    }

    private final Runnable press;
    @Nullable
    private Sign sign;
    private boolean paired, chosen, launch;
    /** Share of the hold that has passed, 0..1; below zero the button is not a held one. */
    private float fill = -1;

    public PushButton(int w, Component text, Runnable press) {
        super(0, 0, w, Ui.H, text);
        this.press = press;
    }

    /** One of a pair or row, of which one is chosen. */
    public PushButton choice(boolean chosen) {
        paired = true;
        this.chosen = chosen;
        return this;
    }

    public PushButton sign(Sign sign) {
        this.sign = sign;
        return this;
    }

    public PushButton launch() {
        launch = true;
        return this;
    }

    public void fill(float share) {
        fill = share;
    }

    @Override
    public void onPress() {
        press.run();
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
        RenderSystem.enableBlend();
        if (launch && active) {
            boolean held = fill >= 0;
            g.blitSprite(held ? LAUNCH_EMPTY : isHoveredOrFocused() ? LAUNCH_ON : LAUNCH, getX(), getY(), width, height);
            int part = Math.round(width * Math.min(1, fill));
            if (held && part > 0) {
                g.enableScissor(getX(), getY(), getX() + part, getY() + height);
                g.blitSprite(LAUNCH, getX(), getY(), width, height);
                g.disableScissor();
            }
        } else if (launch) {
            g.blitSprite(OFF, getX(), getY(), width, height);
        } else {
            boolean dim = paired && !chosen && !isHoveredOrFocused();
            if (dim) g.setColor(0.72f, 0.72f, 0.73f, 1);
            g.blitSprite(SPRITES.get(active, isHoveredOrFocused() || chosen), getX(), getY(), width, height);
            g.setColor(1, 1, 1, 1);
        }
        if (sign != null) sign.draw(g, getX(), getY());
        else renderString(g, Minecraft.getInstance().font, !active ? 0xFFA0A0A0 : paired && !chosen ? Ui.DIM : Ui.WHITE);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
        defaultButtonNarrationText(out);
    }
}
