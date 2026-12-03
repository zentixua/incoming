package ua.zentix.incoming;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The client file's volume quality ({@code nuke_dust_quality}) and glow ({@code bloom}) become one {@code effects_quality}, read
 * once on the loader's real spec-correction path, through a TOML round trip.
 */
class ClientConfigMigrationTest {
    private final ClientConfigMigration migration = new ClientConfigMigration(IncomingConfig.CLIENT_SPEC);

    private String corrected(String text) {
        CommentedConfig config = new TomlParser().parse(text);
        migration.correct(config);
        assertFalse(config.contains("nuke_dust_quality"), "old volume key removed");
        assertFalse(config.contains("bloom"), "old glow key removed");
        assertTrue(migration.isCorrect(config), "corrected once");
        CommentedConfig reloaded = new TomlParser().parse(new TomlWriter().writeToString(config));
        assertTrue(migration.isCorrect(reloaded), "the saved file loads as is");
        return reloaded.get("effects_quality").toString();
    }

    @Test
    void theVolumeQualityCarriesOver() {
        for (String q : new String[]{"OFF", "LOW", "MEDIUM", "HIGH"})
            assertEquals(q, corrected("nuke_dust_quality = \"" + q + "\"\nbloom = \"FULL\"\n"), "volume " + q + " with the finer glow");
    }

    @Test
    void aFileWithOnlyTheGlowTakesItsStep() {
        assertEquals("OFF", corrected("bloom = \"OFF\"\n"));
        assertEquals("MEDIUM", corrected("bloom = \"FAST\"\n"));
        assertEquals("HIGH", corrected("bloom = \"FULL\"\n"));
    }

    @Test
    void anExplicitNewSettingWinsAndAFreshFileTakesTheDefault() {
        assertEquals("LOW", corrected("effects_quality = \"LOW\"\nnuke_dust_quality = \"HIGH\"\n"));
        assertEquals("MEDIUM", corrected(""));
        CommentedConfig fresh = new TomlParser().parse("effects_quality = \"HIGH\"\n");
        migration.correct(fresh);
        assertTrue(migration.isCorrect(fresh));
    }

    /** The glow follows the one quality: none at OFF, the cheaper one at LOW and MEDIUM, the finer one at HIGH. */
    @Test
    void theGlowFollowsTheEffectsQuality() {
        assertEquals("OFF", ua.zentix.incoming.client.fx.layer.FxBloomAccess.glow("OFF"));
        assertEquals("FAST", ua.zentix.incoming.client.fx.layer.FxBloomAccess.glow("LOW"));
        assertEquals("FAST", ua.zentix.incoming.client.fx.layer.FxBloomAccess.glow("MEDIUM"));
        assertEquals("FULL", ua.zentix.incoming.client.fx.layer.FxBloomAccess.glow("HIGH"));
    }
}
