package ua.zentix.destruction.law;

import java.util.Collection;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import solidb.Doors;

/** The door by which the roads are compared. Safe from several threads: nothing is shared. */
public final class SolidB {
    private SolidB() {}

    /**
     * Blocks lost besides those taken. {@code at}: the blocks of the building; what {@code t} has under them is firm ground. {@code take}: a box mined away or null; {@code charge}: the block of a charge of
     * {@code kg} or null; {@code g}: shaking along x, both ways, as a steady push; {@code fine}: 1, 0.5, 0.25 for every number that buys only accuracy.
     */
    public static Collection<int[]> lost(Town t, List<int[]> at, int @Nullable [] take, int @Nullable [] charge, double kg, double g, double fine) {
        Doors.Build b = new Doors.Build(fine);
        int low = at.stream().mapToInt(p -> p[1]).min().orElse(0);
        for (int[] p : at) {
            Stuff s = t.at(p[0], p[1], p[2]);
            if (s.form() == Stuff.Form.VOID) continue;
            if (low < 0) throw new UnsupportedOperationException("a building under the ground at y = 0");
            b.block(p[0], p[1], p[2], s.name(), s.form().name(), s.density(), s.thickness(), s.bend(), s.turn(), s.cover());
        }
        return b.lost(take, charge, kg, g);
    }
}
