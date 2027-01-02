package ua.zentix.destruction.law;

import java.util.*;

/**
 * Twenty buildings with what is expected of each, written down on 1 January 2027 before any result of the three laws of the solid (laws-solid-a, -b, -c) was seen. Knows no law: a law is given the building and the cause
 * and answers with the blocks that are lost. Why each band is what it is: docs/design/laws/twenty.md.
 */
final class Twenty {
    /** What happens: blocks taken away, a charge of so many kg at a place, or the ground shaken by so many g twice a second along x for 5 s. */
    record Cause(int[] take, int[] at, double kg, double g) {
        static Cause take(int... box) { return new Cause(box, null, 0, 0); }
        static Cause charge(double kg, int... at) { return new Cause(null, at, kg, 0); }
        static Cause shake(double g) { return new Cause(null, null, 0, g); }
        public String toString() { return take != null ? "taken " + Arrays.toString(take) : at != null ? kg + " kg at " + Arrays.toString(at) : g + " g"; }
    }
    /** Of the blocks of this box (what was taken by hand not counted) between {@code low} and {@code high} are lost, as shares. */
    record Band(String what, int[] box, double low, double high) {}
    record Case(int building, String name, Town town, Cause cause, Band... bands) {}

    interface Law { Collection<int[]> lost(Town t, List<int[]> at, int[] take, int[] charge, double kg, double g, double fine); }

    static final int[] ALL = {-50, 0, -50, 90, 200, 90};
    static final Stuff B = Stuffs.BOARDS, L = Stuffs.LOG, K = Stuffs.BRICK, S = Stuffs.MASONRY, C = Stuffs.CONCRETE, G = Stuffs.GLASS, O = Stuff.AIR;

    static Band all(double lo, double hi) { return new Band("all", ALL, lo, hi); }
    static Band part(String what, double lo, double hi, int... box) { return new Band(what, box, lo, hi); }

    /** One storey of a house: walls three high, posts in the corners, a pane every third block, a floor over it. */
    static void storey(Town t, int x0, int y, int z0, int w, int d, Stuff wall, Stuff post, Stuff floor) {
        int x1 = x0 + w - 1, z1 = z0 + d - 1;
        t.box(x0, y, z0, x1, y + 2, z1, wall).box(x0 + 1, y, z0 + 1, x1 - 1, y + 2, z1 - 1, O);
        for (int x = x0 + 2; x < x1 - 1; x += 3) t.set(x, y + 1, z0, G).set(x, y + 1, z1, G);
        for (int z = z0 + 2; z < z1 - 1; z += 3) t.set(x0, y + 1, z, G).set(x1, y + 1, z, G);
        for (int x : new int[]{x0, x1}) for (int z : new int[]{z0, z1}) t.box(x, y, z, x, y + 2, z, post);
        t.box(x0, y + 3, z0, x1, y + 3, z1, floor);
    }

    static Town cabin() { Town t = new Town(); storey(t, 0, 0, 0, 8, 7, B, L, B); return t.box(4, 0, 0, 4, 1, 0, O); }

    static Town village(Stuff wall, Stuff floor) {
        Town t = new Town();
        for (int s = 0; s < 2; s++) { storey(t, 0, 4 * s, 0, 13, 9, wall, wall, floor); t.box(6, 4 * s, 1, 6, 4 * s + 2, 7, wall).box(6, 4 * s, 4, 6, 4 * s + 1, 4, O); }
        return t.box(3, 0, 0, 3, 1, 0, O);
    }

    static Town row() {
        Town t = new Town();
        for (int h = 0; h < 4; h++) for (int s = 0; s < 2; s++) { storey(t, 7 * h, 4 * s, 0, 8, 9, K, K, B); if (s == 0) t.box(7 * h + 3, 0, 0, 7 * h + 3, 1, 0, O); }
        return t;
    }

    static Town barn() {
        Town t = new Town().box(0, 0, 0, 30, 4, 14, B).box(1, 0, 1, 29, 4, 13, O).box(0, 5, 0, 30, 5, 14, B);
        for (int x = 0; x <= 30; x += 5) for (int z = 0; z <= 14; z += 7) t.box(x, 0, z, x, 4, z, L);
        return t.box(0, 0, 3, 0, 2, 4, O);
    }

