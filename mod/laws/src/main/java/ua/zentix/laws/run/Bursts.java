package ua.zentix.laws.run;

import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.core.*;
import ua.zentix.laws.run.Mails.*;
import ua.zentix.laws.seam.Front;
import ua.zentix.laws.seam.Struck;

import java.util.*;

/** What goes off: the front runs once over the land as it stands at that tick, and each building in its reach gets its whole blow at the moment the front first comes to it. */
final class Bursts {
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private final Step s;
    private final Run by;
    Bursts(Step s, Run by) { this.s = s; this.by = by; }

    void goesOff(Burst b) {
        int x = At.x(b.at()), y = At.y(b.at()), z = At.z(b.at());
        Front.Curve curve = by.curve(b);
        int reach = by.reach(b) + 1;
        Set<Long> chunks = new TreeSet<>();
        for (int cx = x - reach >> 4; cx <= x + reach >> 4; cx++) for (int cz = z - reach >> 4; cz <= z + reach >> 4; cz++) chunks.add(At.chunk(cx, cz));
        s.read(chunks);
        List<List<Long>> buildings = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        int high = Integer.MIN_VALUE, low = Math.max(by.bottom, y - reach);
        for (long c : chunks) {
            View v = s.land(c);
            high = Math.max(high, v.high << 4);
            for (int q = Math.max(v.low, low >> 4); q < v.high && q <= y + reach >> 4; q++) if (!v.empty(q)) for (int i = 0; i < 4096; i++) {
                int a = i & 15, e = i >> 4 & 15, h = (q << 4) + (i >> 8);
                if (!by.built(v.at(a, h, e))) continue;
                long at = At.of((At.cx(c) << 4) + a, h, (At.cz(c) << 4) + e);
                if (!near(b, at, reach) || seen.contains(at)) continue;
                if (s.loose(at)) buildings.add(List.of(at)); else { List<Long> l = by.together(s, List.of(at)); seen.addAll(l); buildings.add(l); }
            }
        }
        Front.Field front = front(b, curve, low, Math.max(low, Math.min(high, y + reach + 1)));
        // from its box: who is in a hall is no way off it, whatever stands beside
        double[] off = new double[buildings.size()];
        double best = Struck.LINK * Math.cbrt(b.kg() * by.facts.substance(b.substance()).get("bursts") / 4.6e6), first = Double.MAX_VALUE;
        for (int k = 0; k < off.length; k++) first = Math.min(first, off[k] = s.loose(buildings.get(k).getFirst()) ? Double.MAX_VALUE : off(b, buildings.get(k)));
        for (int k = 0; k < off.length; k++) blow(b, front, buildings.get(k), reach, off[k] <= Math.max(best, first) && off[k] < Double.MAX_VALUE);
        if (b.given()) s.move(b.deed(), Holder.GIVEN, Holder.SKY, Holder.KG, Math.round(b.kg() * 1e6));
        s.move(b.deed(), b.given() ? Holder.GIVEN : Holder.FUEL, Holder.SKY, Holder.J, Math.round(by.joules(b) * 100));
    }

    private static double off(Burst b, List<Long> l) {
        int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, hi = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE}, c = {At.x(b.at()), At.y(b.at()), At.z(b.at())};
        for (long a : l) { int[] p = {At.x(a), At.y(a), At.z(a)}; for (int k = 0; k < 3; k++) { lo[k] = Math.min(lo[k], p[k]); hi[k] = Math.max(hi[k], p[k]); } }
        double d = 0;
        for (int k = 0; k < 3; k++) d += sq(Math.max(0, Math.max(lo[k] - c[k], c[k] - hi[k])));
        return Math.sqrt(d);
    }

    private static boolean near(Burst b, long at, int reach) { long x = At.x(at) - At.x(b.at()), y = At.y(at) - At.y(b.at()), z = At.z(at) - At.z(b.at()); return x * x + y * y + z * z <= (long) reach * reach; }

    /** What may not be harmed is solid from the start: the front is asked what it takes with nobody refusing, the guards about that, and once more with what they keep, till nobody has anything new to say. Counted from the charge. */
    private Front.Field front(Burst b, Front.Curve curve, int low, int high) {
        Set<Long> firm = new HashSet<>(), asked = new HashSet<>();
        int ox = At.x(b.at()), oy = At.y(b.at()), oz = At.z(b.at());
        Map<Long, Integer> tops = new HashMap<>();
        while (true) {
            List<Long> takes = new ArrayList<>();
            Front.Field f = s.once(List.of("front", b, Set.copyOf(firm)), () -> by.solvers.front().run(new Front.Land() {
                @Override public Stuff at(int x, int y, int z) { long p = At.of(x + ox, y + oy, z + oz); return firm.contains(p) ? Run.FIRM : by.stands(s, p); }
                @Override public int top(int x, int z) { return tops.computeIfAbsent(At.of(x + ox, 0, z + oz), k -> { int y = high - 1; while (y >= low && s.at(x + ox, y, z + oz) == 0) y--; return y - oy; }); }
                @Override public int low() { return low - oy; }
                @Override public int high() { return high - oy; }
            }, 0, 0, 0, curve));
            f.breaks((x, y, z, stuff) -> takes.add(At.of(x + ox, y + oy, z + oz)));
            if (!asked.addAll(takes) || !firm.addAll(s.kept(List.of(b.deed()), takes))) return f;
        }
    }

    private void blow(Burst b, Front.Field front, List<Long> blocks, int reach, boolean gas) {
        record Face(long at, byte face, Front.Brings brings) {}
        List<Face> l = new ArrayList<>();
        int ox = At.x(b.at()), oy = At.y(b.at()), oz = At.z(b.at());
        double near = Double.MAX_VALUE;
        for (long at : blocks) if (near(b, at, reach)) {
            int x = At.x(at), y = At.y(at), z = At.z(at);
            for (int k = 0; k < 6; k++) {
                if (by.stands(s, At.of(x + D[k][0], y + D[k][1], z + D[k][2])).solid()) continue;
                Front.Brings g = front.brings(x - ox, y - oy, z - oz, k);
                if (g == null) continue;
                l.add(new Face(at, (byte) k, g));
                if (g.peak() > 0) near = Math.min(near, Math.sqrt(sq(x - ox) + sq(y - oy) + sq(z - oz)));
            }
        }
        if (near == Double.MAX_VALUE) return;
        int n = l.size();
        long[] at = new long[n]; byte[] face = new byte[n]; float[] to = new float[Blow.OF * n];
        for (int k = 0; k < n; k++) {
            Front.Brings g = l.get(k).brings;
            at[k] = l.get(k).at; face[k] = l.get(k).face;
            double[] v = {Math.rint(g.peak()), Math.rint(g.push() * 1000) / 1000, g.lasts(), g.after(), g.share()};
            for (int q = 0; q < Blow.OF; q++) to[Blow.OF * k + q] = (float) v[q];
        }
        s.send(by.ticks(b, near), new Blow(b.deed(), b.at(), s.tick, b.substance(), b.kg(), gas, at, face, to));
    }
    private static double sq(double v) { return v * v; }
}
