package ua.zentix.laws.seam;

import ua.zentix.destruction.law.Cells;

/**
 * All that hangs together, as it was found before anything of ours came to it. Blocks by height, then x, then z.
 *
 * @param found the land with the building in it. What is solid there and is not listed is ground; what a guard keeps is a stuff that never breaks (form {@code FIRM}), and not listed. Counted from the building's lowest corner, so that no answer can hang on the place
 * @param now what it is made of since, if that is another thing than it was found as ({@link Struck.Becomes}); null: the same
 */
public record Building(Cells found, int[] x, int[] y, int[] z, Cells now) {
    public Building(Cells found, int[] x, int[] y, int[] z) { this(found, x, y, z, null); }
    /** As it stands. */
    public Cells is() { return now == null ? found : now; }
    public int size() { return x.length; }
}
