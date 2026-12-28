package ua.zentix.incoming.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.StyledSetting;
import ua.zentix.incoming.client.ui.PushButton;
import ua.zentix.incoming.client.ui.Ui;
import ua.zentix.incoming.client.ui.ValueSlider;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/**
 * The settings people change, in four tabs, with the game's own tabs, buttons and sliders. A value goes into the config at
 * once and to its file when the screen closes. The rare technical ones stay in the full list ({@link IncomingConfigScreen}).
 */
public final class SettingsScreen extends Screen {
    private static final int W = 150, FOOTER = 33;

    private final ModContainer mod;
    @Nullable
    private final Screen parent;
    private final TabManager tabs = new TabManager(this::addRenderableWidget, this::removeWidget);
    /** Values as they were when the screen opened. */
    private final Map<ModConfigSpec.ConfigValue<?>, Object> before = new LinkedHashMap<>();
    @Nullable
    private TabNavigationBar bar;
    private Button undo;
    /** The style's button; null while there is nothing to choose. */
    @Nullable
    private PushButton style;
    private int tab, laidW, laidH;

    public SettingsScreen(ModContainer mod, @Nullable Screen parent) {
        super(Component.translatable("incoming.settings.title"));
        this.mod = mod;
        this.parent = parent;
    }

    @Override
    protected void init() {
        laidW = width;
        laidH = height;
        bar = TabNavigationBar.builder(tabs, width).addTabs(mine(), strikes(), nuclear(), world()).build();
        addRenderableWidget(bar);
        int w = Math.min(W, (width - 2 * Ui.GAP - 2 * Ui.GAP) / 3), x = (width - 3 * w - 2 * Ui.GAP) / 2, y = height - FOOTER + 6;
        addRenderableWidget(Button.builder(Component.translatable("incoming.settings.all"), b -> minecraft.setScreen(new IncomingConfigScreen(mod, this))).bounds(x, y, w, Ui.H).build());
        undo = addRenderableWidget(Button.builder(Component.translatable("incoming.settings.undo"), b -> undo()).bounds(x + w + Ui.GAP, y, w, Ui.H).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(x + 2 * (w + Ui.GAP), y, w, Ui.H).build());
        bar.selectTab(tab, false);
        repositionElements();
    }

    @Override
    protected void repositionElements() {
        if (bar == null) return;
        if (laidW != 0 && (laidW != width || laidH != height)) {
            rebuildWidgets();
            return;
        }
        bar.setWidth(width);
        bar.arrangeElements();
        int top = bar.getRectangle().bottom();
        tabs.setTabArea(new ScreenRectangle(0, top, width, height - FOOTER - top));
    }

    // ---------------------------------------------------------------- tabs

    private Page mine() {
        IncomingConfig.Client c = IncomingConfig.CLIENT;
        Page page = new Page(0, "mine", IncomingConfig.CLIENT_SPEC);
        page.flag("blast_effects", c.blastEffects).pick("effects_quality", c.effectsQuality)
                .percent("flash", c.flash, 100).pick("glow", c.glow)
                .percent("camera_shake", c.cameraShake, 200).percent("screen_effects", c.screenEffects, 100)
                .number("zoom", 2, 10, false, z -> (int) Math.round(z), v -> set(c.zoom, (double) v), v -> Component.literal(v + "×"), c.zoom).flag("nuke_tinnitus", c.nukeTinnitus)
                .flag("hud", c.hud).flag("auto_camera", c.autoCamera)
                .flag("sound_muffling", c.soundMuffling);
        // the parts of a nuclear flash have a page of their own
        style = null;
        if (c.styleShown()) page.add(style = new PushButton(W, named("atmosphere", atmosphere()), this::style), c.atmosphere);
        return page;
    }

    private Page strikes() {
        IncomingConfig.Server s = IncomingConfig.SERVER;
        return new Page(1, "strikes", IncomingConfig.SERVER_SPEC)
                .flag("block_damage", s.blockDamage).flag("shatter_glass", s.shatterGlass)
                .flag("fire", s.fire).flag("collapse", s.collapse)
                .flag("debris_stay", s.debrisStay).flag("launch_near_player", s.launchNearPlayer)
                .number("max_salvo", s.maxSalvo, false, SettingsScreen::plain).number("max_spread", s.maxSpread, false, Ui::distance)
                .number("aim_range", s.aimRange, true, Ui::distance).number("map_range", 256, 100_000, true, s.mapRange, Ui::distance)
                .number("max_active_per_player", 0, 100, false, s.maxActivePerPlayer, v -> v == 0 ? Component.translatable("incoming.settings.no_limit") : plain(v)).number("loiter_time", 0, 120, false, s.loiterTime, Ui::time)
                .number("sam_rails", s.samRails, false, SettingsScreen::plain).number("sam_reload", 0, 60, false, s.samReloadSeconds, Ui::time);
    }

