import java.util.*;

/**
 * Waiting by distance beside things that are answered as a whole. A slow event stands at 0; a building asleep, 200 long, begins 10 off; a small event stands just past its far end, 212 off. At a tick only the slow
 * event's own work decides it strikes the building, whose far end gives in the same step and comes to the small event a tick later. The order of work is by chance. One end, whatever the order?
 */
public final class Far {
    static long mix(long v) { v ^= v >>> 31; v *= 0x9E3779B97F4A7C15L; return v ^ v >>> 29; }

    static long[] run(long seed, int length, int slow) {
        Random r = new Random(seed);
        int until = 200, a = 0, b = 0, ahead = 0;
        long sa = 1, sb = 2;
        int strikes = -1;                                      // known only when the slow event has come there
        while (a < until || b < until) {
            boolean first = r.nextInt(slow) == 0;
            if (first && a < until) { sa = mix(sa + a); a++; if (strikes < 0 && a > 60 && (sa & 15) == 3) strikes = a + 1; }
            // to go to b + 1 the slow one must have come to b, or to b + 1 - d / 20 where that is less
            else if (!first && b < until && a >= Math.min(b, b + 1 - length / 20)) { sb = mix(sb + (strikes >= 0 && strikes <= b ? 77 : 0)); b++; ahead = Math.max(ahead, b - a); }
        }
        return new long[]{sb, ahead};
    }

    public static void main(String[] x) {
        for (int[] w : new int[][]{{212, 0}, {12, 1}}) {
            Map<Long, Integer> ends = new TreeMap<>();
            long ahead = 0;
            for (int k = 0; k < 2000; k++) { long[] o = run(k, w[0], 2 + k % 30); ends.merge(o[0], 1, Integer::sum); ahead = Math.max(ahead, o[1]); }
            System.out.printf("distance counted as %d (%s): 2000 orders of work, %d ends; the small event at most %d ticks ahead%n", w[0], w[1] == 0 ? "CONTROL, straight through the building" : "over open ground only", ends.size(), ahead);
        }
    }
}
