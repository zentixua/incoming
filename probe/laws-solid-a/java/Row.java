package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** Rows of charges, 0.5 to 19 kg and on to 38, each a fourth root of two over the last, in one place. Does more ever do less; does a house go at one blow. `puff` or `air` (front and air of laws-one); then buildings by number, all when none. */
final class Row {
    static Object[][] all() {
        List<Object[]> l = new ArrayList<>();
        int[][] in = {{4, 1, 3}, {4, 1, 3}, {4, 1, 3}, {5, 1, 8}, {4, 1, 5}, {4, 1, 5}, {4, 1, 5}, {5, 1, 7}, {10, 1, 4}};
        Object[][] s = Sharp.all();
        for (int i = 0; i < s.length; i++) l.add(new Object[]{s[i][0], s[i][1], in[i]});
        l.add(new Object[]{"home, wood, upstairs", Scenes.home(0), new int[]{6, 7, 8}});
        l.add(new Object[]{"home, stone, upstairs", Scenes.home(2), new int[]{12, 6, 5}});
        l.add(new Object[]{"home, brick, corner", Scenes.home(1), new int[]{2, 1, 2}});
        l.add(new Object[]{"tower, in its foot", Buildings.tower(), new int[]{3, 1, 3}});
        l.add(new Object[]{"home, wood, outside", Scenes.home(0), new int[]{-2, 1, 5}});
        return l.toArray(Object[][]::new);
    }
    public static void main(String[] a) {
        Object[][] all = all();
        int[] pick = a.length > 1 ? Arrays.stream(a, 1, a.length).mapToInt(Integer::parseInt).toArray() : IntStream.range(0, all.length).toArray();
        int many = 26;
        int[] got = IntStream.range(0, pick.length * many).parallel().map(j -> {
            Object[] o = all[pick[j / many]];
            Town t = (Town) o[1];
            double kg = .5 * Math.pow(2, j % many / 4.);
            if (a[0].equals("puff")) return new Puff(t, Look.blocks(t), (int[]) o[2], kg, Bear.STEP).run(12).d.fell.size();
            Charge c = new Charge(t, Look.blocks(t), (int[]) o[2], kg, Bear.STEP);
            c.run(12, 1);
            return c.d.fell.size();
        }).toArray();
        int less = 0, leap = 0;
        for (int i = 0; i < pick.length; i++) {
            int n = Look.blocks((Town) all[pick[i]][1]).size(), top = 0;
            StringBuilder s = new StringBuilder();
            double worst = 0, jump = 0; int was = 0;
            for (int j = 0; j < many; j++) { int g = got[i * many + j]; if (g < .9 * top - 1) less++; worst = Math.max(worst, top == 0 ? 0 : (double) (top - g) / top); jump = Math.max(jump, (double) (g - was) / n); if (was < .2 * n && g > .8 * n) leap++; was = g; top = Math.max(top, g); s.append(' ').append(g); }
            System.out.printf(Locale.ROOT, "%-22s of %4d:%s | most back %.0f %% of what a weaker one took, greatest leap %.0f %% of the house%n", all[pick[i]][0], n, s, 100 * worst, 100 * jump);
        }
        System.out.println("places where a stronger charge took under 0.9 of a weaker one's: " + less + " of " + got.length + "; leaps from under 20 to over 80 %: " + leap);
    }
}
