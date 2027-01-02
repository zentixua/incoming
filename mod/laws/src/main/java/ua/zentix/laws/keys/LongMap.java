package ua.zentix.laws.keys;

import java.util.AbstractCollection;
import java.util.Arrays;
import java.util.Collection;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;

/** Something for each of many places, gone through in the order they came. */
public final class LongMap<V> extends Table {
    private Object[] vals;

    public LongMap() {
        super(0);
        vals = new Object[keys.length];
    }

    @Override
    void room(int many) {
        vals = Arrays.copyOf(vals, many);
        Arrays.fill(vals, n, many, null);
    }

    @Override
    void move(int from, int to) {
        vals[to] = vals[from];
        vals[from] = null;
    }

    /** Null: nothing. */
    @SuppressWarnings("unchecked")
    public V get(long k) {
        int i = find(k);
        return i < 0 ? null : (V) vals[i];
    }

    /** @return what was there */
    @SuppressWarnings("unchecked")
    public V put(long k, V v) {
        int i = add(k);
        if (i < 0) {
            vals[~i] = v;
            return null;
        }
        V was = (V) vals[i];
        vals[i] = v;
        return was;
    }

    public V computeIfAbsent(long k, LongFunction<V> make) {
        V v = get(k);
        if (v == null) put(k, v = make.apply(k));
        return v;
    }

    @SuppressWarnings("unchecked")
    public V remove(long k) {
        int i = find(k);
        if (i < 0) return null;
        V was = (V) vals[i];
        vals[i] = null;
        drop(k);
        return was;
    }

    public void removeIf(LongPredicate goes) {
        for (long k : toArray()) if (goes.test(k)) remove(k);
    }

    @Override
    public void clear() {
        Arrays.fill(vals, 0, n, null);
        super.clear();
    }

    /** As it is now and as it will be; not to be changed while it is gone through. */
    public Collection<V> values() {
        return new AbstractCollection<>() {
            @Override
            public int size() {
                return LongMap.this.size();
            }

            @Override
            public Iterator<V> iterator() {
                return new Iterator<>() {
                    private int i;

                    @Override
                    public boolean hasNext() {
                        while (i < n && !is(i)) i++;
                        return i < n;
                    }

                    @Override
                    @SuppressWarnings("unchecked")
                    public V next() {
                        if (!hasNext()) throw new NoSuchElementException();
                        return (V) vals[i++];
                    }
                };
            }
        };
    }
}
