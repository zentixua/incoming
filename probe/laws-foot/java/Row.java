package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** One scene of trial T2 over the charge, what is lost by kg: ./run.sh Row seed(hex) scene(0..15) kg-from kg-to [how many]. laws-wind-2's brick house: 1ea8066 4 8 19. The stone tower of T2's line missed: a2de302 9 1 2. */
final class Row {
    public static void main(String[] a) {
        Mark.Scene q = Mark.scenes(Long.decode("0x" + a[0])).get(Integer.parseInt(a[1]));
        double lo = Double.parseDouble(a[2]), hi = Double.parseDouble(a[3]);
        int n = a.length > 4 ? Integer.parseInt(a[4]) : 12;
        System.out.println(q.name() + " of " + q.n());
        System.out.println(IntStream.range(0, n).parallel().mapToObj(k -> { double kg = lo * Math.pow(hi / lo, k / (n - 1.)); return String.format(Locale.ROOT, "%.2f:%d", kg, Joined.lost(q.town(), q.at(), null, q.charge(), kg, 0, 1).size()); }).collect(Collectors.joining(" ")));
    }
}
