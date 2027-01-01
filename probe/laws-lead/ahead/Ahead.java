package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/**
 * A burst said ahead is worked ahead, by the real front, air and solid. A street of houses round a charge; one worker takes the houses from the nearest outwards. What a house answers hangs on nothing but its own blocks and what the front
 * brings to each of its faces, so that is the answer's name: when a block changes anywhere the front is worked again (cheap), and a house whose name is still the same keeps its answer. At the burst what has no answer under its name of
 * that moment is worked; that is the lateness. The end must be the one of a burst nobody announced. (First tried by the places an answer had asked about: right too, but the front asks about the whole street, so every change spoiled all:
 * results/ahead-by-place.txt.) The worker's clock is made of work, so that a run can be repeated.
 */
final class Ahead {
    record Change(double when, int[] at, Stuff to) {}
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

    /** The front for one house: from some 12 to 24 ms a chunk; its share of a worker's time. */
    static final double LOOK = .02;
    static final Map<String, Set<Long>> DONE = new java.util.concurrent.ConcurrentHashMap<>();

    static String name(Town t, int h, double kg) {
        List<int[]> at = house(t, h);
        House b;
        synchronized (House.class) { b = new House(t, at, CHARGE, kg, .8); }
        StringBuilder s = new StringBuilder(h + "");
        for (int[] p : Quick.sorted(at)) s.append(p[0]).append(',').append(p[1]).append(',').append(p[2]).append(t.at(p[0], p[1], p[2]).name());
        // the order of blocks inside an answer is its own, so the numbers by block and face can be laid side by side
        s.append(Arrays.toString(b.peak)).append(Arrays.toString(b.lasts)).append(Arrays.toString(b.comes)).append(b.due).append(b.burns);
        try { return new java.math.BigInteger(1, java.security.MessageDigest.getInstance("SHA-256").digest(s.toString().getBytes())).toString(36); } catch (java.security.GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    static Set<Long> work(Town t, int h, double kg) { return House.of(t, house(t, h), CHARGE, kg, 1, null).stream().map(p -> Town.key(p.get(0), p.get(1), p.get(2))).collect(Collectors.toSet()); }

    static Town land(Town first, List<Change> c, double until) { Town t = first(); for (Change q : c) if (q.when <= until) t.set(q.at[0], q.at[1], q.at[2], q.to); return t; }
    static Town first() { return street(); }

    public static void main(String[] a) {
        Solid.strength = .4;
        int many = Integer.parseInt(a[0]);
        double kg = Double.parseDouble(a[1]), T = 200;
        double[] warn = {0, 1, 4, 10, 30, 60};
        Town first = street();
        int[] size = IntStream.range(0, PLACE.length).map(h -> house(first, h).size()).toArray();
        double whole = Arrays.stream(size).sum() * PRICE;
        System.out.println("street of " + PLACE.length + " houses, " + Arrays.toString(size) + " blocks, " + kg + " kg among them; all its work is " + whole + " s of a worker");
        for (int busy : new int[]{2, 12}) {
            double[][] late = new double[warn.length][many];
            int[] same = new int[warn.length], blind = new int[warn.length], worked = new int[warn.length], wasted = new int[warn.length];
            IntStream.range(0, many).parallel().forEach(k -> {
                Random r = new Random(77 + k);
                List<Change> c = new ArrayList<>();
                List<int[]> all = new ArrayList<>();
                for (int h = 0; h < PLACE.length; h++) all.addAll(house(first, h));
                for (int i = 0; i < busy; i++) {
                    double when = T - 60 * r.nextDouble() * r.nextDouble();
                    int[] p = all.get(r.nextInt(all.size()));
                    int kind = r.nextInt(3);
                    c.add(kind == 0 ? new Change(when, p, Stuff.AIR) : kind == 1 ? new Change(when, new int[]{p[0], p[1] + 1, p[2]}, Stuffs.BRICK) : new Change(when, new int[]{r.nextInt(50) - 25, 0, r.nextInt(40) - 20}, Stuffs.MASONRY));
                }
                c.removeIf(q -> Arrays.equals(q.at, CHARGE));
                c.sort(Comparator.comparingDouble(Change::when));
                Town end = land(first, c, T);
                // names of the street after each change, and what each answers
                List<Double> times = new ArrayList<>(List.of(-1.));
                for (Change q : c) times.add(q.when);
                String[][] name = new String[times.size()][PLACE.length];
                for (int i = 0; i < name.length; i++) { Town t = land(first, c, times.get(i)); for (int h = 0; h < PLACE.length; h++) { int g = h; name[i][h] = name(t, h, kg); DONE.computeIfAbsent(name[i][h], q -> work(t, g, kg)); } }
                List<Set<Long>> want = new ArrayList<>();
                for (int h = 0; h < PLACE.length; h++) want.add(work(end, h, kg));
                for (int w = 0; w < warn.length; w++) {
                    double t = T - warn[w];
                    Map<String, Set<Long>> has = new HashMap<>();
                    String[] latest = new String[PLACE.length];
                    int seen = -1, runs = 0;
                    while (t < T) {
                        int now = 0;
                        while (now + 1 < times.size() && times.get(now + 1) <= t) now++;
                        if (now != seen) { seen = now; t += LOOK * PLACE.length; continue; }
                        int h = -1;
                        for (int i = 0; i < PLACE.length && h < 0; i++) if (!has.containsKey(name[now][i])) h = i;
                        if (h < 0) { double at = t; t = times.stream().mapToDouble(q -> q).filter(q -> q > at).min().orElse(T); continue; }
                        double took = size[h] * PRICE;
                        if (t + took > T) break;
                        has.put(name[now][h], DONE.get(name[now][h]));
                        latest[h] = name[now][h];
                        runs++;
                        t += took;
                    }
                    boolean ok = true, bl = true;
                    double left = LOOK * PLACE.length;
                    int used = 0;
                    for (int h = 0; h < PLACE.length; h++) {
                        String n = name[name.length - 1][h];
                        Set<Long> got = has.get(n);
                        if (got == null) left += size[h] * PRICE; else used++;
                        ok &= (got == null ? want.get(h) : got).equals(want.get(h));
                        if (latest[h] != null) bl &= DONE.get(latest[h]).equals(want.get(h));
                    }
                    synchronized (same) { if (ok) same[w]++; if (bl) blind[w]++; worked[w] += runs; wasted[w] += runs - used; }
                    late[w][k] = left;
                }
            });
            System.out.println(busy + " blocks changed in the last minute, two of three of them in the houses, half of them in the last 11 s");
            for (int w = 0; w < warn.length; w++) { double[] l = late[w].clone(); Arrays.sort(l); System.out.printf(Locale.ROOT, "  said %2.0f s ahead: the same end in %d of %d; left to do at the burst %.1f s in the middle, %.1f at most, of %.1f; %.1f houses worked ahead a run, %.1f for nothing; CONTROL, no name asked: %d of %d the same%n", warn[w], same[w], many, l[many / 2], l[many - 1], whole, worked[w] / (double) many, wasted[w] / (double) many, blind[w], many); }
        }
    }
}
