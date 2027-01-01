package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** How far from a building its gas still matters: loss by distance, with the gas worked out to several distances (-Dnear), and with a fence post beside the charge. Args: kg. */
final class Far {
    static final int STEP = Integer.getInteger("apart", 2);
    public static void main(String[] a) {
        for (String k : a) for (int h = 0; h < 2; h++) { double kg = Double.parseDouble(k); int g = h;
            for (boolean post : new boolean[]{false, true}) System.out.println((h == 0 ? "wooden" : "brick") + " house, " + kg + " kg, 2 to " + (STEP * 8) + " off" + (post ? ", a fence post beside" : "") + ": " + Arrays.toString(IntStream.range(0, 8).parallel().map(i -> { int d = STEP * (i + 1); Town t = Yard.house(g); Set<Long> own = Trial.blocks(t).stream().map(p -> Town.key(p[0], p[1], p[2])).collect(Collectors.toSet()); if (post) t.set(8, 0, -d, Stuffs.FENCE); return Yard.lost(t, new int[]{6, 0, -d}, kg, own); }).toArray())); }
    }
}
