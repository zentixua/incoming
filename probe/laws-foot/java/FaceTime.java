package ua.zentix.destruction.law;

import java.util.*;

/** One face through time, as gas and as the wave alone: what presses, and the gas's share of it, mean over each slot of ms. FaceTime <kg> <m off> <house 0 1> <x> <y> [slot ms] */
final class FaceTime {
    public static void main(String[] a) {
        double kg = Double.parseDouble(a[0]), slot = a.length > 5 ? Double.parseDouble(a[5]) : 4;
        int off = Integer.parseInt(a[1]), x = Integer.parseInt(a[3]), y = Integer.parseInt(a[4]);
        Town t = Yard.house(Integer.parseInt(a[2]));
        for (int how = 0; how < 2; how++) {
            Stand s = Blown.stand(t, Trial.blocks(t));
            int o = 6 * s.at(x, y, 0) + 5;
            TreeMap<Integer, double[]> by = new TreeMap<>();
            Blown.TAP.set((now, h, f, p, g) -> { if (f != o) return; double[] v = by.computeIfAbsent((int) (now * 1000 / slot), q -> new double[3]); v[0] += p * h; v[1] += g * h; v[2] += h; });
            int[] c = {6, 0, -off};
            Blown b = how == 0 ? new Blown(t, s, c, kg, 1, false) : Blown.wave(t, s, c, kg, 1);
            b.on(Double.MAX_VALUE);
            Blown.TAP.remove();
            System.out.println(how == 0 ? "gas: ms, Pa on it, Pa of the gas" : "wave");
            StringBuilder l = new StringBuilder();
            by.forEach((k, v) -> { if (Math.abs(v[0] / v[2]) > 200 || Math.abs(v[1] / v[2]) > 200) l.append(String.format(Locale.ROOT, "  %.0f %.0f %.0f |", k * slot, v[0] / v[2], v[1] / v[2])); });
            System.out.println(l);
            System.out.printf(Locale.ROOT, "front there: %.0f Pa, %.4f s, comes %.4f%n", b.peak[o], b.lasts[o], b.comes[o]);
        }
    }
}
