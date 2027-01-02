package ua.zentix.destruction.law;

import java.util.*;

/** Gas alone, no wall gives: what comes of a charge in and beside a hull in a hangar, worked on two grids or drawn into one. */
final class Gas2 {
    static final double[] READ = {.005, .02, .1, .3};
    static final double HEAT = 4.6e6, AFTER = 10.4e6, BURNS = .09;
    static final Stuff W = Stuffs.BOARDS, C = Stuffs.CONCRETE;

    /** 16 x 10 x 12 inside, a gate of 6 x 6 in its +x end, a yard of 4 before it; all round it rock. */
    static Town hangar() { Town t = new Town(); return t.box(-1, 0, -1, 20, 11, 12, C).box(0, 0, 0, 15, 9, 11, Stuff.AIR).box(16, 0, 3, 16, 5, 8, Stuff.AIR).box(17, 0, 0, 20, 11, 11, Stuff.AIR); }
    static final int[] HANGAR = {-1, -1, -1, 20, 11, 12};
    /** 9 x 5 x 5 outside, a door of 1 x 2 in its -x end. */
    static Town hull() { Town t = new Town(); t.ground = Stuff.AIR; return t.box(0, 0, 0, 8, 4, 4, W).box(1, 1, 1, 7, 3, 3, Stuff.AIR).box(0, 1, 2, 0, 2, 2, Stuff.AIR); }
    static final int[] HULL = {0, 0, 0, 8, 4, 4};

    record Scene(String name, Land world, Land craft, double[] charge, double kg) { Space space() { return new Space(world, craft); } }

    /** @param at where the hull's middle is; {@code own}: the charge is at this place of the hull, else of the world */
    static Scene scene(String name, double[] at, double tilt, double[] axis, boolean own, double[] charge, double kg) {
        Stance p = new Stance(new double[]{4.5, 2.5, 2.5}, at).turn(tilt, axis[0], axis[1], axis[2]);
        double[] c = charge.clone();
        if (own) p.world(charge[0], charge[1], charge[2], c);
        return new Scene(name, new Land("hangar", hangar(), HANGAR, Stance.still(), false), new Land("hull", hull(), HULL, p, true), c, kg);
    }

    /** What is read: names, and by moment. */
    static final List<String> NAMES = List.of("gas: hull, Pa", "gas: hangar, Pa", "gone out of the hull, kg", "gone out of the gate, kg", "hull in -x", "hull in +x", "hull in -y", "hull in +y", "hull in -z", "hull in +z", "hull out -x", "hull out +x", "hull out -y", "hull out +y", "hull out -z", "hull out +z", "wall x0", "wall x1", "floor", "roof", "wall z0", "wall z1", "push on hull x", "push on hull y", "push on hull z");
    static final String[] KIND = {"gas", "gas", "out", "out", "in", "in", "in", "in", "in", "in", "skin", "skin", "skin", "skin", "skin", "skin", "wall", "wall", "wall", "wall", "wall", "wall", "whole", "whole", "whole"};

    interface Gives { double over(double x, double y, double z); }

    /** Faces that are pressed: 12 of the hull (in and out by side), 6 of the hangar; each a list of places before it in the world, and its way. */
    static double[][][] faces(Scene s, double off) {
        List<List<double[]>> l = new ArrayList<>();
        for (int i = 0; i < 18; i++) l.add(new ArrayList<>());
        double[] w = new double[3];
        int big = Math.max(1, s.world.nx / 22);
        for (Land a : new Land[]{s.craft, s.world}) for (int c = 0; c < a.holds.length; c++) if (a.wall(c)) for (int d = 0; d < 6; d++) {
            int x = a.x(c) + Grids.D[d][0], y = a.y(c) + Grids.D[d][1], z = a.z(c) + Grids.D[d][2], e = a.cell(x, y, z);
            if (e >= 0 && a.wall(e) || !a.craft && (e < 0 || x < 0 || x >= 16 * big || y < 0 || y >= 10 * big || z < 0 || z >= 12 * big)) continue;
            // the side it is of: a face that looks to -x from inside is of the +x wall
            int g = !a.craft ? 12 + (d / 2 * 2 + (d % 2 == 0 ? 0 : 1)) : e >= 0 && a.holds[e] ? d / 2 * 2 + (d % 2 == 0 ? 0 : 1) : 6 + d / 2 * 2 + (d % 2 == 0 ? 1 : 0);
            for (int i = 0; i < 4; i++) {
                double u = .25 + .5 * (i & 1), v = .25 + .5 * (i >> 1), f = d % 2 == 0 ? 1 + off : -off;
                int k = d / 2;
                a.pose.world(a.x(c) + (k == 0 ? f : u), a.y(c) + (k == 1 ? f : k == 0 ? u : v), a.z(c) + (k == 2 ? f : v), w);
                l.get(g).add(new double[]{w[0], w[1], w[2], d});
            }
        }
        return l.stream().map(q -> q.toArray(double[][]::new)).toArray(double[][][]::new);
    }

