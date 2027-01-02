package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** Wind on whole houses: ./run.sh Winds story | often | length | tornado | turned | found. */
final class Winds {
    record House(String name, Town town, Stuff roof) {}
    static final Stuff B = Stuffs.BOARDS, K = Stuffs.BRICK, S = Stuffs.MASONRY, C = Stuffs.CONCRETE;
    static List<House> six() {
        return List.of(new House("cottage", Buildings.cottage(), B), new House("hut of boards 7 x 7", Real.hut(7, 7, B), B), new House("judges' wood", Cases.wood(), B), new House("judges' stone, board floors", Cases.stone(), B),
                new House("brick 13 x 9, board floors", Twenty.village(K, B), B), new House("brick 13 x 9, concrete floors", Twenty.village(K, C), C));
    }
    static List<House> more() {
        List<House> l = new ArrayList<>(six());
        l.add(new House("cabin", Twenty.cabin(), B)); l.add(new House("barn", Cases.barn(), B)); l.add(new House("villa", Twenty.villa(), B)); l.add(new House("brick hall, board roof", Twenty.hall(), B));
        l.add(new House("glasshouse", Twenty.glasshouse(), Stuffs.GLASS)); l.add(new House("terrace", Twenty.row(), B));
        return l;
    }
    static double q(double v) { return .6 * v * v; }
    static double v(double q) { return Math.sqrt(q / .6); }
    static List<int[]> at(Town t) { return Trial.blocks(t, -4, 0, -4, 90, 90, 90); }
    static Set<Long> gone(Stand s) { Set<Long> g = new HashSet<>(); for (int i = 0; i < s.n; i++) if (!s.here[i]) g.add(Town.key(s.x[i], s.y[i], s.z[i])); return g; }
    static Stand of(Town t) { return Blown.stand(t, at(t)); }

    /** Under open sky, or under nothing but what is itself a step of the roof: roof; else a pane, a wall. */
    static String part(Stand s, int i) { if (s.stuff[i].form() == Stuff.Form.PANE) return "pane"; int a = s.at(s.x[i], s.y[i] + 1, s.z[i]); int b = s.at(s.x[i], s.y[i] - 1, s.z[i]); return a < 0 && (b < 0 || s.y[i] > 3) && (s.at(s.x[i] + 1, s.y[i], s.z[i]) >= 0 || s.at(s.x[i] - 1, s.y[i], s.z[i]) >= 0 || s.at(s.x[i], s.y[i], s.z[i] + 1) >= 0) ? "roof" : b < 0 && s.y[i] > 0 ? "floor" : "wall"; }

    static void story(House h, double wx, double wz) {
        Stand s = of(h.town);
        boolean[] was = new boolean[s.n];
        StringBuilder o = new StringBuilder();
        double[] half = {0};
        // what fell after the last telling belongs to it
        Runnable count = () -> { Map<String, Integer> m = new TreeMap<>(); int c = 0; for (int i = 0; i < s.n; i++) { if (!s.here[i]) c++; if (!s.here[i] && !was[i]) { m.merge(part(s, i), 1, Integer::sum); was[i] = true; } } if (!m.isEmpty()) o.append(m).append(' ').append(100 * c / s.n).append("%"); };
        s.told = (pa, went) -> { count.run(); if (half[0] == 0 && 2 * s.lost() > s.n) half[0] = v(pa); o.append(String.format(Locale.ROOT, "; %.0f m/s ", v(pa))); };
        s.wind(q(110), wx, wz, Stand.GUST);
        count.run();
        System.out.printf(Locale.ROOT, "%-30s %s%s%n", h.name, wx != 0 && wz != 0 ? "slant" : wx != 0 ? "x" : "z", o);
    }

    /** The eight sides, and what one gust of this speed takes of the house as it is. */
    static final double[][] EIGHT = IntStream.range(0, 8).mapToObj(k -> new double[]{Math.round(Math.cos(k * Math.PI / 4) * 1e6) / 1e6, Math.round(Math.sin(k * Math.PI / 4) * 1e6) / 1e6}).toArray(double[][]::new);
    static Set<Long> one(Town t, double v, double[] to, double seconds) { Stand s = of(t); s.wind(q(v), to[0], to[1], seconds); return gone(s); }
    /** What is left, listed anew, as land that slept and is looked at again. */
    static Stand again(Town t, Set<Long> gone) { List<int[]> l = at(t).stream().filter(p -> !gone.contains(Town.key(p[0], p[1], p[2]))).toList(); Cells left = (x, y, z) -> gone.contains(Town.key(x, y, z)) ? Stuff.AIR : t.at(x, y, z); return l.isEmpty() ? null : Blown.stand(left, l); }

