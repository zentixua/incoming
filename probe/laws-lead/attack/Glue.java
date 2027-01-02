package ua.zentix.destruction.law;

import java.util.*;

/** What pulls the ground: a light thing beside holds a tower that leans. And the same loss in one step and in two. */
final class Glue {
    public static void main(String[] a) {
        Stuff S = Site.S, B = Site.B, O = Site.O, K = Site.K;
        int[] one = {0, 0, 0, 3, 0, 4}, four = {0, 0, 0, 3, 3, 4};
        Odd.say("stone tower 5x5x26, foot row out but for one side, alone", tower(), one);
        for (int l : new int[]{1, 2, 3, 6}) Odd.say("  a path of boards " + l + " long, 5 wide, on the ground at that side", tower().box(5, 0, 0, 4 + l, 0, 4, B), one);
        Odd.say("  a path of stone 6 long", tower().box(5, 0, 0, 10, 0, 4, S), one);
        Odd.say("four rows out but for one side, alone", tower(), four);
        Odd.say("  a board hut 5x5 of 3.5 t beside it", tower().box(5, 0, 0, 9, 4, 4, B).box(6, 0, 1, 8, 3, 3, O), four);
        Odd.say("  a brick hut 5x5 beside it", tower().box(5, 0, 0, 9, 4, 4, K).box(6, 0, 1, 8, 3, 3, O), four);
        for (Site w : new Site[]{tower().box(5, 0, 0, 10, 0, 4, B), tower().box(5, 0, 0, 9, 4, 4, B).box(6, 0, 1, 8, 3, 3, O)}) Yard.one("  by the yardstick", w, w.at.containsKey("6 1 0") ? four : one);
        int n = 0, less = 0, more = 0; long d = 0; List<String> say = new ArrayList<>();
        List<Map.Entry<String, Site>> of = new ArrayList<>(Site.all().entrySet());
        for (int k = 0; k < 2500; k++) {
            Random r = new Random(k * 17L + 5);
            var e = of.get(r.nextInt(of.size()));
            List<int[]> l = e.getValue().list();
            int[][] b = new int[2][];
            int[] p = l.get(r.nextInt(l.size()));
            for (int q = 0; q < 2; q++) { int[] c = {p[0] + r.nextInt(7) - 3, p[1] + r.nextInt(3) - 1, p[2] + r.nextInt(7) - 3}; b[q] = new int[]{c[0] - r.nextInt(3), c[1] - r.nextInt(2), c[2] - r.nextInt(3), c[0] + r.nextInt(3), c[1] + r.nextInt(2), c[2] + r.nextInt(3)}; }
            Stand x = e.getValue().stand(), y = e.getValue().stand();
            Mono.cut(x, b[0]); Mono.cut(x, b[1]);
            for (int i = 0; i < y.n; i++) for (int[] c : b) if (y.x[i] >= c[0] && y.y[i] >= c[1] && y.z[i] >= c[2] && y.x[i] <= c[3] && y.y[i] <= c[4] && y.z[i] <= c[5]) y.here[i] = false;
            y.settle();
            n++;
            int q = x.lost() - y.lost();
            if (Math.abs(q) > Math.max(5, x.n / 50)) { if (q > 0) more++; else less++; say.add(String.format("%04d %s %s then %s: %d, at once %d of %d", Math.abs(q), e.getKey(), Arrays.toString(b[0]), Arrays.toString(b[1]), x.lost(), y.lost(), x.n)); }
        }
        say.sort(Comparator.reverseOrder());
        say.stream().limit(5).forEach(q -> System.out.println("  " + q));
        System.out.printf("two steps against one: %d tries, two lose clearly more %d, clearly less %d%n", n, more, less);
    }
    static Site tower() { return new Site().box(0, 0, 0, 4, 25, 4, Site.S).box(1, 0, 1, 3, 25, 3, Site.O); }
}
