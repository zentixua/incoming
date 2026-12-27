package ua.zentix.base.api;

import net.minecraft.world.level.block.state.BlockState;
import ua.zentix.base.inside.Facts;

/**
 * What a block state is to every part: one answer for all, from the data map {@code zentix_effects:facts}, else a guess by the block's own
 * traits, so any mod's block has one. The same object for the same state until data is reloaded; readable on any thread, both sides.
 *
 * @param material what it is made of
 * @param share    share of a whole block it fills: a slab half, stairs three quarters
 * @param fuel     kg of it that burn; 0: it does not
 * @param alive    green wood and leaves, which hardly do
 * @param wet      a liquid fills it or what the block leaves free: by the game's rule it takes a blast whole
 */
public record BlockFacts(Material material, float share, float fuel, boolean alive, boolean wet) {
    public static final BlockFacts AIR = new BlockFacts(Material.AIR, 0, 0, false, false);
    public static final BlockFacts LIQUID = new BlockFacts(Material.AIR, 0, 0, false, true);
    /** Where a window cannot see. */
    public static final BlockFacts UNKNOWN = new BlockFacts(Material.UNKNOWN, 1, 0, false, false);

    public static BlockFacts of(BlockState state) {
        return Facts.of(state);
    }

    /** kg of this block. */
    public double mass() {
        return material.mass() * share;
    }
}