    static String often(House h) {
        int worst = 0, slept = 0, slow = 0, flips = 0, asked = 0;
        for (double v : new double[]{35, 45, 50, 55, 60, 70, 85}) for (double[] to : new double[][]{EIGHT[0], EIGHT[2], EIGHT[1]}) {
            asked++;
            Stand s = of(h.town);
            s.wind(q(v), to[0], to[1], Stand.GUST);
            Set<Long> g = gone(s);
            // gusts of every strength up to it, then the same again
            for (int k = 0; k < 100; k++) s.wind(q(v * (.3 + .7 * ((k * 37 % 100) / 99.))), to[0], to[1], Stand.GUST);
            worst = Math.max(worst, s.lost() - g.size());
            Set<Long> all = new HashSet<>(g);
            for (int k = 0; k < 3; k++) { Stand r = again(h.town, all); if (r == null) break; r.wind(q(v), to[0], to[1], Stand.GUST); all.addAll(gone(r)); }
            slept = Math.max(slept, all.size() - g.size());
            Stand u = of(h.town);
            for (double w = 20; w < v; w++) u.wind(q(w), to[0], to[1], Stand.GUST);
            u.wind(q(v), to[0], to[1], Stand.GUST);
            Set<Long> ramp = gone(u);
            int d = Math.abs(ramp.size() - g.size());
            slow = Math.max(slow, d);
            if (10 * d > s.n) flips++;
        }
        return String.format("%-30s %4d blocks: a hundred gusts more take %d; looked at anew three times %d; raised by 1 m/s at a time differs by %d, over a tenth in %d of %d", h.name, at(h.town).size(), worst, slept, slow, flips, asked);
    }

    static String length(House h) {
        StringBuilder o = new StringBuilder(String.format("%-30s %4d blocks, the worse side:", h.name, at(h.town).size()));
        for (double v : new double[]{45, 60, 80}) { o.append(String.format(Locale.ROOT, "  %.0f m/s", v)); for (double t : new double[]{.02, .05, .1, .2, .5, 3, Stand.STAYS}) o.append(' ').append(Math.max(one(h.town, v, EIGHT[0], t).size(), one(h.town, v, EIGHT[2], t).size())); }
        return o.toString();
    }

    /** A whirl of Rankine's, {@code most} m/s at its rim of 50 blocks, going by along x at 15 m/s, its middle {@code off} beside the house; a look a tick. */
    static String tornado(House h, double most, double off) {
        Stand s = of(h.town);
        double strong = 0, straight = 0;
        int looks = 0;
        double[] own = EIGHT[0];
        for (double t = -40; t <= 40; t += .05) {
            double dx = -15 * t, dz = off, r = Math.max(1, Math.hypot(dx, dz)), turn = most * Math.min(r / 50, 50 / r), vx = -dz / r * turn + 15, vz = dx / r * turn, v = Math.hypot(vx, vz);
            if (v <= 20) { strong = Math.max(strong, v); continue; }
            looks++;
            // the side in sixteenths of a turn, as the law is asked
            double a = Math.rint(Math.atan2(vz, vx) / (Math.PI / 8)) * Math.PI / 8;
            double ux = Math.round(Math.cos(a) * 1e6) / 1e6, uz = Math.round(Math.sin(a) * 1e6) / 1e6;
            if (v > strong) { strong = v; own = new double[]{ux, uz}; }
            s.wind(q(v), ux, uz, Stand.GUST);
        }
        for (double[] to : EIGHT) straight = Math.max(straight, one(h.town, strong, to, Stand.GUST).size());
        return String.format(Locale.ROOT, "%-30s %4d blocks, %3.0f beside it, at most %3.0f m/s: %4d; its strongest gust alone %d; one so strong from the worst of eight sides %4.0f; %d looks", h.name, s.n, off, strong, s.lost(), one(h.town, strong, own, Stand.GUST).size(), straight, looks);
    }

