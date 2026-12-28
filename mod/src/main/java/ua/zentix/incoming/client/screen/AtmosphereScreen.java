package ua.zentix.incoming.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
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
import ua.zentix.incoming.StyledSetting;
import ua.zentix.incoming.client.ui.PushButton;
import ua.zentix.incoming.client.ui.Ui;

/**
 * How strikes are shown and heard: the preset, and under it the parts of a nuclear flash with what they do now. A touched switch makes the preset the player's own. The settings screen
 * it was opened from stores the values and can undo them.
 */
final class AtmosphereScreen extends Screen {
    private static final int W = 150, WIDE = 2 * W + 8, TITLE = 12, TOP = 36, FOOTER = 33;

    private final Screen parent;
    private final BiConsumer<ModConfigSpec.ConfigValue<?>, Object> set;
    /** Each button says its value anew. */
    private final List<Runnable> words = new ArrayList<>();

    AtmosphereScreen(Screen parent, BiConsumer<ModConfigSpec.ConfigValue<?>, Object> set) {
        super(Component.translatable("incoming.settings.atmosphere.title"));
        this.parent = parent;
        this.set = set;
    }

    @Override
    protected void init() {
        words.clear();
        IncomingConfig.Client c = IncomingConfig.CLIENT;
        GridLayout grid = new GridLayout().columnSpacing(8).rowSpacing(4);
        GridLayout.RowHelper rows = grid.createRowHelper(2);
        rows.addChild(button(WIDE, "atmosphere", SettingsScreen::atmosphere, () -> set.accept(c.atmosphere, next(c.atmosphere.get()))), 2);
        for (StyledSetting<?> s : c.scene) {
            if (!s.shown()) continue;
            rows.addChild(button(W, s.key(), () -> value(s.get()), () -> {
                Object to = s.get() instanceof Atmosphere.Length l ? next(l) : (Object) !(Boolean) s.get();
                c.customize(null, set);
                set.accept(s.set, to);
            }));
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
