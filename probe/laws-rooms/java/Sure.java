package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/**
 * How many times the front's blow a house has to hold for the gas to be left out with the same answer. Houses with panes or without, alone and with a neighbour or a garden wall near by, a charge 1 to 40 blocks off, low and high. For each: what is lost with the gas and by the
 * front alone, and how many times the front's blow its weakest wall holds, by the share of open room the charge sees. Where the two answers differ, the house must not have been left out: the greatest number found there is the least that is safe. Args: charges a place, seed, "panes", "walls" or "shut": in and close by buildings of all kinds. -Dgreat: 50 to 450 kg.
 */
final class Sure {
    record Run(String name, double holds, int with, int without, boolean same, double costs) {}
    public static void main(String[] a) {
        int n = Integer.parseInt(a[0]);
        boolean great = Boolean.getBoolean("great");
        Random r = new Random(Long.parseLong(a[1]));
        List<Object[]> jobs = new ArrayList<>();
        Stuff[][] of = {{Stuffs.BOARDS, Stuffs.BOARDS}, {Stuffs.BRICK, Stuffs.CONCRETE}, {Stuffs.BRICK, Stuffs.BOARDS}, {Stuffs.MASONRY, Stuffs.BOARDS}, {Stuffs.LOG, Stuffs.BOARDS}};
        for (Stuff[] w : of) for (boolean panes : a[2].equals("panes") ? new boolean[]{true} : new boolean[]{false}) for (int by = 0; by < 3; by++) for (int off : great ? new int[]{25, 45, 70} : new int[]{4, 8, 12, 17, 23, 30}) for (int q = 0; q < n; q++) {
            Town t = Twenty.village(w[0], w[1]);
            // as it is built it has a pane every third block
            if (!panes) for (int[] p : Trial.blocks(t)) if (t.at(p[0], p[1], p[2]) == Stuffs.GLASS) t.set(p[0], p[1], p[2], w[0]);
            List<int[]> at = Trial.blocks(t);
            // what stands by is not listed: it throws back and shelters
            if (by == 1) t.box(-2, 0, -off - 3, 15, 5, -off - 3, Stuffs.BRICK);
            if (by == 2) t.box(-3, 0, -2, -3, 6, 12, Stuffs.BRICK).box(16, 0, -2, 16, 6, 12, Stuffs.BRICK);
            double kg = great ? 50 * Math.pow(9, r.nextDouble()) : Math.pow(19, r.nextDouble());
            jobs.add(new Object[]{w[0].name() + "/" + w[1].name() + (panes ? ", panes" : "") + new String[]{"", ", a wall behind the charge", ", walls on both sides"}[by] + ", " + off + " off", t, at, new int[]{r.nextInt(13), r.nextInt(4) == 0 ? 4 + r.nextInt(6) : 0, -off}, kg});
        }
        if (a[2].equals("shut")) {
            // in, under and close by buildings of all kinds, small charges too: where the gas has nowhere to go
            jobs.clear();
            Map<String, Town> in = new LinkedHashMap<>();
            in.put("cabin", Twenty.cabin()); in.put("cellar", Twenty.cellar()); in.put("garage", Twenty.garage()); in.put("hall", Twenty.hall()); in.put("glasshouse", Twenty.glasshouse()); in.put("villa", Twenty.villa()); in.put("stone tower", Buildings.tower());
            in.put("rampart", Twenty.rampart()); in.put("bridge", Twenty.bridge()); in.put("chimney", Twenty.chimney());
            for (Stuff w : new Stuff[]{Stuffs.BRICK, Stuffs.MASONRY, Stuffs.CONCRETE, Stuffs.BOARDS}) { Town t = Twenty.village(w, w == Stuffs.BOARDS ? w : Stuffs.CONCRETE); in.put("house of " + w.name(), t); }
            for (Stuff w : new Stuff[]{Stuffs.BRICK, Stuffs.MASONRY, Stuffs.CONCRETE}) { Town t = new Town().box(0, 0, 0, 8, 4, 8, w).box(1, 0, 1, 7, 3, 7, Stuff.AIR).box(4, 0, 0, 4, 1, 0, Stuff.AIR); in.put("shed of " + w.name(), t); in.put("yard of " + w.name(), new Town().box(0, 0, 0, 8, 4, 8, w).box(1, 0, 1, 7, 4, 7, Stuff.AIR)); }
            in.forEach((name, t) -> {
                List<int[]> at = Trial.blocks(t);
                int[] hi = new int[3];
                for (int[] p : at) for (int k = 0; k < 3; k++) hi[k] = Math.max(hi[k], p[k]);
                for (int q = 0; q < n; ) { int[] c = {r.nextInt(hi[0] + 5) - 2, r.nextInt(Math.min(hi[1] + 2, 12)), r.nextInt(hi[2] + 5) - 2}; if (t.at(c[0], c[1], c[2]).solid()) continue; jobs.add(new Object[]{name + " at " + Arrays.toString(c), t, at, c, .05 * Math.pow(380, r.nextDouble())}); q++; }
            });
        }
        List<Run> l = jobs.parallelStream().map(j -> {
            Town t = (Town) j[1]; List<int[]> at = (List<int[]>) j[2]; int[] c = (int[]) j[3]; double kg = (double) j[4];
            Blown.SURE = 0;
            long z = System.nanoTime();
            Stand s = Blown.stand(t, at);
            Blown b = new Blown(t, s, c, kg, 1);
            s.blow(b.broken, b.px, b.pz);
            double costs = (System.nanoTime() - z) / 1e9;
            Stand s2 = Blown.stand(t, at);
            Blown f = new Blown(t, s2, c, kg, 1, false, null, true);
            double lo = 0;
            double room = f.room(f.floor)[0];
            for (double k = .2; k < 60 && f.holds(Math.min(1e4, k / room)); k *= 1.1) lo = k;
            f.on(Double.MAX_VALUE);
            s2.blow(f.broken, f.px, f.pz);
            return new Run(String.format(Locale.ROOT, "%s, %.1f kg", j[0], kg), lo, s.lost(), s2.lost(), Arrays.equals(s.here, s2.here), costs);
        }).toList();
        System.out.println(l.size() + " runs, the gas changes the answer in " + l.stream().filter(q -> !q.same).count() + "; of those that hold the most:");
        l.stream().filter(q -> !q.same).sorted(Comparator.comparingDouble(q -> -q.holds)).limit(12).forEach(q -> System.out.printf(Locale.ROOT, "  holds %.2f times the front: %d with the gas, %d without; %s%n", q.holds, q.with, q.without, q.name));
        double all = l.stream().mapToDouble(q -> q.costs).sum();
        for (double k : new double[]{1.5, 2, 2.5, 3, 4, 5, 6, 8}) System.out.printf(Locale.ROOT, "left out from %.1f times on: %.0f %% of the houses, %.0f %% of the time, %d answers wrong%n", k, 100. * l.stream().filter(q -> q.holds >= k).count() / l.size(), 100 * l.stream().filter(q -> q.holds >= k).mapToDouble(q -> q.costs).sum() / all, l.stream().filter(q -> q.holds >= k && !q.same).count());
    }
}
