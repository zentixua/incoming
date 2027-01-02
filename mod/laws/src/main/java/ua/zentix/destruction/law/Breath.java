package ua.zentix.destruction.law;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import ua.zentix.base.api.Inside;
import ua.zentix.laws.seam.Struck.Out;

/**
 * What a shut place breathes out by its openings after a burst in it, and back in: read of the air {@link Stream} works, tick by tick, and when that has come to one pressure the place goes on as a hollow with its ways out, whose air
 * has weight, until its walls have cooled it and nothing moves. An opening is a face between air that was inside as the land was found and any other, whether it was open then or a wall has gone since. Pure.
 */
final class Breath {
    /** Takes what has gone through in the tick of that number after the first charge; nothing is changed in it afterwards. */
    interface To {
        void tick(int tick, List<Out> through);
    }

    static final double TICK = .05;
    /** kg of soot a kg of TNT leaves in its gas: what of its free carbon, .185 of it, outlives the burning (EPA/600/R-98/103). */
    private static final double SOOT = .185 * .03;
    /** A gram a tick is nothing anybody sees or hears. */
    private static final double LEAST = .001;
    /** What is lost to walls: W/(m² K) by what blows along them, and how black hot sooty gas is (est.). */
    private static final double BLOWN = 10, BLACK = .8, STEFAN = 5.67e-8;
    /** So long at most the hollow is followed, s, and m/s under which all is still: nobody hears it or sees smoke move by it. */
    private static final double LAST = 40, STILL = 5;
    /** What an edge lets by of a hole ({@code Openings}), and how much air beyond both ends of a way out moves with it, over the root of its area. */
    private static final double EDGE = .7, ENDS = .8;
    private static final double G = 1.4, CV = 717.5, R = 287, T0 = 288.15, P0 = Air.P0, RHO = Air.RHO0;
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private final Air air;
    private final Inside inside;
    private final int[] b;
    private final int[] at, x, y, z, face;
    /** By opening, of this tick: kg, J, kg of soot. */
    private final double[][] sum;
    private final To to;
    /** By opening, m/s out by it, when the place goes on as a hollow. */
    private final double[] fast;
    /** What has gone of the walls since; the air itself may still be worked for bodies, who are not there yet. */
    private final BitSet left = new BitSet();
    private int tick;
    private double now;

    /** @param found the land before anything went; {@code b}: the box of {@code air} */
    Breath(Gas.Land found, Air air, int[] b, To to) {
        this.air = air;
        this.b = b;
        this.to = to;
        inside = new Inside(found::solid, b[0], b[1], b[2], b[3], b[4], b[5]);
        int n = 0;
        int[] a = new int[64], x = a.clone(), y = a.clone(), z = a.clone(), f = a.clone();
        for (int q = b[1]; q <= b[4]; q++) for (int p = b[0]; p <= b[3]; p++) for (int r = b[2]; r <= b[5]; r++) for (int k = 0; k < 6; k++) {
            // where the box ends the place goes on: that is no way out
            if (!inside.opens(p, q, r, k) || air.at(p + D[k][0], q + D[k][1], r + D[k][2]) < 0) continue;
            if (n == a.length) {
                a = Arrays.copyOf(a, 2 * n);
                x = Arrays.copyOf(x, 2 * n);
                y = Arrays.copyOf(y, 2 * n);
                z = Arrays.copyOf(z, 2 * n);
                f = Arrays.copyOf(f, 2 * n);
            }
            a[n] = air.at(p, q, r);
            x[n] = p;
            y[n] = q;
            z[n] = r;
            f[n++] = k;
        }
        at = Arrays.copyOf(a, n);
        this.x = x;
        this.y = y;
        this.z = z;
        face = f;
        sum = new double[n][3];
        fast = new double[n];
    }

    /** Nothing leads out, or may. */
    boolean none() {
        return at.length == 0;
    }

    /** The air has gone on by {@code h} s to {@code now}. */
    void on(double now, double h) {
        for (int o = 0; o < at.length; o++) {
            double[] t = air.through(at[o], face[o]);
            if (t[0] == 0) continue;
            sum[o][0] += t[0] * h;
            sum[o][1] += t[1] * h;
            if (t[0] > 0) sum[o][2] += t[0] * h * SOOT * air.fuelled().at[at[o]] / Math.max(air.mass[at[o]], 1e-9);
        }
        this.now = now;
        while (now >= (tick + 1) * TICK) tell();
    }

