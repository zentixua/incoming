package ua.zentix.destruction.law;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;

/** Three laws of support on the same buildings. A: {@link Frame} as it is. B: {@link Solid}, forces and moments block by block. C: {@link Solid} on cells of four blocks. */
final class Trial {
    private Trial() {}

    static final double MARGIN = Double.parseDouble(System.getProperty("margin", "1.5")), FINE = 1e-4;

    interface Load {
        void on(Solid s, double k);
    }

    static void say(String f, Object... a) {
        System.out.printf(Locale.ROOT, f + "%n", a);
    }

    public static void main(String[] a) throws IOException {
        long t = System.nanoTime();
        switch (a[0]) {
            case "hand" -> hand();
            case "brace" -> brace();
            case "mast" -> mast();
            case "push" -> push();
            case "bridge" -> bridge();
            case "mined" -> mined();
            case "falls" -> falls(Path.of(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
            case "speed" -> speed(Integer.parseInt(a[1]));
            case "order" -> order(Integer.parseInt(a[1]));
            case "blow" -> blow();
            case "whole" -> whole();
            case "exact" -> exact();
            case "near" -> near();
            case "wild" -> wild();
            case "sweep" -> sweep(Integer.parseInt(a[1]), Integer.parseInt(a[2]));
            default -> throw new IllegalArgumentException(a[0]);
        }
        say("(%s: %.0f s)", a[0], (System.nanoTime() - t) / 1e9);
    }

    static List<int[]> blocks(Town t, int x0, int y0, int z0, int x1, int y1, int z1) {
        List<int[]> l = new ArrayList<>();
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = y0; y <= y1; y++) if (t.at(x, y, z).form() != Stuff.Form.VOID) l.add(new int[]{x, y, z});
        return l;
    }

    static List<int[]> blocks(Town t) {
        return blocks(t, -10, 0, -10, 90, 200, 90);
    }

    // ---- against sums by hand ----

    static double rel(double got, double hand) {
        return 100 * (got / hand - 1);
    }

    static void hand() {
        double E = Solid.MATS.get("concrete").e(), w = Stuffs.CONCRETE.mass() * Solid.G, I = 1 / 12.0, GA = .35 * E;
        for (int cell : new int[]{1, 4}) {
            say("law %s", cell == 1 ? "B" : "C");
            for (int l : new int[]{4, 8, 16}) {
                // a deck one block wide out of a pier that cannot move
                Town t = new Town().box(0, 0, 0, 0, 0, 0, Stuffs.FIRM).box(1, 0, 0, l, 0, 0, Stuffs.CONCRETE);
                Solid s = new Solid(up(t, 8), up(blocks(t), 8), cell);
                s.solve(1e-8);
                // the first section this law looks at: the root itself, or the first border of its cells
                double m = 0, hand = 0;
                int near = Integer.MAX_VALUE;
                for (int e = 0; e < s.faces; e++) if (s.g.b[e] >= 0 && s.g.nx[e] != 0) {
                    int from = Math.min(s.x[s.g.a[e]], s.x[s.g.b[e]]);
                    double[] v = s.felt(e, new double[6]);
                    if (v == null || from >= near) continue;
                    near = from;
                    m = v[3];
                    hand = w * (l - from) * (l - from) / 2.0;
                }
                // sinks against the pier's head, which turns with the load
                int head = 6 * s.at(0, 8, 0), end = 6 * s.at(l, 8, 0);
                double tip = -(s.q[end + 1] - s.q[head + 1] - s.q[head + 5] * l), by = w * (Math.pow(l, 4) / 8 / (E * I) + l * l / 2.0 / GA);
                if (near == Integer.MAX_VALUE) say("  overhang %2d: no section of it is looked at", l);
                else say("  overhang %2d: moment %d from the root %.0f N m, by hand %.0f, %+.1f %% (at the root %.0f); tip sinks %.3f mm, by hand %.3f, %+.0f %%", l, near, m, hand, rel(m, hand), w * l * l / 2.0, tip * 1e3, by * 1e3, rel(tip, by));
            }
            // portal: two posts 16 high fixed in the ground, a beam between their heads, pushed at the top; with a bar from corner to corner
            int h = 16, L = 16;
            Town t = new Town().box(0, 0, 0, 0, h, 0, Stuffs.CONCRETE).box(L, 0, 0, L, h, 0, Stuffs.CONCRETE).box(0, h, 0, L, h, 0, Stuffs.CONCRETE);
            double H = h + .5, rho = H / L, k = 24 * E * I / Math.pow(H, 3) * (6 * rho + 1) / (6 * rho + 4), free = 0;
            k = 1 / (1 / k + H / (2 * GA));
            for (double bar : new double[]{0, 1e6, 1e7}) {
                Solid f = new Solid(t, blocks(t), cell);
                double[] rod = {f.at(0, 0, 0), f.at(L, h, 0), bar, 1e12};
                Solid s = bar == 0 ? f : new Solid(t, blocks(t), cell, rod);
                Arrays.fill(s.f, 0);
                s.f[6 * s.at(0, h, 0)] = s.f[6 * s.at(L, h, 0)] = 5e4;
                s.solve(1e-9);
                double got = 1e5 / ((s.q[6 * s.at(0, h, 0)] + s.q[6 * s.at(L, h, 0)]) / 2);
                if (bar == 0) free = got;
                double cos = L / Math.hypot(L, h), more = bar * cos * cos;
                say("  portal 16x16, bar %.0e N/m: stiffness %.3e N/m, by hand %.3e, %+.1f %%; the bar alone adds %.3e, by hand %.3e", bar, got, k + more, rel(got, k + more), got - free, more);
            }
        }
    }

    static Town up(Town t, int y) {
        Town u = new Town();
        for (int[] b : blocks(t)) u.set(b[0], b[1] + y, b[2], t.at(b[0], b[1], b[2]));
        u.box(0, 0, 0, 0, y, 0, Stuffs.FIRM);
        return u;
    }

    static List<int[]> up(List<int[]> l, int y) {
        List<int[]> o = new ArrayList<>();
        for (int[] b : l) o.add(new int[]{b[0], b[1] + y, b[2]});
        for (int k = 0; k < y; k++) o.add(new int[]{0, k, 0});
        return o;
    }

    // ---- how much of a push from the side it bears ----

    /** Largest {@code k} nothing falls under, and the first at which a joint gives. The building is proven under its own weight first. */
    static double[] bears(Town t, List<int[]> at, int cell, double top, Load load, double[]... rods) {
        double lo = 0, hi = top;
        double first = 0, bad = top;
        Solid s = new Solid(t, at, cell, rods);
        s.solve(1e-6);
        s.prove(MARGIN);
        double[] dead = s.q.clone(), g = s.f.clone();
        load.on(s, 1);
        s.solve(1e-6);
        double[] live = s.q.clone();
        for (int i = 0; i < live.length; i++) live[i] -= dead[i];
        for (int k = 0; k < 40; k++) {
            double mid = (first + bad) / 2;
            for (int i = 0; i < live.length; i++) s.q[i] = dead[i] + mid * live[i];
            if (s.worst() > 1) bad = mid;
            else first = mid;
        }
        lo = first;
        while (hi / Math.max(lo, 1e-9) > 1.03) {
            double mid = lo <= 0 ? hi / 2 : Math.sqrt(lo * hi);
            Solid c = new Solid(t, at, cell, rods);
            c.solve(1e-6);
            c.prove(MARGIN);
            load.on(c, mid);
            if (c.run(FINE).isEmpty() && !c.unsettled) lo = mid;
            else hi = mid;
        }
        return new double[]{first, lo};
    }

    /** The same of today's law: every block pressed for two seconds by so many of its own weights. It cannot be told from where. */
    static double scalar(Town t, List<int[]> at, double top, java.util.function.ToDoubleFunction<int[]> load) {
        double lo = 0, hi = top;
        for (int k = 0; k < 14; k++) {
            double mid = lo == 0 ? hi / 8 : Math.sqrt(lo * hi);
            if (pressed(t, at, load, mid) == 0) lo = mid;
            else hi = mid;
            if (lo == 0 && hi < 1e-3) return 0;
        }
        return lo;
    }

    static int pressed(Town t, List<int[]> at, java.util.function.ToDoubleFunction<int[]> load, double k) {
        int[] b = at.getFirst();
        Frame f = Frame.around(t, new int[]{b[0]}, new int[]{b[1]}, new int[]{b[2]}, 1, 64);
        for (int s = 0; s < 120; s++) {
            for (int[] p : at) {
                int i = f.at(p[0], p[1], p[2]);
                if (i >= 0 && f.stands(i)) f.press(i, k * load.applyAsDouble(p));
            }
            f.step(1 / 60.0);
        }
        return f.loose.stream().mapToInt(l -> l.nodes().length).sum() + f.crushed.size();
    }

    static Load quake(double gx, double gz) {
        return (s, k) -> s.weigh(gx * k, gz * k);
    }

    /** Five storeys, 3 x 2 bays of five blocks, floors one thick on posts; 0: bare, 1: stairs of blocks in the middle bays, 2: walls there. */
    static Town storeys(int how) {
        Town t = new Town();
        for (int s = 0; s < 5; s++) {
            int y = 5 * s;
            for (int x = 0; x <= 15; x += 5) for (int z = 0; z <= 10; z += 5) t.box(x, y, z, x, y + 3, z, Stuffs.CONCRETE);
            t.box(0, y + 4, 0, 15, y + 4, 10, Stuffs.CONCRETE);
            for (int z : new int[]{0, 10}) for (int k = 1; k <= 4; k++) {
                if (how == 1) {
                    t.set(5 + k, y + k - 1, z, Stuffs.CONCRETE);
                    if (k < 4) t.set(5 + k, y + k, z, Stuffs.CONCRETE);
                }
                if (how == 2) t.box(5 + k, y, z, 5 + k, y + 3, z, Stuffs.CONCRETE);
            }
        }
        return t;
    }

    static double sway(Town t, int cell, double[]... rods) {
        Solid s = new Solid(t, blocks(t), cell, rods);
        s.solve(1e-7);
        double was = s.q[6 * s.at(0, 24, 5)];
        s.weigh(.1, 0);
        s.solve(1e-7);
        return s.q[6 * s.at(0, 24, 5)] - was;
    }

    static double[][] bars(Town t) {
        Solid s = new Solid(t, blocks(t), 1);
        List<double[]> r = new ArrayList<>();
        // a straight bar of the same concrete, one block thick, from the foot of a post to the head of the next: EA/L
        for (int k = 0; k < 5; k++) for (int z : new int[]{0, 10}) {
            int low = k == 0 ? 0 : 5 * k - 1;
            r.add(new double[]{s.at(5, low, z), s.at(10, 5 * k + 4, z), 6e9 / Math.hypot(5, 5 * k + 4 - low), 1156e3});
        }
        return r.toArray(new double[0][]);
    }

    static void brace() {
        say("five storeys of posts and floors, pushed along x by its own mass; share of g at the first joint that gives / at the first block that falls; top sways at 0.1 g, mm");
        // by hand: storey stiffness of 12 posts fixed at both ends (24 E I / h3 a pair), sum of storey shears over it
        String[] names = {"bare", "stairs of blocks", "walls in the middle bay", "straight bars (sum only)"};
        for (int how = 0; how < 4; how++) {
            Town t = storeys(how == 3 ? 0 : how);
            double[][] rods = how == 3 ? bars(t) : new double[0][];
            List<int[]> at = blocks(t);
            StringBuilder r = new StringBuilder("  %-26s %5d blocks |".formatted(names[how], at.size()));
            for (int cell : new int[]{1, 4}) {
                double[] b = bears(t, at, cell, 20, quake(1, 0), rods);
                r.append(String.format(Locale.ROOT, " %s: %.2f / %.2f g, sways %.2f mm |", cell == 1 ? "B" : "C", b[0], b[1], 1e3 * sway(t, cell, rods)));
            }
            if (how < 3) r.append(String.format(Locale.ROOT, " A, every block pressed: %.2f of its weight", scalar(t, at, 20, p -> t.at(p[0], p[1], p[2]).hold().weight())));
            say("%s", r);
        }
        double E = 6e9, H = 5, k = 12 * 12 * E / 12 / (H * H * H);
        Town t = storeys(0);
        double floor = Stuffs.CONCRETE.mass() * Solid.G * .1 * (176 + 12 * 4), d = 0, db = 0;
        double bar = 2 * 6e9 / Math.hypot(5, 5) * .5;
        for (int s = 1; s <= 5; s++) {
            d += s * floor / k;
            db += s * floor / (k + bar);
        }
        say("  by hand, floors that do not bend: bare sways %.2f mm, with straight bars %.2f mm (bars alone; posts and floors do not lengthen)", d * 1e3, db * 1e3);
    }

    static void mast() {
        say("a mast one block thick, 24 high, wind on every block of it; kN/m2 at the first joint that gives / at the fall");
        double one = Stuffs.BRICK.mass() * Solid.G / 1000;
        for (int h : new int[]{3, 6, 12, 24, 48}) {
            Town t = new Town().box(0, 0, 0, 0, h - 1, 0, Stuffs.LOG);
            double[] b = bears(t, blocks(t), 1, 2000, (s, k) -> {
                for (int i = 0; i < s.n; i++) s.f[6 * i] = k * 1000;
            });
            say("  log, %2d high: B %.2f, by hand %.2f, A %.2f", h, b[1], (745e3 + 150 * 9.81 * h) / 6 / (h * h / 2.0) / 1000, scalar(t, blocks(t), 2000, p -> 1 / one));
        }
        for (Stuff of : new Stuff[]{Stuffs.LOG, Stuffs.CONCRETE}) {
            Town bare = new Town().box(0, 0, 0, 0, 23, 0, of);
            // guys: four straight ropes from the head to blocks in the ground 12 away; or stairs of the same blocks
            Town rope = new Town().box(0, 0, 0, 0, 23, 0, of);
            int[][] feet = {{12, 0}, {-12, 0}, {0, 12}, {0, -12}};
            for (int[] p : feet) rope.set(p[0], 0, p[1], Stuffs.FIRM);
            Town stairs = new Town().box(0, 0, 0, 0, 23, 0, of);
            for (int[] p : feet) for (int y = 0; y < 23; y++) {
                int d = 12 - (y + 1) / 2;
                if (d > 0) stairs.set(p[0] / 12 * d, y, p[1] / 12 * d, of);
            }
            List<int[]> at = blocks(rope, -15, 0, -15, 15, 30, 15);
            Solid s = new Solid(rope, at, 1);
            double l = Math.hypot(12, 23), k = 2e10 * 3e-4 / l;
            double[][] ropes = new double[4][];
            for (int i = 0; i < 4; i++) ropes[i] = new double[]{s.at(0, 23, 0), s.at(feet[i][0], 0, feet[i][1]), k, 3e5};
            Load wind = (o, q) -> {
                for (int i = 0; i < o.n; i++) if (o.x[i] == 0 && o.z[i] == 0) o.f[6 * i] = q * 1000;
            };
            double W = 1 / 6.0, pull = Solid.MATS.get(of.name()).pull(), dead = of.mass() * Solid.G * 24;
            double hand = (pull + dead) * W / (24 * 24 / 2.0) / 1000;
            // propped at the head by a spring: R = 3/8 q H / (1 + 3 E I / (k H3)), two ropes in the wind's plane, both work (they are set tight)
            double E = Solid.MATS.get(of.name()).e(), kx = 2 * k * 144 / (l * l), share = .375 / (1 + 3 * E / 12 / (kx * Math.pow(23.5, 3))), roped = (pull + dead) * W / (24 * 24 / 2.0 - share * 24 * 23.5) / 1000;
            for (int cell : new int[]{1, 4}) {
                double[] b = bears(bare, blocks(bare), cell, 200, wind), r = bears(rope, at, cell, 200, wind, ropes), st = bears(stairs, blocks(stairs, -15, 0, -15, 15, 30, 15), cell, 200, wind);
                say("  %-8s %s: bare %.2f / %.2f (by hand %.2f); on ropes %.2f / %.2f (by hand %.2f at the foot); on stairs of blocks %.2f / %.2f", of.name(), cell == 1 ? "B" : "C", b[0], b[1], hand, r[0], r[1], roped, st[0], st[1]);
            }
            double unit = Stuffs.BRICK.mass() * Solid.G / 1000;
            java.util.function.ToDoubleFunction<int[]> p = b -> b[0] == 0 && b[2] == 0 ? 1 / unit : 0;
            say("  %-8s A: bare %.2f; on stairs of blocks %.2f (kN on every block of the mast; from which side cannot be said)", of.name(), scalar(bare, blocks(bare), 2000, p), scalar(stairs, blocks(stairs, -15, 0, -15, 15, 30, 15), 2000, p));
        }
    }

    static Town hut() {
        Town t = new Town().house(0, 0, 9, 7, 4, Stuffs.BOARDS, Stuffs.BOARDS);
        for (int[] c : new int[][]{{0, 0}, {8, 0}, {0, 6}, {8, 6}}) t.box(c[0], 0, c[1], c[0], 3, c[1], Stuffs.LOG);
        return t.set(4, 0, 0, Stuff.AIR).set(4, 1, 0, Stuff.AIR).set(2, 2, 0, Stuffs.GLASS).set(6, 2, 0, Stuffs.GLASS);
    }

    static void push() {
        say("one push of the same size on the same blocks from four sides: kN/m2 on the face at which the first block falls (B, C), pressed so (A)");
        Town wall = new Town().box(0, 0, 0, 12, 5, 0, Stuffs.BRICK), ribbed = new Town().box(0, 0, 0, 12, 5, 0, Stuffs.BRICK);
        for (int x = 0; x <= 12; x += 4) for (int k = 1; k <= 2; k++) ribbed.box(x, 0, k, x, 5 - k, k, Stuffs.BRICK);
        Town brickHut = new Town().house(0, 0, 9, 7, 4, Stuffs.BRICK, Stuffs.CONCRETE);
        Object[][] all = {{"free wall 13x6, brick", wall}, {"the same with buttresses behind", ribbed}, {"front of a brick hut", brickHut}, {"front of the wooden hut", hut()}};
        double unit = Stuffs.BRICK.mass() * Solid.G / 1000;
        for (Object[] o : all) {
            Town t = (Town) o[1];
            List<int[]> at = blocks(t);
            StringBuilder r = new StringBuilder("  %-34s".formatted(o[0]));
            for (int cell : new int[]{1, 4}) {
                r.append(cell == 1 ? " B:" : " | C:");
                for (double[] d : new double[][]{{0, 0, 1}, {0, 0, -1}, {1, 0, 0}, {0, -1, 0}}) {
                    double[] b = bears(t, at, cell, 5000, (s, k) -> {
                        for (int i = 0; i < s.n; i++) if (s.z[i] == 0) {
                            s.f[6 * i] += d[0] * k * 1000;
                            s.f[6 * i + 1] += d[1] * k * 1000;
                            s.f[6 * i + 2] += d[2] * k * 1000;
                        }
                    });
                    r.append(String.format(Locale.ROOT, " %s %.1f", d[2] > 0 ? "from the front" : d[2] < 0 ? "from behind" : d[0] > 0 ? "along" : "down", b[1]));
                }
            }
            r.append(String.format(Locale.ROOT, " | A: %.1f whatever the side", scalar(t, at, 5000, b -> b[2] == 0 ? 1 / unit : 0)));
            say("%s", r);
        }
    }

    // ---- what falls after blocks are taken ----

    static int falls(Town t, List<int[]> at, int cell, List<int[]> take) {
        if (cell == 0) {
            Removals r = new Removals();
            for (int[] b : take) r.add(b[0], b[1], b[2], 0, 0, 0, false, false);
            return Fall.after(t, r, 48).fell.size();
        }
        Solid s = new Solid(t, at, cell);
        s.solve(FINE);
        s.prove(MARGIN);
        for (int[] b : take) s.take(s.at(b[0], b[1], b[2]));
        return s.run(FINE).size();
    }

    static void bridge() {
        say("a deck 5 wide on three piers loses the middle one: how much of it falls, by the length left between the outer two; ribs: two beams one block deep under it");
        for (int ribs = 0; ribs < 2; ribs++) for (int cell : new int[]{0, 1, 4}) {
            StringBuilder r = new StringBuilder("  %-10s %s:".formatted(ribs == 0 ? "plain" : "with ribs", cell == 0 ? "A" : cell == 1 ? "B" : "C"));
            for (int half : new int[]{3, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 20}) {
                Town t = span(half, ribs == 1);
                List<int[]> pier = blocks(t, half + 1, 0, 0, half + 1, 5, 4), all = blocks(t);
                int h = half;
                long deck = 0, piers = 0;
                for (List<Integer> b : fell(t, all, pier, cell)) if (b.get(1) >= 6 && b.get(0) > 0 && b.get(0) < 2 * h + 2) deck++;
                    else piers++;
                r.append(String.format(" %d: %.0f%%%s", 2 * half + 1, 100.0 * deck / blocks(t, 1, 6, 0, 2 * h + 1, 7, 4).size(), piers > 30 ? " and a pier" : ""));
            }
            say("%s", r);
        }
        double w = Stuffs.CONCRETE.mass() * Solid.G, W = 1 / 6.0, pull = Solid.MATS.get("concrete").pull();
        // slab one block thick, ends held by the piers: wL2/12 at the ends, then a hinge there and wL2/16 when it goes altogether (both ends and the middle full)
        double first = Math.sqrt(12 * pull * W / w), last = Math.sqrt(16 * pull * W / w);
        // T of 5 slab blocks over 2 rib blocks: middle axis, moment of inertia about it
        double A = 7, c = (5 * 1.5 + 2 * .5) / A, I = 7 / 12.0 + 5 * Math.pow(1.5 - c, 2) + 2 * Math.pow(c - .5, 2), top = I / (2 - c), low = I / c;
        double fr = Math.sqrt(12 * pull * Math.min(top, low) / (7 * w)), lr = Math.sqrt(8 * pull * (top + low) / (7 * w));
        say("  by hand, clear span: plain gives at %.0f, falls at %.0f; with ribs gives at %.0f, falls at %.0f: times %.2f", first, last, fr, lr, lr / last);
    }

    static Town span(int half, boolean ribs) {
        int l = 2 * half + 1;
        Town t = new Town();
        for (int x : new int[]{0, half + 1, l + 1}) t.box(x, 0, 0, x, 5, 4, Stuffs.CONCRETE);
        if (ribs) t.box(0, 6, 1, l + 1, 6, 1, Stuffs.CONCRETE).box(0, 6, 3, l + 1, 6, 3, Stuffs.CONCRETE).box(0, 7, 0, l + 1, 7, 4, Stuffs.CONCRETE);
        else t.box(0, 6, 0, l + 1, 6, 4, Stuffs.CONCRETE);
        for (int x : new int[]{0, half + 1, l + 1}) if (ribs) t.box(x, 6, 0, x, 6, 4, Stuffs.CONCRETE);
        return t;
    }

    static void mined() {
        say("the walls of a house mined out block by block, lowest course first, all round but the last corner; how many of the course were gone when the first block fell, and how many fell at the end");
        Object[][] all = {{"wooden hut", hut()}, {"brick house 8x8", new Town().house(0, 0, 8, 8, 5, Stuffs.BRICK, Stuffs.CONCRETE)}, {"cottage", Buildings.cottage()}, {"stone tower 7x7x38", Buildings.tower()}};
        for (Object[] o : all) {
            Town t = (Town) o[1];
            List<int[]> at = blocks(t), foot = new ArrayList<>();
            for (int[] b : at) if (b[1] == 0) foot.add(b);
            int[] c = foot.getFirst();
            // round the house from one corner
            double mx = foot.stream().mapToInt(b -> b[0]).average().orElse(0), mz = foot.stream().mapToInt(b -> b[2]).average().orElse(0);
            foot.sort(java.util.Comparator.comparingDouble(b -> Math.atan2(b[2] - mz, b[0] - mx)));
            for (int cell : new int[]{0, 1, 4}) {
                StringBuilder r = new StringBuilder("  %-20s %s: %d in the course;".formatted(o[0], cell == 0 ? "A" : cell == 1 ? "B" : "C", foot.size()));
                for (int proof = 0; proof < 2; proof++) {
                    // 0: each look takes what it finds for proven; 1: only the house as it was built is
                    int first = -1, fell = 0;
                    Town now = copy(t, at);
                    List<int[]> left = new ArrayList<>(at);
                    Solid s = null;
                    List<int[]> gone = new ArrayList<>();
                    for (int k = 0; k < foot.size() && first < 0; k++) {
                        int[] b = foot.get(k);
                        if (proof == 0) {
                            fell = falls(now, left, cell, List.of(b));
                            now.set(b[0], b[1], b[2], Stuff.AIR);
                            left.remove(b);
                        } else if (cell == 0) {
                            gone.add(b);
                            fell = falls(t, at, 0, gone);
                        } else {
                            if (s == null) {
                                s = new Solid(t, at, cell);
                                s.solve(FINE);
                                s.prove(MARGIN);
                            }
                            s.take(s.at(b[0], b[1], b[2]));
                            fell = s.run(FINE).size();
                        }
                        if (fell > 0) first = k + 1;
                    }
                    r.append(String.format(" %s: %s;", proof == 0 ? "every look proves anew" : "proven once, as built", first < 0 ? "never" : "at " + first + ", " + fell + " fell"));
                }
                say("%s", r);
            }
        }
    }

    static Town copy(Town t, List<int[]> at) {
        Town u = new Town();
        for (int[] b : at) u.set(b[0], b[1], b[2], t.at(b[0], b[1], b[2]));
        return u;
    }

    record One(String name, Town town, List<int[]> at) {}

    static One read(Path p) throws IOException {
        List<String> lines = Files.readAllLines(p);
        if (lines.isEmpty()) return new One(p.getFileName().toString(), new Town(), List.of());
        int low = Integer.MAX_VALUE;
        for (String l : lines) low = Math.min(low, Integer.parseInt(l.split(" ")[1]));
        int[] wide = new int[4];
        for (String l : lines) {
            int y = Integer.parseInt(l.split(" ")[1]) - low;
            if (y < 4) wide[y]++;
        }
        for (int y = 0; y < 3 && wide[y] * 3 < wide[y + 1]; y++) low++;
        Town t = new Town();
        List<int[]> at = new ArrayList<>();
        for (String l : lines) {
            String[] w = l.split(" ");
            Stuff s = Names.of(w[3]);
            int[] b = {Integer.parseInt(w[0]), Integer.parseInt(w[1]) - low, Integer.parseInt(w[2])};
            if (s.form() == Stuff.Form.VOID) continue;
            t.set(b[0], b[1], b[2], s);
            if (b[1] >= 0) at.add(b);
        }
        return new One(p.getFileName().toString().replace(".txt", ""), t, at);
    }

    /** Buildings nobody reckoned: do they stand by themselves, and what does one block mined do to them. */
    static void falls(Path dir, int part, int of) throws IOException {
        List<One> all = new ArrayList<>();
        try (var s = Files.list(dir)) {
            for (Path p : s.sorted().toList()) all.add(read(p));
        }
        all.add(new One("~flats", Buildings.flats(), blocks(Buildings.flats())));
        all.add(new One("~tower", Buildings.tower(), blocks(Buildings.tower())));
        all.add(new One("~cottage", Buildings.cottage(), blocks(Buildings.cottage())));
        all.add(new One("~lobby 8", Buildings.lobby(8, Stuffs.CONCRETE), blocks(Buildings.lobby(8, Stuffs.CONCRETE))));
        all.add(new One("~core 6", Buildings.core(31, 31, 6, 7, 8, 5, false), blocks(Buildings.core(31, 31, 6, 7, 8, 5, false))));
        for (int k = part; k < all.size(); k += of) {
            One o = all.get(k);
            if (o.at.size() < 60) continue;
            StringBuilder r = new StringBuilder("ROW " + o.name.replace(' ', '_'));
            int joints = 0, over = 0, hung = 0, n = 0;
            for (double str : new double[]{.5, 1, 2, 4}) for (int cell : new int[]{1, 4}) {
                Solid.strength = str;
                Solid s = new Solid(o.town, o.at, cell);
                n = s.n;
                hung = s.hung;
                if (str == 1 && cell == 1) {
                    s.solve(FINE);
                    joints = s.faces;
                    over = s.prove(1);
                    s = new Solid(o.town, o.at, cell);
                }
                r.append(" s").append(str).append(cell == 1 ? "B" : "C").append('=').append(s.run(FINE).size()).append(s.unsettled ? "?" : "");
            }
            Solid.strength = 1;
            r.append(" n=").append(n).append(" hung=").append(hung).append(" joints=").append(joints).append(" over=").append(over);
            List<int[]> low = new ArrayList<>();
            for (int[] b : o.at) if (b[1] < 5 && Solid.part(o.town.at(b[0], b[1], b[2])) && o.town.at(b[0], b[1], b[2]).solid()) low.add(b);
            for (int cell : new int[]{0, 1, 4}) {
                r.append(cell == 0 ? " A1=" : cell == 1 ? " B1=" : " C1=");
                for (int i = 0; i < 12 && !low.isEmpty(); i++) {
                    int[] b = low.get((int) (Break.hash(i, 7, 3) * low.size()));
                    r.append(i > 0 ? "," : "").append(falls(o.town, o.at, cell, List.of(b)));
                }
            }
            say("%s", r);
        }
    }

    /** What people build and no engineer would: nothing of it may fall until it is touched, nor far away when it is. */
    static void wild() {
        Stuff c = Stuffs.CONCRETE, b = Stuffs.BRICK, w = Stuffs.BOARDS;
        Town cone = new Town();
        for (int y = 0; y < 14; y++) cone.box(20 - y, y, 20 - y, 20 + y, y, 20 + y, b);
        Object[][] all = {{"plaza 41x41 on one post", new Town().box(20, 0, 20, 20, 9, 20, c).box(0, 10, 0, 40, 10, 40, c)},
            {"bridge one block wide, 80 long", new Town().box(0, 0, 0, 0, 8, 0, b).box(79, 0, 0, 79, 8, 0, b).box(0, 9, 0, 79, 9, 0, b)},
            {"roof of boards 41x41 on 4 corners", new Town().box(0, 0, 0, 0, 5, 0, w).box(40, 0, 0, 40, 5, 0, w).box(0, 0, 40, 0, 5, 40, w).box(40, 0, 40, 40, 5, 40, w).box(0, 6, 0, 40, 6, 40, w)},
            {"pyramid on its point", cone},
            {"house in the air", new Town().box(10, 20, 10, 25, 20, 25, c).box(10, 21, 10, 25, 24, 10, b).box(10, 21, 25, 25, 24, 25, b).box(10, 25, 10, 25, 25, 25, w)},
            {"tower 9x9x120 on a post", new Town().box(4, 0, 4, 4, 5, 4, c).box(0, 6, 0, 8, 125, 8, b).box(1, 7, 1, 7, 124, 7, Stuff.AIR)},
            {"arm 30 out of a tower", new Town().box(0, 0, 0, 4, 30, 4, b).box(5, 25, 2, 34, 25, 2, b)}};
        say("what stood though no law allows it; at rest: blocks that fall if only the material counts / if what stood is proven; joints that need it; then 30 single blocks mined anywhere: in how many cases more than 8 fall, the most");
        for (Object[] o : all) {
            Town t = (Town) o[1];
            List<int[]> at = blocks(t, 0, 0, 0, 80, 130, 45);
            StringBuilder r = new StringBuilder("  %-36s %5d blocks |".formatted(o[0], at.size()));
            for (int cell : new int[]{0, 1, 4}) {
                if (cell > 0) {
                    Solid s = new Solid(t, at, cell);
                    int plain = s.run(FINE).size();
                    s = new Solid(t, at, cell);
                    s.solve(FINE);
                    int over = s.prove(MARGIN), rest = s.run(FINE).size();
                    r.append(String.format(" %s: %d / %d, %d of %d joints;", cell == 1 ? "B" : "C", plain, rest, over, s.faces));
                } else r.append(" A:");
                int many = 0, most = 0;
                for (int k = 0; k < 30; k++) {
                    int[] m = at.get((int) (Break.hash(k, 3, 9) * at.size()));
                    int f = falls(t, at, cell, List.of(m));
                    if (f > 8) many++;
                    most = Math.max(most, f);
                }
                r.append(String.format(" mined %d of 30, %d |", many, most));
            }
            say("%s", r);
        }
    }

    /** Whether a law lets parts fall or only all or nothing. */
    static void sweep(int from, int to) {
        Object[][] all = {{"tower, half of its foot", Buildings.tower(), new int[]{0, 0, 0, 6, 1, 4}}, {"cottage, front half", Buildings.cottage(), new int[]{0, 0, 0, 10, 1, 4}}, {"five storeys, 4 posts of a corner", storeys(0), new int[]{0, 0, 0, 5, 3, 5}}, {"flats, end 12 of the ground floor", Buildings.flats(), new int[]{0, 0, 0, 12, 2, 11}}, {"lobby 8, a post", Buildings.lobby(8, Stuffs.CONCRETE), new int[]{6, 0, 9, 6, 2, 9}}, {"bridge, a pier", Buildings.bridge(), new int[]{17, 0, 0, 18, 10, 6}}};
        say("one event, the strength of everything changed: how many fall. A at its own strength; B at shares of ours");
        for (Object[] o : Arrays.copyOfRange(all, from, to)) {
            Town t = (Town) o[1];
            int[] c = (int[]) o[2];
            List<int[]> at = blocks(t), take = blocks(t, c[0], c[1], c[2], c[3], c[4], c[5]);
            StringBuilder r = new StringBuilder("  %-36s %5d stand after it | A: %d".formatted(o[0], at.size() - take.size(), falls(t, at, 0, take)));
            for (double[] v : at.size() > 5000 ? new double[][]{{1, .9}} : new double[][]{{1, 0}, {.01, 0}, {1, .9}, {.25, .9}, {.01, .9}}) {
                Solid.tough = v[0];
                Solid.worstFirst = v[1];
                r.append(String.format("%n      B, joints give %s before they go, %s:", v[0] == 1 ? "2.5 to 10 times" : v[0] > .1 ? "1 to 2.5 times" : "not at all", v[1] > 0 ? "the worst first" : "all at once"));
                for (double k : at.size() > 5000 ? new double[]{.3, .6} : new double[]{.15, .3, .5, .7, 1}) {
                    Solid.strength = k;
                    r.append(String.format(Locale.ROOT, " x%.2f: %d;", k, falls(t, at, 1, take)));
                }
            }
            Solid.strength = Solid.tough = 1;
            Solid.worstFirst = .9;
            say("%s", r);
        }
    }

    // ---- time and memory ----

    static Town high(int storeys) {
        Town t = new Town();
        for (int s = 0; s < storeys; s++) {
            int y = 4 * s;
            for (int x = 0; x < 41; x++) for (int z = 0; z < 41; z++) {
                boolean out = x == 0 || z == 0 || x == 40 || z == 40, in = x % 10 == 0 && z % 10 != 5 || z % 10 == 0 && x % 10 != 5;
                if (out || in) for (int k = 0; k < 3; k++) t.set(x, y + k, z, out && k == 1 && (x + z) % 3 == 1 ? Stuffs.GLASS : Stuffs.BRICK);
                t.set(x, y + 3, z, Stuffs.CONCRETE);
            }
        }
        return t;
    }

    static long used() {
        for (int i = 0; i < 3; i++) System.gc();
        return Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
    }

    static void speed(int storeys) {
        Object[][] all = storeys > 0 ? new Object[][]{{"tower of flats, " + storeys + " storeys", high(storeys)}}
            : new Object[][]{{"wooden hut", hut()}, {"bridge", Buildings.bridge()}, {"mast 24", new Town().box(0, 0, 0, 0, 23, 0, Stuffs.LOG)}, {"mast 96", new Town().box(0, 0, 0, 0, 95, 0, Stuffs.LOG)}, {"five storeys of posts", storeys(0)}, {"cottage", Buildings.cottage()}, {"flats", Buildings.flats()}};
        for (Object[] o : all) {
            Town t = (Town) o[1];
            List<int[]> at = blocks(t, -5, 0, -5, 75, 400, 75);
            List<int[]> low = new ArrayList<>();
            for (int[] b : at) if (b[1] < 3 && t.at(b[0], b[1], b[2]).form() == Stuff.Form.PLATE) low.add(b);
            for (int cell : new int[]{0, 1, 4}) {
                double first = 1e9, one = 1e9, load = 1e9;
                List<Double> each = new ArrayList<>();
                long mem = 0;
                int its = 0, two = 0;
                int warm = at.size() > 30000 ? 3 : at.size() > 3000 ? 12 : 200;
                for (int w = 0; w < warm; w++) {
                    int[] b = low.get((int) (Break.hash(w, 1, 1) * low.size()));
                    if (cell == 0) {
                        long was = w == warm - 1 ? used() : 0, a = System.nanoTime();
                        Frame f = Frame.around(t, new int[]{b[0]}, new int[]{b[1]}, new int[]{b[2]}, 1, 48);
                        long c = System.nanoTime();
                        if (w == warm - 1) mem = used() - was;
                        long d = System.nanoTime();
                        f.remove(b[0], b[1], b[2]);
                        f.step(1 / 60.0);
                        double ms = (System.nanoTime() - d) / 1e6;
                        first = Math.min(first, (c - a) / 1e6);
                        each.add(ms);
                        its = f.n;
                        if (f.n < 0) say("");
                    } else {
                        long was = w == warm - 1 ? used() : 0, a = System.nanoTime();
                        Solid s = new Solid(t, at, cell);
                        long c = System.nanoTime();
                        its = s.solve(FINE);
                        long d = System.nanoTime();
                        s.prove(MARGIN);
                        if (w == warm - 1) mem = used() - was;
                        first = Math.min(first, (c - a) / 1e6);
                        load = Math.min(load, (d - c) / 1e6);
                        for (int k = 0; k < (at.size() > 30000 ? 4 : 1); k++) {
                            b = low.get((int) (Break.hash(w, 1, 7 * k + 1) * low.size()));
                            int i = s.at(b[0], b[1], b[2]);
                            if (!s.here[i]) continue;
                            long g = System.nanoTime();
                            s.take(i);
                            s.release(new ArrayList<>());
                            two = s.solve(FINE);
                            s.worst();
                            each.add((System.nanoTime() - g) / 1e6);
                        }
                    }
                }
                each = new ArrayList<>(each.subList(each.size() / 2, each.size()));
                Collections.sort(each);
                if (cell == 0) say("%-28s %6d blocks | A (looks at %d): made and loaded %.1f ms; one block gone, one answer: %.1f ms, worst %.1f; %.0f MB", o[0], at.size(), its, first, each.get(each.size() / 2), each.getLast(), mem / 1e6);
                else say("%-28s %6d blocks | %s: made %.1f ms, loaded %.1f ms (%d rounds); one block gone, one answer: %.1f ms, worst %.1f (last %d rounds); %.0f MB", o[0], at.size(), cell == 1 ? "B" : "C", first, load, its, each.get(each.size() / 2), each.getLast(), two, mem / 1e6);
            }
        }
    }

    /** Does the end of a fall depend on how exactly each answer is worked out. */
    static void exact() {
        Object[][] all = {{"five storeys, 4 posts of a corner", storeys(0), new int[]{0, 0, 0, 5, 3, 5}, .3}, {"the same", storeys(0), new int[]{0, 0, 0, 5, 3, 5}, .15}, {"bridge, a pier", Buildings.bridge(), new int[]{17, 0, 0, 18, 10, 6}, .3}, {"tower, half of its foot", Buildings.tower(), new int[]{0, 0, 0, 6, 1, 4}, .3}};
        java.util.Arrays.stream(all).parallel().map(o -> {
            Town t = (Town) o[1];
            int[] c = (int[]) o[2];
            List<int[]> at = blocks(t), take = blocks(t, c[0], c[1], c[2], c[3], c[4], c[5]);
            StringBuilder r = new StringBuilder(String.format(Locale.ROOT, "  %s, %.2f of the strength:", o[0], (double) o[3]));
            for (double brittle : new double[]{1, .01}) {
                r.append(brittle == 1 ? " joints that give" : "; joints that snap");
                for (double fine : new double[]{1e-3, 1e-4, 1e-5, 1e-6}) {
                    Solid s;
                    synchronized (Trial.class) {
                        Solid.strength = (double) o[3];
                        Solid.tough = brittle;
                        s = new Solid(t, at, 1);
                        Solid.strength = Solid.tough = 1;
                    }
                    s.solve(fine);
                    s.prove(MARGIN);
                    for (int[] b : take) s.take(s.at(b[0], b[1], b[2]));
                    r.append(String.format(Locale.ROOT, " %.0e: %d", fine, s.run(fine).size()));
                }
            }
            return r.toString();
        }).forEach(l -> say("%s", l));
    }

    /** A whole fall from the event to the last block, all its answers together. */
    static void whole() {
        Object[][] all = {{"five storeys, 4 posts of a corner", storeys(0), new int[]{0, 0, 0, 5, 3, 5}}, {"flats, end 12 of the ground floor", Buildings.flats(), new int[]{0, 0, 0, 12, 2, 11}}};
        for (Object[] o : all) {
            Town t = (Town) o[1];
            int[] c = (int[]) o[2];
            List<int[]> at = blocks(t), take = blocks(t, c[0], c[1], c[2], c[3], c[4], c[5]);
            falls(t, at, 0, take);
            long g = System.nanoTime();
            int a = falls(t, at, 0, take);
            double ms = (System.nanoTime() - g) / 1e6;
            StringBuilder r = new StringBuilder(String.format(Locale.ROOT, "%s, %d blocks: A %.0f ms, %d fell;", o[0], at.size(), ms, a));
            for (int cell : new int[]{1, 4}) {
                Solid.strength = .3;
                Solid s = new Solid(t, at, cell);
                s.solve(FINE);
                s.prove(MARGIN);
                for (int[] b : take) s.take(s.at(b[0], b[1], b[2]));
                g = System.nanoTime();
                int was = s.solves, fell = s.run(FINE).size();
                r.append(String.format(Locale.ROOT, " %s at 0.3 of the strength %.0f ms, %d fell, %d answers;", cell == 1 ? "B" : "C", (System.nanoTime() - g) / 1e6, fell, s.solves - was));
            }
            Solid.strength = 1;
            say("%s", r);
        }
    }

    /** One block gone: only its surroundings asked, against the whole building asked to the end. */
    static void near() {
        for (int storeys : new int[]{4, 40}) {
            Town t = high(storeys);
            List<int[]> at = blocks(t, -5, 0, -5, 45, 400, 45), low = new ArrayList<>();
            for (int[] b : at) if (t.at(b[0], b[1], b[2]) != Stuffs.GLASS && b[1] < 60) low.add(b);
            Solid s = new Solid(t, at, 1);
            s.solve(1e-6);
            double[] rest = s.q.clone(), w = new double[6];
            for (int r : new int[]{6, 10, 16}) {
                List<Double> ms = new ArrayList<>(), wrong = new ArrayList<>(), border = new ArrayList<>();
                double size = 0;
                for (int k = 0; k < (storeys > 10 ? 4 : 12); k++) {
                    Solid o = new Solid(t, at, 1);
                    System.arraycopy(rest, 0, o.q, 0, rest.length);
                    int[] b = low.get((int) (Break.hash(k, 5, 5) * low.size()));
                    int i = o.at(b[0], b[1], b[2]);
                    o.take(i);
                    long g = System.nanoTime();
                    double[] got = o.near(b[0], b[1], b[2], r, FINE);
                    ms.add((System.nanoTime() - g) / 1e6);
                    size = Math.max(size, got[0]);
                    border.add(got[1]);
                    double[] part = new double[o.faces];
                    for (int e = 0; e < o.faces; e++) if (o.on[e]) part[e] = top(o.shares(e, w));
                    o.solve(1e-6);
                    double most = 0;
                    for (int e = 0; e < o.faces; e++) if (o.on[e]) most = Math.max(most, Math.abs(part[e] - top(o.shares(e, w))));
                    wrong.add(most);
                }
                Collections.sort(ms);
                say("%6d blocks, one gone, %2d blocks round it asked (at most %.0f): %.1f ms, worst %.1f; any joint anywhere off by at most %.4f of its strength; its border took at most %.2f of what was out of balance", at.size(), r, size, ms.get(ms.size() / 2), ms.getLast(), Collections.max(wrong), Collections.max(border));
            }
        }
    }

    private static double top(double[] s) {
        return Math.max(0, Math.max(s[0], Math.max(s[1], s[2])));
    }

    // ---- order and axes ----

    static int[] turned(int[] b, int how) {
        int x = b[0], z = b[2];
        if ((how & 4) != 0) x = 40 - x;
        for (int k = 0; k < (how & 3); k++) {
            int v = x;
            x = 40 - z;
            z = v;
        }
        return new int[]{x, b[1], z};
    }

    static void order(int part) {
        say("the same event: blocks given in another order, the building turned and mirrored, moved by whole blocks; how many fall, and in how many cases the same blocks do");
        Object[][] all = {{"flats, all of the front", Buildings.flats(), new int[]{0, 0, 0, 36, 2, 5}}, {"tower, half of its foot", Buildings.tower(), new int[]{0, 0, 0, 6, 1, 4}}, {"cottage, most of its foot", Buildings.cottage(), new int[]{0, 0, 0, 10, 1, 7}}, {"five storeys, 8 posts", storeys(0), new int[]{0, 0, 0, 10, 3, 5}}};
        for (Object[] o : new Object[][]{all[part]}) {
            Town t = (Town) o[1];
            int[] c = (int[]) o[2];
            List<int[]> at = blocks(t), take = blocks(t, c[0], c[1], c[2], c[3], c[4], c[5]);
            for (int law = 0; law < 5; law++) {
                int cell = law == 0 ? 0 : law < 3 ? 1 : 4;
                // weaker too, so that something falls
                Solid.strength = law == 2 || law == 4 ? .15 : 1;
                StringBuilder r = new StringBuilder("  %-26s %s%s:".formatted(o[0], cell == 0 ? "A" : cell == 1 ? "B" : "C", law == 2 || law == 4 ? " (0.15 of the strength)" : ""));
                Set<List<Integer>> plain = fell(t, at, take, cell);
                int same = 0;
                for (int k = 0; k < 3; k++) {
                    List<int[]> p = new ArrayList<>(at), q = new ArrayList<>(take);
                    Collections.shuffle(p, new Random(k));
                    Collections.shuffle(q, new Random(k));
                    if (fell(t, p, q, cell).equals(plain)) same++;
                }
                r.append(" fell ").append(plain.size()).append("; order: same in ").append(same).append(" of 3; turned:");
                int like = 0;
                for (int h = 1; h < 8; h++) {
                    int how = h;
                    Town u = new Town();
                    for (int[] b : at) {
                        int[] w = turned(b, h);
                        u.set(w[0], w[1], w[2], t.at(b[0], b[1], b[2]));
                    }
                    Set<List<Integer>> f = fell(u, at.stream().map(b -> turned(b, how)).toList(), take.stream().map(b -> turned(b, how)).toList(), cell), want = new HashSet<>();
                    for (List<Integer> l : plain) want.add(list(turned(new int[]{l.get(0), l.get(1), l.get(2)}, h)));
                    if (f.equals(want)) like++;
                    r.append(' ').append(f.size());
                }
                r.append(" (same in ").append(like).append(" of 7); moved:");
                like = 0;
                for (int h = 1; h < 4; h++) {
                    int d = h;
                    Town u = new Town();
                    for (int[] b : at) u.set(b[0] + h, b[1], b[2] + h, t.at(b[0], b[1], b[2]));
                    Set<List<Integer>> f = fell(u, at.stream().map(b -> new int[]{b[0] + d, b[1], b[2] + d}).toList(), take.stream().map(b -> new int[]{b[0] + d, b[1], b[2] + d}).toList(), cell), want = new HashSet<>();
                    for (List<Integer> l : plain) want.add(List.of(l.get(0) + h, l.get(1), l.get(2) + h));
                    if (f.equals(want)) like++;
                    r.append(' ').append(f.size());
                }
                say("%s (same in %d of 3)", r, like);
            }
            Solid.strength = 1;
        }
    }

    static List<Integer> list(int[] b) {
        return List.of(b[0], b[1], b[2]);
    }

    static Set<List<Integer>> fell(Town t, List<int[]> at, List<int[]> take, int cell) {
        Set<List<Integer>> out = new HashSet<>();
        if (cell == 0) {
            Removals r = new Removals();
            for (int[] b : take) r.add(b[0], b[1], b[2], 0, 0, 0, false, false);
            for (int[] b : Fall.after(t, r, 48).fell) out.add(list(b));
            return out;
        }
        Solid s = new Solid(t, at, cell);
        s.solve(1e-6);
        s.prove(MARGIN);
        for (int[] b : take) s.take(s.at(b[0], b[1], b[2]));
        for (int i : s.run(1e-6)) out.add(List.of(s.x[i], s.y[i], s.z[i]));
        return out;
    }

    /** Largest share of a joint's strength while it moves: from {@code from}, under its weight and {@code push} for {@code last} seconds. */
    private static double swings(Town t, List<int[]> at, double[] from, double[] push, double last, double dt, double until) {
        Solid.step = dt;
        Solid s = new Solid(t, at, 1);
        Solid.step = 0;
        double[] g = s.f.clone(), u = from.clone(), v = new double[u.length], a = new double[u.length];
        // held there until now
        System.arraycopy(from, 0, s.q, 0, u.length);
        double most = 0, now = 0;
        Solid plain = new Solid(t, at, 1);
        double[] k = new double[u.length];
        plain.g.times(u, k);
        for (int i = 0; i < u.length; i++) a[i] = (g[i] + (last > 0 ? push[i] : 0) - k[i]) / (s.mass[i / 6] / (i % 6 < 3 ? 1 : 6));
        for (int c = 0; now < until; c++) {
            now += dt;
            // share of this step the push lasts
            double on = Math.max(0, Math.min(1, (last - now + dt) / dt));
            for (int i = 0; i < u.length; i++) s.f[i] = g[i] + on * push[i] + s.mass[i / 6] / (i % 6 < 3 ? 1 : 6) * (4 / dt / dt * u[i] + 4 / dt * v[i] + a[i]);
            s.solve(1e-7);
            for (int i = 0; i < u.length; i++) {
                double d = s.q[i] - u[i], w = v[i];
                v[i] = 2 / dt * d - w;
                a[i] = 4 / dt / dt * d - 4 / dt * w - a[i];
                u[i] = s.q[i];
            }
            most = Math.max(most, s.worst());
        }
        return most;
    }

    /** How a push that lasts, a blow that is over at once and a support that goes at once differ from the same force at rest. */
    static void blow() {
        Town t = new Town().box(0, 0, 0, 0, 11, 0, Stuffs.LOG);
        List<int[]> at = blocks(t);
        Solid s = new Solid(t, at, 1);
        s.solve(1e-8);
        double[] rest = s.q.clone(), push = new double[s.f.length];
        double dead = s.worst();
        for (int i = 0; i < s.n; i++) push[6 * i] = 1000;
        for (int i = 0; i < push.length; i++) s.f[i] += push[i];
        s.solve(1e-8);
        double still = s.worst(), T = 2 * Math.PI / (3.516 * Math.sqrt(2.5e9 / 12 / 150) / (12 * 12));
        say("log mast 12 high, 1 kN on every block along x; at rest the worst joint bears %.3f of its strength; its own time by hand %.0f ms", still, T * 1e3);
        for (double last : new double[]{.002, .01, .03, .06, .12, .5}) {
            double got = swings(t, at, rest, push, last, Math.min(.004, last), .5) , hand = last < T / 2 ? 2 * Math.sin(Math.PI * last / T) : 2;
            say("  lasts %3.0f ms: %.3f of the strength, %.2f times the same force at rest; one mass on a spring by hand %.2f", last * 1e3, got, got / still, hand);
        }
        for (double last : new double[]{.002, .01, .03}) {
            double k = .02 / last;
            double[] p = push.clone();
            for (int i = 0; i < p.length; i++) p[i] *= k;
            say("  the same 20 N s on every block within %2.0f ms (%.1f kN): %.3f of the strength", last * 1e3, k, swings(t, at, rest, p, last, Math.min(.002, last), .3));
        }
        Town b = span(5, false), c = span(5, false).box(6, 0, 0, 6, 5, 4, Stuff.AIR);
        Solid was = new Solid(b, blocks(b), 1), is = new Solid(c, blocks(c), 1);
        was.solve(1e-8);
        is.solve(1e-8);
        double[] from = new double[is.q.length];
        for (int i = 0; i < is.n; i++) System.arraycopy(was.q, 6 * was.at(is.x[i], is.y[i], is.z[i]), from, 6 * i, 6);
        double at1 = is.worst(), sudden = swings(c, blocks(c), from, new double[from.length], 0, .002, .3);
        say("bridge of 11 loses its middle pier: worst joint %.3f with it, %.3f without it at rest, %.3f when it goes at once: %.2f times", was.worst(), at1, sudden, sudden / at1);
    }
}