    private Page nuclear() {
        IncomingConfig.Server s = IncomingConfig.SERVER;
        return new Page(2, "nuclear", IncomingConfig.SERVER_SPEC)
                .flag("nuke_enabled", s.nukeEnabled).flag("nuke_ops_only", s.nukeOpsOnly)
                .flag("carrier_nukes", s.carrierNukes).number("nuke_max_yield", s.nukeMaxYield, true, v -> Component.translatable("incoming.scope.kt", v))
                .number("nuke_flight_time", 10, 600, true, t -> t / 20, v -> set(s.nukeFlightTime, v * 20), Ui::time, s.nukeFlightTime).number("nuke_second_key_window", s.nukeSecondKeyWindow, false, Ui::time)
                .flag("nuke_block_damage", s.nukeBlockDamage).flag("nuke_crater", s.nukeCrater)
                .flag("nuke_fires", s.nukeFires).flag("nuke_tree_fall", s.nukeTreeFall)
                .flag("nuke_fallout", s.nukeFallout).flag("nuke_black_rain", s.nukeBlackRain)
                .flag("nuke_radiation", s.nukeRadiation).flag("nuke_mob_radiation", s.nukeMobRadiation);
    }

    private Page world() {
        IncomingConfig.Server s = IncomingConfig.SERVER;
        return new Page(3, "world", IncomingConfig.SERVER_SPEC)
                .pick("scale_preset", s.scalePreset).flag("designator_for_everyone", s.designatorForEveryone)
                .flag("early_warning", s.earlyWarning).flag("map_players", s.mapPlayers)
                .flag("sight_rules", s.sightRules).number("sight_memory", 0, 300, false, s.sightMemory, Ui::time)
                .flag("grid_enabled", s.gridEnabled).flag("grid_nuke", s.gridNuke)
                .number("grid_restore_hours", 0, 168, false, h -> (int) Math.round(h), v -> set(s.gridRestoreHours, (double) v), v -> Component.translatable("incoming.settings.hours", v), s.gridRestoreHours)
                .number("far_range", s.farRange, true, Ui::distance)
                .number("work_budget", s.workBudgetMs, false, v -> Component.translatable("incoming.settings.ms", v));
    }

    /** The page of the style over the settings, which store it. */
    public static void style(ModContainer mod) {
        SettingsScreen under = new SettingsScreen(mod, null);
        Minecraft.getInstance().setScreen(under);
        under.style();
    }

    private void style() { minecraft.setScreen(new AtmosphereScreen(this, this::put)); }

    /** A governed value by the player's hand: the preset is theirs from now on. */
    private <T> void touch(StyledSetting<T> s, T to) {
        IncomingConfig.CLIENT.customize(null, this::put);
        set(s.set, to);
        if (style != null) style.setMessage(named("atmosphere", atmosphere()));
    }

    static Component atmosphere() {
        return Component.translatable("incoming.settings.atmosphere." + IncomingConfig.CLIENT.atmosphere.get().name().toLowerCase(Locale.ROOT));
    }

    /** Back from a page of its own: what it changed is said anew. */
    @Override
    public void added() {
        if (bar != null) rebuildWidgets();
    }

    private static Component plain(int v) {
        return Component.literal(Integer.toString(v));
    }

    private static Component named(String key, Component value) {
        return CommonComponents.optionNameValue(Component.translatable("incoming.settings." + key), value);
    }

    /** One tab: its values two in a row, in the order they are added. */
    private final class Page extends GridLayoutTab {
        private final GridLayout.RowHelper rows = layout.columnSpacing(8).rowSpacing(4).createRowHelper(2);
        private final int index;
        /** Why nothing here can be changed now; null when it can. */
        @Nullable
        private final Component locked;
        private final boolean loaded;

        Page(int index, String name, ModConfigSpec spec) {
            super(Component.translatable("incoming.settings.tab." + name));
            this.index = index;
            Minecraft mc = Minecraft.getInstance();
            loaded = spec.isLoaded();
            // the same limits as NeoForge's own screen: the world's rules are the server's
            locked = !loaded ? ConfigurationScreen.TOOLTIP_CANNOT_EDIT_NOT_LOADED
                    : spec != IncomingConfig.SERVER_SPEC ? null
                    : mc.getCurrentServer() != null ? ConfigurationScreen.TOOLTIP_CANNOT_EDIT_THIS_WHILE_ONLINE
                    : mc.hasSingleplayerServer() && mc.getSingleplayerServer().isPublished() ? ConfigurationScreen.TOOLTIP_CANNOT_EDIT_THIS_WHILE_OPEN_TO_LAN : null;
        }

        private <T> T now(ModConfigSpec.ConfigValue<T> v) {
            return loaded ? v.get() : v.getDefault();
        }

        private Page add(AbstractWidget w, ModConfigSpec.ConfigValue<?> value) {
            String about = value.getSpec().getTranslationKey() + ".tooltip";
            w.active = locked == null;
            if (locked != null) w.setTooltip(Tooltip.create(locked));
            else if (Language.getInstance().has(about)) w.setTooltip(Tooltip.create(Component.translatable(about)));
            rows.addChild(w);
            return this;
        }

