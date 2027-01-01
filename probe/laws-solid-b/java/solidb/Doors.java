package solidb;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Supplier;
import ua.zentix.base.api.Material;

/** What another package needs to compare with: losses only, no blows. */
public final class Doors {
    public record Done(Map<int[], Material> blocks, List<int[]> taken, TreeSet<String> fell, double found, double fall) {}
    public record Row(String name, int times, Supplier<Done> run) {}

    public static List<Row> rows() {
        List<Row> l = new ArrayList<>();
        for (Scenes.Scene c : Scenes.ALL) if (!c.name().matches("(03|04|05|06|07|15a|16|17|20b|27).*")) l.add(new Row(c.name(), c.name().matches("2[23].*") ? 2 : 8, () -> done(c.run().get())));
        return l;
    }

    static Done done(Site s) {
        Map<int[], Material> b = new LinkedHashMap<>();
        for (int i = 0; i < s.s.n; i++) b.put(new int[]{s.s.x[i], s.s.y[i], s.s.z[i]}, s.mat[i]);
        List<int[]> t = new ArrayList<>();
        for (int i : s.taken) t.add(new int[]{s.s.x[i], s.s.y[i], s.s.z[i]});
        TreeSet<String> f = new TreeSet<>();
        for (int i : s.fell) f.add(s.s.x[i] + " " + s.s.y[i] + " " + s.s.z[i]);
        return new Done(b, t, f, s.msProve, s.msFall);
    }

    /** A building from outside, block by block, with this law's numbers at half the handbook strength (solid-b.md says why). */
    public static final class Build {
        private final Site s = new Site();
        private final Map<String, Material> known = new java.util.HashMap<>();

        public Build(double fine) {
            s.fine = fine;
            s.own = .5;
        }

        public void block(int x, int y, int z, String name, String form, double density, double thickness, double bend, double turn, double cover) {
            s.set(x, y, z, known.computeIfAbsent(name + density, n -> new Material(name, Material.Form.valueOf(form), density, thickness, bend, turn, .1, cover, Material.Breach.ROCK, false, 0, Material.Hold.NONE)));
        }

        public List<int[]> lost(int[] take, int[] charge, double kg, double g) {
            s.found();
            if (take != null) s.take(take[0], take[1], take[2], take[3], take[4], take[5]);
            if (charge != null) s.blow(charge[0] + .5, charge[1] + .5, charge[2] + .5, kg);
            s.quake = g;
            s.fall();
            List<int[]> l = new ArrayList<>();
            for (long k : s.places()) l.add(new int[]{Site.kx(k), Site.ky(k), Site.kz(k)});
            return l;
        }
    }
}
