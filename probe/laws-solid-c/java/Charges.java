package ua.zentix.destruction.law;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.*;

/**
 * Charges over the whole range at many places in and round many buildings: does more of it ever do clearly less, how much does a hundredth more change, and is there a house that goes all or not at all.
 * Steps of a tenth from 1 to 19 kg, and a hundredth over each.
 */
final class Charges {
    static final Map<String, Town> OF = new LinkedHashMap<>();
    static {
        Stuff b = Stuffs.BOARDS, k = Stuffs.BRICK, m = Stuffs.MASONRY;
        OF.put("cabin wood", Cases.cabin(b, b, 9, 7));
        OF.put("cabin brick", Cases.cabin(k, Stuffs.CONCRETE, 9, 7));
        OF.put("hall stone", Cases.cabin(m, b, 15, 15));
        OF.put("hall wood", Cases.cabin(b, b, 15, 15));
        OF.put("two storeys wood", Cases.wood());
        OF.put("two storeys brick", Cases.brick());
        OF.put("two storeys stone", Cases.stone());
        OF.put("five on posts", Cases.posts());
        OF.put("tower", Buildings.tower());
        OF.put("barn", Cases.barn());
        OF.put("cottage", Cases.village(0));
        OF.put("stone house", Cases.village(1));
        OF.put("flat-roofed", Cases.village(2));
        OF.put("panels", Cases.panels());
        OF.put("bridge", Buildings.bridge());
        OF.put("stair", Cases.stair(16));
        OF.put("plate on a post", Cases.plate());
    }

    static List<int[]> places(Town t, int[][] at, int many, long seed) {
        Random r = new Random(seed);
        List<int[]> l = new ArrayList<>();
        while (l.size() < many) {
            int i = r.nextInt(at[0].length), x = at[0][i] + r.nextInt(7) - 3, y = Math.max(0, at[1][i] + r.nextInt(3) - 1), z = at[2][i] + r.nextInt(7) - 3;
            if (t.at(x, y, z).form() == Stuff.Form.VOID) l.add(new int[]{x, y, z});
        }
        return l;
    }

    public static void main(String[] a) {
        int many = a.length > 0 ? Integer.parseInt(a[0]) : 24;
        long seed = a.length > 1 ? Long.parseLong(a[1]) : 11;
        double[] kg = IntStream.range(0, 32).mapToDouble(k -> Math.pow(1.1, k)).toArray();
        System.out.println("building, blocks | lost in the mean at 1, 2, 5, 10, 19 kg, % | places where more does less by over 2 %, the worst drop % | a hundredth more: mean, nine in ten under, most % | greatest jump for a tenth more %");
        String only = a.length > 2 ? a[2] : "";
        OF.entrySet().parallelStream().filter(o -> o.getKey().matches(only.isEmpty() ? ".*" : only)).map(o -> {
            Town t = o.getValue();
            int[][] at = Run.blocks(t);
            int n = at[0].length, less = 0;
            double drop = 0, jump = 0;
            double[] mean = new double[kg.length];
            List<Double> hair = new ArrayList<>();
            String where = "";
            for (int[] p : places(t, at, many, seed)) {
                double top = 0, worst = 0;
                int was = -1;
                for (int k = 0; k < kg.length; k++) {
                    Set<Long> l = Run.of(t, at, new Cases.Charge(kg[k], p[0], p[1], p[2])).lost(), more = Run.of(t, at, new Cases.Charge(kg[k] * 1.01, p[0], p[1], p[2])).lost();
                    long off = l.stream().filter(q -> !more.contains(q)).count() + more.stream().filter(q -> !l.contains(q)).count();
                    hair.add(100. * off / n);
                    mean[k] += 100. * l.size() / n / many;
                    if (top - l.size() > worst) worst = top - l.size();
                    top = Math.max(top, l.size());
                    if (was >= 0) jump = Math.max(jump, 100. * (l.size() - was) / n);
                    was = l.size();
                }
                if (worst > .02 * n) less++;
                if (100 * worst / n > drop) { drop = 100 * worst / n; where = Arrays.toString(p); }
            }
            Collections.sort(hair);
            return String.format(Locale.ROOT, "%-18s %5d | %4.1f %4.1f %4.1f %4.1f %4.1f | %2d of %d, %.1f %s | %.2f, %.2f, %.1f | %.1f", o.getKey(), n, mean[0], mean[7], mean[17], mean[24], mean[31], less, many, drop, where, hair.stream().mapToDouble(v -> v).average().orElse(0), hair.get(hair.size() * 9 / 10), hair.getLast(), jump);
        }).forEachOrdered(System.out::println);
    }
}