    static Town stair() { Town t = new Town(); for (int i = 0; i < 16; i++) t.box(i, i, 0, i, i, 2, S).box(i, i + 1, 0, i, i + 1, 2, S); return t; }

    static Town plate() { return new Town().box(5, 0, 5, 5, 7, 5, S).box(0, 8, 0, 10, 8, 10, S); }

    static Town chimney() { Town t = new Town().box(0, 0, 0, 4, 27, 4, K).box(1, 0, 1, 3, 27, 3, O); return t; }

    static Town garage() {
        Town t = new Town();
        for (int s = 0; s < 3; s++) { for (int x = 0; x <= 20; x += 5) for (int z = 0; z <= 20; z += 5) t.box(x, 4 * s, z, x, 4 * s + 2, z, C); t.box(0, 4 * s + 3, 0, 20, 4 * s + 3, 20, C); }
        return t;
    }

    static Town block() {
        Town t = new Town();
        for (int s = 0; s < 7; s++) { storey(t, 0, 4 * s, 0, 25, 11, K, K, C); for (int x = 6; x < 24; x += 6) t.box(x, 4 * s, 1, x, 4 * s + 2, 9, K); t.box(1, 4 * s, 5, 23, 4 * s + 2, 5, K); for (int x = 3; x < 24; x += 6) t.box(x, 4 * s, 5, x, 4 * s + 1, 5, O); }
        return t;
    }

    static Town bridge() { Town t = new Town().box(0, 7, 0, 40, 7, 4, S); for (int x = 0; x <= 40; x += 8) t.box(x, 0, 0, x, 6, 4, S); return t; }

    static Town glasshouse() {
        Town t = new Town().box(0, 0, 0, 12, 3, 6, G).box(1, 0, 1, 11, 3, 5, O).box(0, 4, 0, 12, 4, 6, G);
        for (int x = 0; x <= 12; x += 3) t.box(x, 0, 0, x, 4, 0, L).box(x, 0, 6, x, 4, 6, L).box(x, 4, 0, x, 4, 6, L);
        return t.box(0, 4, 0, 12, 4, 0, L).box(0, 4, 6, 12, 4, 6, L);
    }

    static Town watch() {
        Town t = new Town();
        for (int x : new int[]{0, 6}) for (int z : new int[]{0, 6}) t.box(x, 0, z, x, 11, z, L);
        t.box(0, 12, 0, 6, 12, 6, B).box(0, 13, 0, 6, 13, 6, B).box(1, 13, 1, 5, 13, 5, O);
        return t;
    }

    static Town rampart() { return new Town().box(0, 0, 0, 24, 6, 2, S); }

    static Town villa() {
        Town t = new Town();
        storey(t, 0, 0, 0, 17, 8, B, L, B);
        storey(t, 0, 0, 7, 8, 13, B, L, B);
        t.box(1, 0, 7, 6, 2, 7, B).box(3, 0, 7, 3, 1, 7, O).box(8, 0, 1, 8, 2, 6, B).box(8, 0, 3, 8, 1, 3, O);
        for (int x = 9; x <= 16; x += 7) t.box(x, 0, 12, x, 2, 12, L);
        return t.box(8, 3, 8, 16, 3, 12, B).box(12, 0, 0, 12, 1, 0, O);
    }

    static Town hall() { Town t = new Town(); t.box(0, 0, 0, 14, 5, 24, K).box(1, 0, 1, 13, 5, 23, O).box(0, 6, 0, 14, 6, 24, B); for (int z = 4; z < 24; z += 4) t.box(0, 6, z, 14, 6, z, L); for (int z = 2; z < 23; z += 4) t.box(0, 2, z, 0, 3, z, G).box(14, 2, z, 14, 3, z, G); return t.box(7, 0, 0, 7, 2, 0, O); }

    static Town cellar() {
        Town t = new Town().box(0, 0, 0, 12, 3, 10, S).box(1, 0, 1, 11, 3, 9, O).box(0, 4, 0, 12, 4, 10, S);
        for (int z = 2; z <= 8; z += 3) for (int x = 3; x <= 9; x += 3) t.box(x, 0, z, x, 3, z, S);
        for (int s = 0; s < 2; s++) storey(t, 0, 5 + 4 * s, 0, 13, 11, B, L, B);
        return t.box(0, 0, 4, 0, 1, 4, O);
    }

