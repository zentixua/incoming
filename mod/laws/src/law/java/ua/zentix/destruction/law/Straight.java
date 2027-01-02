package ua.zentix.destruction.law;

import ua.zentix.laws.front.OneFront;
import ua.zentix.base.api.Shock;

import java.util.*;

/**
 * Where the gas of a charge is when it begins to go as air does. What a charge throws out flies straight, far faster than sound, until it has swept up as much air as it weighs itself, 0.58 m for the cube root of its kilograms; each direction carries
 * its share, and what stands in its way holds it there. So the nearer a charge lies to an opening the more goes in by it, as much as that opening fills of its sight, and none is lost by waiting. All of it in the charge's own block instead left it by six
 * equal faces, and before a wall it was gone into the open before a pane had moved.
 * <p>What lies in the way and is out of it before that flight is over holds nothing: the push of the front throws a pane two centimetres in a hundred-thousandth of a second, a wall of brick before a small charge not by far. One rule for every
 * stuff, by its own weight and by how far it has to move ({@link Stuff#opens}).
 * <p>Whole numbers along lines that lie alike in all three ways: the same turned and mirrored.
 */
final class Straight {
    /** Lines to each side of a cube round the charge, along one edge of it; even, so that none runs along a block's edge. */
    private static final int LINES = 24;
    private static final double WHOLE = 1e12;
    /** What of it comes to rest in each block, by its place from the charge, in the order of height, x, z: whole numbers, {@link #all} together. */
    final int[][] at;
    final double[] share;
    /** What it has thrown out of its way, by place from the charge, and when that was out of the way, s. */
    final Map<List<Integer>, Double> out = new HashMap<>();

    /** What may be thrown out of the way at a place from the charge; null: nothing there can be. */
    interface Gives { Stuff at(int x, int y, int z); }

    static double far(double kg) { return Math.cbrt(3 * kg / (4 * Math.PI * Air.RHO0)); }

    Straight(double kg, Gas.Land solid, Gives gives) { this(kg, NONE, solid, gives); }
    static final int[] NONE = new int[3];
    /** kg/m3 of a cast charge. */
    private static final double CAST = 1630;
    /** Where in its block the middle of a charge can lie: it is a ball, and no nearer to what stands beside its block than its own radius. As a point against a wall it would only brush all of the wall but the one block it touches. */
    static int[] lies(int[] in, double kg, Gas.Land solid) {
        int most = Math.max(0, (int) Math.floor((.5 - Math.cbrt(3 * kg / (4 * Math.PI * CAST))) * FINE));
        int[] r = in.clone();
        for (int q = 0; q < 3; q++) {
            int way = Integer.signum(in[q]);
            if (Math.abs(in[q]) > most && solid.solid(q == 0 ? way : 0, q == 1 ? way : 0, q == 2 ? way : 0)) r[q] = way * most;
        }
        return r;
    }
    /** Parts of a block its place is told in. */
    static final int FINE = 16;
    /** The same of a place along one way; on the border itself it would be in two blocks. */
    static int part(double v) { v += 1e-7; int most = FINE / 2 - 1; return Math.clamp(Math.round((v - Math.floor(v) - .5) * FINE), -most, most); }
    /** {@code in}: where in its block the charge lies, sixteenths of it from the middle. */
    Straight(double kg, int[] in, Gas.Land solid, Gives gives) {
        double far = far(kg), flight = 0;
        OneFront.Wave w = OneFront.Wave.tnt(kg);
        for (double x = .05; x < far; x += .1) flight += .1 / Shock.front(w.peak(x));
        Map<List<Integer>, long[]> to = new TreeMap<>(Comparator.<List<Integer>>comparingInt(p -> p.get(1)).thenComparingInt(p -> p.get(0)).thenComparingInt(p -> p.get(2)));
        long all = 0;
        for (int k = 0; k < 3; k++) for (int s = -1; s <= 1; s += 2) for (int a = 1 - LINES; a < LINES; a += 2) for (int b = 1 - LINES; b < LINES; b += 2) {
            int[] d = {k == 0 ? s * LINES : a, k == 1 ? s * LINES : k == 0 ? a : b, k == 2 ? s * LINES : b};
            double l = Math.sqrt((double) LINES * LINES + a * a + b * b), of = WHOLE / (l * l * l), gone = 0;
            int[] is = {0, 0, 0}, n = {0, 0, 0}, to16 = new int[3];
            while (true) {
                // the nearest border of the block, compared in whole numbers of sixteenths; two at once only where two ways are alike
                for (int q = 0; q < 3; q++) to16[q] = 16 * n[q] + 8 - Integer.signum(d[q]) * in[q];
                int first = 0;
                for (int q = 1; q < 3; q++) if ((long) to16[q] * Math.abs(d[first]) < (long) to16[first] * Math.abs(d[q])) first = q;
                double r = to16[first] * l / (16. * Math.abs(d[first]));
                boolean ends = r >= far;
                int[] next = is.clone();
                int ways = 0;
                if (!ends) {
                    for (int q = 0; q < 3; q++) if ((long) to16[q] * Math.abs(d[first]) == (long) to16[first] * Math.abs(d[q])) { ways |= 1 << q; next[q] += Integer.signum(d[q]); }
                    ends = !free(next, r, kg, flight, solid, gives);
                    // past an edge: one of the two beside it has to be open
                    if (!ends && Integer.bitCount(ways) > 1) {
                        boolean any = false;
                        for (int q = 0; q < 3; q++) if ((ways >> q & 1) != 0) { int[] by = is.clone(); by[q] = next[q]; any |= free(by, r, kg, flight, solid, gives); }
                        ends = !any;
                    }
                }
                double till = ends ? 1 : r * r * r / (far * far * far);
                long part = (long) Math.rint(of * (till - gone));
                gone = till;
                all += part;
                to.computeIfAbsent(List.of(is[0], is[1], is[2]), p -> new long[1])[0] += part;
                if (ends) break;
                for (int q = 0; q < 3; q++) if ((ways >> q & 1) != 0) n[q]++;
                is = next;
            }
        }
        at = new int[to.size()][];
        share = new double[at.length];
        int i = 0;
        for (var e : to.entrySet()) { at[i] = e.getKey().stream().mapToInt(v -> v).toArray(); share[i++] = (double) e.getValue()[0] / all; }
    }

    private boolean free(int[] p, double r, double kg, double flight, Gas.Land solid, Gives gives) {
        if (!solid.solid(p[0], p[1], p[2])) return true;
        List<Integer> key = List.of(p[0], p[1], p[2]);
        if (out.containsKey(key)) return true;
        Stuff s = gives == null ? null : gives.at(p[0], p[1], p[2]);
        if (s == null || s.form() == Stuff.Form.FIRM) return false;
        // by its own middle and not by where a line comes to it, or the first line would decide
        double to = Math.max(.5, Math.sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]) - .5), late = s.opens() * s.mass() / Blown.push(to, kg, 1, 0, 1);
        if (late > flight) return false;
        out.put(key, late);
        return true;
    }
}
