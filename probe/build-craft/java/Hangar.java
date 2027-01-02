package ua.zentix.destruction.law;

import java.util.*;

/**
 * The hangar of the foundation's section 10: a charge in a hull or beside it, the hull in a hangar with the gate open, straight or askew; gas alone, no wall gives. Two lands of a metre against one grid of a quarter of a metre into which both are
 * drawn, by the same air; and for measure the same scene straight, drawn into one grid of a metre. Args: in | beside, degrees, axis z | slant.
 */
final class Hangar {
    static final double[] READ = {.005, .02, .1, .3};
    static final double HEAT = 4.6e6, AFTER = 10.4e6, BURNS = .08;
    static Town hangar() { Town t = new Town(); return t.box(-1, 0, -1, 20, 11, 12, Stuffs.CONCRETE).box(0, 0, 0, 15, 9, 11, Stuff.AIR).box(16, 0, 3, 16, 5, 8, Stuff.AIR).box(17, 0, 0, 20, 11, 11, Stuff.AIR); }
    static final int[] HANGAR = {-1, -1, -1, 20, 11, 12}, HULL = {0, 0, 0, 8, 4, 4};
    record Scene(Land world, Land craft, double[] charge, double kg) { Space space() { return new Space(world, craft); } }
    static Scene scene(double[] at, double tilt, double[] axis, boolean own, double[] charge, double kg) {
        Stance p = new Stance(new double[]{4.5, 2.5, 2.5}, at).turn(tilt, axis[0], axis[1], axis[2]);
        double[] c = charge.clone();
        if (own) p.world(charge[0], charge[1], charge[2], c);
        return new Scene(new Land("hangar", hangar(), HANGAR, Stance.still(), false), new Land("hull", Shadow.hull(), HULL, p, true), c, kg);
    }
    static Scene named(String n, double tilt, double[] axis) { return n.equals("in") ? scene(new double[]{7.5, 4.5, 6.5}, tilt, axis, true, new double[]{5.5, 2.5, 2.5}, 1) : scene(new double[]{9.5, 4.5, 6.5}, tilt, axis, false, new double[]{2.5, 1.5, 3.5}, 1); }
    static final String[] NAMES = {"gas: hull, Pa", "gas: hangar, Pa", "gone out of the hull, kg", "gone out of the gate, kg", "hull in -x", "hull in +x", "hull in -y", "hull in +y", "hull in -z", "hull in +z", "hull out -x", "hull out +x", "hull out -y", "hull out +y", "hull out -z", "hull out +z", "wall x0", "wall x1", "floor", "roof", "wall z0", "wall z1", "push on hull x", "push on hull y", "push on hull z"};
    static final String[] KIND = {"gas", "gas", "out", "out", "in", "in", "in", "in", "in", "in", "skin", "skin", "skin", "skin", "skin", "skin", "wall", "wall", "wall", "wall", "wall", "wall", "whole", "whole", "whole"};

    /** Faces pressed: 12 sides of the hull, in and out, 6 of the hangar; places a little before each, and its way in the land's own axes. */
    static double[][][] faces(Scene s) {
        List<List<double[]>> l = new ArrayList<>();
        for (int i = 0; i < 18; i++) l.add(new ArrayList<>());
        double[] w = new double[3];
        for (Land a : new Land[]{s.craft, s.world}) for (int c = 0; c < a.holds.length; c++) if (a.wall(c)) for (int d = 0; d < 6; d++) {
            int x = a.x(c) + Land.D[d][0], y = a.y(c) + Land.D[d][1], z = a.z(c) + Land.D[d][2], e = a.cell(x, y, z);
            if (e >= 0 && a.wall(e) || !a.craft && (e < 0 || x < 0 || x >= 16 || y < 0 || y >= 10 || z < 0 || z >= 12)) continue;
            int g = !a.craft ? 12 + (d / 2 * 2 + (d % 2 == 0 ? 0 : 1)) : e >= 0 && a.holds[e] ? d / 2 * 2 + (d % 2 == 0 ? 0 : 1) : 6 + d / 2 * 2 + (d % 2 == 0 ? 1 : 0);
            for (int i = 0; i < 4; i++) {
                double u = .25 + .5 * (i & 1), v = .25 + .5 * (i >> 1), f = d % 2 == 0 ? 1 + 1e-3 : -1e-3;
                int k = d / 2;
                a.pose.world(a.x(c) + (k == 0 ? f : u), a.y(c) + (k == 1 ? f : k == 0 ? u : v), a.z(c) + (k == 2 ? f : v), w);
                double[] n = a.pose.out(Land.D[d][0], Land.D[d][1], Land.D[d][2]);
                l.get(g).add(new double[]{w[0], w[1], w[2], d, n[0], n[1], n[2]});
            }
        }
        return l.stream().map(q -> q.toArray(double[][]::new)).toArray(double[][][]::new);
    }

