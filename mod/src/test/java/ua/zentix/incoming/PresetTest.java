package ua.zentix.incoming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.ConfigValue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.Atmosphere.Length;

/** The presets: a choice sets its row, a hand on one setting makes it CUSTOM with the rest as it was, and no file loses a value. */
class PresetTest {
    private static final IncomingConfig.Client C = IncomingConfig.CLIENT;
    private static final IncomingConfig.Server S = IncomingConfig.SERVER;
    private static final List<Preset<?>> ALL = List.of(C.style, S.speed, S.leaves);

    @BeforeEach
    void load() throws ReflectiveOperationException {
        for (ModConfigSpec spec : new ModConfigSpec[]{IncomingConfig.CLIENT_SPEC, IncomingConfig.SERVER_SPEC}) {
            CommentedConfig config = CommentedConfig.inMemory();
            spec.correct(config);
            var constructor = Class.forName("net.neoforged.fml.config.LoadedConfig").getDeclaredConstructor(CommentedConfig.class, Path.class, ModConfig.class);
            constructor.setAccessible(true);
            spec.acceptConfig((IConfigSpec.ILoadedConfig) constructor.newInstance(config, null, null));
        }
    }

    @AfterEach
    void unload() {
        IncomingConfig.CLIENT_SPEC.acceptConfig(null);
        IncomingConfig.SERVER_SPEC.acceptConfig(null);
    }

    @SuppressWarnings("unchecked")
    private static void set(ConfigValue<?> v, Object to) { ((ConfigValue<Object>) v).set(to); }

    private static Map<String, Object> active(Preset<?> p) {
        Map<String, Object> out = new TreeMap<>();
        for (ConfigValue<?> v : p.parts()) out.put(String.join(".", v.getPath()), p.active(v));
        return out;
    }

    /** Another value of the same kind that no preset has. */
    private static Object other(Object v) {
        return v instanceof Boolean b ? !b : v instanceof Double ? (Object) .4 : v == Length.OFF ? Length.LONG : Length.OFF;
    }

    @Test
    void theStylesRows() {
        assertEquals(Atmosphere.CINEMA, C.atmosphere.get());
        assertEquals(List.of(Atmosphere.CINEMA, Atmosphere.LIFE, Atmosphere.SOFT), C.style.choices());
        style(true, Length.LONG, 1, 1, 1, true, 2.2);
        C.style.choose(Atmosphere.LIFE, PresetTest::set);
        style(false, Length.SHORT, 1, 1, 1, true, 1);
        C.style.choose(Atmosphere.SOFT, PresetTest::set);
        style(false, Length.OFF, 0, .15, 0, false, .5);
    }

    private static void style(boolean film, Length gesture, double flash, double shake, double screen, boolean ears, double ground) {
        for (var v : List.of(C.flashStrike, C.flashDeafness, C.mushroomRoar, C.wideHaze)) assertEquals(film, v.get(), v.getPath().toString());
        for (var v : List.of(C.flashHand, C.flashEyes)) assertEquals(gesture, v.get(), v.getPath().toString());
        assertEquals(List.of(flash, shake, screen), List.of(C.flash.get(), C.cameraShake.get(), C.screenEffects.get()));
        assertEquals(ears, C.nukeTinnitus.get());
        assertEquals(ground, C.groundTremor.get());
        // spares the ears of frightened voices too; what the mobs do is seen in every style
        assertEquals(ears, C.mobFlashVoices.get());
        assertEquals(true, C.mobFlashPose.get());
    }

    @Test
    void theAftermathsRows() {
        var ruins = List.of(S.blockDamage, S.shatterGlass, S.fire, S.debrisStay, S.collapse, S.nukeBlockDamage, S.nukeFires, S.nukeTreeFall, S.nukeCrater, S.gridEnabled, S.gridNuke);
        var rays = List.of(S.nukeFallout, S.nukeRadiation, S.nukeMobRadiation, S.nukeBlackRain);
        assertEquals(ruins.size() + rays.size(), S.leaves.parts().size());
        for (Aftermath a : new Aftermath[]{Aftermath.NO_RADIATION, Aftermath.NO_DESTRUCTION, Aftermath.FULL}) {
            S.leaves.choose(a, PresetTest::set);
            for (var v : ruins) assertEquals(a != Aftermath.NO_DESTRUCTION, v.get(), a + " " + v.getPath());
            for (var v : rays) assertEquals(a == Aftermath.FULL, v.get(), a + " " + v.getPath());
        }
    }

    @Test
    void theSpeedsRows() {
        S.speed.choose(IncomingConfig.ScalePreset.REAL, PresetTest::set);
        assertEquals(List.of(1.0, 1.0, 1.0), List.of(S.flightSpeed(), S.waveSpeed(), S.effectsScale()));
        S.speed.choose(IncomingConfig.ScalePreset.GAME, PresetTest::set);
        assertEquals(List.of(0.0, .6, 1.0), List.of(S.flightSpeed(), S.waveSpeed(), S.effectsScale()));
    }

