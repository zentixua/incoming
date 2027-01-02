package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** A charge outside a house: with a bare yard, a lamp post, a fence or a wall behind it; and walked away from the wall a block at a time. What the blast does not need must not decide. */
final class Yard {
    static int lost(Town t, int[] c, double kg, Set<Long> of) { return (int) Joined.lost(t, Trial.blocks(t, -40, 0, -40, 60, 60, 60), null, c, kg, 0, 1).stream().filter(p -> of == null || of.contains(Town.key(p[0], p[1], p[2]))).count(); }
    static Town house(int k) { return k == 0 ? Twenty.village(Stuffs.BOARDS, Stuffs.BOARDS) : Twenty.village(Stuffs.BRICK, Stuffs.CONCRETE); }
    public static void main(String[] a) {
        if (a.length > 0) {
            // the charge at which the house goes: a thing in the yard is worth as much charge as it moves this by
            String[] of = {"bare yard", "a lamp post 4 behind", "a lamp post 9 behind", "a fence post 2 behind", "a fence post beside", "a garden wall 3 behind"};
            double[] at = IntStream.range(0, 6).parallel().mapToDouble(y -> {
                double lo = 2, hi = 8;
                while (hi / lo > 1.002) { double kg = Math.sqrt(lo * hi); Town t = house(0); Set<Long> own = Trial.blocks(t).stream().map(p -> Town.key(p[0], p[1], p[2])).collect(Collectors.toSet());
                    if (y == 1) t.box(5, 0, -6, 5, 3, -6, Stuffs.LOG); if (y == 2) t.box(5, 0, -11, 5, 3, -11, Stuffs.LOG); if (y == 3) t.set(5, 0, -4, Stuffs.FENCE); if (y == 4) t.set(8, 0, -2, Stuffs.FENCE); if (y == 5) t.box(0, 0, -5, 12, 1, -5, Stuffs.BRICK);
                    if (lost(t, new int[]{5, 0, -2}, kg, own) > 300) hi = kg; else lo = kg; }
                return Math.sqrt(lo * hi); }).toArray();
            for (int y = 0; y < 6; y++) System.out.printf(Locale.ROOT, "wooden house goes at, charge 2 outside, %-22s %.3f kg, %+.1f %% of the bare yard's%n", of[y], at[y], 100 * (at[y] / at[0] - 1));
            return;
        }
        String[] yard = {"bare yard", "a lamp post 4 behind", "a fence post 2 behind", "a shed 6 behind", "a garden wall 3 behind"};
        List<int[]> jobs = new ArrayList<>();
        for (int k = 0; k < 2; k++) for (int y = 0; y < yard.length; y++) for (int kg : new int[]{1, 5, 19}) jobs.add(new int[]{k, y, kg});
        int[] got = jobs.parallelStream().mapToInt(j -> {
            Town t = house(j[0]);
            Set<Long> of = Trial.blocks(t).stream().map(p -> Town.key(p[0], p[1], p[2])).collect(Collectors.toSet());
            if (j[1] == 1) t.box(5, 0, -6, 5, 3, -6, Stuffs.LOG);
            if (j[1] == 2) t.set(5, 0, -4, Stuffs.FENCE);
            if (j[1] == 3) t.house(3, -13, 5, 5, 3, Stuffs.BOARDS, Stuffs.BOARDS);
            if (j[1] == 4) t.box(0, 0, -5, 12, 1, -5, Stuffs.BRICK);
            return lost(t, new int[]{5, 0, -2}, j[2], of);
        }).toArray();
        for (int k = 0; k < 2; k++) for (int y = 0; y < yard.length; y++) System.out.printf("%-6s house of 510, charge 2 outside, %-22s 1, 5, 19 kg: %s%n", k == 0 ? "wooden" : "brick", yard[y], Arrays.toString(Arrays.copyOfRange(got, 15 * k + 3 * y, 15 * k + 3 * y + 3)));
        int[] far = IntStream.rangeClosed(1, 12).parallel().map(d -> { Town t = house(0); return lost(t, new int[]{5, 0, -d}, 5, Trial.blocks(t).stream().map(p -> Town.key(p[0], p[1], p[2])).collect(Collectors.toSet())); }).toArray();
        System.out.println("wooden house, 5 kg, 1 to 12 blocks from its wall: " + Arrays.toString(far));
        int[] in = IntStream.rangeClosed(-3, 2).parallel().map(d -> { Town t = house(0).box(4, 0, -3, 8, 0, -1, Stuff.AIR); t.box(3, 3, -3, 8, 3, -1, Stuffs.BOARDS).box(3, 0, -3, 3, 2, -3, Stuffs.LOG).box(8, 0, -3, 8, 2, -3, Stuffs.LOG); return lost(t, new int[]{5, 0, -3 + d}, 5, Trial.blocks(house(0)).stream().map(p -> Town.key(p[0], p[1], p[2])).collect(Collectors.toSet())); }).toArray();
        System.out.println("the same with a porch of 3, charge from 3 before its edge to 2 past it: " + Arrays.toString(in));
    }
}
