package ua.zentix.incoming.client.screen;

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
import ua.zentix.incoming.Atmosphere;
import ua.zentix.incoming.ConfigMigration;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.StyledSetting;

import java.util.List;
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
        private AbstractWidget preset;

        Section(Screen parent, ModConfig config, ModConfigSpec spec, Component title) {
            super(new Context(config.getModId(), parent, config, spec, spec.getValues().entrySet(), spec.getSpec().entrySet().stream().collect(java.util.stream.Collectors.toMap(e -> e.getKey(), e -> e.getValue())),
                    List.of(), (c, k, e) -> hidden(config, k) ? null : e), title);
            client = config.getType() == ModConfig.Type.CLIENT;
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
            Element made = super.createEnumValue(key, spec, now(key, source), target);
            if (!client || !key.equals("atmosphere") || made == null) return made;
            preset = made.getWidget(options);
            return new Element(made.name(), made.tooltip(), preset);
        }

        @Override
        @SuppressWarnings("unchecked")
        protected void onChanged(String key) {
            super.onChanged(key);
            if (!client) return;
            StyledSetting<?> s = part(key);
            if (s != null) {
                IncomingConfig.CLIENT.customize(s, (v, to) -> ((ModConfigSpec.ConfigValue<Object>) v).set(to));
                if (preset instanceof CycleButton<?> b) ((CycleButton<Atmosphere>) b).setValue(IncomingConfig.CLIENT.atmosphere.get());
            }
            // the values of all it governs; not inside the click on a row of the list that is made anew
            if (key.equals("atmosphere")) minecraft.tell(this::rebuild);
        }
    }
}