    private void tell() {
        List<Out> l = new ArrayList<>();
        for (int o = 0; o < at.length; o++) {
            double[] s = sum[o];
            if (Math.abs(s[0]) > LEAST) l.add(new Out(x[o], y[o], z[o], face[o], tick * TICK, (tick + 1) * TICK, s[1], s[0], s[2]));
            Arrays.fill(s, 0);
        }
        to.tick(tick++, l);
    }

    /** One hole of a hollow. */
    private static final class Hole {
        final List<Integer> faces = new ArrayList<>();
        /** m², m of air that moves in it, m/s out by it. */
        double area, neck, speed;
    }

    /** A place whose air is one. */
    private static final class Hollow {
        double volume, mass, heat, smoke, walls;
        final BitSet cells = new BitSet();
        final List<Hole> holes = new ArrayList<>();
    }

    /** From here on without the worked air: each place by what is in it now. {@code joules}: what its gas has still to burn, in some hundredths of a second: at once; {@code doors}: what of its walls goes later, by its time. */
    void rest(double joules, List<Stream.Opens> doors) {
        for (int o = 0; o < at.length; o++) fast[o] = air.through(at[o], face[o])[0] / air.mass[at[o]] / EDGE;
        List<Hollow> all = hollows();
        for (Hollow h : all) h.heat += joules * h.smoke / Math.max(air.fuelled().gave, 1e-9);
        // the tick that is under way is told whole
        double first = (tick + 1) * TICK - now;
        int door = 0;
        for (boolean goes = true; (goes || door < doors.size()) && now < LAST; first = TICK) {
            goes = false;
            int was = door;
            for (; door < doors.size() && doors.get(door).at() <= now; door++) {
                Stream.Opens d = doors.get(door);
                if (air.at(d.x(), d.y(), d.z()) >= 0) left.set(air.at(d.x(), d.y(), d.z()));
            }
            if (door > was) for (Hollow h : all) {
                for (Hole o : h.holes) for (int f : o.faces) fast[f] = o.speed;
                holes(h);
            }
            for (Hollow h : all) goes |= on(h, first);
            now += first;
            tell();
        }
    }

    /** True: it still moves. */
    private boolean on(Hollow w, double seconds) {
        int n = (int) Math.ceil(seconds / .001);
        double h = seconds / n;
        boolean goes = false;
        for (int i = 0; i < n; i++) {
            double p = w.heat * (G - 1) / w.volume, kelvin = w.heat / (w.mass * CV), dense = w.mass / w.volume, mass = 0, heat = 0;
            for (Hole o : w.holes) {
                double of = o.speed >= 0 ? dense : RHO, fast = Math.sqrt(G * R * (o.speed >= 0 ? kelvin : T0));
                o.speed += h * (p - P0) / (of * o.neck);
                // what has gone through leaves its motion outside: closed form, so it never turns by it
                o.speed /= 1 + h * Math.abs(o.speed) / (2 * o.neck);
                o.speed = Math.clamp(o.speed, -fast, fast);
                double kg = Math.min((o.speed >= 0 ? dense : RHO) * o.speed * o.area * EDGE * h, .2 * w.mass / w.holes.size()), from = kg > 0 ? kelvin : T0;
                mass += kg;
                heat += kg * G * CV * from;
                double over = kg * G * CV * (from - T0), soot = kg > 0 ? SOOT * w.smoke * kg / w.mass : 0;
                for (int f : o.faces) {
                    sum[f][0] += kg / o.faces.size();
                    sum[f][1] += over / o.faces.size();
                    sum[f][2] += soot / o.faces.size();
                }
                goes |= Math.abs(o.speed) > STILL;
            }
            w.smoke *= 1 - Math.max(0, mass) / w.mass;
            w.mass -= mass;
            w.heat -= heat;
            kelvin = w.heat / (w.mass * CV);
            double loses = w.walls * (BLOWN * (kelvin - T0) + BLACK * STEFAN * (kelvin * kelvin * kelvin * kelvin - T0 * T0 * T0 * T0)) * h, cold = w.mass * CV * T0;
            w.heat += Math.clamp(-loses, -.1 * Math.abs(w.heat - cold), .1 * Math.abs(w.heat - cold));
        }
        return goes;
    }

