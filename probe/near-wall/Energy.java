package ua.zentix.destruction.law;

import java.util.*;

/** What of a charge's heat and unburnt gas is in the building by time, as shares of what it was given (4.6 MJ/kg). */
final class Energy {
    static void run(String name, int x, int y, int z, double kg, Set<Long> cut) throws Exception {
        Nearer f = Nearer.flats(25, 13, 6, true);
        Cells c = f.cells(cut);
        List<int[]> l = new ArrayList<>(f.blocks);
        l.removeIf(p -> cut.contains(Nearer.key(p[0], p[1], p[2])));
        Blown b = Blown.begin(c, l, x, y, z, kg);
        var fa = Blown.class.getDeclaredField("air"); fa.setAccessible(true);
        var ff = Air.class.getDeclaredField("fuels"); ff.setAccessible(true);
        StringBuilder s = new StringBuilder(name + "\n");
        for (double t : new double[]{.0002, .0005, .001, .002, .004, .008, .015, .03, .06, .1}) {
            b.on(t);
            Air a = (Air) fa.get(b);
            double in = 0, fuel = 0, all = 0, allf = 0, near = 0;
            float[] at = ((List<Air.Fuel>) ff.get(a)).isEmpty() ? null : ((List<Air.Fuel>) ff.get(a)).getFirst().at;
            for (int X = -12; X < 36; X++) for (int Y = 0; Y < 30; Y++) for (int Z = -14; Z < 26; Z++) {
                int i = a.at(X, Y, Z); if (i < 0) continue;
                all += a.e[i]; if (at != null) allf += at[i];
                if (X >= 0 && X < 25 && Z >= 0 && Z < 13 && Y < 24) { in += a.e[i]; if (at != null) fuel += at[i]; }
            }
            s.append(String.format(Locale.ROOT, "  %6.1f ms  in %.3f of all %.3f  fuel in %.3f of %.3f%n", b.now() * 1e3, in / kg / Blown.HEAT, all / kg / Blown.HEAT, fuel / kg, allf / kg));
        }
        System.out.print(s);
    }
    public static void main(String[] a) throws Exception {
        run("50 kg on the pane, cut", 10, 9, -1, 50, Set.of(Nearer.key(10, 9, 0)));
        run("50 kg before the pane", 10, 9, -1, 50, Set.of());
        run("50 kg in the window", 10, 9, 0, 50, Set.of(Nearer.key(10, 9, 0)));
        run("8 kg in the room", 10, 9, 1, 8, Set.of());
    }
}
