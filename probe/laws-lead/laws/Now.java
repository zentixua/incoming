package ua.zentix.destruction.law;

import java.util.*;

/** The solid of #1673 as it stands, behind the door: front, air and joints in time; -Dtough, -Dpower for its table. */
final class Now implements Twenty.Law {
    static final double POWER = Double.parseDouble(System.getProperty("power", ".4"));
    public Collection<int[]> lost(Town t, List<int[]> at, int[] take, int[] charge, double kg, double g, double fine) {
        Solid.strength = POWER;
        if (charge != null) return House.of(t, at, charge, kg, fine, null).stream().map(p -> new int[]{p.get(0), p.get(1), p.get(2)}).toList();
        Quick d;
        synchronized (House.class) { d = new Quick(t, at, .8 * fine); }
        if (take != null) for (int[] p : at) if (Twenty.in(take, p)) { int i = d.s.at(p[0], p[1], p[2]); if (i >= 0) d.s.take(i); }
        double look = 0;
        if (g > 0) while (d.time < 5) { if (d.time >= look) { d.s.release(d.fell); look += 1 / 240.; } d.push = g * 9.81 * Math.sin(4 * Math.PI * d.time); d.step(); }
        d.push = 0;
        d.last = d.time;
        d.run(.5, d.time + 12);
        return d.fell.stream().map(i -> new int[]{d.s.x[i], d.s.y[i], d.s.z[i]}).toList();
    }
}
