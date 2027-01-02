package ua.zentix.laws.core;

/** Land in plain arrays, each by {@code x + 16 z + 256 y}; null: nothing there. They are never written to again. */
public record Sections(int low, int[][] of) implements Ground {
    @Override public int high() { return low + of.length; }
    @Override public boolean empty(int section) { return of[section - low] == null; }
    @Override public int at(int x, int y, int z) { int[] s = of[(y >> 4) - low]; return s == null ? 0 : s[x | z << 4 | (y & 15) << 8]; }
}
