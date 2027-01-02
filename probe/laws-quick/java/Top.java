package ua.zentix.destruction.law;
import java.util.*;
/** What keeps a house from being over: the faces still pressed by more than calm, and by what. Args: house, kg, x, y, z. */
final class Top {
    public static void main(String[] a) {
        Town t = (Town) Home.OF[Integer.parseInt(a[0])][1];
        Blown b = Blown.begin(t, Houses.BLOCKS.get(t), Integer.parseInt(a[2]), Integer.parseInt(a[3]), Integer.parseInt(a[4]), Double.parseDouble(a[1]));
        Air air = (Air) Spent.get(b, "air");
        int[] node = (int[]) Spent.get(b, "node");
        boolean[] gives = (boolean[]) Spent.get(b, "gives");
        double[] pace = (double[]) Spent.get(b, "pace"), gap = (double[]) Spent.get(b, "gap");
        for (double w : new double[]{.2, .3, .4, .6, .8, 1, 1.5, 2, 3}) {
            boolean over = b.on(w);
            int loud = 0, give = 0, slow = 0; double top = 0, soft = 0; int who = -1;
            for (int o = 0; o < node.length; o++) if (node[o] != -2) { double p = Math.abs(air.over(node[o])); if (p > 300) loud++; if (p > top) { top = p; who = o; } }
            for (int i = 0; i < gives.length; i++) if (gives[i] && !b.broken[i]) { give++; if (gap[i] < .05) slow++; }
            System.out.printf(Locale.ROOT, "%.3f s: lost %d, giving %d (hardly moved %d), faces over 300 Pa %d, most %.0f Pa at block %d %d %d face %d; flights %d, last of the front %.3f%n", b.now(), Even.count(b.broken), give, slow, loud, top, b.s.x[who / 6], b.s.y[who / 6], b.s.z[who / 6], who % 6, ((List<?>) Spent.get(b, "flights")).size(), (double) Spent.get(b, "last"));
            if (over) break;
        }
    }
}
