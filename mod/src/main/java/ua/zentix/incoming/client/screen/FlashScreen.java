package ua.zentix.incoming.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import ua.zentix.incoming.Atmosphere;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.ui.PushButton;
import ua.zentix.incoming.client.ui.Ui;

/** The parts of a nuclear flash, one by one, under the style they belong to. The settings screen it was opened from stores the values and can undo them. */
final class FlashScreen extends Screen {
    private static final int W = 150, WIDE = 2 * W + 8, TITLE = 12, TOP = 36, FOOTER = 33;

    private final SettingsScreen parent;
    /** Each button says its value anew. */
    private final List<Runnable> words = new ArrayList<>();

    FlashScreen(SettingsScreen parent) {
        super(Component.translatable("incoming.settings.flash_scene"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        words.clear();
        IncomingConfig.Client c = IncomingConfig.CLIENT;
        GridLayout grid = new GridLayout().columnSpacing(8).rowSpacing(4);
        GridLayout.RowHelper rows = grid.createRowHelper(2);
        rows.addChild(button(WIDE, "atmosphere", () -> SettingsScreen.choice("atmosphere", c.atmosphere.get()), () -> parent.next(c.style)), 2);
        for (ModConfigSpec.ConfigValue<?> v : c.scene()) {
            rows.addChild(button(W, v.getPath().getLast(), () -> value(v.get()), () -> parent.touch(v, v.get() instanceof Atmosphere.Length l ? next(l) : (Object) !(Boolean) v.get())));
        }
        grid.arrangeElements();
        FrameLayout.alignInRectangle(grid, 0, TOP, width, height - FOOTER - TOP, .5F, 0);
        grid.visitWidgets(this::addRenderableWidget);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds((width - W) / 2, height - FOOTER + 6, W, Ui.H).build());
    }

    private PushButton button(int w, String key, java.util.function.Supplier<Component> value, Runnable press) {
        PushButton b = new PushButton(w, Component.empty(), () -> {
            press.run();
            words.forEach(Runnable::run);
        });
        Runnable say = () -> b.setMessage(CommonComponents.optionNameValue(Component.translatable("incoming.settings." + key), value.get()));
        say.run();
        words.add(say);
        b.setTooltip(Tooltip.create(Component.translatable("incoming.config." + key + ".tooltip")));
        return b;
    }

    /** The next of its kind, with Shift the one before. */
    private static <E extends Enum<E>> E next(E now) {
        E[] all = now.getDeclaringClass().getEnumConstants();
        return all[Math.floorMod(now.ordinal() + (hasShiftDown() ? -1 : 1), all.length)];
    }

    private static Component value(Object v) {
        return v instanceof Atmosphere.Length l ? Component.translatable("incoming.settings.gesture." + l.name().toLowerCase(Locale.ROOT)) : CommonComponents.optionStatus((Boolean) v);
    }

    @Override
    public void onClose() { minecraft.setScreen(parent); }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        g.drawCenteredString(font, title, width / 2, TITLE, Ui.WHITE);
        g.blit(Screen.HEADER_SEPARATOR, 0, TOP - 10, 0, 0, width, 2, 32, 2);
        g.blit(Screen.FOOTER_SEPARATOR, 0, height - FOOTER - 2, 0, 0, width, 2, 32, 2);
    }
}
