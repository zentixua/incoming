package ua.zentix.blast.law;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A number for each of the places that have one, by {@link Room#key}. They lie together and are asked for by neighbours, so by cubes of eight, which are kept for the next blast. */
final class Numbers {
    static final int NONE = -1;
    /** Cubes kept, a megabyte. */
    private static final int KEPT = 512;
    private static final long INSIDE = Room.key(7, 7, 7);

    private Long2ObjectOpenHashMap<int[]> cubes = new Long2ObjectOpenHashMap<>();
    private final List<int[]> spare = new ArrayList<>();
    /** The cube asked last, none to begin with, and what it holds; null: nothing. */
    private long last = 1;
    private int[] at;

    void clear() {
        for (int[] c : cubes.values()) {
            if (spare.size() >= KEPT) break;
            Arrays.fill(c, NONE);
            spare.add(c);
        }
        if (cubes.size() > KEPT) cubes = new Long2ObjectOpenHashMap<>();
        else cubes.clear();
        at = null;
        last = 1;
    }

    void free() {
        clear();
        spare.clear();
        cubes = new Long2ObjectOpenHashMap<>();
    }

    int get(long place) {
        long cube = place & ~INSIDE;
        if (cube != last) {
            at = cubes.get(cube);
            last = cube;
        }
        return at == null ? NONE : at[index(place)];
    }

    void put(long place, int number) {
        if (get(place) == NONE && at == null) {
            if (spare.isEmpty()) Arrays.fill(at = new int[512], NONE);
            else at = spare.removeLast();
            cubes.put(last, at);
        }
        at[index(place)] = number;
    }

    private static int index(long place) {
        return (int) (place >> 38 & 7) << 6 | (int) (place >> 12 & 7) << 3 | (int) place & 7;
    }
}
