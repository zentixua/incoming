package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** Loss by charge in small steps beside the limit of the wooden house, for what stands in the yard. */
final class Curve {
    public static void main(String[] a) {
        double lo = Double.parseDouble(a[0]), hi = Double.parseDouble(a[1]); int n = Integer.parseInt(a[2]);
        for (int w = 3; w < a.length; w++) {
            int y = Integer.parseInt(a[w]);
            int[] l = IntStream.range(0, n).parallel().map(i -> { Town t = Yard.house(0); Set<Long> own = Trial.blocks(t).stream().map(p -> Town.key(p[0], p[1], p[2])).collect(Collectors.toSet());
                if (y == 1) t.box(5, 0, -6, 5, 3, -6, Stuffs.LOG); if (y == 3) t.set(5, 0, -4, Stuffs.FENCE); if (y == 4) t.set(8, 0, -2, Stuffs.FENCE);
                return Yard.lost(t, new int[]{5, 0, -2}, lo * Math.pow(hi / lo, i / (n - 1.)), own); }).toArray();
            System.out.println(y + ": " + Arrays.toString(l));
        }
    }
}
