package ua.zentix.blast.law;

import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/** Blocks from one place, the cracks they wear from another. */
public record Worn(Cells cells, Cells cracks) implements Cells {
    /** Nothing is cracked. */
    public static final Cells NONE = (x, y, z) -> Stuff.AIR;

    public static Cells of(Cells cells, Cells cracks) {
        return cracks == NONE ? cells : new Worn(cells, cracks);
    }

    @Override
    public Stuff at(int x, int y, int z) {
        return cells.at(x, y, z);
    }

    @Override
    public double strain(int x, int y, int z) {
        return cracks.strain(x, y, z);
    }
}