    static String note;
    /** The scene worked on grids 1 / q m wide: by the scaling of blasts that is the scene q times as large, its charge q^3 times, its time q times. @param one both lands drawn into the world's grid */
    static double[][] run(Scene s, int q, boolean one) {
        Space sp = s.space();
        double[] o = new double[3], w = new double[3];
        Land world = s.world;
        Cells drawn = (x, y, z) -> {
            double[] t = new double[3];
            int c = sp.whose((x + .5) / q, (y + .5) / q, (z + .5) / q, t);
            // past the land the world as it is
            return c < 0 ? world.cells.at(Math.floorDiv(x, q), Math.floorDiv(y, q), Math.floorDiv(z, q)) : sp.wall(c) ? Stuffs.CONCRETE : Stuff.AIR;
        };
        Land big = new Land("world", one ? drawn : (x, y, z) -> world.cells.at(Math.floorDiv(x, q), Math.floorDiv(y, q), Math.floorDiv(z, q)), new int[]{world.x0 * q, world.y0 * q, world.z0 * q, (world.x0 + world.nx) * q - 1, (world.y0 + world.ny) * q - 1, (world.z0 + world.nz) * q - 1}, Stance.still(), false);
        Land h = s.craft;
        Stance p = new Stance(Arrays.stream(h.pose.middle).map(v -> v * q).toArray(), Arrays.stream(h.pose.at).map(v -> v * q).toArray());
        System.arraycopy(h.pose.r, 0, p.r, 0, 9);
        Land hull = new Land("hull", (x, y, z) -> h.cells.at(Math.floorDiv(x, q), Math.floorDiv(y, q), Math.floorDiv(z, q)), new int[]{h.x0 * q, h.y0 * q, h.z0 * q, (h.x0 + h.nx) * q - 1, (h.y0 + h.ny) * q - 1, (h.z0 + h.nz) * q - 1}, p, true);
        Space sq = one ? new Space(big) : new Space(big, hull);
        int[][] boxes = new int[sq.of.length][];
        boxes[boxes.length - 1] = new int[]{big.x0, big.y0, big.z0, big.x0 + big.nx, big.y0 + big.ny, big.z0 + big.nz};
        float g0 = Air.GRAV; Air.GRAV = 9.81f / q;
        Airs a = new Airs(sq, boxes, Arrays.stream(s.charge).map(v -> v * q).toArray(), 1e9);
        // evenly over the block the charge lies in
        int t = sp.whose(s.charge[0], s.charge[1], s.charge[2], o), lt = sp.land(t);
        Land in = sp.of[lt];
        double kg = s.kg * q * q * q;
        List<int[]> into = new ArrayList<>();
        for (int i = 0; i < q * q * q; i++) { int c = t - sp.base[lt]; in.pose.world(in.x(c) + (i % q + .5) / q, in.y(c) + (i / q % q + .5) / q, in.z(c) + (i / q / q + .5) / q, w); int n = a.whose(w[0] * q, w[1] * q, w[2] * q); if (n != Airs.SHUT) into.add(new int[]{n, a.ownerLand()}); }
        for (int[] n : into) a.give(n[0], n[1], kg * HEAT / into.size(), kg / into.size());
        double[][][] faces = faces(s);
        int[][][] node = new int[18][][];
        for (int g = 0; g < 18; g++) {
            node[g] = new int[faces[g].length][];
            for (int i = 0; i < node[g].length; i++) {
                double[] f = faces[g][i];
                // for a face drawn in steps the first open cell before it
                for (double far = 0; far < .5 && node[g][i] == null; far += .25 / q) { int n = a.whose((f[0] + far * f[4]) * q, (f[1] + far * f[5]) * q, (f[2] + far * f[6]) * q); if (n != Airs.SHUT) node[g][i] = new int[]{n, a.ownerLand()}; if (!one) break; }
            }
        }
        double[][] at = new double[READ.length][];
        double[] push = new double[18], net = new double[3];
        double now = 0, given = kg * HEAT, before = a.energy();
        int r = 0;
        long ns = System.nanoTime();
        while (r < READ.length) {
            double k = Math.min(Blown.step(now, 1), READ[r] - now);
            if (now < BURNS) given += a.burn(kg * AFTER * Math.min(k, BURNS - now) / BURNS);
            for (int g = 0; g < 18; g++) {
                double sum = 0;
                for (int i = 0; i < node[g].length; i++) { double v = node[g][i] == null ? 0 : a.pressure(node[g][i][0], node[g][i][1]); sum += v; if (g < 12) { int d = (int) faces[g][i][3]; net[d / 2] += (d % 2 == 0 ? -1 : 1) * v / 4 * k; } }
                push[g] += sum / Math.max(1, faces[g].length) * k;
            }
            a.tau = Blown.SWING * Blown.step(now, 1) * q;
            a.on(k * q);
            now += k;
            if (now < READ[r] - 1e-9) continue;
            double[] v = new double[6];
            Air b = a.box[a.box.length - 1];
            a.each((l, i, room, j, smoke) -> {
                boolean ship = l < sq.of.length - 1;
                int m = i % b.n, x = m / b.nz + b.x0;
                if (one) { double[] e = new double[3]; int c = sp.whose((x + .5) / q, (i / b.n - 1 + b.y0 + .5) / q, (m % b.nz + b.z0 + .5) / q, e); ship = c >= 0 && sp.of[sp.land(c)] == s.craft; }
                if (ship) { v[0] += .4 * j; v[1] += room; v[4] += smoke; } else if (x < 16 * q) { v[2] += .4 * j; v[3] += room; } else v[5] += smoke;
            });
            double[] y = new double[25];
            y[0] = v[0] / v[1]; y[1] = v[2] / v[3]; y[2] = s.kg - v[4] / q / q / q; y[3] = s.kg - (total(a) - v[5]) / q / q / q;
            System.arraycopy(push, 0, y, 4, 18); System.arraycopy(net, 0, y, 22, 3);
            at[r++] = y;
        }
        note = String.format(Locale.ROOT, "%s of %.2f m: %d pieces, %d openings, %d of them between the lands, %d steps, %.2f s; J missing %.1e of what was given", one ? "one grid" : "two grids", 1. / q, a.n, a.k, a.doors, a.steps, (System.nanoTime() - ns) / 1e9, (a.energy() - given) / given);
        Air.GRAV = g0;
        return at;
    }
    private static double total(Airs a) { double[] t = {0}; a.each((l, i, room, j, smoke) -> t[0] += smoke); return t[0]; }