    /** Turned by quarters, mirrored, listed in another order, moved: blocks that differ. */
    static String turned(House h) {
        int worst = 0, n = 0;
        List<int[]> at = at(h.town);
        for (double v : new double[]{45, 55, 65, 85}) for (double[] to : new double[][]{{1, 0}, {0, 1}, {Math.sqrt(.5), Math.sqrt(.5)}}) {
            Set<Long> g = one(h.town, v, to, Stand.GUST);
            for (int k = 1; k < 8; k++) {
                Town t = new Town();
                int q = k;
                List<int[]> l = new ArrayList<>();
                for (int[] p : at) { int[] r = turn(p, q); t.set(r[0], r[1], r[2], h.town.at(p[0], p[1], p[2])); l.add(r); }
                Collections.shuffle(l, new Random(k));
                double wx = to[0], wz = to[1];
                if ((q & 4) != 0) wx = -wx;
                for (int j = 0; j < (q & 3); j++) { double u = wx; wx = -wz; wz = u; }
                int[][] c = Run.columns(l);
                Stand s = new Stand(t, c[0], c[1], c[2]);
                s.wind(q(v), wx, wz, Stand.GUST);
                Set<Long> want = new HashSet<>();
                for (int[] p : at) if (g.contains(Town.key(p[0], p[1], p[2]))) { int[] r = turn(p, q); want.add(Town.key(r[0], r[1], r[2])); }
                Set<Long> got = gone(s), d = new HashSet<>(got);
                d.removeAll(want);
                want.removeAll(got);
                worst = Math.max(worst, d.size() + want.size());
                if (WHO && d.size() + want.size() > 0) System.out.println(h.name + " " + v + " " + Arrays.toString(to) + " turn " + k + " lost " + g.size() + " too much " + d.stream().map(Winds::say).toList() + " too little " + want.stream().map(Winds::say).toList());
                n++;
            }
        }
        return String.format("%-30s %d runs, at most %d blocks differ", h.name, n, worst);
    }
    private static final boolean WHO = Boolean.getBoolean("who");
    private static String say(long k) { return ((k >> 40) - 4096) + " " + ((k >> 20 & 0xFFFFF) - 4096) + " " + ((k & 0xFFFFF) - 4096); }
    private static int[] turn(int[] p, int k) { int x = (k & 4) != 0 ? -p[0] : p[0], z = p[2]; for (int j = 0; j < (k & 3); j++) { int u = x; x = -z; z = u; } return new int[]{x + 7, p[1], z - 3}; }

    /** Every plan at hand, as found. */
    static List<House> found() {
        List<House> l = new ArrayList<>(more());
        for (Real.Case c : Real.cases()) l.add(new House("#1699 " + c.id(), c.town(), null));
        for (Twenty.Case c : Twenty.cases()) l.add(new House("twenty " + c.building(), c.town(), null));
        for (Cases.Case c : Cases.LIST) l.add(new House("c " + c.id(), c.town(), null));
        l.add(new House("lobby", Buildings.lobby(12, C), null)); l.add(new House("core", Buildings.core(27, 27, 12, 9, 7, 5, false), null)); l.add(new House("bridge", Buildings.bridge(), null)); l.add(new House("island", Cases.island(), null)); l.add(new House("panels", Cases.panels(), null));
        Map<Town, House> once = new LinkedHashMap<>();
        for (House h : l) once.putIfAbsent(h.town, h);
        return List.copyOf(once.values());
    }

    public static void main(String[] a) {
        long z = System.nanoTime();
        switch (a[0]) {
            case "story" -> { for (House h : more()) { story(h, 1, 0); story(h, 0, 1); story(h, Math.sqrt(.5), Math.sqrt(.5)); } }
            case "often" -> more().parallelStream().map(Winds::often).toList().forEach(System.out::println);
            case "length" -> more().parallelStream().map(Winds::length).toList().forEach(System.out::println);
            case "tornado" -> more().parallelStream().flatMap(h -> Stream.of(tornado(h, 60, 0), tornado(h, 60, 50), tornado(h, 60, 400))).toList().forEach(System.out::println);
            case "turned" -> more().parallelStream().map(Winds::turned).toList().forEach(System.out::println);
            case "found" -> {
                List<House> l = found();
                List<String> bad = l.parallelStream().flatMap(h -> {
                    List<String> o = new ArrayList<>();
                    Stand u = of(h.town);
                    u.settle();
                    if (u.lost() > 0) o.add(h.name + " untouched loses " + u.lost());
                    for (double[] to : EIGHT) { int g = one(h.town, 20, to, Stand.GUST).size(), g2 = one(h.town, 31, to, Stand.GUST).size(); if (g > 0) o.add(h.name + " at 20 m/s loses " + g); if (g2 > 0) o.add("31: " + h.name + " loses " + g2 + " of " + u.n); }
                    Stand k = of(h.town); k.shake(.03, 0); if (k.lost() > 0) o.add(h.name + " at 0.03 g loses " + k.lost());
                    return o.stream().distinct();
                }).toList();
                System.out.println(l.size() + " plans: " + bad.stream().filter(s -> !s.startsWith("31")).count() + " faults untouched, at 20 m/s from eight sides, or in a shake of 0.03 g");
                bad.forEach(System.out::println);
            }
            default -> throw new IllegalArgumentException(a[0]);
        }
        System.out.printf(Locale.ROOT, "%.0f s%n", (System.nanoTime() - z) / 1e9);
    }
}
