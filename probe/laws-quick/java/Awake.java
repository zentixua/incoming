package ua.zentix.destruction.law;
import java.util.*;
/** How much of the box is worked as the burst goes on. */
final class Awake {
    public static void main(String[] a) {
        Town t = (Town) Home.OF[1][1];
        for (double kg : new double[]{1, 19}) {
            Blown b = Blown.begin(t, Houses.BLOCKS.get(t), 4, 1, 5, kg);
            Air air = (Air) Spent.get(b, "air");
            StringBuilder s = new StringBuilder();
            for (double w : new double[]{.0005, .001, .002, .003, .005, .01, .02, .03, .04, .06, .1}) { b.on(w); s.append(String.format(" %.4f s (%d): y %s-%s x %s-%s z %s-%s;", b.now(), air.steps, Spent.get(air, "lowY"), Spent.get(air, "highY"), Spent.get(air, "lowX"), Spent.get(air, "highX"), Spent.get(air, "lowZ"), Spent.get(air, "highZ"))); }
            System.out.println(kg + " kg, box " + air.ny + " " + air.nx + " " + air.nz + s);
        }
    }
}
