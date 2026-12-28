package ua.zentix.scene;

import net.minecraft.client.gui.screens.Screen;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.ModConfigSpec;
import ua.zentix.base.Base;
import ua.zentix.matter.MatterSettings;

/** What the player lets smoke and dust cost where the scene draws them itself: one setting for every mod on the library. A mod that lends its engine has its own. */
public final class SmokeSetting {
    enum Quality { OFF, LOW, MEDIUM, HIGH }

    private static final ModConfigSpec SPEC;
    private static final ModConfigSpec.EnumValue<Quality> QUALITY;

    static {
        var b = new ModConfigSpec.Builder();
        QUALITY = b.comment("Detail of the smoke and dust of explosions, fires and collapses. LOW is lighter on a weak graphics card, HIGH is the finest.",
                        "Each lowers its own detail while smoke takes more of the card's time a frame than the setting allows. OFF: none is drawn.",
                        "A mod that draws smoke with settings of its own goes by those.")
                .translation("zentix_effects.config.smoke_quality").defineEnum("smoke_quality", Quality.MEDIUM);
        SPEC = b.build();
    }

    private SmokeSetting() {}

    static void register(ModContainer library) {
        library.registerConfig(ModConfig.Type.CLIENT, SPEC);
        button(library);
    }

    /** The settings button of a mod in the game's list of mods opens this setting. */
    public static void button(ModContainer mod) {
        mod.registerExtensionPoint(IConfigScreenFactory.class, (IConfigScreenFactory) (of, back) -> screen(back));
    }

    /** The setting itself, for a mod whose own settings stand beside it. */
    public static Screen screen(Screen back) { return new ConfigurationScreen(ModList.get().getModContainerById(Base.ID).orElseThrow(), back); }

    static Quality now() { return SPEC.isLoaded() ? QUALITY.get() : Quality.MEDIUM; }

    static MatterSettings spend(Quality q) {
        return switch (q) {
            case OFF, LOW -> MatterSettings.LOW;
            case MEDIUM -> MatterSettings.MEDIUM;
            case HIGH -> MatterSettings.HIGH;
        };
    }
}
