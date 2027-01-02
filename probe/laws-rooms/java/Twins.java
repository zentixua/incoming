package ua.zentix.destruction.law;
import java.util.*;
import java.util.concurrent.*;
/** Three kinds of house with one charge, over and over on three workers from the first moment of a program on: each has to be as the first of its kind, to the last bit. Args: rounds of 20, kg, "small" for three cabins: a start costs less, and it is while the program is being compiled that numbers could come out otherwise. */
final class Twins {
    public static void main(String[] a) throws Exception {
        int rounds = Integer.parseInt(a[0]), odd = 0, all = 0;
        double kg = Double.parseDouble(a[1]);
        Stuff[] of = {Stuffs.BOARDS, Stuffs.BRICK, Stuffs.MASONRY};
        Town[] town = new Town[3];
        for (int i = 0; i < 3; i++) if (a.length > 2) Twenty.storey(town[i] = new Town(), 0, 0, 0, 8, 7, of[i], of[i], Stuffs.BOARDS); else town[i] = (Town) Home.OF[i][1];
        Map<Integer, List<Blown.Gone>> first = new HashMap<>();
        ExecutorService e = Executors.newFixedThreadPool(3);
        for (int r = 0; r < rounds; r++) {
            Blown.Bare.forget();
            List<Future<List<Blown.Gone>>> l = new ArrayList<>();
            for (int i = 0; i < 20; i++) { Town t = town[i % 3]; l.add(e.submit(() -> Blown.burst(t, Trial.blocks(t), 4, 1, 5, kg))); }
            for (int i = 0; i < 20; i++) {
                List<Blown.Gone> g = l.get(i).get(), f = first.putIfAbsent(i % 3, g);
                all++;
                if (f == null || f.equals(g)) continue;
                odd++;
                Set<String> x = new TreeSet<>(), y = new TreeSet<>();
                int when = 0;
                for (Blown.Gone p : f) x.add(p.x() + " " + p.y() + " " + p.z()); for (Blown.Gone p : g) y.add(p.x() + " " + p.y() + " " + p.z());
                double from = 9; for (int q = 0; q < Math.min(f.size(), g.size()); q++) if (!f.get(q).equals(g.get(q))) { from = Math.min(f.get(q).when(), g.get(q).when()); break; }
                Set<String> lost = new TreeSet<>(x); lost.removeAll(y); y.removeAll(x);
                System.out.printf(Locale.ROOT, "  round %d, house %d, %s: %d blocks for %d, other from %.4f s on, only in the first %s, only here %s%n", r, i, of[i % 3].name(), g.size(), f.size(), from, lost, y);
            }
        }
        e.shutdown();
        System.out.println(odd + " of " + all + " houses not as their twins at " + kg + " kg");
    }
}
