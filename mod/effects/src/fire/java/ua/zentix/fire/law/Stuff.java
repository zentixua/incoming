package ua.zentix.fire.law;

import org.jetbrains.annotations.Nullable;

/**
 * What stands in a place, as a fire sees it. The times are game numbers, not physical: a metre of real wood chars 0.65 mm a minute, and a house that
 * burns for hours is no game.
 */
public enum Stuff { // saved by its number: append only
    /** Lets fire and gas through: air, and what is too thin to matter. */
    AIR(0, 0, 0, false),
    BOARDS(7, 42, .42, true),
    /** Stairs, slabs, fences, doors. */
    THIN(7, 46, .16, false),
    LOG(13, 110, .97, true),
    LEAVES(2.2, 9, 0, false),
    /** Wool, beds: long enough to light the wall it stands at. */
    CLOTH(3, 40, 0, true),
    GRASS(1.2, 5, 0, false),
    GLASS(0, 0, 0, true),
    STONE(0, 0, 0, true),
    WATER(0, 0, 0, false),
    /** Burning fuel that lies on what is under it: the place itself is air. Its fuel is counted in the longest it may burn. */
    POOL(0, 1800, 0, false),
    /** Gas goes by, but things lie on it: stone slabs, stairs, bars, lava. */
    HOLDS(0, 0, 0, false);

    /** Seconds of a touching flame's whole heat that light it. */
    final double catches;
    /** Seconds its fuel lasts. */
    final double burns;
    /** How often it is left as char when its fuel is out; else it is gone. */
    final double stays;
    /** Fills its place: gas does not pass. */
    final boolean shuts;

    Stuff(double catches, double burns, double stays, boolean shuts) {
        this.catches = catches;
        this.burns = burns;
        this.stays = stays;
        this.shuts = shuts;
    }

    /** Whether a fire of this can go on where {@code now} stands. */
    public boolean fits(@Nullable Stuff now) {
        return now == (this == POOL ? AIR : this);
    }

    public boolean fuel() {
        return burns > 0;
    }
}
