package ua.zentix.incoming.client.screen;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.IncomingConfig.Client.Drama;
import ua.zentix.incoming.client.ui.PushButton;

/** The nuke's dramatic mode and its effects, on a page of their own behind {@link SettingsScreen}: a value works at once and goes to the file when the page closes. */
public final class DramaScreen extends Screen {
    private static final int W = 150;
    private final Screen parent;
    private boolean touched;

    public DramaScreen(Screen parent) {
        super(Component.translatable("incoming.config.dramatic_mode"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        IncomingConfig.Client c = IncomingConfig.CLIENT;
        HeaderAndFooterLayout page = new HeaderAndFooterLayout(this);
        page.addTitleHeader(title, font);
        GridLayout grid = new GridLayout().columnSpacing(8).rowSpacing(4);
        GridLayout.RowHelper rows = grid.createRowHelper(2);
        rows.addChild(flag("dramatic_mode", c.dramaticMode, 2 * W + 8, true), 2);
        rows.addChild(new StringWidget(2 * W + 8, 4, Component.empty(), font), 2);
        for (Drama d : Drama.values()) rows.addChild(flag(d.key(), c.drama.get(d), W, c.dramaticMode.get() && (!d.hurts || c.nukeTinnitus.get())));
        page.addToContents(grid);
        page.addToFooter(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).width(200).build());
        page.visitWidgets(this::addRenderableWidget);
        page.arrangeElements();
    }

    private PushButton flag(String key, ModConfigSpec.BooleanValue v, int w, boolean active) {
        PushButton b = new PushButton(w, CommonComponents.optionStatus(Component.translatable("incoming.config." + key), v.get()), () -> {
            v.set(!v.get());
            touched = true;
            rebuildWidgets();
        });
        b.setTooltip(Tooltip.create(Component.translatable("incoming.config." + key + ".tooltip")));
        b.active = active;
        return b;
    }

    @Override
    public void onClose() {
        if (touched) IncomingConfig.CLIENT_SPEC.save();
        minecraft.setScreen(parent);
    }
}
