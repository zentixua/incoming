package ua.zentix.destruction.law;
import java.util.*;
/** Which rooms hold the step of the large cells down: by their size, how many, and the longest step each would allow. */
final class Holds {
    public static void main(String[] a) {
        for (double[] w : new double[][]{{0, 1}, {1, 1}, {2, 19}, {0, 19}}) {
            Town t = (Town) Home.OF[(int) w[0]][1];
            Blown b = Blown.begin(t, Houses.BLOCKS.get(t), 4, 1, 5, w[1]);
            Air air = (Air) Spent.get(b, "air");
            b.on(.3);
            Rooms r = (Rooms) Spent.get(air, "rooms");
            double[] vol = (double[]) Spent.get(r, "vol"), len = (double[]) Spent.get(r, "len"), face = (double[]) Spent.get(r, "face"), q = (double[]) Spent.get(r, "quick"), one = (double[]) Spent.get(r, "one");
            int[] la = (int[]) Spent.get(r, "la"), lb = (int[]) Spent.get(r, "lb");
            int rooms = (int) Spent.get(r, "rooms"), links = (int) Spent.get(r, "links");
            double[] rate = new double[rooms]; int[] many = new int[rooms];
            for (int l = 0; l < links; l++) if (face[l] > 0) { double x = .5 * Math.max(q[la[l]], q[lb[l]]) * face[l] / len[l]; rate[la[l]] += x; rate[lb[l]] += x; many[la[l]]++; many[lb[l]]++; }
            TreeMap<Integer, double[]> m = new TreeMap<>();
            int[] under = new int[6];
            for (int i = 1; i < rooms; i++) if (vol[i] > 0) { double dt = 1000 / Math.sqrt(rate[i] * one[i]); double[] v = m.computeIfAbsent((int) vol[i], k -> new double[]{0, 1e9, 0, 0}); v[0]++; v[1] = Math.min(v[1], dt); v[2] += dt; v[3] += many[i]; if (dt < 7) for (int k = (int) dt; k < 6; k++) under[k]++; }
            StringBuilder s = new StringBuilder(Home.OF[(int) w[0]][0] + " " + w[1] + " kg, rooms under 1..6 ms: " + Arrays.toString(under) + "; ");
            m.forEach((k, v) -> s.append(String.format(Locale.ROOT, "%d m3: %.0f, least %.1f ms mean %.1f, %.0f openings; ", k, v[0], v[1], v[2] / v[0], v[3] / v[0])));
            System.out.println(s);
        }
    }
}
