package ua.zentix.incoming;

import net.neoforged.neoforge.common.ModConfigSpec;

/** A config spec that moves older files' keys before NeoForge's own correction; the settings screen edits its {@link #delegate}. */
public interface ConfigMigration {
    ModConfigSpec delegate();
}
