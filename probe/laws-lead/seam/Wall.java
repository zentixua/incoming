import java.util.*;
import ua.zentix.destruction.law.*;

/** The cases of {@link Near} by the law as it is now: the quick air, its edge that lets the wave go, the front, and the gas among the walls less the gas on bare ground. Against the same references (results/near-walls-a.txt, -b.txt: full equations at 0.25 m). */
public final class Wall {
    /** 1: the plain difference; 2: it fades when the front has gone by; 0: that, and never past nothing. */
    static final int WAY = Integer.getInteger("way", 1);
    public static void main(String[] a) throws Exception {
        List<double[]> ref = new ArrayList<>();
        for (String f : a) for (String l : java.nio.file.Files.readAllLines(java.nio.file.Path.of(f))) if (l.contains("REFERENCE")) ref.add(Arrays.stream(l.substring(50).trim().split("\\s+")).mapToDouble(Double::parseDouble).toArray());
        System.out.println("push on the wall until .005 .01 .02 .05 .1 s, Pa s: the law / the equations");
        int good = 0, all = 0;
        for (int q = 0; q < Near.ALL.length; q++) {
            Near.Room o = Near.ALL[q];
            boolean wall = o.w() < 0;
            if (wall) o = new Near.Room(o.name(), 12, 8, 16, o.r(), o.kg(), true);
            Near.Room r = o;
            double[] c = {o.r(), wall ? 1.5 : o.h() / 2., o.d() / 2.};
            Gas.Land w = wall ? (x, y, z) -> x < 0 && y < 5 && z > 2 && z < 13 || y < 0 : (x, y, z) -> !(World.in(x, 0, r.w() - 1) && World.in(y, 0, r.h() - 1) && World.in(z, 0, r.d() - 1))
                && !(r.door() && x >= r.w() && World.in(y, 0, 1) && World.in(z, r.d() / 2 - 1, r.d() / 2)) && !(r.door() && x > r.w() + 1);
            int cx = (int) c[0], cy = (int) c[1], cz = (int) c[2];
            Air air = new Air(w, -4, -1, -4, o.w() + 5, o.h() + 4, o.d() + 4), free = new Air((x, y, z) -> y < 0, -4, -1, -4, o.w() + 5, o.h() + 4, o.d() + 4);
            for (Air g : new Air[]{air, free}) { g.from(c[0], c[1], c[2]); g.give(g.at(cx, cy, cz), o.kg() * Parts.DETONATION, o.kg()); }
            double[] f = Near.front(o.r(), o.kg());
            double l = Math.E * f[1] / f[0], t = 0, sum = 0, owed = 0;
            StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "%2d %-32s %4.1f m %2.0f kg", q, o.name(), o.r(), o.kg()));
            for (int k = 0; k < Near.UNTIL.length; k++) {
                while (t < Near.UNTIL[k] - 1e-9) {
                    double dt = Math.min(Math.clamp(t * .005, 2.5e-5, 1e-3), Near.UNTIL[k] - t), x = (t + dt / 2 - f[2]) / l, g = 0, b = 0;
                    for (int y = -1; y < 1; y++) for (int z = -1; z < 1; z++) { int yy = (int) Math.floor(c[1] + y + .5), zz = (int) Math.floor(c[2] + z + .5); g += air.over(air.at(0, yy, zz)) / 4; b += free.over(free.at(0, yy, zz)) / 4; }
                    if (WAY != 1) b *= x < 1 ? 1 : Math.exp(1 - x);
                    g = WAY > 0 ? g - b : b * g <= 0 ? g : g - Math.signum(g) * Math.min(Math.abs(b), Math.abs(g));
                    double p = g;
                    if (x >= 0 && x < 1) { p = Math.max(g, f[0] * (1 - x) * Math.exp(-x)); owed += (p - g) * dt; }
                    else if (x >= 1 && x < 12) p = Math.max(-.9 * Flow.P0, g - owed * Math.E * (x - 1) * Math.exp(-x) / l);
                    sum += p * dt;
                    air.tau = free.tau = .05 * Math.clamp(t * .01, 1e-4, 2e-3); air.on(dt); free.on(dt);
                    t += dt;
                }
                double e = ref.get(q)[k];
                boolean ok = Math.abs(sum - e) < 30 || sum / e < 1.5 && e / sum < 1.5;
                all++; if (ok) good++;
                s.append(String.format(Locale.ROOT, "  %5.0f/%-5.0f%s", sum, e, ok ? " " : "!"));
            }
            System.out.println(s);
        }
        System.out.println("within 1.5 times, or 30 Pa s: " + good + " of " + all);
    }
}
