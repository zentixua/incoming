package ua.zentix.incoming;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The former two quality settings fold into {@code effects_quality} on the loader's real correction path, TOML round trip included. */
class ClientConfigMigrationTest {
    private final ClientConfigMigration migration = new ClientConfigMigration(IncomingConfig.CLIENT_SPEC);

    private CommentedConfig corrected(String toml) {
        CommentedConfig config = new TomlParser().parse(toml);
        migration.correct(config);
        return config;
    }

    @Test
    void oldVolumeQualityCarriesOverAndOldKeysGo() {
        for (String q : new String[]{"OFF", "LOW", "MEDIUM", "HIGH"}) {
            CommentedConfig config = new TomlParser().parse("nuke_dust_quality = \"" + q + "\"\nbloom = \"FULL\"\n");
            assertFalse(migration.isCorrect(config));
            migration.correct(config);
            assertEquals(q, config.get(ClientConfigMigration.QUALITY).toString(), "the volumes' quality, the costlier setting, is kept");
            assertFalse(config.contains("nuke_dust_quality"));
            assertFalse(config.contains("bloom"));
            assertTrue(migration.isCorrect(config));
            CommentedConfig reloaded = new TomlParser().parse(new TomlWriter().writeToString(config));
            migration.correct(reloaded);
            assertEquals(q, reloaded.get(ClientConfigMigration.QUALITY).toString());
            assertTrue(migration.isCorrect(reloaded));
        }
    }

    @Test
    void freshFileBloomAloneAndUnknownValueTakeTheDefault() {
        for (String text : new String[]{"", "bloom = \"OFF\"\n", "nuke_dust_quality = \"ULTRA\"\n"}) {
            CommentedConfig config = corrected(text);
            assertEquals("MEDIUM", config.get(ClientConfigMigration.QUALITY).toString(), text);
            assertFalse(config.contains("bloom"));
            assertFalse(config.contains("nuke_dust_quality"));
        }
    }

    @Test
    void explicitNewSettingWins() {
        CommentedConfig config = corrected("nuke_dust_quality = \"HIGH\"\neffects_quality = \"LOW\"\n");
        assertEquals("LOW", config.get(ClientConfigMigration.QUALITY).toString());
        assertFalse(config.contains("nuke_dust_quality"));
    }

    @Test
    void lowerCaseOldValueIsRead() {
        assertEquals("HIGH", corrected("nuke_dust_quality = \"high\"\n").get(ClientConfigMigration.QUALITY).toString());
    }
    /**
     * The glow chosen apart from the volumes stays the player's: a dust quality and a glow its quality would not give keep
     * that glow in {@code glow}; a glow the quality gives anyway stays AUTO (absent), following the quality.
     */
    @Test
    void separateGlowChoiceIsKept() {
        String[][] cases = {{"HIGH", "OFF", "OFF"}, {"OFF", "FULL", "FULL"}, {"OFF", "FAST", "FAST"}, {"MEDIUM", "FULL", "FULL"},
                {"MEDIUM", "FAST", null}, {"HIGH", "FULL", null}, {"OFF", "OFF", null}};
        for (String[] c : cases) {
            CommentedConfig config = corrected("nuke_dust_quality = \"" + c[0] + "\"\nbloom = \"" + c[1] + "\"\n");
            assertEquals(c[0], config.get(ClientConfigMigration.QUALITY).toString(), String.join(" ", c));
            Object glow = config.get(ClientConfigMigration.GLOW);
            assertEquals(c[2] == null ? "AUTO" : c[2], glow == null ? null : glow.toString(), String.join(" ", c));
            assertFalse(config.contains("bloom"));
            CommentedConfig reloaded = new TomlParser().parse(new TomlWriter().writeToString(config));
            migration.correct(reloaded);
            assertEquals(c[2] == null ? "AUTO" : c[2], reloaded.get(ClientConfigMigration.GLOW).toString());
        }
        // bloom alone keeps the glow against the default quality
        assertEquals("OFF", corrected("bloom = \"off\"\n").get(ClientConfigMigration.GLOW).toString());
        // an explicit new glow wins
        assertEquals("FAST", corrected("bloom = \"OFF\"\nglow = \"FAST\"\n").get(ClientConfigMigration.GLOW).toString());
    }
}
