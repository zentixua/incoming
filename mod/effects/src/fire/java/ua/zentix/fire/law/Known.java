package ua.zentix.fire.law;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/** What a step has read of its {@link Place}: flames that stand together ask for the same blocks a hundred times, and a block of the world is dear to read. */
final class Known implements Place {
    private static final Stuff[] STUFFS = Stuff.values();
    private static final byte UNREAD = 0, NOT_READY = 1, FIRST = 2;

    private final Place place;
    /** By cube of 16. */
    private final Long2ObjectOpenHashMap<byte[]> cubes = new Long2ObjectOpenHashMap<>();
    private final List<byte[]> spare = new ArrayList<>();
    private long lastKey;
    private byte @Nullable [] last;

    Known(Place place) {
        this.place = place;
    }

    /** All is to be read anew. Room is kept for as much as was read last. */
    void forget() {
        spare.clear();
        for (byte[] cube : cubes.values()) {
            Arrays.fill(cube, UNREAD);
            spare.add(cube);
        }
        cubes.clear();
        last = null;
    }

    @Override
    public @Nullable Stuff at(int x, int y, int z) {
        long key = Place.key(x >> 4, y >> 4, z >> 4);
        byte[] cube = last;
        if (cube == null || key != lastKey) {
            cube = cubes.get(key);
            if (cube == null) cubes.put(key, cube = spare.isEmpty() ? new byte[4096] : spare.removeLast());
            last = cube;
            lastKey = key;
        }
        int i = (y & 15) << 8 | (z & 15) << 4 | x & 15;
        byte b = cube[i];
        if (b == UNREAD) {
            Stuff s = place.at(x, y, z);
            cube[i] = b = s == null ? NOT_READY : (byte) (FIRST + s.ordinal());
        }
        return b == NOT_READY ? null : STUFFS[b - FIRST];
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