    static final class Meter {
        final double[][] at = new double[READ.length][];
        final double[] push = new double[18], net = new double[3];
        final double[][][] faces;
        final Scene s;
        Meter(Scene s, double off) { this.s = s; faces = faces(s, off); }
        void add(Gives p, double dt) {
            double[] f = new double[3];
            for (int g = 0; g < 18; g++) {
                double sum = 0;
                for (double[] q : faces[g]) { double v = p.over(q[0], q[1], q[2]); sum += v; if (g < 12) f[(int) q[3] / 2] += ((int) q[3] % 2 == 0 ? -1 : 1) * v / 4; }
                push[g] += sum / Math.max(1, faces[g].length) * dt;
            }
            for (int k = 0; k < 3; k++) net[k] += f[k] * dt;
        }
        double[] read(double hull, double hangar, double outHull, double outGate) {
            double[] r = new double[25];
            r[0] = hull; r[1] = hangar; r[2] = outHull; r[3] = outGate;
            System.arraycopy(push, 0, r, 4, 18);
            System.arraycopy(net, 0, r, 22, 3);
            return r;
        }
    }

    static String note = "";
    /** The same scene q times as large in all its lengths, so that a block is q blocks a side: by the scaling of blasts the same pressures at q times the time, q^3 times the charge. */
    static Scene larger(Scene s, int q) {
        Land[] l = new Land[2];
        for (int i = 0; i < 2; i++) {
            Land a = i == 0 ? s.world : s.craft;
            Stance p = new Stance(Arrays.stream(a.pose.middle).map(v -> v * q).toArray(), Arrays.stream(a.pose.at).map(v -> v * q).toArray());
            System.arraycopy(a.pose.r, 0, p.r, 0, 9);
            l[i] = new Land(a.name, (x, y, z) -> a.cells.at(Math.floorDiv(x, q), Math.floorDiv(y, q), Math.floorDiv(z, q)), new int[]{a.x0 * q, a.y0 * q, a.z0 * q, (a.x0 + a.nx) * q - 1, (a.y0 + a.ny) * q - 1, (a.z0 + a.nz) * q - 1}, p, a.craft);
        }
        return new Scene(s.name, l[0], l[1], Arrays.stream(s.charge).map(v -> v * q).toArray(), s.kg * q * q * q);
    }
    /** On two grids of blocks 1 / q m wide. */
    static double[][] twoFine(Scene s0, int q) {
        Scene s = larger(s0, q);
        Grids g = new Grids(s.space(), 101325, 101325 / (287 * 288.15), s.charge);
        g.air.weight /= q;
        // evenly over the block of the scene the charge lies in
        double[] o = new double[3], w = new double[3];
        int t = s0.space().whose(s0.charge[0], s0.charge[1], s0.charge[2], o);
        Space b = s0.space();
        Land a = b.of[b.land(t)];
        int c0 = t - b.base[b.land(t)];
        for (int i = 0; i < q * q * q; i++) { a.pose.world(a.x(c0) + (i % q + .5) / q, a.y(c0) + (i / q % q + .5) / q, a.z(c0) + (i / q / q + .5) / q, w); g.give(w[0] * q, w[1] * q, w[2] * q, s0.kg * HEAT, s0.kg); }
        Meter m = new Meter(s, 1e-3);
        int[][][] who = new int[18][][]; double[][][] sh = new double[18][][];
        double now = 0;
        for (int r = 0; r < READ.length; ) {
            // the time is the scene's; the blocks' is q times it
            double k = Math.min(Blown.step(now, 1) / q, READ[r] - now);
            if (now < BURNS) g.air.burn(s.kg * AFTER * Math.min(k, BURNS - now) / BURNS);
            m.add(g::over, k);
            g.air.on(k * q, 1);
            now += k;
            if (now < READ[r] - 1e-9) continue;
            double[] v = sums(g, s);
            m.at[r] = m.read(v[0], v[1], (g.air.total(g.air.smoke) + g.air.outSmoke - v[2]) / q / q / q, (g.air.outSmoke + v[3]) / q / q / q);
            for (int i = 22; i < 25; i++) m.at[r][i] /= q * q;
            r++;
        }
        note = String.format(Locale.ROOT, "blocks of %.2f m: pieces %d, openings %d, of them between the lands %d; %d steps", 1. / q, g.air.n, g.links, g.between, g.air.steps);
        return m.at;
    }

