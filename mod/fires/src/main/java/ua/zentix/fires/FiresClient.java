package ua.zentix.fires;

import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import ua.zentix.scene.SmokeSetting;

/** The mod's settings button: what fire may do in this world, and how much its smoke may cost. */
@Mod(value = WorldFires.ID, dist = Dist.CLIENT)
public final class FiresClient {
    public FiresClient(ModContainer mod) {
        mod.registerExtensionPoint(IConfigScreenFactory.class, (IConfigScreenFactory) Settings::new);
    }

    /** The game's own screen shows the settings of one mod; the smoke's belong to the library. */
    static final class Settings extends OptionsSubScreen {
        private final ModContainer mod;

        Settings(ModContainer mod, Screen back) {
            super(back, Minecraft.getInstance().options, Component.translatable("zentix_fires.configuration.title"));
            this.mod = mod;
        }

        @Override
        protected void addOptions() {
            list.addSmall(button("zentix_fires.settings.world", () -> new ConfigurationScreen(mod, this)), button("zentix_fires.settings.smoke", () -> SmokeSetting.screen(this)));
        }

        private Button button(String text, Supplier<Screen> to) {
            return Button.builder(Component.translatable(text), b -> minecraft.setScreen(to.get())).build();
        }
    }
}
