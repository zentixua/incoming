package ua.zentix.destruction.law;

import java.io.*;
import java.util.*;

/** The same houses under the same bursts here and by today's planner (game/): {@code Beside out <file>} writes them out, {@code Beside ours} says what the new law takes of each. Houses stand with their length along or across the way of the wave. */
final class Beside {
    record Scene(String name, City.Kind house, double kt, double high, int away, boolean alongX) {}
    static List<Scene> scenes() {
        List<Scene> l = new ArrayList<>();
        for (Damage.Case k : Damage.cases()) for (int way = 0; way < 2; way++) l.add(new Scene("case " + k.id() + (way == 0 ? " along" : " across"), k.house(), k.kt(), k.high(), (int) Math.round(k.at()), way == 0));
        City.Kind[] k = City.kinds();
        for (double kt : new double[]{15, 1000}) for (int i : new int[]{0, 1, 2, 3, 5, 7, 9}) for (double psi : new double[]{1, 2, 3, 5, 8, 12, 20})
            l.add(new Scene(k[i].name().replace(' ', '_') + " " + (int) kt + "kt " + (int) psi + "psi", k[i], kt, 0, (int) Math.round(Nuke.range(psi, 0, kt)), true));
        return l;
    }
    static char letter(Stuff s) { return s == Stuffs.BRICK ? 'B' : s == Stuffs.CONCRETE ? 'C' : s == Stuffs.BOARDS ? 'P' : s == Stuffs.LOG ? 'L' : s == Stuffs.MASONRY ? 'M' : s == Stuffs.GLASS ? 'G' : '?'; }

    public static void main(String[] a) throws IOException {
        if (a[0].equals("out")) {
            try (PrintWriter w = new PrintWriter(a[1])) {
                for (Scene s : scenes()) {
                    w.printf(Locale.ROOT, "%s;%f;%f;%d;%b;", s.name, s.kt, s.high, s.away, s.alongX);
                    int[][] at = s.house.at();
                    for (int i = 0; i < at[0].length; i++) w.print((i == 0 ? "" : " ") + at[0][i] + "," + at[1][i] + "," + at[2][i] + "," + letter(s.house.town().at(at[0][i], at[1][i], at[2][i])));
                    w.println();
                }
            }
            return;
        }
        for (Scene s : scenes()) {
            if (s.name.startsWith("case i")) continue;
            City c = new City(64);
            City.House h = c.put(s.house, -s.house.wide() / 2, -s.house.deep() / 2);
            int ox = s.alongX ? -s.away - h.wide() / 2 : 0, oz = s.alongX ? 0 : -s.away - h.deep() / 2;
            Nuke w = new Nuke(s.kt, s.high);
            City.Front f = new City.Front(c, ox, 1, oz, w, s.away + 70);
            f.sweep.field(f::note);
            Blow b = Blow.of(f, w, ox, 1, oz, h, c.from(h));
            int all = 0, out = 0;
            for (int i = 0; i < h.at()[0].length; i++) if (s.house.town().at(h.at()[0][i], h.at()[1][i], h.at()[2][i]) != Stuffs.GLASS) { all++; if (Arrays.binarySearch(b.lost, h.at()[0][i] << 16 | h.at()[1][i] << 8 | h.at()[2][i]) >= 0) out++; }
            System.out.printf(Locale.ROOT, "%s;%.1f;%.0f%n", s.name, 100. * out / all, (b.box + b.walls + b.rest + b.fall) / 1e6);
        }
    }
}
