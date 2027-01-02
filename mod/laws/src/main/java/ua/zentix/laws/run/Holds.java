package ua.zentix.laws.run;

import ua.zentix.laws.core.At;

import java.util.Arrays;
import java.util.Map;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;

/**
 * Until when each block of a building has a way to the ground at all, through blocks that have not gone by then. The law says of each what presses it out and when, and what bears too little; between two of its moments, and for what is pressed out late, its
 * last neighbour may have gone long before. Nothing waits in the air for its own moment: it goes with its last hold. No strength is asked here.
 */
final class Holds {
    private Holds() {}
    /** It never loses it; it never had one, or is gone already. */
    static final long EVER = Long.MAX_VALUE, NONE = -1;
    private static final int[][] D = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}, {1, 1, 0}, {1, -1, 0}, {1, 0, 1}, {1, 0, -1}, {0, 1, 1}, {0, 1, -1}};

    /**
     * @param goes   by block: the tick in which it goes, {@link #EVER}: it stays
     * @param ground whether land bears it, or it is never to go
     * @param loose  a fence, a lantern: it hangs on faces alone, and is no neighbour to two that touch along an edge
     * @return by block the tick in which its last way goes; {@link #NONE} for what had none even with every block in its place
     */
    static long[] until(long[] at, Map<Long, Integer> index, long[] goes, IntPredicate ground, IntPredicate loose) {
        int n = at.length;
        long[] until = new long[n];
        int[] up = IntStream.range(0, n).toArray(), first = up.clone(), last = up.clone(), next = new int[n];
        Arrays.fill(next, -1);
        Arrays.fill(until, NONE);
        boolean[] in = new boolean[n], held = new boolean[n];
        // those that stay longest first: what has joined the ground by then has a way for as long as the one that joined it stays
        int[] order = IntStream.range(0, n).boxed().sorted((a, b) -> goes[a] != goes[b] ? Long.compare(goes[b], goes[a]) : Integer.compare(a, b)).mapToInt(i -> i).toArray();
        for (int i : order) {
            in[i] = true;
            if (ground.test(i)) { held[i] = true; until[i] = goes[i]; }
            int x = At.x(at[i]), y = At.y(at[i]), z = At.z(at[i]);
            for (int[] d : D) for (int s = -1; s <= 1; s += 2) {
                Integer j = index.get(At.of(x + s * d[0], y + s * d[1], z + s * d[2]));
                if (j == null || !in[j] || d[0] * d[0] + d[1] * d[1] + d[2] * d[2] > 1 && (loose.test(i) || loose.test(j) || shares(index, loose, x, y, z, s * d[0], s * d[1], s * d[2]))) continue;
                int a = root(up, i), b = root(up, j);
                if (a == b) continue;
                if (held[a] != held[b]) for (int k = first[held[a] ? b : a]; k >= 0; k = next[k]) until[k] = goes[i];
                up[b] = a;
                next[last[a]] = first[b];
                last[a] = last[b];
                held[a] |= held[b];
            }
        }
        return until;
    }

    /** Two that touch along an edge hold each other only where no block stood beside both: as the law has it. */
    private static boolean shares(Map<Long, Integer> index, IntPredicate loose, int x, int y, int z, int dx, int dy, int dz) {
        return dx != 0 && body(index, loose, At.of(x + dx, y, z)) || dy != 0 && body(index, loose, At.of(x, y + dy, z)) || dz != 0 && body(index, loose, At.of(x, y, z + dz));
    }

    private static boolean body(Map<Long, Integer> index, IntPredicate loose, long at) {
        Integer i = index.get(at);
        return i != null && !loose.test(i);
    }

    private static int root(int[] up, int i) {
        while (up[i] != i) i = up[i] = up[up[i]];
        return i;
    }
}
