package ua.zentix.incoming.client.screen;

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
import ua.zentix.incoming.Atmosphere;
import ua.zentix.incoming.ConfigMigration;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.StyledSetting;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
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

    private static final class Section extends ConfigurationSectionScreen {
        private final boolean client;
        /** The preset's own button. */
        @Nullable
        private CycleButton<Atmosphere> preset;
        /** What the preset governs, and itself, as stored now and before each step that can be undone. */
        private Map<ModConfigSpec.ConfigValue<?>, Object> state = Map.of();
        private final Deque<Map<ModConfigSpec.ConfigValue<?>, Object>> states = new ArrayDeque<>();
        /** An undo or a reset is at work. */
        private boolean whole;

        Section(Screen parent, ModConfig config, ModConfigSpec spec, Component title) {
            super(new Context(config.getModId(), parent, config, spec, spec.getValues().entrySet(), spec.getSpec().entrySet().stream().collect(java.util.stream.Collectors.toMap(e -> e.getKey(), e -> e.getValue())),
                    List.of(), (c, k, e) -> hidden(config, k) ? null : e), title);
            client = config.getType() == ModConfig.Type.CLIENT;
            if (client) state = state();
        }

        /** A switch whose effect is not in the game yet, and the preset while it has none. */
        private static boolean hidden(ModConfig config, String key) {
            if (config.getType() != ModConfig.Type.CLIENT) return false;
            StyledSetting<?> s = part(key);
            return s != null ? !s.shown() : key.equals("atmosphere") && !IncomingConfig.CLIENT.styleShown();
        }

        @Nullable
        private static StyledSetting<?> part(String key) {
            for (StyledSetting<?> s : IncomingConfig.CLIENT.styled) if (s.key().equals(key)) return s;
            return null;
        }

        // what the preset governs shows its value under the present one, and touched makes the preset the player's own
        @SuppressWarnings("unchecked")
        private <T> Supplier<T> now(String key, Supplier<T> source) {
            StyledSetting<?> s = client ? part(key) : null;
            return s == null ? source : () -> (T) s.get();
        }

        @Override
        protected Element createBooleanValue(String key, ModConfigSpec.ValueSpec spec, Supplier<Boolean> source, Consumer<Boolean> target) {
            return super.createBooleanValue(key, spec, now(key, source), target);
        }

        @Override
        protected Element createDoubleValue(String key, ModConfigSpec.ValueSpec spec, Supplier<Double> source, Consumer<Double> target) {
            return super.createDoubleValue(key, spec, now(key, source), target);
        }

        @Override
        protected <T extends Enum<T>> Element createEnumValue(String key, ModConfigSpec.ValueSpec spec, Supplier<T> source, Consumer<T> target) {
            if (!client || !key.equals("atmosphere")) return super.createEnumValue(key, spec, now(key, source), target);
            // not the usual one: that keeps a value of its own, which would not know of a preset changed by a touch
            var value = IncomingConfig.CLIENT.atmosphere;
            preset = CycleButton.<Atmosphere>builder(a -> Component.literal(a.name())).withValues(Atmosphere.values()).displayOnlyValue().withInitialValue(value.get())
                    .create(0, 0, Button.DEFAULT_WIDTH, Button.DEFAULT_HEIGHT, getTranslationComponent(key), (b, to) -> {
                        Consumer<Atmosphere> put = v -> {
                            value.set(v);
                            onChanged(key);
                        };
                        undoManager.add(put, to, put, value.get());
                    });
            preset.setTooltip(Tooltip.create(getTooltipComponent(key, null)));
            return new Element(getTranslationComponent(key), getTooltipComponent(key, null), preset);
        }

        @Override
        protected void onChanged(String key) {
            super.onChanged(key);
            if (!client || whole) return;
            states.addLast(state);
            StyledSetting<?> s = part(key);
            if (s != null) {
                IncomingConfig.CLIENT.customize(s, Section::write);
                if (preset != null) preset.setValue(IncomingConfig.CLIENT.atmosphere.get());
            }
            state = state();
            // the values of all it governs; not inside the click on a row of the list that is made anew
            if (key.equals("atmosphere")) minecraft.tell(this::rebuild);
        }

        // One touch changes the preset and all it governs, which the undo of the touched value knows nothing of: with each step goes the state before it.

        private static Map<ModConfigSpec.ConfigValue<?>, Object> state() {
            Map<ModConfigSpec.ConfigValue<?>, Object> out = new LinkedHashMap<>();
            for (StyledSetting<?> s : IncomingConfig.CLIENT.styled) out.put(s.set, s.set.get());
            out.put(IncomingConfig.CLIENT.atmosphere, IncomingConfig.CLIENT.atmosphere.get());
            return out;
        }

        @SuppressWarnings("unchecked")
        private static void write(ModConfigSpec.ConfigValue<?> v, Object to) { ((ModConfigSpec.ConfigValue<Object>) v).set(to); }

        @Override
        protected void createUndoButton() {
            super.createUndoButton();
            if (client) undoButton = whole(undoButton, () -> {
                var before = states.pollLast();
                if (before != null) before.forEach(Section::write);
            });
        }

        @Override
        protected void createResetButton() {
            super.createResetButton();
            if (client) resetButton = whole(resetButton, () -> states.addLast(state));
        }

        /** The button's press as one step, then {@code after} it. */
        private Button whole(Button of, Runnable after) {
            Button b = Button.builder(of.getMessage(), pressed -> {
                whole = true;
                of.onPress();
                whole = false;
                after.run();
                state = state();
                rebuild();
            }).tooltip(of.getTooltip()).width(of.getWidth()).build();
            b.active = of.active;
            return b;
        }
    }
}
