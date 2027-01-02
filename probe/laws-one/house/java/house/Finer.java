package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** Which step the end hangs on: the building's own, or that of the air and the pressures. quick|bear, strength, scene, kg. */
final class Finer {
    public static void main(String[] a) {
        House.quick = a[0].equals("quick");
        Solid.strength = Double.parseDouble(a[1]);
        Object[] o = House.SCENES[Integer.parseInt(a[2])];
        Town t = (Town) o[1];
        double kg = Double.parseDouble(a[3]);
        double[] f = {1, .5, .25, .125};
        int[][] r = new int[4][4];
        IntStream.range(0, 16).boxed().sorted(Comparator.comparing(k -> -k % 4 - k / 4)).parallel().forEach(k -> {
            House h;
            synchronized (House.class) { h = new House(t, Trial.blocks(t), (int[]) o[2], kg, .8 * f[k / 4]); }
            h.run(12, f[k % 4]);
            r[k / 4][k % 4] = h.d.fell.size();
        });
        System.out.println(o[0] + ", " + kg + " kg, strength " + Solid.strength + "; across: steps of air and pressure x 1 .5 .25 .125, down: the building's");
        for (int[] q : r) System.out.println("   " + Arrays.toString(q));
    }
}
