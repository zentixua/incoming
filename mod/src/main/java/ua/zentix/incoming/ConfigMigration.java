package ua.zentix.incoming;

import com.electronwill.nightconfig.core.CommentedConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/** A config spec that moves older files' keys before NeoForge's own correction; the settings screen edits its {@link #delegate}. */
public interface ConfigMigration {
    ModConfigSpec delegate();

    /** NeoForge's own correction, with a line in the log for each value of the player it does not keep (it says nothing itself). */
    default void correctRest(CommentedConfig config) {
        delegate().correct(config, (action, path, was, now) -> {
            if (now == null) Incoming.LOG.warn("Setting {} = {} is no more, left out", String.join(".", path), was);
            else if (was != null) Incoming.LOG.warn("Setting {} cannot be {}, set to {}", String.join(".", path), was, now);
        });
    }

    /** One value an older version wrote, moved: the log says where. */
    static void tell(String was, Object value, String is, Object now) {
        Incoming.LOG.info("Setting of an older version: {} = {} is now {} = {}", was, value, is, now);
    }
}
