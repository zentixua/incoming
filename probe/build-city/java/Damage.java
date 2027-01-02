package ua.zentix.destruction.law;

import java.util.*;

/** Published houses at published pressures (MARK.md, M3): each alone on flat ground. */
final class Damage {
    record Case(String id, String say, City.Kind house, double kt, double high, double at, double least, double most) {}
    static List<Case> cases() {
        City.Kind wood = City.kind("wood", (Town) Home.OF[0][1]), brick = City.kind("brick, wooden floors", Home.house(Stuffs.BRICK, Stuffs.BRICK, Stuffs.BOARDS)), panel = City.kind("panels, one storey", City.cabin(Stuffs.CONCRETE, Stuffs.CONCRETE)),
            posts = City.kind("frame", City.frame(5, 31, 13)), big = City.kind("large brick", City.flats(3, 36, 13, 9, Stuffs.BRICK, Stuffs.BOARDS));
        double ft = .3048;
        return List.of(new Case("a", "wood, 5 psi, 16 kt", wood, 16, 91, Nuke.range(5, 91, 16), .5, 1), new Case("b", "wood, 1.7 psi", wood, 16, 91, Nuke.range(1.7, 91, 16), 0, .15),
            new Case("c", "brick, 5 psi, 29 kt", brick, 29, 152, Nuke.range(5, 152, 29), .5, 1), new Case("d", "brick, 1.7 psi", brick, 29, 152, Nuke.range(1.7, 152, 29), 0, .15),
            new Case("e", "panels, 5 psi, 29 kt", panel, 29, 152, Nuke.range(5, 152, 29), 0, .1), new Case("f", "wood, 3 psi, 22 kt", wood, 22, 500, Nuke.range(3, 500, 22), .5, 1),
            new Case("g", "wood, 2 psi, 22 kt", wood, 22, 500, Nuke.range(2, 500, 22), 0, .25), new Case("h", "wood, 1 Mt, 22,000 ft", wood, 1000, 0, 22000 * ft, .5, 1),
            new Case("i", "frame, 0.13 mile, 15 kt", posts, 15, 580, .13 * 1609, 0, .5), new Case("k", "large brick, 6300 ft, 22 kt", big, 22, 500, 6300 * ft, .5, 1), new Case("l", "large brick, 1 psi", big, 22, 500, Nuke.range(1, 500, 22), 0, .1));
    }

    public static void main(String[] a) {
        int in = 0;
        for (Case k : cases()) {
            StringBuilder s = new StringBuilder();
            double most = 0, least = 1;
            for (int way = 0; way < 2; way++) {
                City c = new City(64);
                City.House h = c.put(k.house, -k.house.wide() / 2, -k.house.deep() / 2);
                int d = (int) Math.round(k.at), ox = way == 0 ? -d - h.wide() / 2 : 0, oz = way == 0 ? 0 : -d - h.deep() / 2;
                boolean above = k.id.equals("i");
                Nuke w = new Nuke(k.kt, k.high);
                int oy = 1;
                City.Front f;
                if (above) { oy = (int) k.high; w = null; }
                Nuke n = above ? null : w;
                swift.Sweep.Wave v = above ? new swift.Sweep.Wave() {
                    double g(double r) { return Math.sqrt(Math.max(0, r * r - k.high * k.high)); }
                    public double peak(double r) { return 1000 * 6.895 * ua.zentix.incoming.nuclear.model.HobBlast.psi(g(r), k.high, k.kt) / 2; }
                    public double impulse(double r) { return peak(r) * ua.zentix.incoming.nuclear.model.HobBlast.positivePhaseSeconds(g(r), k.high, k.kt) / 2; }
                } : n;
                f = new City.Front(c, ox, oy, oz, v, (int) Math.hypot(k.at + 60, above ? k.high + 10 : 10));
                f.sweep.field(f::note);
                Blow b = Blow.of(f, v, ox, oy, oz, h, c.from(h));
                int all = 0, out = 0;
                for (int i = 0; i < h.at()[0].length; i++) {
                    Stuff u = k.house.town().at(h.at()[0][i], h.at()[1][i], h.at()[2][i]);
                    if (u == Stuffs.GLASS || above && u != Stuffs.CONCRETE) continue;
                    all++;
                    if (Arrays.binarySearch(b.lost, h.at()[0][i] << 16 | h.at()[1][i] << 8 | h.at()[2][i]) >= 0) out++;
                }
                double r = Math.hypot(k.at, above ? k.high : 0);
                if (way == 0) s.append(String.format(Locale.ROOT, "%-2s %-28s %5.0f m %5.1f kPa for %.2f s:", k.id, k.say, k.at, v.peak(r) / 1000 * (above ? 2 : 1), 2 * v.impulse(r) / v.peak(r)));
                s.append(String.format(Locale.ROOT, "  %s %3.0f %% (%d by the wave, %d fell; %d rooms, %.0f ms walls %d asks, %.0f rest, %.0f fall)", way == 0 ? "along" : "across", 100. * out / all, b.knocked, b.fell, b.rooms, b.walls / 1e6, b.asks, b.rest / 1e6, b.fall / 1e6));
                most = Math.max(most, 1. * out / all); least = Math.min(least, 1. * out / all);
            }
            boolean ok = least >= k.least && most <= k.most;
            if (ok) in++;
            System.out.printf(Locale.ROOT, "%s  asked %.0f to %.0f: %s%n", s, 100 * k.least, 100 * k.most, ok ? "in" : "OUT");
        }
        System.out.println(in + " of " + cases().size() + " in");
    }
}
