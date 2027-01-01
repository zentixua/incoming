package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** How sharp the law is: charges by chance (0.5 to 19 kg, any place of the air in and one block round) in nine buildings. What of the lost blocks changes at half the step, at 1 % and at 10 % more charge, and turned. Seed, charges a building. */
final class Sharp {
    static Object[][] all() {
        Stuff W = Stuffs.BOARDS, L = Stuffs.LOG, B = Stuffs.BRICK, M = Stuffs.MASONRY, C = Stuffs.CONCRETE;
        return new Object[][]{{"cabin, wood", Scenes.cabin(W, L, W)}, {"cabin, brick", Scenes.cabin(B, B, C)}, {"cabin, stone", Scenes.cabin(M, M, W)}, {"hall, wood", Scenes.hall()}, {"home, wood", Scenes.home(0)}, {"home, brick", Scenes.home(1)}, {"home, stone", Scenes.home(2)}, {"barn", Scenes.barn()}, {"row, brick", Scenes.row()}};
    }
    static int[] turn(int[] b, int k) { int x = b[0], z = b[2]; if (k >= 4) x = -x; for (int i = 0; i < k % 4; i++) { int s = x; x = -z; z = s; } return new int[]{x, b[1], z}; }

    public static void main(String[] a) {
        long seed = Long.parseLong(a[0]);
        int many = Integer.parseInt(a[1]);
        Object[][] all = all();
        double[] tot = new double[6];
        double[][][] r = IntStream.range(0, all.length * many).parallel().mapToObj(j -> {
            Town t = (Town) all[j / many][1];
            List<int[]> at = Look.blocks(t);
            Random by = new Random(seed * 1000 + j);
            int x1 = at.stream().mapToInt(b -> b[0]).max().orElse(0), y1 = at.stream().mapToInt(b -> b[1]).max().orElse(0), z1 = at.stream().mapToInt(b -> b[2]).max().orElse(0);
            int[] c;
            do c = new int[]{by.nextInt(x1 + 3) - 1, by.nextInt(y1 + 1), by.nextInt(z1 + 3) - 1}; while (t.at(c[0], c[1], c[2]).form() != Stuff.Form.VOID);
            double kg = .5 * Math.pow(38, by.nextDouble());
            int k = 1 + by.nextInt(7);
            Bear p = new Puff(t, at, c, kg, Bear.STEP).run(12).d;
            Set<Long> plain = p.lost();
            Town u = new Town();
            for (int[] b : at) { int[] w = turn(b, k); u.set(w[0], w[1], w[2], t.at(b[0], b[1], b[2])); }
            List<int[]> ut = new ArrayList<>(at.stream().map(b -> turn(b, k)).toList());
            Collections.shuffle(ut, by);
            Set<Long> turned = new Puff(u, ut, turn(c, k), kg, Bear.STEP).run(12).d.lost(), want = new HashSet<>();
            for (int i : p.fell) { int[] w = turn(new int[]{p.x[i], p.y[i], p.z[i]}, k); want.add(Town.key(w[0], w[1], w[2])); }
            return new double[][]{{plain.size(), Judge.off(plain, new Puff(t, at, c, kg, Bear.STEP / 2).run(12).d.lost()), Judge.off(plain, new Puff(t, at, c, kg * 1.01, Bear.STEP).run(12).d.lost()), Judge.off(plain, new Puff(t, at, c, kg * 1.1, Bear.STEP).run(12).d.lost()), Judge.off(turned, want), at.size()}};
        }).toArray(double[][][]::new);
        double wild = 0; int big = 0;
        for (int b = 0; b < all.length; b++) {
            double[] s = new double[6];
            StringBuilder l = new StringBuilder();
            for (int j = b * many; j < (b + 1) * many; j++) { double[] v = r[j][0]; for (int k = 0; k < 6; k++) { s[k] += v[k]; tot[k] += v[k]; } if (v[1] > .03 * v[0] + 1) big++; l.append(String.format(" %.0f/%.0f/%.0f/%.0f", v[0], v[1], v[2], v[3])); }
            System.out.printf(Locale.ROOT, "%-13s of %4.0f lost %4.0f; of the lost: half step %4.1f %%, +1 %% charge %4.1f, +10 %% %4.1f, turned %.0f |%s%n", all[b][0], s[5] / many, s[0] / many, 100 * s[1] / s[0], 100 * s[2] / s[0], 100 * s[3] / s[0], s[4], l.length() < 260 ? l : "");
        }
        System.out.printf(Locale.ROOT, "ALL %d charges: lost %.0f in the mean (%.0f %%); of the lost: half step %.2f %%, +1 %% charge %.2f %%, +10 %% %.2f %%; over 3 %% and a block at half the step: %d; turned and shuffled: %.0f blocks off%n", r.length, tot[0] / r.length, 100 * tot[0] / tot[5], 100 * tot[1] / tot[0], 100 * tot[2] / tot[0], 100 * tot[3] / tot[0], big, tot[4]);
    }
}