    /** A player who chose nothing has the default preset's own values in the file. */
    @Test
    void defaultsAreTheDefaultRows() {
        for (Preset<?> p : ALL) for (ConfigValue<?> v : p.parts()) assertEquals(p.active(v), v.getDefault(), v.getPath().toString());
    }

    /** From every preset, a hand on every setting: CUSTOM, the rest as it was; the hand taken back: the preset again. */
    @Test
    void aTouchKeepsTheRest() {
        for (Preset<?> p : ALL) touches(p);
    }

    private static <P extends Enum<P>> void touches(Preset<P> p) {
        for (P from : p.choices()) for (ConfigValue<?> v : p.parts()) {
            p.choose(from, PresetTest::set);
            var then = active(p);
            Object was = v.get(), to = other(was);
            set(v, to);
            p.touched(v, PresetTest::set);
            then.put(String.join(".", v.getPath()), to);
            assertEquals("CUSTOM", p.choice.get().name(), from + " " + v.getPath());
            assertEquals(then, active(p));
            set(v, was);
            p.touched(v, PresetTest::set);
            assertEquals(from, p.choice.get(), v.getPath().toString());
        }
    }

    /** Numbers of the scale that an old file holds under GAME never counted, and a touch on another of them does not wake them. */
    @Test
    void aSleepingNumberStaysAsleep() {
        S.nukeEffectsScale.set(.3);
        assertEquals(1, S.effectsScale());
        S.flightSpeed.set(.5);
        S.speed.touched(S.flightSpeed, PresetTest::set);
        assertEquals(IncomingConfig.ScalePreset.CUSTOM, S.scalePreset.get());
        assertEquals(List.of(.5, .6, 1.0), List.of(S.flightSpeed(), S.waveSpeed(), S.effectsScale()));
    }

    /** Every section of the settings, from every choice and from own values, put back to its defaults and undone: the names tell the truth, what other sections hold stays. */
    @Test
    void resetOfASectionAndItsUndo() {
        List<List<ConfigValue<?>>> sections = List.of(List.of(S.scalePreset, S.flightSpeed), List.of(S.aftermath, S.blockDamage, S.shatterGlass, S.fire, S.debrisStay, S.collapse),
                List.of(S.nukeEffectsScale, S.nukeWaveSpeed, S.nukeBlockDamage, S.nukeFires, S.nukeTreeFall, S.nukeCrater, S.nukeFallout, S.nukeRadiation, S.nukeMobRadiation, S.nukeBlackRain),
                List.of(S.gridEnabled, S.gridNuke));
        List<Runnable> states = List.of(() -> S.leaves.choose(Aftermath.NO_RADIATION, PresetTest::set), () -> S.leaves.choose(Aftermath.NO_DESTRUCTION, PresetTest::set),
                () -> hand(S.leaves, S.nukeCrater, false), () -> { hand(S.speed, S.flightSpeed, .5); hand(S.speed, S.nukeWaveSpeed, .8); hand(S.speed, S.nukeEffectsScale, .3); },
                () -> S.nukeEffectsScale.set(.3), () -> S.speed.choose(IncomingConfig.ScalePreset.REAL, PresetTest::set));
        List<ConfigValue<?>> all = new java.util.ArrayList<>(List.of(S.scalePreset, S.aftermath));
        all.addAll(S.speed.parts());
        all.addAll(S.leaves.parts());
        for (Runnable state : states) for (var section : sections) {
            Preset.reset(all, ALL, PresetTest::set);
            assertEquals("GAME FULL", S.scalePreset.get() + " " + S.aftermath.get());
            state.run();
            var was = Preset.stored(all, ALL);
            var effect = active(S.speed);
            var before = Preset.stored(section, ALL);
            Preset.reset(section, ALL, PresetTest::set);
            for (ConfigValue<?> v : section) assertEquals(v.getDefault(), v.get(), v.getPath().toString());
            for (var p : List.of(S.speed, S.leaves)) {
                // the scale's sleeping numbers may differ from its row
                if (p == S.leaves) assertTrue(p.parts().stream().allMatch(v -> v.get().equals(p.active(v))), "the name fits: " + p.choice.get());
                if (section.contains(p.choice)) assertEquals(p.choice.getDefault(), p.choice.get());
            }
            before.forEach(PresetTest::set);
            assertEquals(was, Preset.stored(all, ALL));
            assertEquals(effect, active(S.speed));
        }
    }

    private static void hand(Preset<?> p, ConfigValue<?> v, Object to) {
        set(v, to);
        p.touched(v, PresetTest::set);
    }

    // ---------------------------------------------------------------- files

    private static CommentedConfig old(String name) throws IOException {
        try (var in = new InputStreamReader(PresetTest.class.getResourceAsStream("/config-3.15.2/" + name), StandardCharsets.UTF_8)) {
            return new TomlParser().parse(in);
        }
    }