    /** On two grids. */
    static double[][] two(Scene s, double fine) {
        Space sp = s.space();
        Grids g = new Grids(sp, 101325, 101325 / (287 * 288.15), s.charge);
        g.air.fine = fine;
        g.give(s.charge[0], s.charge[1], s.charge[2], s.kg * HEAT, s.kg);
        double given = s.kg * HEAT, mass0 = g.air.total(g.air.mass), had = g.air.total(g.air.energy);
        Meter m = new Meter(s, 1e-3);
        double now = 0, tick = 0;
        boolean moves = Arrays.stream(s.craft.pose.speed).anyMatch(v -> v != 0) || Arrays.stream(s.craft.pose.spin).anyMatch(v -> v != 0);
        int ticks = 0, r = 0;
        long ns = 0, between = 0;
        while (r < READ.length) {
            if (moves && now >= tick - 1e-9) { if (tick > 0) g.after(); g.make(.05); ns += g.ns; between += g.between; tick += .05; ticks++; }
            double h = Math.min(Blown.step(now, fine), READ[r] - now);
            if (moves) h = Math.min(h, tick - now);
            if (now < BURNS) g.air.burn(s.kg * AFTER * Math.min(h, BURNS - now) / BURNS);
            m.add(g::over, h);
            g.air.on(h, moves ? tick - now : 1);
            now += h;
            if (now < READ[r] - 1e-9) continue;
            double[] q = sums(g, s);
            m.at[r] = m.read(q[0], q[1], g.air.total(g.air.smoke) + g.air.outSmoke - q[2], g.air.outSmoke + q[3]);
            r++;
        }
        given += g.air.burnt;
        note = String.format(Locale.ROOT, "pieces %d, openings %d, of them between the lands %d; %d steps, %d rounds; J missing %.1e of what was given, made up %.1e; kg missing %.1e; work on the hull's way %.0f J%s", g.air.n, g.links, g.between, g.air.steps, g.air.rounds,
            (g.air.total(g.air.energy) + g.air.total(g.air.motion) + g.air.outEnergy + g.air.work - g.air.newEnergy - had - g.air.burnt) / given, g.air.made / given, (g.air.total(g.air.mass) + g.air.outMass - g.air.newMass - mass0) / mass0, g.air.work, ticks > 0 ? String.format(Locale.ROOT, "; made anew %d times, %.2f ms each, %d looks, %d openings", ticks, ns / 1e6 / ticks, g.looks, between / ticks) : "");
        return m.at;
    }
    /** Mean pressure in the hull and in the hangar, smoke in the hull, smoke in the yard. */
    static double[] sums(Grids g, Scene s) {
        double[] q = new double[4];
        double vh = 0, vg = 0;
        double[] o = new double[g.air.n];
        Space sp = g.s;
        for (int c = 0; c < sp.cells; c++) {
            int p = g.piece[c];
            if (p < 0 || g.free[c] <= 0) continue;
            int l = sp.land(c);
            Land a = sp.of[l];
            double f = g.free[c];
            if (a == s.craft) { q[0] += g.air.over(p) * f; vh += f; q[2] += g.air.smoke[p] * f / g.air.room[p]; }
            else if (a.x(c - sp.base[l]) < 16 * ((a.nx) / 22)) { q[1] += g.air.over(p) * f; vg += f; }
            else q[3] += g.air.smoke[p] * f / g.air.room[p];
        }
        q[0] /= vh; q[1] /= vg;
        return q;
    }