    static int[] within(double[][] is, double[][] ref, StringBuilder b) {
        Map<String, String> worst = new LinkedHashMap<>();
        Map<String, Double> most = new HashMap<>();
        int in = 0, of = 0;
        double sum = 0;
        for (int r = 0; r < READ.length; r++) for (int i = 0; i < 25; i++) {
            double top = 0;
            for (int j = 0; j < 25; j++) if (KIND[j].equals(KIND[i])) top = Math.max(top, Math.abs(ref[r][j]));
            if (top < Map.of("gas", 300., "out", .01, "in", 10., "skin", 5., "wall", 5., "whole", 50.).get(KIND[i])) continue;
            if (Math.abs(ref[r][i]) < .02 * top && Math.abs(is[r][i]) < .02 * top) continue;
            double m = Math.abs(is[r][i] - ref[r][i]) / Math.max(Math.abs(ref[r][i]), .1 * top);
            of++;
            if (m <= .1) in++;
            sum += Math.min(m, 1);
            if (m > most.getOrDefault(KIND[i], -1.)) { most.put(KIND[i], m); worst.put(KIND[i], String.format(Locale.ROOT, "%s %.0f %% at %.0f ms", NAMES[i], 100 * m, 1e3 * READ[r])); }
        }
        b.append(String.join("; ", worst.values()));
        return new int[]{in, of, (int) Math.round(1000 * sum / of)};
    }
    static void show(String n, double[][] is, double[][] ref) { StringBuilder b = new StringBuilder(); int[] w = within(is, ref, b); System.out.printf("  %-34s off by %.1f %% in the mean, within a tenth %d of %d; worst: %s%n      %s%n", n, w[2] / 10., w[0], w[1], b, note); }

    /** The fine grid takes half a minute: kept in build/fine by scene. */
    static double[][] kept(String key, Scene s, int q) {
        java.nio.file.Path p = java.nio.file.Path.of("build/fine", key.replace(' ', '-') + "-" + q + ".txt");
        try {
            if (java.nio.file.Files.exists(p)) { List<String> l = java.nio.file.Files.readAllLines(p); note = l.getFirst() + " (kept)"; return l.stream().skip(1).map(v -> Arrays.stream(v.split(" ")).mapToDouble(Double::parseDouble).toArray()).toArray(double[][]::new); }
            double[][] r = run(s, q, true);
            StringBuilder b = new StringBuilder(note + "\n");
            for (double[] l : r) b.append(Arrays.toString(l).replaceAll("[\\[\\],]", "")).append("\n");
            java.nio.file.Files.createDirectories(p.getParent());
            java.nio.file.Files.writeString(p, b);
            return r;
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
    public static void main(String[] a) {
        double tilt = Double.parseDouble(a[1]);
        double[] axis = a.length > 2 && a[2].equals("slant") ? new double[]{.3, .5, 1} : new double[]{0, 0, 1};
        Scene s = named(a[0], tilt, axis), straight = named(a[0], 0, axis);
        int q = Integer.getInteger("fine", 4);
        double[][] ref = kept(String.join(" ", a), s, q);
        System.out.println("charge " + a[0] + ", " + tilt + " deg: held against " + note);
        show("two lands of a metre", run(s, 1, false), ref);
        show("one grid of a metre", run(s, 1, true), ref);
        if (Boolean.getBoolean("half")) show("two lands of half a metre", run(s, 2, false), ref);
        if (Boolean.getBoolean("values")) { double[][] v = run(s, 1, false); for (int i = 0; i < 25; i++) { System.out.printf("%-26s", NAMES[i]); for (int r = 0; r < 4; r++) System.out.printf(Locale.ROOT, "  %10.4g %10.4g", v[r][i], ref[r][i]); System.out.println(); } }
        double[][] ref0 = kept(a[0] + " straight", straight, q);
        show("the same straight, one grid", run(straight, 1, true), ref0);
        show("the same straight, two lands", run(straight, 1, false), ref0);
    }
}
