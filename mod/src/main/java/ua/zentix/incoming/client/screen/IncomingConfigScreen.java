package ua.zentix.incoming.client.screen;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.ConfigurationScreen.ConfigurationSectionScreen;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.ConfigMigration;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.Preset;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Standard NeoForge editor with the configs' migration decorators unwrapped for value widgets. */
public final class IncomingConfigScreen extends OptionsSubScreen {
    private final ModContainer mod;

    public IncomingConfigScreen(ModContainer mod, Screen parent) {
        super(parent, Minecraft.getInstance().options, Component.literal(mod.getModInfo().getDisplayName()));
        this.mod = mod;
    }

    @Override
    protected void addOptions() {
        for (ModConfig.Type type : ModConfig.Type.values()) {
            for (ModConfig config : ModConfigs.getConfigSet(type)) {
                if (!config.getModId().equals(mod.getModId())) continue;
                ModConfigSpec spec = config.getSpec() instanceof ConfigMigration migration
                        ? migration.delegate() : (ModConfigSpec) config.getSpec();
                Component title = Component.translatable("neoforge.configuration.uitext.type." + type.extension(), mod.getModInfo().getDisplayName());
                Button button = Button.builder(title, b -> minecraft.setScreen(new Section(this, config, spec, title)))
                        .width(ConfigurationScreen.BIG_BUTTON_WIDTH).build();
                // Same edit restrictions as NeoForge's ConfigurationScreen, including a world opened to LAN.
                button.active = spec.isLoaded() && (type != ModConfig.Type.SERVER
                        || minecraft.getCurrentServer() == null && (!minecraft.hasSingleplayerServer() || !minecraft.getSingleplayerServer().isPublished()));
                if (!button.active) button.setTooltip(Tooltip.create(!spec.isLoaded() ? ConfigurationScreen.TOOLTIP_CANNOT_EDIT_NOT_LOADED
                        : minecraft.getCurrentServer() != null ? ConfigurationScreen.TOOLTIP_CANNOT_EDIT_THIS_WHILE_ONLINE
                        : ConfigurationScreen.TOOLTIP_CANNOT_EDIT_THIS_WHILE_OPEN_TO_LAN));
                list.addSmall(button, null);
            }
        }
    }

    /** One file or a section of it, the {@link Preset}s over its values included: a touch on one of these names the preset anew, a choice of the preset sets them. */
    private static final class Section extends ConfigurationSectionScreen {
        private static final List<Preset<?>> PRESETS = List.of(IncomingConfig.CLIENT.style, IncomingConfig.SERVER.speed, IncomingConfig.SERVER.leaves);
        /** The preset's own button, if it stands in this section. */
        private final Map<Preset<?>, CycleButton<Enum<?>>> buttons = new HashMap<>();

        Section(Screen parent, ModConfig config, ModConfigSpec spec, Component title) {
            super(new Context(config.getModId(), parent, config, spec, spec.getValues().entrySet(), specs(spec.getSpec()),
                    List.of(), (c, k, e) -> hidden(c.entries(), k) ? null : e), title);
        }

        private Section(Context above, Section parent, UnmodifiableConfig specs, String key, UnmodifiableConfig values, Component title) {
            super(above, parent, specs(specs), key, values.entrySet(), title);
        }

        private static Map<String, Object> specs(UnmodifiableConfig of) {
            return of.entrySet().stream().collect(java.util.stream.Collectors.toMap(e -> e.getKey(), e -> e.getValue()));
        }

        /** A switch whose effect is not in the game yet. */
        private static boolean hidden(java.util.Set<? extends UnmodifiableConfig.Entry> entries, String key) {
            ModConfigSpec.ConfigValue<?> v = value(entries, key);
            return v != null && IncomingConfig.CLIENT.hidden(v);
        }

        @Nullable
        private static ModConfigSpec.ConfigValue<?> value(java.util.Set<? extends UnmodifiableConfig.Entry> entries, String key) {
            for (UnmodifiableConfig.Entry e : entries) if (e.getKey().equals(key) && e.getRawValue() instanceof ModConfigSpec.ConfigValue<?> v) return v;
            return null;
        }

        /** The preset over this value; null: none. */
        @Nullable
        private static Preset<?> over(@Nullable ModConfigSpec.ConfigValue<?> v) {
            for (Preset<?> p : PRESETS) if (v != null && p.parts().contains(v)) return p;
            return null;
        }

        @SuppressWarnings("unchecked")
        private static void write(ModConfigSpec.ConfigValue<?> v, Object to) { ((ModConfigSpec.ConfigValue<Object>) v).set(to); }

