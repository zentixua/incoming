package ua.zentix.destruction.law;
import java.util.*; import java.util.stream.*;
/** For the owner's questions: a stone keep, an obsidian-like bunker is rock; a house on four posts; a hundred TNT. */
final class Castle {
    static Town keep() { Town t = new Town(); t.house(0, 0, 21, 21, 8, Stuffs.MASONRY, Stuffs.BOARDS); t.house(1, 1, 19, 19, 8, Stuffs.MASONRY, Stuffs.BOARDS); t.box(2, 4, 2, 18, 4, 18, Stuffs.BOARDS); for (int x : new int[]{7, 13}) for (int z : new int[]{7, 13}) t.box(x, 0, z, x, 7, z, Stuffs.LOG); return t; }
    public static void main(String[] a) {
        Object[][] j = {{"stone keep, walls two thick, board floors: inside 1", keep(), 5, 1, 5, 1.}, {"the same inside 19", keep(), 5, 1, 5, 19.}, {"the same outside, 2 off, 1", keep(), 10, 0, -3, 1.}, {"the same outside, 2 off, 19", keep(), 10, 0, -3, 19.},
            {"brick house outside 2 off 19", Yard.house(1), 5, 0, -2, 19.}, {"wooden outside 2 off 1", Yard.house(0), 5, 0, -2, 1.}, {"wooden outside 2 off 19", Yard.house(0), 5, 0, -2, 19.}};
        Arrays.stream(j).parallel().map(q -> { Town t = (Town) q[1]; int n = Trial.blocks(t).size(); var g = Blown.burst(t, Trial.blocks(t), (int) q[2], (int) q[3], (int) q[4], (double) q[5]); return q[0] + " kg: " + g.size() + " of " + n + ", by stuff " + new TreeMap<>(g.stream().collect(Collectors.groupingBy(p -> t.at(p.x(), p.y(), p.z()).name(), Collectors.counting()))); }).forEachOrdered(System.out::println);
    }
}