    /** What the twenty are, in order; a case of a building's own number may have more than one cause. */
    static List<Case> cases() {
        Town cabin = cabin(), brick = village(K, C), stone = village(S, B), row = row(), barn = barn(), stair = stair(), plate = plate(), chimney = chimney(), garage = garage(), block = block(), bridge = bridge(), glass = glasshouse(), watch = watch(), rampart = rampart(), villa = villa(), hall = hall(), cellar = cellar(), tower = Buildings.tower(), cottage = Buildings.cottage(), posts = Trial.storeys(2);
        List<Case> l = new ArrayList<>();
        l.add(new Case(1, "cabin, one room, charge in it", cabin, Cause.charge(1, 3, 0, 3), all(.25, 1)));
        l.add(new Case(1, "cabin, charge 6 m off", cabin, Cause.charge(1, 4, 0, -6), all(0, .25)));
        l.add(new Case(2, "brick house", brick, Cause.charge(1, 3, 0, 4), all(0, .15), part("upper floor", 0, .1, 0, 4, 0, 12, 7, 8)));
        l.add(new Case(2, "brick house, the heaviest block", brick, Cause.charge(19, 3, 0, 4), all(.2, 1)));
        l.add(new Case(3, "stone house, board floors", stone, Cause.charge(1, 3, 0, 4), all(.01, .35), part("other room's outer wall", 0, .25, 12, 0, 0, 12, 6, 8)));
        l.add(new Case(4, "terrace of four, the second", row, Cause.charge(1, 10, 0, 4), all(.01, .3), part("fourth house", 0, .03, 22, 0, 0, 28, 7, 8)));
        l.add(new Case(4, "terrace of four, 5 kg", row, Cause.charge(5, 10, 0, 4), all(.05, .7), part("fourth house", 0, .1, 22, 0, 0, 28, 7, 8)));
        l.add(new Case(5, "barn loses a middle post", barn, Cause.take(15, 0, 7, 15, 4, 7), all(0, .15), part("ends", 0, 0.01, 0, 0, 0, 7, 5, 14)));
        l.add(new Case(6, "free stair, an edge block of its foot mined", stair, Cause.take(2, 2, 0, 2, 2, 0), all(0, .06)));
        l.add(new Case(7, "plate on one post, a rim block mined", plate, Cause.take(0, 8, 5, 0, 8, 5), all(0, .03)));
        l.add(new Case(7, "plate on one post, the post gone", plate, Cause.take(5, 1, 5, 5, 6, 5), part("plate", .95, 1, 0, 8, 0, 10, 8, 10)));
        l.add(new Case(8, "chimney, over half its foot", chimney, Cause.take(0, 0, 0, 4, 2, 2), part("over the cut", .7, 1, 0, 3, 0, 4, 27, 4)));
        l.add(new Case(8, "chimney, one block of its foot", chimney, Cause.take(2, 0, 0, 2, 0, 0), all(0, .01)));
        l.add(new Case(9, "garage loses a middle post", garage, Cause.take(10, 0, 10, 10, 2, 10), all(0, .35), part("outer bays", 0, .05, 0, 0, 0, 4, 11, 20)));
        l.add(new Case(10, "seven storeys, 5 kg in a corner flat of the third", block, Cause.charge(5, 3, 8, 2), all(0, .3), part("other end", 0, .02, 13, 0, 0, 24, 27, 10)));
        l.add(new Case(11, "stone bridge loses a pier", bridge, Cause.take(16, 0, 0, 16, 6, 4), all(.02, .45), part("far spans", 0, .02, 26, 0, 0, 40, 7, 4)));
        l.add(new Case(12, "glasshouse, 1 kg 8 m off", glass, Cause.charge(1, 6, 0, -8), part("posts and rails at the back", 0, .1, 0, 0, 6, 12, 4, 6), all(.05, .8)));
        l.add(new Case(13, "watchtower, two legs of one side", watch, Cause.take(0, 0, 0, 0, 3, 6), part("platform", .8, 1, 0, 12, 0, 6, 13, 6)));
        l.add(new Case(14, "rampart, 1 kg against it", rampart, Cause.charge(1, 12, 0, -1), all(0, .03)));
        l.add(new Case(14, "rampart, 19 kg against it", rampart, Cause.charge(19, 12, 0, -1), all(0, .35), part("ends", 0, .05, 0, 0, 0, 4, 6, 2)));
        l.add(new Case(15, "wooden villa with a wing", villa, Cause.charge(1, 4, 0, 14), all(.05, .7), part("other end", 0, .15, 12, 0, 0, 16, 3, 7)));
        l.add(new Case(16, "brick hall, wooden roof", hall, Cause.charge(1, 7, 0, 5), all(0, .4), part("far gable", 0, .1, 0, 0, 24, 14, 5, 24)));
        l.add(new Case(17, "wooden house on a stone cellar, in the cellar", cellar, Cause.charge(1, 7, 0, 3), all(0, .4), part("cellar's outer walls", 0, .25, 0, 0, 0, 12, 3, 0)));
        l.add(new Case(18, "tower, a pane's column of its foot", tower, Cause.take(3, 0, 0, 3, 1, 0), all(0, .01)));
        l.add(new Case(18, "tower, 1 kg in its foot", tower, Cause.charge(1, 3, 0, 3), all(0, .15)));
        l.add(new Case(19, "cottage in a light shake", cottage, Cause.shake(.1), all(0, .01)));
        l.add(new Case(20, "five storeys with infill, a light shake", posts, Cause.shake(.05), all(0, .01)));
        l.add(new Case(20, "five storeys with infill, a violent shake", posts, Cause.shake(1), all(.05, 1)));
        return l;
    }

