package ua.zentix.fire.law;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

/** Something for each of very many places that lie together, by cubes of 16: neighbours are asked for in turn, and it never stops to grow as a whole. */
final class Cubes<T> {
    private static final class Cube {
        final Object[] at = new Object[4096];
        int many;
    }

    private final Long2ObjectOpenHashMap<Cube> cubes = new Long2ObjectOpenHashMap<>();
    private long lastKey;
    private @Nullable Cube last;

    private @Nullable Cube cube(long place) {
        // the numbers of a place without the last four bits of each
        long key = place & ~(15L << 38 | 15L << 12 | 15);
        if (last == null || key != lastKey) {
            last = cubes.get(key);
            lastKey = key;
        }
        return last;
    }

    private static int in(long place) {
        return (int) (place & 15) << 8 | (int) (place >> 12 & 15) << 4 | (int) (place >> 38 & 15);
    }

    @SuppressWarnings("unchecked")
    @Nullable T get(long place) {
        Cube c = cube(place);
        return c == null ? null : (T) c.at[in(place)];
    }

    /** @return what was there */
    @SuppressWarnings("unchecked")
    @Nullable T put(long place, T it) {
        Cube c = cube(place);
        if (c == null) cubes.put(lastKey, c = last = new Cube());
        Object was = c.at[in(place)];
        if (was == null) c.many++;
        c.at[in(place)] = it;
        return (T) was;
    }

    /** Takes it away if it is there. */
    void remove(long place, T it) {
        Cube c = cube(place);
        if (c == null || c.at[in(place)] != it) return;
        c.at[in(place)] = null;
        if (--c.many > 0) return;
        cubes.remove(lastKey);
        last = null;
    }

    void clear() {
        cubes.clear();
        last = null;
    }
}
