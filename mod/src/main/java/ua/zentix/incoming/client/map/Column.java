package ua.zentix.incoming.client.map;

import net.minecraft.world.level.material.MapColor;

/**
 * Top of one column of the map's terrain, packed in an {@code int}: every source reads into it, tiles and stores keep it. Height + 2048 (12 bits: first air above the ground, as in
 * a heightmap), {@link MapColor} ID of the top block (6 bits), water depth above the bottom 0–16 (5 bits, 0 is land), presence bit, canopy 0–63 (6 bits) and its known bit; 0 means
 * nothing is known of the column. The canopy is the blocks from the top down to the ground under leaves and what grows through them ({@code DustTop.top}, where nuclear dust lies;
 * 0 without leaves on top); one saved before canopies were measured is unknown.
 */
final class Column {
    /** Water deeper than this has the same map darkness. */
    static final int MAX_WATER_DEPTH = 16;
    /** Blocks to search below the heightmap top for a coloured block under transparent ones (glass, light). */
    static final int MAX_COLORLESS = 8;
    /**
     * Deepest canopy kept, blocks, by every source (6 bits here): deeper reads as unknown, also the bound of a scan down through
     * leaves (chosen: over twice a vanilla jungle or dark-oak crown's height over its floor; a modded giant tree past it is unknown).
     */
    static final int MAX_CANOPY = 63;
    private static final int PRESENT = 1 << 23, CANOPY = 1 << 30, HEIGHT_BIAS = 2048;
    /** All but the canopy: what the map shows. */
    private static final int SHOWN = (1 << 24) - 1;

    private Column() {}

    /** With an unknown canopy. */
    static int pack(int height, int color, int waterDepth) {
        return pack(height, color, waterDepth, -1);
    }

    /** @param canopy −1 or over {@link #MAX_CANOPY}: unknown */
    static int pack(int height, int color, int waterDepth, int canopy) {
        int h = Math.max(0, Math.min(4095, height + HEIGHT_BIAS));
        int c = canopy >= 0 && canopy <= MAX_CANOPY ? CANOPY | canopy << 24 : 0;
        return PRESENT | h | (color & 0x3F) << 12 | Math.min(MAX_WATER_DEPTH, Math.max(0, waterDepth)) << 18 | c;
    }

    static boolean present(int packed) {
        return (packed & PRESENT) != 0;
    }

    static int height(int packed) {
        return (packed & 0xFFF) - HEIGHT_BIAS;
    }

    static int color(int packed) {
        return packed >>> 12 & 0x3F;
    }

    static int waterDepth(int packed) {
        return packed >>> 18 & 0x1F;
    }

    /** −1 unknown. */
    static int canopy(int packed) {
        return (packed & CANOPY) != 0 ? packed >>> 24 & 0x3F : -1;
    }

    /** Where dust lies: the ground under a canopy, the top without one; {@code Double.NaN} under an unknown canopy and in an unknown column. */
    static double ground(int packed) {
        if (!present(packed)) return Double.NaN;
        int canopy = canopy(packed);
        if (canopy >= 0) return height(packed) - canopy;
        return color(packed) == MapColor.PLANT.id ? Double.NaN : height(packed);
    }

    /** Same height, colour and water. */
    static boolean same(int a, int b) {
        return ((a ^ b) & SHOWN) == 0;
    }
}