    /** As {@link #one}, kept on the disk: a grid of a quarter of a metre takes minutes. */
    static double[][] kept(String key, Scene s, String cell) throws java.io.IOException {
        java.nio.file.Path p = java.nio.file.Path.of("build-ref", key.replace(' ', '_') + "_" + cell.replace(":", "-") + ".txt");
        if (!java.nio.file.Files.exists(p)) {
            boolean hull = cell.startsWith("hull:");
            double h = Double.parseDouble(hull ? cell.substring(5) : cell);
            double[][] r = one(s, h, 1, hull ? s.craft.pose : Stance.still());
            java.nio.file.Files.createDirectories(p.getParent());
            StringBuilder b = new StringBuilder(note + "\n");
            for (double[] l : r) b.append(Arrays.toString(l).replaceAll("[\\[\\],]", "")).append("\n");
            java.nio.file.Files.writeString(p, b);
            return r;
        }
        List<String> l = java.nio.file.Files.readAllLines(p);
        note = l.get(0) + " (kept)";
        return l.stream().skip(1).map(q -> Arrays.stream(q.split(" ")).mapToDouble(Double::parseDouble).toArray()).toArray(double[][]::new);
    }

    static double[][] one(Scene s, double h, double fine, Stance axes) {
        Fine f = new Fine(s.space(), h, 101325, 101325 / (287 * 288.15), s.charge, axes);
        f.air.fine = fine;
        f.give(s.space(), s.charge, s.kg * HEAT, s.kg);
        Meter m = new Meter(s, 1e-3);
        // for a face drawn in steps the first open cell before it
        int[][] near = near(f, s, m, h);
        double now = 0;
        int r = 0;
        while (r < READ.length) {
            double k = Math.min(Blown.step(now, 1) * h * fine, READ[r] - now);
            if (now < BURNS) f.air.burn(s.kg * AFTER * Math.min(k, BURNS - now) / BURNS);
            double[] n = new double[3];
            for (int g = 0; g < 18; g++) { double sum = 0; int many = 0; for (int i = 0; i < near[g].length; i++) { if (near[g][i] < 0) continue; double v = f.air.over(near[g][i]); sum += v; many++; if (g < 12) { int d = (int) m.faces[g][i][3]; n[d / 2] += (d % 2 == 0 ? -1 : 1) * v / 4; } } m.push[g] += sum / Math.max(1, near[g].length) * k; }
            for (int c = 0; c < 3; c++) m.net[c] += n[c] * k;
            f.air.on(k, 1);
            now += k;
            if (now < READ[r] - 1e-9) continue;
            double[] q = new double[4]; double vh = 0, vg = 0;
            Space sp = s.space();
            for (int c = 0; c < f.piece.length; c++) { int p = f.piece[c]; if (p < 0) continue; if (sp.of[sp.land(f.who[c])] == s.craft) { q[0] += f.air.over(p); vh++; q[2] += f.air.smoke[p]; } else if (f.x(c) < 16) { q[1] += f.air.over(p); vg++; } else q[3] += f.air.smoke[p]; }
            m.at[r++] = m.read(q[0] / vh, q[1] / vg, f.air.total(f.air.smoke) + f.air.outSmoke - q[2], f.air.outSmoke + q[3]);
        }
        note = String.format(Locale.ROOT, "one grid of %.2f m: %d cells, %d steps, %d rounds", h, f.air.n, f.air.steps, f.air.rounds);
        return m.at;
    }
    static int[][] near(Fine f, Scene s, Meter m, double h) {
        int[][] near = new int[18][];
        for (int g = 0; g < 18; g++) { near[g] = new int[m.faces[g].length]; for (int i = 0; i < near[g].length; i++) near[g][i] = before(f, s, m.faces[g][i], g < 12 ? s.craft.pose : s.world.pose, h); }
        return near;
    }
    private static int before(Fine f, Scene s, double[] q, Stance p, double h) {
        int d = (int) q[3];
        double[] v = p.out(Grids.D[d][0], Grids.D[d][1], Grids.D[d][2]);
        for (double a = .01; a < .9 * Math.max(h, .5); a += h / 4) { int c = f.cell(q[0] + a * v[0], q[1] + a * v[1], q[2] + a * v[2]); if (c >= 0 && f.piece[c] >= 0) return f.piece[c]; }
        return -1;
    }

