package ua.zentix.incoming;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Run the loader's real spec-correction path before acceptance, including TOML round trips. */
class ServerConfigMigrationTest {
    private final ServerConfigMigration migration = new ServerConfigMigration(IncomingConfig.SERVER_SPEC);

    @Test
    void oldFalseSurvivesCorrectionAndSaveReload() {
        CommentedConfig config = new TomlParser().parse("[world]\nsiren = false\n");
        assertFalse(migration.isCorrect(config));
        migration.correct(config);
        assertFalse(config.<Boolean>get("world.early_warning"));
        assertFalse(config.contains("world.siren"));
        assertTrue(migration.isCorrect(config));
        CommentedConfig reloaded = new TomlParser().parse(new TomlWriter().writeToString(config));
        migration.correct(reloaded);
        assertFalse(reloaded.<Boolean>get("world.early_warning"));
        assertTrue(migration.isCorrect(reloaded));
    }

    @Test
    void oldTrueAndFreshDefaultsKeepNetwork() {
        for (String text : new String[]{"", "[world]\nsiren = true\n"}) {
            CommentedConfig config = new TomlParser().parse(text);
            migration.correct(config);
            assertTrue(config.<Boolean>get("world.early_warning"));
            assertFalse(config.contains("world.siren"));
        }
    }

    @Test
    void explicitNewSettingWinsBothWays() {
        for (boolean enabled : new boolean[]{true, false}) {
            CommentedConfig config = new TomlParser().parse("[world]\nsiren = " + !enabled + "\nearly_warning = " + enabled + "\n");
            migration.correct(config);
            assertEquals(enabled, config.<Boolean>get("world.early_warning"));
            assertFalse(config.contains("world.siren"));
        }
    }

    /** Power restore was real minutes; it is now hours of the world's day: the old value keeps its meaning under a vanilla day. */
    @Test
    void restoreMinutesBecomeGameHours() {
        CommentedConfig config = new TomlParser().parse("[grid]\nrestore_minutes = 15.0\n");
        assertFalse(migration.isCorrect(config));
        migration.correct(config);
        assertEquals(18.0, config.<Number>get("grid.restore_hours").doubleValue(), 1e-9);
        assertFalse(config.contains("grid.restore_minutes"));
        assertTrue(migration.isCorrect(config));
        CommentedConfig fresh = new TomlParser().parse("");
        migration.correct(fresh);
        assertEquals(18.0, fresh.<Number>get("grid.restore_hours").doubleValue(), 1e-9, "default: a day's repairs");
        CommentedConfig both = new TomlParser().parse("[grid]\nrestore_minutes = 5.0\nrestore_hours = 30.0\n");
        migration.correct(both);
        assertEquals(30.0, both.<Number>get("grid.restore_hours").doubleValue(), 1e-9, "explicit new setting wins");
    }

    /**
     * The GAME wave default rose from 0.25 to 0.35 and to 0.6: a file an older jar wrote with an old default takes the new one
     * once; a value set by hand stays, and so does an old default set after this jar rewrote the key's comment.
     */
    @Test
    void oldWaveDefaultMovesOnceHandValuesStay() {
        String old = "[nuclear]\n\t#Works with scale.scale_preset = CUSTOM. Speed of the blast wave (0.25 is the GAME preset).\n\twave_speed = 0.25\n";
        CommentedConfig config = new TomlParser().parse(old);
        assertFalse(migration.isCorrect(config));
        migration.correct(config);
        assertEquals(IncomingConfig.GAME_WAVE_SPEED, config.<Number>get("nuclear.wave_speed").doubleValue(), 1e-12);
        CommentedConfig last = new TomlParser().parse(old.replace("0.25", "0.35"));
        migration.correct(last);
        assertEquals(IncomingConfig.GAME_WAVE_SPEED, last.<Number>get("nuclear.wave_speed").doubleValue(), 1e-12, "the default of 3.14-3.15 too");

        CommentedConfig fresh = new TomlParser().parse("");
        migration.correct(fresh);
        assertEquals(IncomingConfig.GAME_WAVE_SPEED, fresh.<Number>get("nuclear.wave_speed").doubleValue(), 1e-12, "new default");

        CommentedConfig hand = new TomlParser().parse(old.replace("0.25\n", "0.2\n"));
        migration.correct(hand);
        assertEquals(0.2, hand.<Number>get("nuclear.wave_speed").doubleValue(), 1e-12, "a hand value stays");

        // the player sets 0.25 under this jar: the saved file carries this jar's comment, and the value survives reloads
        config.set("nuclear.wave_speed", 0.25);
        CommentedConfig reloaded = new TomlParser().parse(new TomlWriter().writeToString(config));
        assertTrue(migration.isCorrect(reloaded));
        migration.correct(reloaded);
        assertEquals(0.25, reloaded.<Number>get("nuclear.wave_speed").doubleValue(), 1e-12);
    }

    /** Under CUSTOM an old default is the wave the world runs: kept, with or without an old comment. */
    @Test
    void customWaveStays() {
        // the spec reads the enum ignoring case (NAME_IGNORECASE): "custom" runs as CUSTOM too
        for (String preset : new String[]{"CUSTOM", "custom"}) for (String comment : new String[]{"", "\t#Works with scale.scale_preset = CUSTOM. (0.25 is the GAME preset).\n"}) {
            CommentedConfig config = new TomlParser().parse("[scale]\nscale_preset = \"" + preset + "\"\n[nuclear]\n" + comment + "\twave_speed = 0.35\n");
            migration.correct(config);
            assertEquals(0.35, config.<Number>get("nuclear.wave_speed").doubleValue(), 1e-12);
            assertTrue(migration.isCorrect(config));
        }
    }

    /** What the correction does not keep of a player's file is said in the log, one line a setting. */
    @Test
    void whatIsNotKeptIsSaid() {
        java.util.List<String> said = new java.util.ArrayList<>();
        var appender = new org.apache.logging.log4j.core.appender.AbstractAppender("said", null, null, true, org.apache.logging.log4j.core.config.Property.EMPTY_ARRAY) {
            @Override
            public void append(org.apache.logging.log4j.core.LogEvent e) { said.add(e.getMessage().getFormattedMessage()); }
        };
        appender.start();
        var log = (org.apache.logging.log4j.core.Logger) org.apache.logging.log4j.LogManager.getLogger(Incoming.LOG.getName());
        log.addAppender(appender);
        try {
            migration.correct(new TomlParser().parse("[world]\nsiren = false\nblast_power = 3\n[air_defense]\nrails = 99\n[nuclear]\nwave_speed = 0.35\n"));
        } finally {
            log.removeAppender(appender);
        }
        assertEquals(java.util.List.of("Setting of an older version: world.siren = false is now world.early_warning = false",
                "Setting of an older version: nuclear.wave_speed = 0.35 is now nuclear.wave_speed = 0.6"), said.subList(0, 2));
        assertTrue(said.contains("Setting world.blast_power = 3 is no more, left out"), said.toString());
        assertTrue(said.stream().anyMatch(l -> l.startsWith("Setting air_defense.rails cannot be 99")), said.toString());
        assertEquals(4, said.size(), said.toString());
    }
}
