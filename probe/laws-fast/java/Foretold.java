package ua.zentix.destruction.law;

import swift.Sweep;

import java.util.*;
import java.util.stream.*;

/** What the front's own rule says at once of what the joints lose later, and how many houses are equal in all that is asked of them. kg. */
final class Foretold {
    public static void main(String[] a) {
        Solid.strength = .4;
        for (String x0 : a) {
            double kg = Double.parseDouble(x0);
            Ward w = new Ward(200, 24, 14, 1, 319);
            for (Ward.House h : w.houses) Rest.know(h);
            Sweep.Wave wave = Sweep.Wave.tnt(1.8 * kg);
            float[] arrives = Plot.arrivals(wave, 400);
            Sweep f = new Sweep(w, 0, 1, 0, wave, Math.min(284, Sweep.reach(wave, true)));
            Map<Long, Float> gone = new HashMap<>();
            f.field((x, y, z, r) -> gone.merge(Town.key(x, y, z), r, Math::min));
            Plot.Charge c = new Plot.Charge(0, 0, 1, 0, f, wave, arrives, gone);
            List<Plot> ps = w.houses.parallelStream().map(h -> { Plot p = new Plot(h, List.of(c), true); return p; }).toList();
            int equal = 0;
            for (int i = 0; i < ps.size(); i++) for (int j = 0; j < i; j++) if (ps.get(i).same(ps.get(j))) { equal++; break; }
            int[] n = new int[5];
            ps.parallelStream().forEach(p -> {
                Ward.House h = p.house;
                Set<Long> rule = new HashSet<>(), lost = new HashSet<>();
                if (c.close(h)) { for (int[] b : h.at()) if (gone.containsKey(Town.key(b[0] + h.x(), b[1], b[2] + h.z()))) rule.add(Town.key(b[0], b[1], b[2])); }
                else f.box(h.x(), h.z(), h.x() + h.wide() - 1, h.z() + h.deep() - 1, (x, y, z, r) -> { if (y >= 0) rule.add(Town.key(x - h.x(), y, z - h.z())); });
                p.run();
                int soon = 0;
                for (int i = 0; i < p.many; i++) { lost.add(Town.key(p.s.x[p.lost[i]], p.s.y[p.lost[i]], p.s.z[p.lost[i]])); if (p.when[i] - p.begins < .1) soon++; }
                int both = (int) rule.stream().filter(lost::contains).count();
                synchronized (n) { n[0] += rule.size(); n[1] += lost.size(); n[2] += both; n[3] += soon; n[4] += lost.isEmpty() ? 1 : 0; }
            });
            System.out.printf(Locale.ROOT, "%.0f kg: the rule takes %d blocks with the front, the joints lose %d in the end (%d in the first tenth of a second); of the rule's %.1f %% go in the end too, and they are %.1f %% of all that goes; houses that are equal in blocks and loads to another: %d of %d; houses that lose nothing: %d%n", kg, n[0], n[1], n[3], 100. * n[2] / n[0], 100. * n[2] / n[1], equal, ps.size(), n[4]);
        }
    }
}
