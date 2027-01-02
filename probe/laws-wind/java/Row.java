package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** One scene of trial T2 over the charge, at three steps: ./run.sh Row seed(hex) scene(0..15) kg-from kg-to. What is lost, by kg. The brick house that rule 9 takes whole: OFF=3 ./run.sh Row 1ea8066 4 8 19, and OFF=3,9 beside it. */
final class Row {
    public static void main(String[] a) {
        Mark.law = new JoinedDoor();
        Mark.Scene q = Mark.scenes(Long.decode("0x" + a[0])).get(Integer.parseInt(a[1]));
        double lo = Double.parseDouble(a[2]), hi = Double.parseDouble(a[3]);
        int n = 12;
        System.out.println(q.name());
        for (double fine : new double[]{1, .5, .25}) System.out.println("  step " + fine + ": " + IntStream.range(0, n).parallel().mapToObj(k -> { double kg = lo * Math.pow(hi / lo, k / (n - 1.)); return String.format(Locale.ROOT, "%.1f:%d", kg, Mark.run(q, null, q.charge(), kg, 0, fine).size()); }).collect(Collectors.joining(" ")));
    }
}
