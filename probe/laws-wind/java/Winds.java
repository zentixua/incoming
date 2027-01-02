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
        s.wind(q(110), wx, wz, 3);
        count.run();
        System.out.printf(Locale.ROOT, "%-30s %s%s%n", h.name, wx != 0 && wz != 0 ? "slant" : wx != 0 ? "x" : "z", o);
    }

    public static void main(String[] a) {
        switch (a[0]) {
            case "story" -> { for (House h : more()) { story(h, 1, 0); story(h, 0, 1); story(h, Math.sqrt(.5), Math.sqrt(.5)); } }
            default -> throw new IllegalArgumentException(a[0]);
        }
    }
}
