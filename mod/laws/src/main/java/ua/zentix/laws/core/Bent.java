package ua.zentix.laws.core;

/**
 * A block that was pressed and holds, as the law saw it: for who shows it and keeps it. The engine keeps nothing of it and, as a {@link Note}, it stands in no record; who wants it to count later says so with what comes then.
 *
 * @param tick  when what pressed it was over
 * @param share of all it can bend before it is lost, 0 to 1
 */
public record Bent(long deed, long at, long tick, double share) {}