    /** By kind: the worst miss against one frame, and how many are within a tenth. */
    static void compare(String name, double[][] is, double[][] ref, boolean all) {
        StringBuilder b = new StringBuilder();
        int in = 0, many = 0;
        Map<String, double[]> worst = new LinkedHashMap<>();
        for (int r = 0; r < READ.length; r++) {
            // the largest of its kind in the scene, over all four moments
            Map<String, Double> top = new HashMap<>();
            for (double[] m : ref) for (int i = 0; i < KIND.length; i++) top.merge(KIND[i], Math.abs(m[i]), Math::max);
            if (all) b.append(String.format(Locale.ROOT, "  after %.0f ms%n", READ[r] * 1e3));
            for (int i = 0; i < KIND.length; i++) {
                double t = top.get(KIND[i]);
                // next to nothing in both says nothing
                if (t < 1e-4 || Math.max(Math.abs(is[r][i]), Math.abs(ref[r][i])) < .01 * t) continue;
                double e = Math.abs(is[r][i] - ref[r][i]) / Math.max(Math.abs(ref[r][i]), .1 * t);
                // within the noise of what matters at all
                many++;
                if (e <= .1) in++;
                int rr = r;
                worst.compute(KIND[i], (k, v) -> v == null || e > v[0] ? new double[]{e, rr, 0} : v);
                if (all) b.append(String.format(Locale.ROOT, "    %-26s %12.4g one frame %12.4g  %5.1f %%%n", NAMES.get(i), is[r][i], ref[r][i], 100 * e));
            }
        }
        StringBuilder w = new StringBuilder();
        for (var e : worst.entrySet()) w.append(String.format(Locale.ROOT, "%s %.1f %% at %.0f ms; ", e.getKey(), 100 * e.getValue()[0], 1e3 * READ[(int) e.getValue()[1]]));
        System.out.printf(Locale.ROOT, "%s%n  within a tenth: %d of %d; worst: %s%n%s", name, in, many, w, b);
    }

    static final double[] Z = {0, 0, 1}, XX = {1, 0, 0}, ANY = {.3, .5, 1};
    static Scene pick(String n, double tilt, double off) {
        return switch (n) {
            case "in" -> scene("charge in the hull", new double[]{7.5 + off, 4.5 + off, 5.5 + off}, tilt, Z, true, new double[]{5.5, 2.5, 2.5}, 1);
            case "any" -> scene("charge in the hull, turned about a slant", new double[]{7.5 + off, 4.5 + off, 5.5 + off}, tilt, ANY, true, new double[]{5.5, 2.5, 2.5}, 1);
            case "beside" -> scene("charge beside the hull", new double[]{6.5 + off, 4.5 + off, 3.5 + off}, tilt, Z, false, new double[]{8.5, 2.5, 9.5}, 1);
            case "door" -> scene("door against the wall", new double[]{4.5, 4.5 + off, 5.5 + off}, tilt, XX, true, new double[]{5.5, 2.5, 2.5}, 1);
            default -> throw new IllegalArgumentException(n);
        };
    }

    public static void main(String[] a) throws java.io.IOException {
        // scene tilt offset, cell of the one grid (0: two grids, fine), ...
        Scene s = pick(a[0], Double.parseDouble(a[1]), Double.parseDouble(a[2]));
        String h = a[3];
        long t = System.nanoTime();
        double[][] ref = h.equals("0") ? two(s, 1) : kept(a[0] + " " + a[1] + " " + a[2], s, h);
        System.out.printf(Locale.ROOT, "%s, %s deg, %s off: %s, %.1f s%n", s.name, a[1], a[2], note, (System.nanoTime() - t) / 1e9);
        for (int i = 4; i < a.length; i++) {
            t = System.nanoTime();
            boolean grids = a[i].startsWith("two");
            double[][] is = a[i].startsWith("two:") ? twoFine(s, Integer.parseInt(a[i].substring(4))) : grids ? two(s, 1) : kept(a[0] + " " + a[1] + " " + a[2], s, a[i]);
            compare((grids ? "TWO GRIDS: " : "") + note + String.format(Locale.ROOT, ", %.1f s", (System.nanoTime() - t) / 1e9), is, ref, Boolean.getBoolean("all"));
        }
    }
}