    private static CommentedConfig server(CommentedConfig c) {
        new ServerConfigMigration(IncomingConfig.SERVER_SPEC).correct(c);
        assertTrue(new ServerConfigMigration(IncomingConfig.SERVER_SPEC).isCorrect(c));
        return c;
    }

    private static CommentedConfig client(CommentedConfig c) {
        new ClientConfigMigration(IncomingConfig.CLIENT_SPEC).correct(c);
        assertTrue(new ClientConfigMigration(IncomingConfig.CLIENT_SPEC).isCorrect(c));
        return c;
    }

    /** Every value of the file as release 3.15.2 wrote it is there after the load. */
    private static void kept(UnmodifiableConfig was, UnmodifiableConfig is, String at) {
        for (var e : was.entrySet()) {
            Object a = e.getValue(), b = is.get(List.of(e.getKey()));
            if (a instanceof UnmodifiableConfig inner) kept(inner, (UnmodifiableConfig) b, at + e.getKey() + ".");
            else assertEquals(String.valueOf(a), String.valueOf(b), at + e.getKey());
        }
    }

    @Test
    void untouchedFilesOfTheReleaseGetTheDefaults() throws IOException {
        CommentedConfig s = server(old("incoming-server.toml")), c = client(old("incoming-client.toml"));
        kept(old("incoming-client.toml"), c, "");
        CommentedConfig was = old("incoming-server.toml");
        was.remove("nuclear.wave_speed"); // moved by its own rule (ServerConfigMigrationTest)
        kept(was, s, "");
        assertEquals("FULL GAME CINEMA", s.get("world.aftermath") + " " + s.get("scale.scale_preset") + " " + c.get("atmosphere"));
    }

    /** Own values of the release, one at a time and in every combination that has a name of its own: they stay, and the name tells the truth. */
    @Test
    void ownValuesOfTheReleaseStay() throws IOException {
        for (ConfigValue<?> v : S.leaves.parts()) {
            CommentedConfig f = old("incoming-server.toml"), was = old("incoming-server.toml");
            f.set(v.getPath(), false);
            was.set(v.getPath(), false);
            was.remove("nuclear.wave_speed");
            kept(was, server(f), "");
            assertEquals("CUSTOM", f.get("world.aftermath").toString(), v.getPath().toString());
        }
        Object[][] own = {{"flash", .3}, {"camera_shake", 0.0}, {"screen_effects", 0.0}, {"nuke_tinnitus", false}};
        for (Object[] o : own) {
            CommentedConfig f = old("incoming-client.toml"), was = old("incoming-client.toml");
            f.set((String) o[0], o[1]);
            was.set((String) o[0], o[1]);
            kept(was, client(f), "");
            assertEquals("CUSTOM", f.get("atmosphere").toString(), o[0].toString());
            assertEquals("true", f.get("flash_strike").toString(), "the scene is the default style's");
        }
        CommentedConfig f = old("incoming-server.toml");
        f.set("scale.flight_speed", .5);
        f.set("nuclear.effects_scale", .3);
        assertEquals("GAME", server(f).get("scale.scale_preset").toString(), "what never counted does not begin to");
        assertEquals(.5, f.<Double>get("scale.flight_speed"));
        assertEquals(.3, f.<Double>get("nuclear.effects_scale"));
        f.set("scale.scale_preset", "CUSTOM");
        f.set("nuclear.wave_speed", .35);
        assertEquals("CUSTOM 0.35 0.3", server(f).get("scale.scale_preset") + " " + f.get("nuclear.wave_speed") + " " + f.get("nuclear.effects_scale"));
    }

    /** A hand in the file counts at once, whatever preset is named there. */
    @Test
    void aHandInTheFileIsATouch() {
        CommentedConfig f = server(CommentedConfig.inMemory());
        f.set("world.block_damage", false);
        assertFalse(new ServerConfigMigration(IncomingConfig.SERVER_SPEC).isCorrect(f));
        assertEquals("CUSTOM", server(f).get("world.aftermath").toString());
        assertEquals(false, f.get("world.block_damage"));
        CommentedConfig c = client(new TomlParser().parse("flash = 1\ncamera_shake = 0.3\natmosphere = \"SOFT\"\n"));
        assertEquals("CUSTOM", c.get("atmosphere").toString());
        assertEquals("OFF false", c.get("flash_eyes") + " " + c.get("nuke_tinnitus"), "what the file lacks comes from the preset it names");
        assertEquals("LIFE", client(new TomlParser().parse("atmosphere = \"life\"\n")).get("atmosphere").toString().toUpperCase(java.util.Locale.ROOT));
    }

    @Test
    void everySettingIsNamed() {
        for (Preset<?> p : ALL) for (ConfigValue<?> v : p.parts()) assertTrue(v.getSpec().getTranslationKey().startsWith("incoming.config."));
        for (ConfigValue<?> v : C.style.parts()) assertEquals("incoming.config." + v.getPath().getLast(), v.getSpec().getTranslationKey());
    }
}
