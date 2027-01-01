package ua.zentix.destruction.law;

import it.unimi.dsi.fastutil.longs.*;
import java.util.*;
import java.util.stream.*;

/**
 * A burst said ahead is worked ahead, by the real front, air and solid. A street of houses round a charge; one worker takes the houses from the nearest outwards, each on a copy of the land as it is when it begins, and notes every
 * place the answer has asked about. Until the burst blocks are mined and set at random moments. A change spoils the answers that asked about that place and no others. At the burst what is spoiled or missing is worked; that is the
 * lateness. The end must be the one of a burst nobody announced. The worker's clock is made of work (a block of a house costs so much), so that a run can be repeated.
 */
final class Ahead {
    record Change(double when, int[] at, Stuff to) {}
    record Answer(Set<Long> lost, LongOpenHashSet read, double begun) {}
    static final int[][] PLACE = {{-12, 4}, {4, 5}, {-13, -12}, {5, -13}, {16, 3}, {-25, 2}};
    static final int[] CHARGE = {0, 0, 0};
    /** Seconds of a worker for a block of a house: 2 to 4.5 s for some 850 (proof.md, [house]). */
    static final double PRICE = 4e-3;

    static Town street() {
        Town t = new Town();
        Town[] of = {Twenty.cabin(), Twenty.village(Stuffs.BOARDS, Stuffs.BOARDS), Buildings.cottage(), Twenty.cabin(), Twenty.village(Stuffs.BRICK, Stuffs.CONCRETE), Twenty.cabin()};
        for (int h = 0; h < of.length; h++) for (int[] p : Trial.blocks(of[h])) t.set(p[0] + PLACE[h][0], p[1], p[2] + PLACE[h][1], of[h].at(p[0], p[1], p[2]));
        return t;
    }
    /** All that hangs together with the plan of house h now: what is set beside it belongs to it. */
    static List<int[]> house(Town t, int h) { int x = PLACE[h][0], z = PLACE[h][1]; return Trial.blocks(t, x - 1, 0, z - 1, x + 13, 20, z + 9); }

    static Answer work(Town now, int h, double when, double kg) {
        Town t = now.copy();
        LongOpenHashSet read = new LongOpenHashSet();
        List<int[]> at;
        Collection<List<Integer>> l;
        Town.READ.set(read);
        try { at = house(t, h); l = House.of(t, at, CHARGE, kg, 1, null); } finally { Town.READ.remove(); }
        return new Answer(l.stream().map(p -> Town.key(p.get(0), p.get(1), p.get(2))).collect(Collectors.toSet()), read, when);
    }

    public static void main(String[] a) {
        Solid.strength = .4;
        int many = Integer.parseInt(a[0]);
        double kg = Double.parseDouble(a[1]), T = 200;
        double[] warn = {0, 1, 4, 10, 60};
        Town first = street();
        int[] size = IntStream.range(0, PLACE.length).map(h -> house(first, h).size()).toArray();
        System.out.println("street of " + PLACE.length + " houses, " + Arrays.toString(size) + " blocks, " + kg + " kg among them; all its work is " + Arrays.stream(size).sum() * PRICE + " s of a worker");
        double[][] late = new double[warn.length][many];
        int[] same = new int[warn.length], blind = new int[warn.length], spoiled = new int[warn.length], worked = new int[warn.length];
        int[] changes = {0};
        IntStream.range(0, many).parallel().forEach(k -> {
            Random r = new Random(77 + k);
            List<Change> c = new ArrayList<>();
            Town land = first.copy();
            List<int[]> all = new ArrayList<>();
            for (int h = 0; h < PLACE.length; h++) all.addAll(house(first, h));
            for (int i = 0; i < 12; i++) {
                double when = T - 60 * r.nextDouble() * r.nextDouble();
                int[] p = all.get(r.nextInt(all.size()));
                int kind = r.nextInt(3);
                c.add(kind == 0 ? new Change(when, p, Stuff.AIR) : kind == 1 ? new Change(when, new int[]{p[0], p[1] + 1, p[2]}, Stuffs.BRICK) : new Change(when, new int[]{r.nextInt(50) - 25, 0, r.nextInt(40) - 20}, Stuffs.MASONRY));
            }
            c.removeIf(q -> Arrays.equals(q.at, CHARGE));
            c.sort(Comparator.comparingDouble(Change::when));
            Town end = first.copy();
            for (Change q : c) end.set(q.at[0], q.at[1], q.at[2], q.to);
            List<Set<Long>> want = new ArrayList<>();
            for (int h = 0; h < PLACE.length; h++) want.add(work(end, h, T, kg).lost);
            for (int w = 0; w < warn.length; w++) {
                double t = T - warn[w];
                Answer[] got = new Answer[PLACE.length];
                int bad = 0, runs = 0;
                while (t < T) {
                    int h = -1;
                    for (int i = 0; i < got.length && h < 0; i++) { Answer g = got[i]; double now = t; if (g == null || c.stream().anyMatch(q -> q.when > g.begun && q.when <= now && g.read.contains(Town.key(q.at[0], q.at[1], q.at[2])))) { if (g != null) bad++; h = i; } }
                    if (h < 0) { double now = t; t = c.stream().mapToDouble(Change::when).filter(q -> q > now).min().orElse(T); continue; }
                    double took = size[h] * PRICE;
                    if (t + took > T) break;
                    Town at = first.copy();
                    for (Change q : c) if (q.when <= t) at.set(q.at[0], q.at[1], q.at[2], q.to);
                    got[h] = work(at, h, t, kg);
                    runs++;
                    t += took;
                }
                boolean ok = true, bl = true;
                double left = 0;
                for (int h = 0; h < got.length; h++) {
                    Answer g = got[h];
                    boolean good = g != null && c.stream().noneMatch(q -> q.when > g.begun && g.read.contains(Town.key(q.at[0], q.at[1], q.at[2])));
                    if (!good) left += size[h] * PRICE;
                    ok &= (good ? g.lost : work(end, h, T, kg).lost).equals(want.get(h));
                    if (g != null) bl &= g.lost.equals(want.get(h));
                }
                synchronized (same) { if (ok) same[w]++; if (bl) blind[w]++; spoiled[w] += bad; worked[w] += runs; changes[0] = c.size(); }
                late[w][k] = left;
            }
        });
        for (int w = 0; w < warn.length; w++) { double[] l = late[w].clone(); Arrays.sort(l); System.out.printf(Locale.ROOT, "said %2.0f s ahead: the same end in %d of %d; left to do at the burst %.1f s in the middle, %.1f at most; %.1f answers worked ahead a run, %.1f of them spoiled and worked again; CONTROL, spoiled answers kept: %d of %d the same%n", warn[w], same[w], many, l[many / 2], l[many - 1], worked[w] / (double) many, spoiled[w] / (double) many, blind[w], many); }
    }
}
