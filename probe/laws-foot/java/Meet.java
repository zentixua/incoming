package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/**
 * Where gas and wave meet: loss of a house by how many sizes of the charge (m / kg^(1/3)) it is off, worked as gas ({@link Blown} with its air), as the wave alone ({@link Wash}), and as the law has it.
 * Meet <kg> [houses, 0 wood 1 brick] [from sizes] [to] [how many]
 */
final class Meet {
    static int lost(Town t, int off, double kg, int how) {
        List<int[]> at = Trial.blocks(t);
        int[] c = {6, 0, -off};
        Stand s = Blown.stand(t, at);
        Blown b = how == 3 ? new Blown(t, s, c, kg, 1, false, null, true) : how == 0 ? new Blown(t, s, c, kg, 1, false) : how == 1 ? Blown.wave(t, s, c, kg, 1) : Blown.begin(t, s, c, kg, 1);
        b.on(Double.MAX_VALUE);
        b.answer();
        return s.lost();
    }
    public static void main(String[] a) {
        double kg = Double.parseDouble(a[0]), from = a.length > 2 ? Double.parseDouble(a[2]) : 2.5, to = a.length > 3 ? Double.parseDouble(a[3]) : 7;
        int n = a.length > 4 ? Integer.parseInt(a[4]) : 10;
        int[] off = IntStream.range(0, n).map(i -> (int) Math.round(Math.cbrt(kg) * (from + (to - from) * i / (n - 1)))).toArray();
        for (char h : (a.length > 1 ? a[1] : "01").toCharArray()) {
            System.out.println((h == '0' ? "wood" : "brick") + ", " + a[0] + " kg, m off " + Arrays.toString(off));
            for (int how : new int[]{1, 3, 2}) { int w = how; System.out.println("  " + new String[]{"gas ", "wave", "law ", "front alone"}[how] + " " + Arrays.toString(Arrays.stream(off).parallel().map(d -> lost(Yard.house(h - '0'), d, kg, w)).toArray())); }
        }
    }
}