        /** What a value is in effect: under the scale's GAME and REAL its numbers in the file do not count. */
        @SuppressWarnings("unchecked")
        private <T> Supplier<T> now(String key, Supplier<T> source) {
            ModConfigSpec.ConfigValue<?> v = value(context.entries(), key);
            Preset<?> p = over(v);
            return p == null ? source : () -> (T) p.active(v);
        }

        @Override
        protected Element createDoubleValue(String key, ModConfigSpec.ValueSpec spec, Supplier<Double> source, Consumer<Double> target) {
            return super.createDoubleValue(key, spec, now(key, source), target);
        }

        @Override
        protected <T extends Enum<T>> Element createEnumValue(String key, ModConfigSpec.ValueSpec spec, Supplier<T> source, Consumer<T> target) {
            ModConfigSpec.ConfigValue<?> v = value(context.entries(), key);
            for (Preset<?> p : PRESETS) if (p.choice == v) return choice(key, p);
            return super.createEnumValue(key, spec, source, target);
        }

        /** Not the usual button: that keeps a value of its own, which would not know of a name changed by a touch. */
        private <P extends Enum<P>> Element choice(String key, Preset<P> p) {
            CycleButton<Enum<?>> b = CycleButton.<Enum<?>>builder(a -> IncomingConfig.shown(key, a)).withValues(new ArrayList<Enum<?>>(p.choices())).displayOnlyValue().withInitialValue(p.choice.get())
                    .create(0, 0, Button.DEFAULT_WIDTH, Button.DEFAULT_HEIGHT, getTranslationComponent(key), (pressed, to) -> {
                        Map<ModConfigSpec.ConfigValue<?>, Object> before = Preset.stored(List.of(p.choice), PRESETS);
                        // from CUSTOM the button would go on from where it was before it
                        Enum<?> go = p.choices().contains(p.choice.get()) ? to : p.choices().getFirst();
                        undoManager.add(x -> {
                            p.choose(p.choice.getDefault().getDeclaringClass().cast(go), Section::write);
                            onChanged(key);
                        }, null, x -> {
                            before.forEach(Section::write);
                            onChanged(key);
                        }, null);
                    });
            b.setTooltip(Tooltip.create(getTooltipComponent(key, null)));
            buttons.put(p, b);
            return new Element(getTranslationComponent(key), getTooltipComponent(key, null), b);
        }

        @Override
        protected void onChanged(String key) {
            super.onChanged(key);
            ModConfigSpec.ConfigValue<?> v = value(context.entries(), key);
            Preset<?> p = over(v);
            if (p != null) {
                p.touched(v, Section::write);
                if (buttons.get(p) != null) buttons.get(p).setValue(p.choice.get());
            }
            // the values it governs; not inside the click on a row of the list that is made anew
            for (Preset<?> c : PRESETS) if (c.choice == v) minecraft.tell(this::rebuild);
        }

        /** A reset is one step, with the presets it touches: NeoForge's own would put back one value of a preset after another, and only those of this section. */
        @Override
        protected void createResetButton() {
            super.createResetButton();
            Button of = resetButton;
            resetButton = Button.builder(of.getMessage(), b -> {
                List<ModConfigSpec.ConfigValue<?>> values = new ArrayList<>();
                List<String> keys = new ArrayList<>();
                for (UnmodifiableConfig.Entry e : context.entries()) if (e.getRawValue() instanceof ModConfigSpec.ConfigValue<?> v && !(getValueSpec(e.getKey()) instanceof ModConfigSpec.ListValueSpec)) {
                    values.add(v);
                    keys.add(e.getKey());
                }
                Map<ModConfigSpec.ConfigValue<?>, Object> before = Preset.stored(values, PRESETS);
                undoManager.add(x -> {
                    Preset.reset(values, PRESETS, Section::write);
                    keys.forEach(super::onChanged);
                }, null, x -> {
                    before.forEach(Section::write);
                    keys.forEach(super::onChanged);
                }, null);
                rebuild();
            }).tooltip(of.getTooltip()).width(of.getWidth()).build();
        }

        /** NeoForge's sections of a section know nothing of the presets. */
        @Override
        protected Element createSection(String key, UnmodifiableConfig subconfig, UnmodifiableConfig subsection) {
            Element made = super.createSection(key, subconfig, subsection);
            if (made == null) return null;
            AbstractWidget old = made.getWidget(options);
            Button open = Button.builder(old.getMessage(), b -> minecraft.setScreen(sectionCache.computeIfAbsent(key,
                    k -> new Section(context, this, subconfig, key, subsection, Component.translatable(getTranslationKey(key))).rebuild()))).tooltip(old.getTooltip()).width(Button.DEFAULT_WIDTH).build();
            return new Element(made.name(), made.tooltip(), open, false);
        }

        /** Shown again: a preset in one section governs values in others. */
        @Override
        public void added() {
            super.added();
            if (list != null) rebuild();
        }
    }
}
