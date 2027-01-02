package ua.zentix.destruction.law;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;
/** attack */
public final class Atk {
    static final int F = 12, W = 26;
    static final Stuff WATER = new Stuff("water", Stuff.Form.VOID, 1000, 1, 0, 0, 0, 0, Cut.EARTH, false, 0, Stuff.Hold.NONE);
    interface Land { int top(int x, int z); }
    static Town land(Land l) { Town t = new Town(); for (int x = -W; x <= W + 12; x++) for (int z = -W; z <= W; z++) { int h = l.top(x, z); if (h > 0) t.box(x, 0, z, x, h - 1, z, Stuffs.SOIL); } return t; }
    static List<int[]> put(Town on, Town h, int up) { List<int[]> l = new ArrayList<>(); for (int[] p : Trial.blocks(h)) { on.set(p[0], p[1] + up, p[2], h.at(p[0], p[1], p[2])); l.add(new int[]{p[0], p[1] + up, p[2]}); } return l; }
    static Town brick() { return Twenty.village(Stuffs.BRICK, Stuffs.CONCRETE); }
    static String burst(Cells t, List<int[]> at, double kg, int... c) {
        long z = System.nanoTime();
        try {
            List<Blown.Gone> g = Blown.burst(t, at, c[0], c[1], c[2], kg);
            int blown = 0, soil = 0; for (Blown.Gone q : g) { if (!q.fell()) blown++; if (t.at(q.x(), q.y(), q.z()).natural()) soil++; }
            return String.format(Locale.ROOT, "%d lost (%d by push, %d natural) of %d, %.1f s", g.size(), blown, soil, at.size(), (System.nanoTime() - z) / 1e9);
        } catch (Throwable e) { return "THROWS " + e + " at " + (e.getStackTrace().length > 0 ? e.getStackTrace()[0] : ""); }
    }
    static void say(String n, String v) { System.out.println(n + ": " + v); System.out.flush(); }
    static double shake(Cells t, List<int[]> at, int way, Set<Long> own) {
        double from = .02;
        for (double by : new double[]{1.2, 1.02}) for (double g = from; ; g *= by) { if (g > 8) return 8; Stand s = Blown.stand(t, at); s.shake(g, way); int n = 0; for (int i = 0; i < s.n; i++) if (!s.here[i] && own.contains(Town.key(s.x[i], s.y[i], s.z[i]))) n++; if (4 * n <= own.size()) continue; if (by < 1.1) return g; from = g / by; break; }
        return 8;
    }
    static Set<Long> keys(Collection<int[]> l) { Set<Long> s = new HashSet<>(); for (int[] p : l) s.add(Town.key(p[0], p[1], p[2])); return s; }
    static List<int[]> soil(Town t, int x0, int y0, int z0, int x1, int y1, int z1) { List<int[]> l = new ArrayList<>(); for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) if (t.at(x, y, z).natural()) l.add(new int[]{x, y, z}); return l; }
    static List<int[]> plus(List<int[]> a, List<int[]> b) { Set<Long> k = keys(a); List<int[]> l = new ArrayList<>(a); for (int[] p : b) if (k.add(Town.key(p[0], p[1], p[2]))) l.add(p); return l; }

    static void water() {
        for (double kg : new double[]{8}) {
            Town t = land((x, z) -> F); t.box(13, F - 3, -6, 20, F - 1, 14, WATER); List<int[]> b = put(t, brick(), F);
            for (int y : new int[]{F + 1, F, F - 1, F - 2}) say("pool beside the house, water top at F-1, charge " + kg + " kg at x 15, y F" + (y - F), burst(t, b, kg, 15, y, 4));
            for (int q = 0; q < 6; q++) {
                Town u = land((x, z) -> F); List<int[]> h = put(u, brick(), F);
                String n = new String[]{"nothing", "water curtain 1 thick", "soil wall 1 thick, unlisted", "soil wall 1 thick, listed", "glass pane, unlisted", "brick wall 1 thick, unlisted"}[q];
                Stuff s = q == 0 ? Stuff.AIR : q == 1 ? WATER : q < 4 ? Stuffs.SOIL : q == 4 ? Stuffs.GLASS : Stuffs.BRICK;
                if (q > 0) u.box(15, F, -6, 15, F + 9, 14, s);
                if (q == 3) h = plus(h, soil(u, 15, F, -6, 15, F + 9, 14));
                say("between charge 19 kg (x 17) and house (wall x 12): " + n, burst(u, h, 19, 17, F, 4));
            }
            // one source of water in the room, and the pane inside
            Town u = land((x, z) -> F); List<int[]> h = put(u, brick(), F); u.set(3, F, 4, WATER);
            say("charge 4 kg in a block of water on the floor of the room", burst(u, h, 4, 3, F, 4));
            u.set(3, F, 4, Stuff.AIR); say("the same without water", burst(u, h, 4, 3, F, 4));
        }
    }
    static void mono() {
        for (int q = 0; q < 3; q++) {
            StringBuilder b = new StringBuilder();
            for (double kg : new double[]{1, 2, 3, 4, 5, 6, 8, 11, 15, 19, 30}) {
                Town u = land((x, z) -> q0(x)); List<int[]> h = new ArrayList<>(); int[] c = {3, F, 4};
                if (q < 2) { u = land((x, z) -> F - 5); if (q == 0) u.box(-W, F - 5, -W, W + 12, F - 4, W, WATER); Town g = new Town().box(0, 4, 0, 12, 4, 8, Stuffs.BOARDS); for (int x = 0; x <= 12; x += 4) for (int z = 0; z <= 8; z += 4) g.box(x, 0, z, x, 3, z, Stuffs.LOG); h.addAll(put(u, g, F - 5)); h.addAll(put(u, brick(), F)); }
                else { u = land((x, z) -> x >= 13 ? F + 3 : F); h = put(u, brick(), F); }
                List<Blown.Gone> g = Blown.burst(u, h, c[0], c[1], c[2], kg);
                b.append(String.format(Locale.ROOT, " %.0f:%d(%d)", kg, g.size(), g.stream().filter(p -> !p.fell()).count()));
            }
            say(new String[]{"stilts over water, inside", "stilts over dry land, inside", "leaning on a bank 3, inside"}[q] + ", kg:lost(by push)", b.toString());
        }
    }
    static int q0(int x) { return F; }
    static void stand() {
        // a tower 5x5x24 of brick and what props it
        for (int q = 0; q < 8; q++) {
            String n = new String[]{"free", "soil step 1 high on +x", "soil pillar 1x1, 12 high, at +x, unlisted", "the same pillar listed", "one soil block at height 20, unlisted (on a brick post)", "the same block listed", "cliff 12 at +x", "one leaf-thin: 1x1 soil pillar 24 high"}[q];
            Town t = land((x, z) -> F); Town w = new Town(); for (int y = 0; y < 24; y++) for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) if (x % 4 == 0 || z % 4 == 0) w.set(x, y, z, Stuffs.BRICK);
            List<int[]> own = put(t, w, F), b = own;
            if (q == 1) t.box(5, F, -8, 20, F, 12, Stuffs.SOIL);
            if (q == 2 || q == 3) t.box(5, F, 2, 5, F + 11, 2, Stuffs.SOIL);
            if (q == 3) b = plus(own, soil(t, 5, F, 2, 5, F + 11, 2));
            if (q == 4 || q == 5) { t.box(5, F, 2, 5, F + 19, 2, Stuffs.FENCE); t.set(5, F + 20, 2, Stuffs.SOIL); b = plus(own, IntStream.range(0, 20).mapToObj(y -> new int[]{5, F + y, 2}).toList()); }
            if (q == 5) b = plus(b, List.of(new int[]{5, F + 20, 2}));
            if (q == 6) t.box(5, F, -8, 20, F + 11, 12, Stuffs.SOIL);
            if (q == 7) t.box(5, F, 2, 5, F + 23, 2, Stuffs.SOIL);
            // its foot on the side of the prop mined: three rows of x = 4, y 0..1 and the walls to x = 2
            Stand s = Blown.stand(t, b); int took = 0;
            for (int[] p : own) if (p[1] < F + 2 && p[0] >= 2) { s.lose(p[0], p[1], p[2]); took++; }
            s.settle(); int f = 0; Set<Long> k = keys(own); for (int i = 0; i < s.n; i++) if (!s.here[i] && k.contains(Town.key(s.x[i], s.y[i], s.z[i]))) f++;
            say("tower 5x5x24, " + n, String.format(Locale.ROOT, "shake along x %.2f g, along z %.2f g; foot mined on the prop's side (%d): %d of %d gone", shake(t, b, 0, k), shake(t, b, 4, k), took, f, own.size()));
        }
    }
    static void cliff() {
        // platforms stuck to a cliff
        for (Stuff rock : new Stuff[]{Stuffs.SOIL, Stuffs.ROCK}) for (int q = 0; q < 5; q++) {
            Town t = new Town(); t.box(0, 0, -12, 8, 30, 20, rock);
            Town h = new Town(); String n;
            if (q == 0) { n = "balcony of boards 5x3"; h.box(9, 15, 0, 11, 15, 4, Stuffs.BOARDS); }
            else if (q == 1) { n = "concrete slab 9 wide, 6 out"; h.box(9, 15, 0, 14, 15, 8, Stuffs.CONCRETE); }
            else if (q == 2) { n = "brick house hung on the cliff"; h.box(9, 15, 0, 15, 19, 8, Stuffs.BRICK).box(10, 16, 1, 14, 18, 7, Stuff.AIR); }
            else if (q == 3) { n = "bridge of boards 14 long, cliff to cliff"; h.box(9, 15, 0, 22, 15, 2, Stuffs.BOARDS); t.box(23, 0, -12, 31, 30, 20, rock); }
            else { n = "iron beam 1x1, 16 out"; h.box(9, 15, 0, 24, 15, 0, Stuffs.METAL); }
            List<int[]> b = new ArrayList<>(); for (int[] p : Trial.blocks(h)) { t.set(p[0], p[1], p[2], h.at(p[0], p[1], p[2])); b.add(p); }
            StringBuilder o = new StringBuilder();
            for (int m = 0; m < 2; m++) {
                List<int[]> at = m == 0 ? b : plus(b, soil(t, 6, 10, -3, q == 3 ? 26 : 8, 22, 11));
                Stand s = Blown.stand(t, at); s.settle(); o.append(m == 0 ? " unlisted: " : "; listed: ").append("untouched falls ").append(s.lost());
                // each single block taken: the most that falls
                int most = 0; int[] w = null; int over = 0;
                for (int[] p : b) { Stand u = Blown.stand(t, at); u.lose(p[0], p[1], p[2]); u.settle(); int l = u.lost(); if (l > 3) over++; if (l > most) { most = l; w = p; } }
                o.append(", one block mined: at most ").append(most).append(" at ").append(Arrays.toString(w)).append(", ").append(over).append(" blocks take >3");
            }
            say((rock == Stuffs.SOIL ? "soil cliff, " : "rock cliff, ") + n + " (" + b.size() + ")", o.toString());
        }
    }
    static void rock() {
        for (Stuff wall : new Stuff[]{Stuffs.ROCK, Stuffs.MASONRY}) for (int q = 0; q < 4; q++) {
            Town t = land((x, z) -> q0(x)); if (q == 1 || q == 2) t.box(13, F, -10, 25, F + 11, 18, Stuffs.SOIL); if (q == 3) t.box(13, F, 4, 13, F + 7, 4, Stuffs.SOIL);
            List<int[]> b = put(t, Twenty.village(wall, Stuffs.BOARDS), F), at = q == 2 ? plus(b, soil(t, 13, F - 3, -2, 16, F + 9, 10)) : b;
            for (double kg : new double[]{19}) { List<Blown.Gone> g = Blown.burst(t, at, 9, F, 4, kg); say("house of " + wall.name() + ", " + new String[]{"free", "bank 12 at its wall, unlisted", "the same listed", "a 1x1 pillar of soil at its wall, unlisted"}[q] + ", " + kg + " kg in the room by the bank", g.size() + " lost, of the bank wall (x 12) by push " + g.stream().filter(p -> p.x() == 12 && !p.fell()).count() + ", all " + g.stream().filter(p -> p.x() == 12).count() + ", opposite room wall x 6 by push " + g.stream().filter(p -> p.x() == 6 && !p.fell()).count()); }
        }
    }
    static void island() {
        for (int deep : new int[]{0, 1, 2, 4, 5}) for (int m : new int[]{2, 5}) {
            if (deep == 0 && m == 5) continue;
            Town t = new Town(); int y = 30; t.box(-5, y - 5, -5, 17, y - 1, 13, Stuffs.SOIL);
            List<int[]> b = put(t, brick(), y), at = deep == 0 ? b : plus(b, soil(t, -m, y - deep, -m, 12 + m, y, 8 + m));
            say("floating island 23x19x5 of soil, house on it, land listed " + deep + " deep, margin " + m + ", 19 kg inside", burst(t, at, 19, 3, y, 4));
        }
        for (int deep : new int[]{0, 1, 2, 3, 5}) {
            Town t = land((x, z) -> F); t.box(-4, F - 8, -4, 16, F - 3, 12, Stuff.AIR);
            List<int[]> b = put(t, brick(), F), at = deep == 0 ? b : plus(b, soil(t, -2, F - deep, -2, 14, F, 10));
            say("house over a cave, lid of 2 soil, listed " + deep + " deep, 19 kg inside", burst(t, at, 19, 3, F, 4));
            say("    the same, 19 kg in the cave", burst(t, at, 19, 3, F - 8, 4));
        }
    }
    static void height() {
        for (int q = 0; q < 4; q++) {
            StringBuilder o = new StringBuilder();
            for (int up = 0; up <= 8; up++) {
                Town t = land((x, z) -> F); if (q == 1) t.box(15, 0, 4, 15, F - 1, 4, Stuff.AIR); if (q == 2) t.box(15, 1, -20, 17, F - 1, 20, Stuff.AIR); if (q == 3) t.box(16, 1, -20, W + 12, F - 1, 20, Stuff.AIR);
                List<int[]> b = put(t, brick(), F);
                List<Blown.Gone> g = Blown.burst(t, b, 15, F + up - 3 < F && t.at(15, F + up - 3, 4).solid() ? F : F + up - 3, 4, 8);
                o.append(" ").append(up - 3).append(":").append(g.size());
            }
            say("8 kg 3 m from the wall, by height over the yard, " + new String[]{"plain", "over a shaft 1x1", "over a ravine 3 wide, 11 deep", "over a cliff"}[q], o.toString());
        }
    }
    static void cost() {
        Town a = land((x, z) -> F); List<int[]> b = put(a, brick(), F);
        say("plain, 19 kg inside", burst(a, b, 19, 3, F, 4));
        say("again", burst(a, b, 19, 3, F, 4));
        say("plain, 19 kg 30 up over the roof", burst(a, b, 19, 3, F + 38, 4));
        say("plain, 150 kg inside", burst(a, b, 150, 3, F, 4));
        say("plain, 500 kg inside", burst(a, b, 500, 3, F, 4));
        Town t = land((x, z) -> x >= 13 ? 90 : 90 - 60); Town w = new Town(); for (int y = 0; y < 60; y++) for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) if (x % 6 == 0 || z % 6 == 0 || y % 4 == 3) w.set(x + 6, y, z, x % 6 == 0 || z % 6 == 0 ? Stuffs.BRICK : Stuffs.BOARDS);
        List<int[]> h = put(t, w, 30);
        say("tower 7x7x60 against a cliff of 60, 19 kg inside at its foot", burst(t, h, 19, 9, 30, 3));
        say("the same listed 3 into the cliff", burst(t, plus(h, soil(t, 13, 30, -2, 15, 89, 8)), 19, 9, 30, 3));
        Town f = land((x, z) -> 30); List<int[]> h2 = put(f, w, 30); say("the same tower free", burst(f, h2, 19, 9, 30, 3));
    }
    static Town stilt(List<int[]> h) { Town u = land((x, z) -> F - 5); Town g = new Town().box(0, 4, 0, 12, 4, 8, Stuffs.BOARDS); for (int x = 0; x <= 12; x += 4) for (int z = 0; z <= 8; z += 4) g.box(x, 0, z, x, 3, z, Stuffs.LOG); h.addAll(put(u, g, F - 5)); h.addAll(put(u, brick(), F)); return u; }
    static void jump() {
        List<int[]> h = new ArrayList<>(); Town u = stilt(h); StringBuilder o = new StringBuilder();
        double lo = 3, hi = 4; int a = 83, b = 249;
        for (int k = 0; k < 7; k++) { double m = (lo + hi) / 2; int n = Blown.burst(u, h, 3, F, 4, m).size(); o.append(String.format(Locale.ROOT, " %.3f:%d", m, n)); if (n < 166) lo = m; else hi = m; }
        say("stilts, inside, where the loss leaps", o.toString());
        for (double kg : new double[]{lo, hi}) { o = new StringBuilder(); for (int[] w : new int[][]{{6, F - 5, 4}, {2, F - 5, 2}, {-2, F - 5, 4}, {14, F - 5, 4}}) { u.set(w[0], w[1], w[2], Stuffs.SOIL); o.append(" ").append(Arrays.toString(w)).append(":").append(Blown.burst(u, h, 3, F, 4, kg).size()); u.set(w[0], w[1], w[2], Stuff.AIR); } say(String.format(Locale.ROOT, "  %.3f kg, without %d; one block of soil put under or by it", kg, Blown.burst(u, h, 3, F, 4, kg).size()), o.toString()); }
        o = new StringBuilder(); lo = 8; hi = 11;
        for (int k = 0; k < 6; k++) { double m = (lo + hi) / 2; int n = Blown.burst(u, h, 3, F, 4, m).size(); o.append(String.format(Locale.ROOT, " %.3f:%d", m, n)); if (n > 210) lo = m; else hi = m; }
        say("stilts, inside, where more charge takes less", o.toString());
    }
    static void turn() {
        for (int q = 0; q < 2; q++) {
            Town t = q == 0 ? land((x, z) -> x >= 13 && x <= 22 && z >= 3 && z <= 5 || x < 13 ? F : F + 8) : land((x, z) -> F + (x > 14 ? 2 : 0)); if (q == 1) { t.box(14, 1, 2, 15, F + 2, 4, Stuff.AIR); t.box(10, F, -6, 20, F + 1, -3, WATER); }
            List<int[]> h = put(t, brick(), F); int[] c = q == 0 ? new int[]{17, F, 4} : new int[]{15, F - 2, 3}; StringBuilder o = new StringBuilder(); Set<Long> first = null;
            for (int k = 0; k < 8; k++) { int r = k;
                UnaryOperator<int[]> to = p -> { int x = r >= 4 ? -p[0] : p[0], z = p[2]; for (int i = 0; i < r % 4; i++) { int w = x; x = -z; z = w; } return new int[]{x, p[1], z}; }, back = p -> { int x = p[0], z = p[2]; for (int i = 0; i < r % 4; i++) { int w = x; x = z; z = -w; } return new int[]{r >= 4 ? -x : x, p[1], z}; };
                Cells w = (x, y, z) -> { int[] p = back.apply(new int[]{x, y, z}); return t.at(p[0], p[1], p[2]); }; int[] d = to.apply(c);
                Set<Long> g = keys(Blown.burst(w, h.stream().map(to).toList(), d[0], d[1], d[2], 19).stream().map(e -> back.apply(new int[]{e.x(), e.y(), e.z()})).toList()); if (first == null) first = g; Set<Long> y = new HashSet<>(g); y.removeAll(first); Set<Long> v = new HashSet<>(first); v.removeAll(g); o.append(" ").append(g.size()).append("/").append(y.size() + v.size()); }
            say(q == 0 ? "ravine to the wall, turned (lost/different)" : "pit and pool, turned", o.toString());
        }
    }
    static void lean() {
        for (int high : new int[]{12, 20, 32}) for (int q = 0; q < 4; q++) {
            Stuff wall = Stuffs.BRICK; Town w = new Town(); for (int y = 0; y < high; y++) for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) if (x % 6 == 0 || z % 6 == 0 || y % 4 == 3) w.set(x + 6, y, z, x % 6 == 0 || z % 6 == 0 ? wall : Stuffs.BOARDS);
            int qq = q; Town t = land((x, z) -> qq > 0 && x >= 13 ? F + high : F); if (q == 3) t.box(13, F, -W, W + 12, F + high - 1, W, Stuffs.ROCK);
            List<int[]> h = put(t, w, F); if (q == 2) h = plus(h, soil(t, 13, F, -2, 15, F + high - 1, 8));
            say("tower 7x7x" + high + ", " + new String[]{"free", "soil cliff as high, unlisted", "the same listed", "rock cliff, unlisted"}[q] + ", 19 kg in its foot", burst(t, h, 19, 9, F, 3));
        }
    }
    public static void main(String[] a) {
        for (String w : a) { long z = System.nanoTime(); say("== " + w, ""); switch (w) { case "water" -> water(); case "mono" -> mono(); case "stand" -> stand(); case "cliff" -> cliff(); case "rock" -> rock(); case "island" -> island(); case "height" -> height(); case "cost" -> cost(); case "lean" -> lean(); case "jump" -> jump(); case "turn" -> turn(); }
            System.out.printf("   %.0f s%n", (System.nanoTime() - z) / 1e9); }
    }
}
