package ua.zentix.laws.keys;

import java.util.Arrays;

/** An amount for each of many places; what was never told of is 0. */
public final class LongDoubles extends Table {
    private double[] vals;

    public LongDoubles() {
        super(0);
        vals = new double[keys.length];
    }

    @Override
    void room(int many) {
        vals = Arrays.copyOf(vals, many);
    }

    @Override
    void move(int from, int to) {
        vals[to] = vals[from];
    }

    public double get(long k) {
        return get(k, 0);
    }

    public double get(long k, double none) {
        int i = find(k);
        return i < 0 ? none : vals[i];
    }

    public void put(long k, double v) {
        int i = add(k);
        vals[i < 0 ? ~i : i] = v;
    }

    public void addTo(long k, double v) {
        int i = add(k);
        if (i < 0) vals[~i] = v;
        else vals[i] += v;
    }

    /** The smaller of the two stays. */
    public void least(long k, double v) {
        int i = add(k);
        if (i < 0) vals[~i] = v;
        else vals[i] = Math.min(vals[i], v);
    }

    public void remove(long k) {
        if (find(k) >= 0) drop(k);
    }

    /** All become so many times as much; what falls below the least goes. */
    public void fade(double by, double least) {
        for (int i = 0; i < n; i++) vals[i] *= by;
        for (long k : toArray()) if (get(k) < least) drop(k);
    }
}
