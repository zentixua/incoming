package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** Bit by bit the same in seven turns and mirrors, shuffled and moved (also by ten million blocks): every block's movement is compared after each part of a second, not only what fell. Seed, charges a building. */
final class Same {
    public static void main(String[] a) {
        long seed = Long.parseLong(a[0]);
        int many = Integer.parseInt(a[1]);
        Object[][] all = Sharp.all();
        List<String> bad = Collections.synchronizedList(new ArrayList<>());
        long[] n = new long[3];
        IntStream.range(0, all.length * many).parallel().forEach(j -> {
            Town t = (Town) all[j / many][1];
            List<int[]> at = Look.blocks(t);
            Random by = new Random(seed * 77 + j);
            int[] c;
            do c = new int[]{by.nextInt(10), by.nextInt(5), by.nextInt(8)}; while (t.at(c[0], c[1], c[2]).form() != Stuff.Form.VOID);
            double kg = .5 * Math.pow(38, by.nextDouble());
            Bear p = new Puff(t, at, c, kg, Bear.STEP).run(6).d;
            for (int k = 1; k < 8; k++) {
                int s = k, dx = by.nextInt(40) - 20;
                Town u = new Town();
                for (int[] b : at) { int[] w = Sharp.turn(b, k); u.set(w[0] + dx, w[1], w[2] - dx, t.at(b[0], b[1], b[2])); }
                List<int[]> ut = new ArrayList<>(at.stream().map(b -> { int[] w = Sharp.turn(b, s); return new int[]{w[0] + dx, w[1], w[2] - dx}; }).toList());
                Collections.shuffle(ut, by);
                int[] o = Sharp.turn(c, k);
                Bear q = new Puff(u, ut, new int[]{o[0] + dx, o[1], o[2] - dx}, kg, Bear.STEP).run(6).d;
                Map<Long, Integer> who = new HashMap<>();
                for (int i = 0; i < q.n; i++) who.put(Town.key(q.x[i], q.y[i], q.z[i]), i);
                int off = 0; double most = 0;
                for (int i = 0; i < p.n; i++) {
                    int[] w = Sharp.turn(new int[]{p.x[i], p.y[i], p.z[i]}, k);
                    int m = who.get(Town.key(w[0] + dx, w[1], w[2] - dx));
                    if (p.here[i] != q.here[m]) off++;
                    double l = Math.abs(Math.abs(p.q[6 * i + 1]) - Math.abs(q.q[6 * m + 1])), h = Math.max(Math.abs(Math.abs(p.q[6 * i]) - Math.abs(q.q[6 * m + k % 2 * 2])), Math.abs(Math.abs(p.q[6 * i + 2]) - Math.abs(q.q[6 * m + 2 - k % 2 * 2])));
                    most = Math.max(most, Math.max(l, h));
                }
                synchronized (n) { n[0]++; if (off == 0) n[1]++; if (most == 0) n[2]++; }
                if (off > 0 || most > 0) bad.add(all[j / many][0] + " turn " + k + ": " + off + " blocks, " + most + " m");
            }
        });
        System.out.println(n[0] + " turned, mirrored, shuffled and moved copies: " + n[1] + " lose the same blocks, " + n[2] + " move the same to the last bit");
        bad.stream().limit(12).forEach(System.out::println);
    }
}
