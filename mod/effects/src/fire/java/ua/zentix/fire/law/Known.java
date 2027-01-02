package ua.zentix.fire.law;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * What a fire has read of its {@link Place}: flames that stand together ask for the same blocks a hundred times, step after step, and a block of the world is dear to
 * read. It holds until somebody tells that a block became another.
 */
final class Known implements Place {
    private static final Stuff[] STUFFS = Stuff.values();
    private static final byte UNREAD = 0, FIRST = 1;

    private final Place place;
    /** By cube of 16. */
    private final Long2ObjectOpenHashMap<byte[]> cubes = new Long2ObjectOpenHashMap<>();
    private final List<byte[]> spare = new ArrayList<>();
    /** The heights that were ever read, in cubes. */
    private int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
    private long lastKey;
    private byte @Nullable [] last;

    Known(Place place) {
        this.place = place;
    }

    void clear() {
        cubes.clear();
        spare.clear();
        last = null;
    }

    boolean isEmpty() {
        return cubes.isEmpty();
    }

    /** Lets go of what is due in this step, a little each time: a mod may write past the world. */
    void age(long step) {
        last = null;
        cubes.long2ObjectEntrySet().removeIf(e -> {
            long key = e.getLongKey();
            if (!Changes.due(step, key)) return false;
            place.anew(Place.x(key) << 4, Place.y(key) << 4, Place.z(key) << 4);
            return forget(e.getValue());
        });
    }

    /** The chunk is another, or its neighbours are. */
    void forget(int chunkX, int chunkZ) {
        last = null;
        for (int y = low; y <= high; y++) {
            byte[] cube = cubes.remove(Place.key(chunkX, y, chunkZ));
            if (cube != null) forget(cube);
        }
    }

    private boolean forget(byte[] cube) {
        Arrays.fill(cube, UNREAD);
        // some for the next: more are not needed at once
        if (spare.size() < 64) spare.add(cube);
        return true;
    }

    /** What stands there became another; null: it has to be asked for. */
    void set(int x, int y, int z, @Nullable Stuff s) {
        byte[] cube = cube(x, y, z);
        if (cube != null) cube[in(x, y, z)] = s == null ? UNREAD : (byte) (FIRST + s.ordinal());
    }

    private byte @Nullable [] cube(int x, int y, int z) {
        long key = Place.key(x >> 4, y >> 4, z >> 4);
        if (last == null || key != lastKey) {
            last = cubes.get(key);
            lastKey = key;
        }
        return last;
    }

    private static int in(int x, int y, int z) {
        return (y & 15) << 8 | (z & 15) << 4 | x & 15;
    }

    @Override
    public @Nullable Stuff at(int x, int y, int z) {
        byte[] cube = cube(x, y, z);
        int i = in(x, y, z);
        if (cube != null && cube[i] != UNREAD) return STUFFS[cube[i] - FIRST];
        Stuff s = place.at(x, y, z);
        // not in memory now: that may change without a word
        if (s == null) return null;
        if (cube == null) {
            cubes.put(lastKey, last = cube = spare.isEmpty() ? new byte[4096] : spare.removeLast());
            low = Math.min(low, y >> 4);
            high = Math.max(high, y >> 4);
        }
        cube[i] = (byte) (FIRST + s.ordinal());
        return s;
    }

    @Override
    public boolean ready(int x, int z) {
        return place.ready(x, z);
    }

    @Override
    public int top(int x, int z) {
        return place.top(x, z);
    }

    @Override
    public boolean rains(int x, int y, int z) {
        return place.rains(x, y, z);
    }

    @Override
    public double damp(int x, int y, int z, double common) {
        return place.damp(x, y, z, common);
    }
}
