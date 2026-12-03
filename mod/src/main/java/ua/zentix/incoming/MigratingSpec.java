package ua.zentix.incoming;

import net.neoforged.neoforge.common.ModConfigSpec;

/** A config spec that corrects older files before NeoForge loads them; the settings screen edits the spec it wraps. */
public interface MigratingSpec {
    ModConfigSpec delegate();
}
