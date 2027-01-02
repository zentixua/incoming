package ua.zentix.laws.run;

import ua.zentix.laws.core.Places;

import java.util.Arrays;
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

    /**
     * @param goes   by block: the tick in which it goes, {@link #EVER}: it stays
     * @param ground whether land bears it, or it is never to go
     * @param loose  a fence, a lantern: it hangs on faces alone, and is no neighbour to two that touch along an edge
     * @return by block the tick in which its last way goes; {@link #NONE} for what had none even with every block in its place
     */
    static long[] until(Places at, long[] goes, IntPredicate ground, IntPredicate loose) {
        int n = at.size(), many = 0;
        int[] beside = at.beside();
        long[] until = new long[n];
        int[] up = new int[n], last = new int[n], next = new int[n], order = new int[n];
        for (int i = 0; i < n; i++) { up[i] = last[i] = i; if (goes[i] == EVER) order[many++] = i; }
        int[] first = up.clone();
        Arrays.fill(next, -1);
        Arrays.fill(until, NONE);
        boolean[] in = new boolean[n], held = new boolean[n], hangs = new boolean[n];
        for (int i = 0; i < n; i++) hangs[i] = loose.test(i);
        // those that stay longest first: what has joined the ground by then has a way for as long as the one that joined it stays
        int[] others = IntStream.range(0, n).filter(i -> goes[i] != EVER).boxed().sorted((a, b) -> goes[a] != goes[b] ? Long.compare(goes[b], goes[a]) : Integer.compare(a, b)).mapToInt(i -> i).toArray();
        System.arraycopy(others, 0, order, many, others.length);
        for (int i : order) {
            in[i] = true;
            if (ground.test(i)) { held[i] = true; until[i] = goes[i]; }
            for (int o = 0; o < 18; o++) {
                int j = beside[18 * i + o];
                if (j < 0 || !in[j] || EDGE[o] && (hangs[i] || hangs[j] || shares(beside, hangs, i, o))) continue;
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

    /** Of the eighteen ways of {@link Places#beside}: which lead along an edge, and the two blocks that stand beside both ends of it. */
    private static final boolean[] EDGE = new boolean[18];
    private static final int[][] BOTH = new int[18][];
    static {
        for (int o = 0; o < 18; o++) {
            int[] d = Places.way(o);
            EDGE[o] = d[0] * d[0] + d[1] * d[1] + d[2] * d[2] > 1;
            int[] l = new int[2];
            int m = 0;
            for (int p = 0; p < 18 && EDGE[o]; p++) { int[] e = Places.way(p); if (e[0] * e[0] + e[1] * e[1] + e[2] * e[2] == 1 && e[0] * d[0] + e[1] * d[1] + e[2] * d[2] == 1) l[m++] = p; }
            BOTH[o] = l;
        }
    }
    /** Two that touch along an edge hold each other only where no block stood beside both: as the law has it. */
    private static boolean shares(int[] beside, boolean[] hangs, int i, int o) { for (int p : BOTH[o]) { int k = beside[18 * i + p]; if (k >= 0 && !hangs[k]) return true; } return false; }

    private static int root(int[] up, int i) {
        while (up[i] != i) i = up[i] = up[up[i]];
        return i;
    }
}