    private List<Hollow> hollows() {
        BitSet leads = new BitSet();
        for (int o = 0; o < at.length; o++) leads.set(6 * at[o] + face[o]);
        List<Hollow> out = new ArrayList<>();
        boolean[] seen = new boolean[air.all];
        for (int o = 0; o < at.length; o++) {
            if (seen[at[o]]) continue;
            Hollow w = new Hollow();
            ArrayDeque<int[]> next = new ArrayDeque<>();
            next.add(new int[]{x[o], y[o], z[o]});
            seen[at[o]] = true;
            while (!next.isEmpty()) {
                int[] p = next.poll();
                int i = air.at(p[0], p[1], p[2]);
                w.cells.set(i);
                w.volume++;
                w.mass += air.mass[i];
                w.heat += air.e[i] + Air.E0;
                w.smoke += air.fuelled().at[i];
                for (int k = 0; k < 6; k++) {
                    int a = p[0] + D[k][0], c = p[1] + D[k][1], d = p[2] + D[k][2], j = air.at(a, c, d);
                    if (j < 0 || leads.get(6 * i + k) && air.there[j] != 0) continue;
                    if (air.there[j] == 0) w.walls++;
                    // a partition that has gone joins two rooms; where the wall to the street stood the street begins
                    else if (!seen[j] && (inside.at(a, c, d) || gone(a, c, d, k))) {
                        seen[j] = true;
                        next.add(new int[]{a, c, d});
                    }
                }
            }
            holes(w);
            out.add(w);
        }
        return out;
    }

    /** What stood there has gone, and behind it is a room again. */
    private boolean gone(int a, int c, int d, int k) {
        for (int n = 1; n <= 3; n++) if (inside.at(a + n * D[k][0], c + n * D[k][1], d + n * D[k][2])) return true;
        return false;
    }

    private boolean open(int o) {
        int[] d = D[face[o]];
        int j = air.at(x[o] + d[0], y[o] + d[1], z[o] + d[2]);
        return air.there[j] != 0 || left.get(j);
    }

    /** Its ways out as its walls are now. */
    private void holes(Hollow w) {
        w.holes.clear();
        List<Integer> mine = new ArrayList<>();
        for (int o = 0; o < at.length; o++) if (w.cells.get(at[o]) && open(o)) mine.add(o);
        Map<List<Integer>, Integer> left = new HashMap<>();
        for (int o : mine) left.put(List.of(x[o], y[o], z[o], face[o]), o);
        for (int from : mine) {
            if (left.remove(List.of(x[from], y[from], z[from], face[from])) == null) continue;
            Hole h = new Hole();
            ArrayDeque<Integer> next = new ArrayDeque<>(List.of(from));
            double flows = 0;
            while (!next.isEmpty()) {
                int o = next.poll(), f = face[o];
                h.faces.add(o);
                flows += fast[o];
                for (int k = 0; k < 6; k++) if (k / 2 != f / 2) {
                    Integer q = left.remove(List.of(x[o] + D[k][0], y[o] + D[k][1], z[o] + D[k][2], f));
                    if (q != null) next.add(q);
                }
            }
            h.area = h.faces.size();
            h.speed = flows / h.area;
            h.neck = deep(h) + ENDS * Math.sqrt(h.area);
            w.holes.add(h);
        }
    }

    /** How far in from a hole its way is no wider than itself, m. */
    private int deep(Hole h) {
        int[] in = D[face[h.faces.getFirst()] ^ 1];
        Set<List<Integer>> own = new HashSet<>();
        for (int o : h.faces) own.add(List.of(x[o], y[o], z[o]));
        for (int n = 1; ; n++) {
            int through = 0, aside = 0;
            for (int o : h.faces) {
                int a = x[o] + n * in[0], c = y[o] + n * in[1], d = z[o] + n * in[2];
                if (!inside.at(a, c, d)) continue;
                through++;
                for (int k = 0; k < 6; k++) if (k / 2 != face[o] / 2 && inside.at(a + D[k][0], c + D[k][1], d + D[k][2]) && !own.contains(List.of(x[o] + D[k][0], y[o] + D[k][1], z[o] + D[k][2]))) aside++;
            }
            // it ends, or opens into what is wider than it by half of its rim
            if (2 * through < h.faces.size() || aside > 2 * Math.sqrt(h.area)) return n;
        }
    }
}
