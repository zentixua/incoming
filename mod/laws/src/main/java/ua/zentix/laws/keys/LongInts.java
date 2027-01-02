package ua.zentix.laws.keys;

import java.util.Arrays;

/** A number for each of many places; -1: none. Any thread may ask once nobody changes it any more. */
public final class LongInts extends Table {
    private int[] vals;

    public LongInts() {
        this(0);
    }

    public LongInts(int likely) {
        super(likely);
        vals = new int[keys.length];
    }

    @Override
    void room(int many) {
        vals = Arrays.copyOf(vals, many);
    }

    @Override
    void move(int from, int to) {
        vals[to] = vals[from];
    }

    public int get(long k) {
        int i = find(k);
        return i < 0 ? -1 : vals[i];
    }

    public void put(long k, int v) {
        int i = add(k);
        vals[i < 0 ? ~i : i] = v;
    }

    /** What was never told of counts from 0. */
    public void addTo(long k, int v) {
        int i = add(k);
        if (i < 0) vals[~i] = v;
        else vals[i] += v;
    }

    public void remove(long k) {
        if (find(k) >= 0) drop(k);
    }

    @FunctionalInterface
    public interface Each {
        void is(long k, int v);
    }

    /** In the order they came. */
    public void each(Each of) {
        for (int i = 0; i < n; i++) if (is(i)) of.is(keys[i], vals[i]);
    }
}
