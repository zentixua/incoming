package ua.zentix.base;

import net.neoforged.fml.common.Mod;

/**
 * What every part shares: facts of blocks, the cause of an event, the one writer of blocks, the work of a tick, clocks and
 * air. It breaks, burns and shows nothing by itself. Borders: docs/design/modules.md.
 */
@Mod(Base.ID)
public final class Base {
    /** The library's own id, one for all its parts. A part with an entry of its own adds another {@code @Mod} class with it. */
    public static final String ID = "zentix_effects";
}
