package ua.zentix.laws.keys;

import java.util.Arrays;
import java.util.function.LongPredicate;

/** A long for each of many places; what was never told of is 0. */
public final class LongLongs extends Table {
    private long[] vals;

    public LongLongs() {
        super(0);
        vals = new long[keys.length];
    }

    @Override
    void room(int many) {
        vals = Arrays.copyOf(vals, many);
    }

    @Override
    void move(int from, int to) {
        vals[to] = vals[from];
    }

    public long get(long k) {
        int i = find(k);
        return i < 0 ? 0 : vals[i];
    }

    public void put(long k, long v) {
        int i = add(k);
        vals[i < 0 ? ~i : i] = v;
    }

    public void remove(long k) {
        if (find(k) >= 0) drop(k);
    }

    /** Those go whose number is so. */
    public void removeIf(LongPredicate goes) {
        for (long k : toArray()) if (goes.test(get(k))) drop(k);
    }

    @FunctionalInterface
    public interface Any {
        boolean is(long k, long v);
    }

    public boolean any(Any of) {
        for (int i = 0; i < n; i++) if (is(i) && of.is(keys[i], vals[i])) return true;
        return false;
    }
}
