package ua.zentix.laws.run;

import ua.zentix.destruction.law.*;
import ua.zentix.laws.core.*;
import ua.zentix.laws.run.Mails.*;

import java.util.*;

/** What a charge takes by touch where it lies ({@link Opening}): the near end of its front, and the only part that is there at once, for it asks for no land but what is within its reach. */
final class Digs {
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private final Step s;
    private final Run by;
    Digs(Step s, Run by) { this.s = s; this.by = by; }

    /** Blocks from the charge beyond which it touches nothing. */
    static int reach(double kg, double size, double deep) {
        if (deep > 0) return (int) Math.ceil(deep + Math.max(Crater.of(kg, deep, 1).radius(), Math.max(Cut.EARTH.depth(kg, Cut.INSIDE), Opening.shaken(kg)))) + 1;
        return (int) Math.ceil(Math.max(Crater.of(kg, 0, size).radius(), Cut.EARTH.depth(kg, Cut.ON_FACE)) + Math.cbrt(kg)) + 1;
    }

    void digs(List<Lain> l, Hits h) {
        for (Lain c : l) {
            double kg = Run.tnt(by.facts, c.substance(), c.kg());
            Set<Long> firm = new HashSet<>();
            int ox = At.x(c.at()), oy = At.y(c.at()), oz = At.z(c.at());
            while (true) {
                Cells land = (x, y, z) -> { long p = At.of(x + ox, y + oy, z + oz); return firm.contains(p) ? Run.FIRM : by.stands(s, p); };
                Removals r = hole(c, kg, land);
                List<Long> at = new ArrayList<>();
                for (int k = 0; k < r.size; k++) at.add(At.of(r.x[k] + ox, r.y[k] + oy, r.z[k] + oz));
                if (s.falls(c.deed())) for (int k = 0; k < r.torn; k++) at.add(At.of(r.loosened[3 * k] + ox, r.loosened[3 * k + 1] + oy, r.loosened[3 * k + 2] + oz));
                // what is kept bears what is over it and shuts its side of the hole
                if (firm.addAll(s.kept(List.of(c.deed()), at))) continue;
                int n = at.size();
                // sheets piled solid let a hole go on farther than any other
                Set<Long> chunks = new TreeSet<>();
                for (long a : at) chunks.add(At.chunk(a));
                s.own(chunks);
                double[] way = new double[3 * n];
                boolean[] bits = new boolean[n];
                // ground over a hollow sinks as it is
                for (int k = 0; k < r.size; k++) { way[3 * k] = r.vx[k]; way[3 * k + 1] = r.vy[k]; way[3 * k + 2] = r.vz[k]; bits[k] = r.crushed[k]; }
                Dug d = new Dug(c.deed(), at.stream().mapToLong(a -> a).toArray(), new int[n], Run.ways(way), bits, false);
                for (int k = 0; k < n; k++) if (s.at(d.at()[k]) != 0) h.dig(d, k);
                if (c.deep() > 0) stays(c, kg, land, r);
                break;
            }
        }
    }

    /** What does not come out where it went in: into a cave or a bunker it has come through to, where it bursts when its front would, and the rest the ground takes. */
    private void stays(Lain c, double kg, Cells land, Removals r) {
        int[] w = D[c.way()];
        Under.Hollow h = Under.into(land, r, .5 + .49 * w[0], .5 + .49 * w[1], .5 + .49 * w[2], kg, w[0], w[1], w[2], c.deep());
        long at = h == null ? c.at() : At.of(At.x(c.at()) + h.x(), At.y(c.at()) + h.y(), At.z(c.at()) + h.z());
        double in = h == null ? 0 : c.kg() * h.kg() / kg;
        s.send(1, new Stays(c.deed(), at, c.substance(), c.kg() - Run.vents(by.facts, c.substance(), c.kg(), c.deep()), in));
        // what the ground takes shakes what stands on it; the rock of a roof near by is thrown down by touch (Opening)
        double shakes = (c.kg() - Run.vents(by.facts, c.substance(), c.kg(), c.deep()) - in) * kg / c.kg();
        int deep = (int) c.deep();
        if (shakes > 0) s.send(1, new Heave(c.deed(), At.of(At.x(c.at()) + w[0] * deep, At.y(c.at()) + w[1] * deep, At.z(c.at()) + w[2] * deep), shakes, c.deep(), r.struck != null && r.struck.cut() != Cut.EARTH ? GroundShock.Medium.ROCK : GroundShock.Medium.SOIL));
        if (in > 0) s.send(1, new Burst(c.deed(), at, c.substance(), in, true));
    }

    /** In the charge's own numbers. Water it lies in has the whole of it, as the game has it. */
    private Removals hole(Lain c, double kg, Cells land) {
        Removals out = new Removals();
        if (Under.water(land.at(0, 0, 0))) return out;
        // the rim is as uneven as chance has it: by the deed and the tick, or every pit would be the same one; never by where in the world it is
        long seed = (c.deed() * 0x9E3779B97F4A7C15L ^ s.tick) * 0xD6E8FEB86659FD93L;
        int sx = (int) (seed >>> 44), sy = (int) (seed >>> 24 & 0xFFFFF), sz = (int) (seed & 0xFFFFF);
        Cells there = (x, y, z) -> land.at(x - sx, y - sy, z - sz);
        if (c.way() >= 0) {
            int[] w = D[c.way()];
            Opening.contact(there, sx + .5 + .49 * w[0], sy + .5 + .49 * w[1], sz + .5 + .49 * w[2], w[0], w[1], w[2], c.deep(), kg, c.deep() > 0 ? 1 : by.facts.digs(), out);
        } else for (int y = -1; Crater.raised(kg, -1 - y) > 0; y--) {
            Stuff m = land.at(0, y, 0);
            if (m.solid() && m.natural()) Opening.contact(there, sx + .5, sy + y + 1.05, sz + .5, 0, -1, 0, 0, kg, by.facts.digs() * Crater.raised(kg, -1 - y), out);
            if (m.solid() || Under.water(m)) break;
        }
        for (int k = 0; k < out.size; k++) {
            out.crushed[k] |= out.crater[k] && Break.hash(out.x[k], out.y[k], out.z[k] + 1) < Crater.SCATTERED;
            out.x[k] -= sx;
            out.y[k] -= sy;
            out.z[k] -= sz;
        }
        for (int k = 0; k < 3 * out.torn; k++) out.loosened[k] -= k % 3 == 0 ? sx : k % 3 == 1 ? sy : sz;
        return out;
    }
}
