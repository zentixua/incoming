package ua.zentix.incoming;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.electronwill.nightconfig.core.CommentedConfig;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.Atmosphere.Length;

/** The preset fixes the switches, and a touched one starts from what was active. */
class AtmosphereTest {
    private static final IncomingConfig.Client C = IncomingConfig.CLIENT;

    @BeforeEach
    void load() throws ReflectiveOperationException {
        CommentedConfig config = CommentedConfig.inMemory();
        IncomingConfig.CLIENT_SPEC.correct(config);
        var constructor = Class.forName("net.neoforged.fml.config.LoadedConfig").getDeclaredConstructor(CommentedConfig.class, Path.class, ModConfig.class);
        constructor.setAccessible(true);
        IncomingConfig.CLIENT_SPEC.acceptConfig((IConfigSpec.ILoadedConfig) constructor.newInstance(config, null, null));
    }

    @AfterEach
    void unload() { IncomingConfig.CLIENT_SPEC.acceptConfig(null); }

    @SuppressWarnings("unchecked")
    private static void set(ModConfigSpec.ConfigValue<?> v, Object to) { ((ModConfigSpec.ConfigValue<Object>) v).set(to); }

    private static Map<String, Object> active() {
        Map<String, Object> out = new TreeMap<>();
        for (StyledSetting<?> s : C.styled) out.put(s.key(), s.get());
        return out;
    }

    private static Map<String, Object> all(boolean film, Length gesture) {
        return new TreeMap<>(Map.of("flash_strike", film, "flash_deafness", film, "mushroom_roar", film, "wide_haze", film, "flash_hand", gesture, "flash_eyes", gesture,
                "flash", 1.0, "camera_shake", 1.0, "screen_effects", 1.0, "nuke_tinnitus", true));
    }

    /** Another value than any preset has. */
    private static void scatter() {
        for (StyledSetting<?> s : C.styled) set(s.set, s.get() instanceof Boolean b ? (Object) !b : s.get() instanceof Double ? (Object) .4 : Length.OFF);
    }

    @Test
    void everySettingInEveryPreset() {
        assertEquals(Atmosphere.CINEMA, C.atmosphere.get());
        assertEquals(all(true, Length.LONG), active());
        scatter();
        assertEquals(all(true, Length.LONG), active(), "a preset does not read what is set");
        C.atmosphere.set(Atmosphere.CUSTOM);
        for (StyledSetting<?> s : C.styled) assertEquals(s.set.get(), s.get(), s.key());
        assertEquals(.4, C.flash.get());
        assertEquals(false, C.flashStrike.get());
        C.atmosphere.set(Atmosphere.LIFE);
        assertEquals(all(false, Length.SHORT), active());
    }

    /** The file of a player who chose nothing holds the default preset's own values. */
    @Test
    void defaultsAreTheDefaultPresets() {
        for (StyledSetting<?> s : C.styled) assertEquals(s.get(), s.set.getDefault(), s.key());
    }

    /** The style's page: the rest as it was, then the touched one. */
    @Test
    void customStartsFromWhatWasActive() {
        for (Atmosphere from : new Atmosphere[]{Atmosphere.LIFE, Atmosphere.CINEMA}) {
            C.atmosphere.set(from);
            scatter();
            var was = active();
            C.customize(null, AtmosphereTest::set);
            assertEquals(Atmosphere.CUSTOM, C.atmosphere.get());
            assertEquals(was, active());
            C.flashHand.set.set(Length.OFF);
            C.customize(null, AtmosphereTest::set);
            assertEquals(Length.OFF, C.flashHand.get(), "nothing is taken over twice");
        }
    }

    /** The full list has stored the touched one before it says so; a reset to the defaults is no touch. */
    @Test
    void theFullListKeepsTheTouchedOne() {
        C.atmosphere.set(Atmosphere.LIFE);
        C.flash.set.set(.3);
        C.customize(C.flash, AtmosphereTest::set);
        var then = all(false, Length.SHORT);
        then.put("flash", .3);
        assertEquals(Atmosphere.CUSTOM, C.atmosphere.get());
        assertEquals(then, active());
        C.atmosphere.set(Atmosphere.CINEMA);
        C.flashStrike.set.set(true);
        C.customize(C.flashStrike, AtmosphereTest::set);
        assertEquals(Atmosphere.CINEMA, C.atmosphere.get());
    }

    /** A file from before the preset: own values stay the player's, a file nobody touched gets the default. */
    @Test
    void anOlderFileKeepsItsOwnValues() {
        String[][] cases = {{"", "CINEMA"}, {"flash = 1.0\ncamera_shake = 1.0\nnuke_tinnitus = true\n", "CINEMA"}, {"flash = 0.3\n", "CUSTOM"}, {"nuke_tinnitus = false\n", "CUSTOM"},
                {"camera_shake = 0\n", "CUSTOM"}, {"atmosphere = \"LIFE\"\nflash = 0.3\n", "LIFE"}, {"flash = 7.0\n", "CINEMA"}, {"zoom = 6.0\n", "CINEMA"}, {"flash = 1\n", "CINEMA"}};
        for (String[] c : cases) {
            CommentedConfig config = new com.electronwill.nightconfig.toml.TomlParser().parse(c[0]);
            new ClientConfigMigration(IncomingConfig.CLIENT_SPEC).correct(config);
            assertEquals(c[1], config.get("atmosphere").toString(), c[0]);
            assertEquals("true", config.get("flash_strike").toString(), "the scene is the default one");
            if (c[0].contains("flash = 0.3")) assertEquals(.3, config.<Double>get("flash"));
        }
    }

    @Test
    void everySettingIsNamed() {
        for (StyledSetting<?> s : C.styled) assertEquals("incoming.config." + s.key(), s.set.getSpec().getTranslationKey());
    }
}
