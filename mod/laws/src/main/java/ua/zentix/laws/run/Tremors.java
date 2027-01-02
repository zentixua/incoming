package ua.zentix.laws.run;

import ua.zentix.destruction.law.GroundShock;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.core.*;
import ua.zentix.laws.run.Mails.*;

import java.util.*;

/** What a charge that touches the ground, or lies in it, sends through it: a shake under every building that stands on it, and rock that comes off the roof of a hole. */
final class Tremors {
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    /** m/s of the ground under which nothing is asked: by the law itself the weakest wall goes between 0.3 and 0.5 (StirTest), in life from some 0.2 on (USBM RI 8507). */
    static final double HARMLESS = .2;
    /** m/s at which the rock round an open tunnel comes off everywhere; loose stones, which are no blocks, fall from a tenth of it on (Hendron 1977 by the tunnels of the Underground Explosion Tests; est.). */
    static final double SPALLS = 4;
    private final Step s;
    private final Run by;
    private final int x, y, z;
    /** Null: the charge has nothing to do with the ground. */
    final GroundShock.Source source;

    Tremors(Step s, Run by, Burst b, double tnt) { this(s, by, b.at(), null, b, tnt); }
    Tremors(Step s, Run by, Heave h) { this(s, by, h.at(), h.source(), h, h.kg()); }
    private Tremors(Step s, Run by, long at, GroundShock.Source is, Laws.Mail of, double tnt) {
        this.s = s; this.by = by; x = At.x(at); y = At.y(at); z = At.z(at);
        source = is != null ? is : s.once(List.of("ground", of), () -> new Object[]{lies(tnt)})[0] instanceof GroundShock.Source g ? g : null;
    }

    /** Blocks within which it asks anything of what stands. */
    static int reach(GroundShock.Source of) { int r = 0; while (GroundShock.standing(of, r + 1).peakVelocityMps() >= HARMLESS) r++; return r; }

    private boolean land(int a, int b, int c) { if (b < by.bottom) return true; if (b >= by.top) return false; Stuff u = by.stuff(s.at(a, b, c)); return u.solid() && u.natural(); }
    /** Rock bears bending, soil hardly any. */
    private boolean rock(int a, int b, int c) { return land(a, b, c) && (b < by.bottom || by.stuff(s.at(a, b, c)).bend() >= 1e5); }

    private GroundShock.Source lies(double tnt) {
        boolean touches = land(x, y, z);
        for (int[] d : D) touches |= land(x + d[0], y + d[1], z + d[2]);
        if (!touches) return null;
        int all = 0, in = 0, hard = 0;
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) for (int c = -2; c <= 2; c++) if (Math.max(Math.abs(a), Math.max(Math.abs(b), Math.abs(c))) == 2) { all++; if (land(x + a, y + b, z + c)) in++; if (rock(x + a, y + b, z + c)) hard++; }
        // how deep it is shut in: the least that lies over it or near it, as far as it matters, and only as far as it is shut in on all sides
        int most = (int) Math.ceil(.5 * Math.cbrt(tnt)) + 1, deep = most;
        for (int[] d : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) { int n = 0; for (int h = 1; h <= most; h++) if (land(x + d[0], y + h, z + d[1])) n++; deep = Math.min(deep, n); }
        double shut = Math.max(0, Math.min(1, ((double) in / all - .6) / .3));
        return new GroundShock.Source(tnt, deep * shut, 2 * hard > in ? GroundShock.Medium.ROCK : GroundShock.Medium.SOIL);
    }

    /** As a house on one plate feels it: what comes to all the places it stands with, on the average. Both ways where it comes askew. Nothing, if that is harmless. */
    List<Tremor> under(long deed, List<Long> building) {
        List<Long> foot = building.stream().filter(a -> land(At.x(a), At.y(a) - 1, At.z(a))).toList();
        if (foot.isEmpty()) return List.of();
        double v = 0, g = 0, dx = 0, dz = 0;
        for (long a : foot) {
            double p = At.x(a) - x, q = At.y(a) - y, r = At.z(a) - z;
            GroundShock.Sample m = GroundShock.standing(source, Math.sqrt(p * p + q * q + r * r));
            v += m.peakVelocityMps();
            g += m.peakVelocityMps() * 2 * Math.PI * m.frequencyHz();
            dx += p; dz += r;
        }
        v /= foot.size(); g /= foot.size();
        if (v < HARMLESS) return List.of();
        double beat = Math.rint(g / v / (2 * Math.PI) * 1e3) / 1e3;
        long[] on = foot.stream().mapToLong(a -> a).toArray();
        List<Tremor> l = new ArrayList<>();
        for (int way = 0; way <= 4; way += 4) if (way == 0 ? Math.abs(dx) >= Math.abs(dz) : Math.abs(dz) >= Math.abs(dx)) l.add(new Tremor(deed, on, Math.rint(g / 9.80665 * 1e4) / 1e4, way, beat, 1 / beat));
        return l;
    }

    /** Rock with a hole under it that comes down, but for what a building stands on, by how far off it is, m. */
    Map<Long, List<Long>> sheds() {
        Map<Long, List<Long>> l = new TreeMap<>();
        double r = 0;
        while (GroundShock.standing(source, r + .5).peakVelocityMps() >= SPALLS) r += .5;
        int n = (int) r;
        for (int b = Math.max(-n, by.bottom + 1 - y); b <= n; b++) for (int a = -n; a <= n; a++) for (int c = -n; c <= n; c++) if (a * a + b * b + c * c <= r * r && rock(x + a, y + b, z + c) && y + b < by.top && s.at(x + a, y + b - 1, z + c) == 0 && !by.built(s.at(x + a, y + b + 1, z + c))) l.computeIfAbsent((long) Math.sqrt(a * a + b * b + c * c), k -> new ArrayList<>()).add(At.of(x + a, y + b, z + c));
        return l;
    }
}