    static List<int[]> blocks(Town t) { return Trial.blocks(t); }

    /** Each case's bands, one line a case; what a law cannot say at all counts as out. */
    static int judge(Law law, java.util.function.Consumer<String> say) {
        List<Case> l = cases();
        String[] out = new String[l.size()];
        boolean[] ok = new boolean[l.size()];
        java.util.stream.IntStream.range(0, l.size()).parallel().forEach(i -> {
            Case c = l.get(i);
            List<int[]> at = blocks(c.town);
            long z = System.nanoTime();
            Collection<int[]> lost;
            try { lost = law.lost(c.town, at, c.cause.take, c.cause.at, c.cause.kg, c.cause.g, 1); } catch (UnsupportedOperationException e) { out[i] = String.format(Locale.ROOT, "OUT  %2d %-52s cannot be said", c.building, c.name); return; }
            StringBuilder s = new StringBuilder();
            ok[i] = true;
            for (Band b : c.bands) {
                long of = at.stream().filter(p -> in(b.box, p) && !(c.cause.take != null && in(c.cause.take, p))).count(), gone = lost.stream().filter(p -> in(b.box, p) && !(c.cause.take != null && in(c.cause.take, p))).count();
                double q = of == 0 ? 0 : (double) gone / of;
                boolean in = q >= b.low - 1e-9 && q <= b.high + 1e-9;
                ok[i] &= in;
                s.append(String.format(Locale.ROOT, " | %s %d of %d = %.0f %% (%.0f to %.0f)%s", b.what, gone, of, 100 * q, 100 * b.low, 100 * b.high, in ? "" : " <-"));
            }
            out[i] = String.format(Locale.ROOT, "%s %2d %-52s%s  [%.1f s]", ok[i] ? "ok  " : "OUT ", c.building, c.name, s, (System.nanoTime() - z) / 1e9);
        });
        int n = 0;
        for (int i = 0; i < out.length; i++) { say.accept(out[i]); if (ok[i]) n++; }
        say.accept(n + " of " + out.length + " in their bands");
        return n;
    }

    static boolean in(int[] b, int[] p) { return p[0] >= b[0] && p[1] >= b[1] && p[2] >= b[2] && p[0] <= b[3] && p[1] <= b[4] && p[2] <= b[5]; }

    /** The plans, to look at: size and a front view. */
    public static void main(String[] a) {
        Set<Integer> seen = new HashSet<>();
        for (Case c : cases()) {
            List<int[]> at = blocks(c.town);
            System.out.println(c.building + " " + c.name + ": " + at.size() + " blocks, " + c.cause);
            for (Band b : c.bands) { long of = at.stream().filter(p -> in(b.box, p)).count(); if (of == 0) throw new IllegalStateException("an empty band: " + b.what); }
            if (c.cause.at != null && c.town.at(c.cause.at[0], c.cause.at[1], c.cause.at[2]).solid()) throw new IllegalStateException("the charge is in a block");
        }
    }
}
