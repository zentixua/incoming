package ua.zentix.destruction.law;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Function;

/**
 * Buildings as they were found, with all that {@link Stand} has worked out about them: that what stands is seen to stand is four fifths of a question and the same for each piece that hits the house. Of a mansion it took 70 % of all threads for a minute
 * and a half after one TNT. Each is for one who asks at a time, and is taken again only if every block that was looked at for it is still the same. It may be lost at any moment: it saves time and changes no answer.
 */
final class Stood {
    /** Blocks of all that are kept together: some 0.6 KB each, 50 MB. */
    private static final int MOST = 80_000;

    /** @param other for questions in which its blocks have become something else ({@link Stand#becomes}): that is written into what all its copies share, so these have one of their own, which is put right after each */
    private record Kept(Seen seen, Stand as, boolean other) {}
    /** The one used last at the end. */
    private final ArrayDeque<Kept> all = new ArrayDeque<>();
    private int blocks;

    /** What is asked gets the building whole, as {@code new Stand(found, x, y, z)} would be. */
    <T> T ask(Cells found, int[] x, int[] y, int[] z, boolean other, Function<Stand, T> question) {
        Kept k = take(x, y, z, other);
        if (k != null && !k.seen.holds(found)) k = null;
        if (k == null) {
            Seen s = new Seen(found);
            k = new Kept(s, new Stand(s, x.clone(), y.clone(), z.clone()), other);
            // what it bore as it was found is worked out before anything else is written there
            if (other) k.as.becomes(s);
        }
        // whoever fails leaves it half worked: then it is gone
        T said = question.apply(new Stand(k.as));
        if (other) k.as.becomes(k.seen);
        k.seen.of = null;
        put(k);
        return said;
    }

    private synchronized Kept take(int[] x, int[] y, int[] z, boolean other) {
        for (Iterator<Kept> i = all.descendingIterator(); i.hasNext(); ) {
            Kept k = i.next();
            if (k.other != other || k.as.n != x.length || !Arrays.equals(k.as.x, x) || !Arrays.equals(k.as.y, y) || !Arrays.equals(k.as.z, z)) continue;
            i.remove();
            blocks -= k.as.n;
            return k;
        }
        return null;
    }

    private synchronized void put(Kept k) {
        all.addLast(k);
        blocks += k.as.n;
        while (blocks > MOST) blocks -= all.removeFirst().as.n;
    }

    /** The land as it was looked at, by cubes of sixteen. */
    private static final class Seen implements Cells {
        private static final class Cube { final Stuff[] is = new Stuff[4096]; double[] bent; }
        private final Map<Long, Cube> cubes = new HashMap<>();
        private Cells of;
        private Cube near;
        private long nearAt = Long.MIN_VALUE;
        Seen(Cells of) { this.of = of; }

        private Cube cube(int x, int y, int z) {
            long c = (long) (x >> 4 & 0x1FFFFF) << 42 | (long) (y >> 4 & 0x1FFFFF) << 21 | z >> 4 & 0x1FFFFF;
            if (c != nearAt) { near = cubes.computeIfAbsent(c, k -> new Cube()); nearAt = c; }
            return near;
        }
        private static int in(int x, int y, int z) { return (y & 15) << 8 | (x & 15) << 4 | z & 15; }
        @Override public Stuff at(int x, int y, int z) {
            Cube c = cube(x, y, z);
            int i = in(x, y, z);
            Stuff v = c.is[i];
            return v != null ? v : (c.is[i] = of.at(x, y, z));
        }
        @Override public double strain(int x, int y, int z) {
            Cube c = cube(x, y, z);
            int i = in(x, y, z);
            if (c.bent == null) { c.bent = new double[4096]; Arrays.fill(c.bent, -1); }
            return c.bent[i] >= 0 ? c.bent[i] : (c.bent[i] = of.strain(x, y, z));
        }
        private static int part(long c, int shift) { return (int) (c >> shift << 43 >> 43) << 4; }
        /** All of it is looked at anew, so whoever notes what an answer hangs on hears of it. */
        boolean holds(Cells now) {
            for (var e : cubes.entrySet()) {
                int x = part(e.getKey(), 42), y = part(e.getKey(), 21), z = part(e.getKey(), 0);
                Cube c = e.getValue();
                for (int i = 0; i < 4096; i++) {
                    int p = x | i >> 4 & 15, q = y | i >> 8, r = z | i & 15;
                    if (c.is[i] != null) { Stuff v = now.at(p, q, r); if (v != c.is[i] && !v.equals(c.is[i])) return false; }
                    if (c.bent != null && c.bent[i] >= 0 && now.strain(p, q, r) != c.bent[i]) return false;
                }
            }
            of = now;
            return true;
        }
    }
}
