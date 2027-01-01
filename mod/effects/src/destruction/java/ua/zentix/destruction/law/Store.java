package ua.zentix.destruction.law;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The arrays of looks that are over, for those to come. A look at a large building is tens of megabytes that live for seconds: too long for the memory of young things, where they would cost nothing, and in
 * that of old ones they lie dead until the collector has gone through all of it. A fall makes dozens of looks, a raid hundreds, and they filled the memory faster than that. Each is given back once, by
 * whoever had it and points at it no more ({@link Frame#leave}), and taken as good as new: all 0. It may be longer than asked for: how many are in use is for the owner to know.
 */
public final class Store {
    /** Of all falls. */
    public static final Store KEPT = new Store(Runtime.getRuntime().maxMemory() / 32);
    /** Everything is made anew. */
    static final Store NONE = new Store(0);
    /** Bytes under which the memory of young things does well enough. */
    private static final int SMALL = 1 << 15;

    private final long most;
    /** The longest unused first. */
    private final List<Object> free = new ArrayList<>();
    private long bytes;

    Store(long most) {
        this.most = most;
    }

    int[] ints(int size) {
        int[] is = (int[]) take(int[].class, size, 4L * size);
        if (is == null) return new int[size];
        Arrays.fill(is, 0, size, 0);
        return is;
    }

    double[] doubles(int size) {
        double[] is = (double[]) take(double[].class, size, 8L * size);
        if (is == null) return new double[size];
        Arrays.fill(is, 0, size, 0);
        return is;
    }

    float[] floats(int size) {
        float[] is = (float[]) take(float[].class, size, 4L * size);
        if (is == null) return new float[size];
        Arrays.fill(is, 0, size, 0);
        return is;
    }

    long[] longs(int size) {
        long[] is = (long[]) take(long[].class, size, 8L * size);
        if (is == null) return new long[size];
        Arrays.fill(is, 0, size, 0);
        return is;
    }

    byte[] bytes(int size) {
        byte[] is = (byte[]) take(byte[].class, size, size);
        if (is == null) return new byte[size];
        Arrays.fill(is, 0, size, (byte) 0);
        return is;
    }

    boolean[] marks(int size) {
        boolean[] is = (boolean[]) take(boolean[].class, size, size);
        if (is == null) return new boolean[size];
        Arrays.fill(is, 0, size, false);
        return is;
    }

    /** The shortest that will do, and no more than a quarter longer. */
    private Object take(Class<?> of, int size, long bytes) {
        return bytes < SMALL || most == 0 ? null : find(of, size);
    }

    private synchronized Object find(Class<?> of, int size) {
        int best = -1, least = size + size / 4 + 1;
        for (int i = free.size() - 1; i >= 0; i--) {
            Object o = free.get(i);
            if (o.getClass() != of) continue;
            int length = length(o);
            if (length >= size && length < least) {
                best = i;
                least = length;
            }
        }
        if (best < 0) return null;
        Object is = free.remove(best);
        bytes -= weight(is);
        return is;
    }

    /** Nobody uses these any more; null: there was none. */
    synchronized void back(Object... arrays) {
        if (most == 0) return;
        for (Object o : arrays) if (o != null && weight(o) >= SMALL) {
            free.add(o);
            bytes += weight(o);
        }
        int old = 0;
        while (bytes > most) bytes -= weight(free.get(old++));
        free.subList(0, old).clear();
    }

    /** No fall is left that will ask. */
    public synchronized void clear() {
        free.clear();
        bytes = 0;
    }

    private static int length(Object o) {
        return java.lang.reflect.Array.getLength(o);
    }

    private static long weight(Object o) {
        return (long) length(o) * (o instanceof double[] || o instanceof long[] ? 8 : o instanceof int[] || o instanceof float[] ? 4 : 1);
    }
}