        Page flag(String key, ModConfigSpec.BooleanValue v) {
            PushButton[] b = new PushButton[1];
            b[0] = new PushButton(W, named(key, CommonComponents.optionStatus(now(v))), () -> {
                set(v, !v.get());
                b[0].setMessage(named(key, CommonComponents.optionStatus(v.get())));
            });
            return add(b[0], v);
        }

        Page flag(String key, StyledSetting<Boolean> s) {
            PushButton[] b = new PushButton[1];
            b[0] = new PushButton(W, named(key, CommonComponents.optionStatus(s.get())), () -> {
                touch(s, !s.get());
                b[0].setMessage(named(key, CommonComponents.optionStatus(s.get())));
            });
            return add(b[0], s.set);
        }

        <E extends Enum<E>> Page pick(String key, ModConfigSpec.EnumValue<E> v) {
            PushButton[] b = new PushButton[1];
            b[0] = new PushButton(W, named(key, choice(key, now(v))), () -> {
                E[] all = v.get().getDeclaringClass().getEnumConstants();
                set(v, all[Math.floorMod(v.get().ordinal() + (hasShiftDown() ? -1 : 1), all.length)]);
                b[0].setMessage(named(key, choice(key, v.get())));
            });
            return add(b[0], v);
        }

        private Component choice(String key, Enum<?> e) {
            return Component.translatable("incoming.settings." + key + "." + e.name().toLowerCase(Locale.ROOT));
        }

        Page percent(String key, StyledSetting<Double> s, int max) {
            return add(new ValueSlider(W, p -> named(key, Component.literal(p + "%")), 0, max, false, (int) Math.round(s.get() * 100), n -> {}, p -> touch(s, p / 100.0)), s.set);
        }

        Page number(String key, ModConfigSpec.IntValue v, boolean log, IntFunction<Component> said) {
            ModConfigSpec.Range<Integer> range = v.getSpec().getRange();
            return number(key, range.getMin(), range.getMax(), log, v, said);
        }

        /** Within {@code min..max}, the part of its range that makes sense by hand. */
        Page number(String key, int min, int max, boolean log, ModConfigSpec.IntValue v, IntFunction<Component> said) {
            return number(key, min, max, log, n -> n, n -> set(v, n), said, v);
        }

        /** {@code get}: the stored value in the units shown. */
        <T> Page number(String key, int min, int max, boolean log, java.util.function.ToIntFunction<T> get, IntConsumer set, IntFunction<Component> said, ModConfigSpec.ConfigValue<T> v) {
            int value = get.applyAsInt(now(v));
            return add(new ValueSlider(W, n -> named(key, said.apply(n)), Math.min(min, value), Math.max(max, value), log && min > 0, value, n -> {}, set), v);
        }

        @Override
        public void doLayout(ScreenRectangle area) {
            tab = index;
            layout.arrangeElements();
            net.minecraft.client.gui.layouts.FrameLayout.alignInRectangle(layout, area, 0.5F, 0);
            layout.setY(area.top() + 8);
        }
    }

    // ---------------------------------------------------------------- values

    private <T> void set(ModConfigSpec.ConfigValue<T> v, T to) {
        before.putIfAbsent(v, v.get());
        v.set(to);
    }

    @SuppressWarnings("unchecked")
    private void put(ModConfigSpec.ConfigValue<?> v, Object to) {
        set((ModConfigSpec.ConfigValue<Object>) v, to);
    }

    @SuppressWarnings("unchecked")
    private void undo() {
        before.forEach((v, was) -> ((ModConfigSpec.ConfigValue<Object>) v).set(was));
        save();
        rebuildWidgets();
    }

    /** Both files, if anything in them has been touched. */
    private void save() {
        if (before.isEmpty()) return;
        List<ModConfigSpec> specs = new ArrayList<>(List.of(IncomingConfig.CLIENT_SPEC));
        if (IncomingConfig.SERVER_SPEC.isLoaded()) specs.add(IncomingConfig.SERVER_SPEC);
        for (ModConfigSpec s : specs) s.save();
        before.clear();
    }

    @Override
    public void onClose() {
        save();
        minecraft.setScreen(parent);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        return bar != null && bar.keyPressed(key) || super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        undo.active = before.entrySet().stream().anyMatch(e -> !e.getValue().equals(e.getKey().get()));
        super.render(g, mouseX, mouseY, partial);
        g.blit(Screen.FOOTER_SEPARATOR, 0, height - FOOTER - 2, 0, 0, width, 2, 32, 2);
    }

    @Override
    protected void renderMenuBackground(GuiGraphics g) {
        g.blit(CreateWorldScreen.TAB_HEADER_BACKGROUND, 0, 0, 0, 0, width, bar == null ? 24 : bar.getRectangle().bottom(), 16, 16);
        int top = bar == null ? 24 : bar.getRectangle().bottom();
        renderMenuBackground(g, 0, top, width, height - top);
    }
}
