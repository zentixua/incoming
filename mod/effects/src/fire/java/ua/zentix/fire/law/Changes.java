package ua.zentix.fire.law;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.util.List;

/** In which step blocks of a cube of four last became others: what was read of cubes that have not changed since need not be read again. */
final class Changes {
    /** Steps after which a thing is read again though nobody told of a change: a mod may write past the world. */
    private static final int AGE = 60;

    private final Long2LongOpenHashMap steps = new Long2LongOpenHashMap();
    /** The same of whole chunks. */
    private final Long2LongOpenHashMap chunks = new Long2LongOpenHashMap();
    /** Counts the steps, from 1 on. */
    private long step = 1;

    long step() {
        return step;
    }

    /** All that is read from now on is read anew. */
    void next() {
        step++;
        // older ones forbid nothing that would still be kept
        if ((step & 63) == 0) for (var all : List.of(steps, chunks)) all.values().removeIf(s -> step - s > AGE + 32);
    }

    private static long spread(long own) {
        return own * 0x9E3779B97F4A7C15L >>> 59;
    }

    /** Whether a thing is to be let go of in this step because of its age; {@code own} as in {@link #holds}. */
    static boolean due(long step, long own) {
        return (step + spread(own * 31)) % AGE == 0;
    }

    void at(int x, int y, int z) {
        steps.put(Place.key(x >> 2, y >> 2, z >> 2), step);
    }

    void chunk(int x, int z) {
        chunks.put(Place.key(x, 0, z), step);
    }

    void clear() {
        steps.clear();
        chunks.clear();
    }

    /**
     * Whether what was read in the step {@code read} still stands there, between these corners. A change of that very step may have come before or after.
     *
     * @param own any number that is the same for one thing, so that not all are read again at once
     */
    boolean holds(long read, long own, int x0, int y0, int z0, int x1, int y1, int z1) {
        if (step - read > AGE + spread(own)) return false;
        for (int x = x0 >> 4; x <= x1 >> 4 && !chunks.isEmpty(); x++) for (int z = z0 >> 4; z <= z1 >> 4; z++) if (chunks.get(Place.key(x, 0, z)) >= read) return false;
        if (steps.isEmpty()) return true;
        // under a high roof there are more cubes than changes
        if (steps.size() < (long) ((x1 >> 2) - (x0 >> 2) + 1) * ((y1 >> 2) - (y0 >> 2) + 1) * ((z1 >> 2) - (z0 >> 2) + 1)) {
            for (var s : steps.long2LongEntrySet()) {
                long at = s.getLongKey();
                int x = Place.x(at), y = Place.y(at), z = Place.z(at);
                if (s.getLongValue() >= read && x >= x0 >> 2 && x <= x1 >> 2 && y >= y0 >> 2 && y <= y1 >> 2 && z >= z0 >> 2 && z <= z1 >> 2) return false;
            }
            return true;
        }
        for (int x = x0 >> 2; x <= x1 >> 2; x++) {
            for (int z = z0 >> 2; z <= z1 >> 2; z++) for (int y = y0 >> 2; y <= y1 >> 2; y++) if (steps.get(Place.key(x, y, z)) >= read) return false;
        }
        return true;
    }
}
