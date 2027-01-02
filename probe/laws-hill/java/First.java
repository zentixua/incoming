package ua.zentix.destruction.law;
import java.util.*;
/** A wooden house with a charge inside on slopes made steeper by sixteenths, what is lost by weight (arg edge); what a first burst of a weight costs and the next one, s of one thread, on the plain and on a slope, where the plain's gas is asked at two heights (arg cost). */
final class First {
    static Ruin.Scene at(double g, int k) { Town t = Hills.land(Hills.slope(g, 13, 9, 1)), h = Ruin.HOUSES.get("wood"); List<int[]> b = Hills.put(t, h, Trial.blocks(h), Ruin.F); List<Ruin.Scene> l = new ArrayList<>(); Ruin.add(l, "", "wood", t, b, 2, 3); return l.get(k); }
    public static void main(String[] a) {
        if (a[0].equals("edge")) { double[] kg = {7, 7.25, 7.5, 7.6, 7.75, 8, 8.25, 8.5, 9, 10}; System.out.println("lost by kg " + Arrays.toString(kg)); for (int i : new int[]{0, 1, 2, 4, 8, 16}) { Ruin.Scene s = at(i / 16., 0); StringBuilder b = new StringBuilder("slope " + i + "/16:"); for (double m : kg) b.append(" ").append(Ruin.lost(s.t(), s.at(), s.c(), m).size()); System.out.println(b); } return; }
        for (int warm = 0; warm < 3; warm++) Ruin.lost(at(.5, 1).t(), at(.5, 1).at(), at(.5, 1).c(), 19);
        for (double g : new double[]{0, .5}) for (double kg : new double[]{19, 100, 450}) {
            Ruin.Scene s = at(g, 1);
            double[] t = new double[2];
            Blown.Bare.forget();
            for (int k = 0; k < 2; k++) { long z = System.nanoTime(); Ruin.lost(s.t(), s.at(), s.c(), kg); t[k] = (System.nanoTime() - z) / 1e9; }
            System.out.printf(Locale.ROOT, "slope %.1f, uphill, %3.0f kg: first %.2f s, again %.2f%n", g, kg, t[0], t[1]);
        }
    }
}
