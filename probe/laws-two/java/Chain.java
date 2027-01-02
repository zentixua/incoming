package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** A chain of charges along two houses, as build-burst has it: what it costs, by parts, one warm thread; and what the ruin is when each that joins is worked anew from the beginning. Args: kg, ticks between, numbers of charges. */
final class Chain {
    public static void main(String[] a) {
        Town t = new Town(); Stuff b = Stuffs.BOARDS, r = Stuffs.BRICK;
        for (int h = 0; h < 2; h++) for (int s = 0; s < 2; s++) t.box(16 * h, 4 * s, 0, 16 * h + 10, 4 * s + 3, 8, h == 0 ? r : b).box(16 * h, 4 * s + 3, 0, 16 * h + 10, 4 * s + 3, 8, b).box(16 * h + 1, 4 * s, 1, 16 * h + 9, 4 * s + 2, 7, Stuff.AIR).box(16 * h + 2, 4 * s + 1, 0, 16 * h + 2, 4 * s + 1, 0, Stuff.AIR);
        List<int[]> at = Trial.blocks(t);
        double kg = Double.parseDouble(a[0]), every = Double.parseDouble(a[1]) * .05;
        for (int q = 2; q < a.length; q++) {
            int n = Integer.parseInt(a[q]);
            List<Many.Charge> l = IntStream.range(0, n).mapToObj(i -> new Many.Charge(1 + i, 0, -3, kg, i * every)).toList();
            Set<Long> x = null, y = null, w0 = null; double time = 0, slow = 0; String parts = "";
            for (int k = 0; k < 4; k++) {
                for (var w : Many.TIME) w.reset();
                Many.ANEW = k == 1 || k == 2; Many.BIG = k == 2;
                long z = System.nanoTime();
                Many m = new Many(t, Blown.stand(t, at), l, 1).work();
                double s = (System.nanoTime() - z) / 1e9;
                Set<Long> g = Mark.keys(m.answer().stream().map(p -> new int[]{p.x(), p.y(), p.z()}).toList());
                if (k == 1) { y = g; slow = s; } else if (k == 2) w0 = g; else { x = g; time = s; parts = Arrays.stream(Many.TIME).map(w -> String.format(Locale.ROOT, "%.2f", w.sum() / 1e9)).collect(Collectors.joining(", ")); }
            }
            System.out.printf(Locale.ROOT, "%d charges of %.0f kg %.2f s apart: %d of %d lost in %.2f s (bare ground, air, fronts, faces, a charge coming, the solid: %s); each joined from the beginning: %d lost, %d others, %.2f s; in one box for all from the first on: %d lost, %d others than the first, %d than the second%n", n, kg, every, x.size(), at.size(), time, parts, y.size(), Mark.apart(x, y), slow, w0.size(), Mark.apart(x, w0), Mark.apart(y, w0));
        }
    }
}
