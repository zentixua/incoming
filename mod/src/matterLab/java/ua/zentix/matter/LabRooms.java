package ua.zentix.matter;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Shape;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Blocks that shut air in and blocks that change under it, with the engine's own types alone. {@code house}: hot gas is made in a shut house in the first
 * hundredths of a second; its walls stand for a second, then break block by block, and rubble fills cells full of smoke. {@code crater}: gas is made on open ground
 * while a hole of a few blocks opens under it, which the coarse cells hardly see.
 */
final class LabRooms {
    private LabRooms() {}

    private static double f(Map<String, String> set, String k, double or) { return set.containsKey(k) ? Double.parseDouble(set.get(k)) : or; }

    static void run(File out, Map<String, String> set) throws Exception {
        List<String> only = set.containsKey("only") ? List.of(set.get("only").split(",")) : List.of("house", "crater"); boolean bad = false;
        if (only.contains("house")) bad |= house(out, set);
        if (only.contains("crater")) bad |= crater(out, set);
        if (bad) System.exit(1);
    }

    private static boolean house(File out, Map<String, String> set) throws Exception {
        LabWorld w = new LabWorld(-32, -32, 64, 64, -8, 32); w.box(-4, 0, -4, 5, 6, 5, 2); w.box(-3, 0, -3, 4, 5, 4, 0);
        if (set.containsKey("door")) w.box(-4, 0, 0, -3, 2, 1, 0);
        MatterLab lab = new MatterLab(w, (int) f(set, "bricks", 640), out); MatterEngine e = lab.engine; e.law.angle = (float) f(set, "angle", .011); e.eye((float) f(set, "eye", -20), 4, -18); lab.upload();
        double kg = f(set, "kg", 4), had = f(set, "breaks", 1), ends = f(set, "end", 3), given = 0, floats = 0, speed = 0, late = 0, div = 0, most = 0, heat = 0; long broken = 0, t0 = System.nanoTime(); Random r = new Random(3);
        Amounts a = Amounts.heat(kg * 1.31e6).plus(Amounts.gas(kg * .7)).plus(Amounts.matter(kg * 57, 100, 40, 0)).plus(Amounts.outward(kg * 163));
        Emitter blast = Emitter.steady(a, 0, .03, Shape.ball(0, .7, 0, 1.5), Dust.GREY, .9, 3);
        List<int[]> shell = new ArrayList<>(); for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) for (int y = 0; y <= 5; y++) if (w.full(x, y, z)) shell.add(new int[]{x, y, z}); java.util.Collections.shuffle(shell, r);
        int gone = 0;
        for (int k = 0; k * .05 < ends; k++) {
            double t = k * .05;
            if (t >= had && k % 2 == 0 && gone < shell.size()) {
                // a tenth of the house comes down at a time: its blocks go, and some come to lie on the floor and beside it
                for (int i = 0; i < shell.size() / 10 + 1 && gone < shell.size(); i++, gone++) {
                    int[] b = shell.get(gone); w.box(b[0], b[1], b[2], b[0] + 1, b[1] + 1, b[2] + 1, 0);
                    if (i % 2 == 0) { int x = b[0] + r.nextInt(3) - 1, z = b[2] + r.nextInt(3) - 1, y = 0; while (y < 4 && w.full(x, y, z)) y++; w.box(x, y, z, x + 1, y + 1, z + 1, 2); }
                }
                w.changed(1); lab.upload();
            }
            Release q = t < .1 ? Release.of(blast, 0, 0, 0, t, t + .05) : null; if (q != null) { given += q.amounts().soot() + q.amounts().fine() + q.amounts().coarse(); floats += q.amounts().soot() + q.amounts().fine(); }
            e.step(.05f, q == null ? List.of() : List.of(q)); double[] h = e.held(null); double held = h[0] + h[1] + h[2]; heat = Math.max(heat, h[3]);
            speed = Math.max(speed, e.topSpeed); if (t > .5) late = Math.max(late, e.topSpeed); div = Math.max(div, e.worstDivergence); most = Math.max(most, held); broken += e.broken;
            if (set.containsKey("log")) System.out.printf(Locale.ROOT, "%s t %.3f steps %d speed %.1f div %.2f held %.2f of %.2f heat %.0f broken %d bricks %d %s%s%n", LabFastest.pressure(e, new double[]{0.25, 3.25, 0.25}, new double[]{2.25, 1.25, 2.25}, new double[]{-6.25, 1.25, 0.25}), e.time(), e.steps, e.topSpeed, e.worstDivergence, held, given, h[3], e.broken, e.bricksInUse(), java.util.Arrays.toString(e.bricksByLevel()), set.containsKey("where") ? LabFastest.of(e, 3) : "");
        }
        double[] h = e.held(null); double held = h[0] + h[1] + h[2]; boolean fails = late > 40 || most > 1.01 * given || broken > 0 || lost(h, floats);
        System.out.printf(Locale.ROOT, "house: %s; air at most %.0f m/s, after half a second %.0f, divergence %.1f 1/s, held at most %.1f, at last %.1f (soot %.1f fine %.1f coarse %.1f) of %.1f m² (%+.2f %%), broken %d, %.0f s%n", fails ? "FAILS" : "holds", speed, late, div, most, held, h[0], h[1], h[2], given, 100 * (held / given - 1), broken, (System.nanoTime() - t0) / 1e9);
        if (set.containsKey("shoot")) { lab.shoot(-14, 5, -16, 0, 3, 0, 50); lab.save("house", 1); }
        e.close(); return fails;
    }

    /** The hole is a corner of the coarsest cells, so its gas is all they have of air there: as a rate by that air, the most a byte can round it up to, it drove the air to 900 m/s. */
    private static boolean crater(File out, Map<String, String> set) throws Exception {
        LabWorld w = new LabWorld(-32, -32, 64, 64, -8, 32); MatterLab lab = new MatterLab(w, (int) f(set, "bricks", 640), out); MatterEngine e = lab.engine; e.law.angle = (float) f(set, "angle", .011); e.eye(-20, 4, -18);
        double kg = f(set, "kg", 6), given = 0, floats = 0, speed = 0, late = 0, div = 0, most = 0; long broken = 0, t0 = System.nanoTime(); float dt = (float) f(set, "step", .025);
        Emitter blast = Emitter.steady(Amounts.heat(kg * 1.31e6).plus(Amounts.gas(kg * .7)).plus(Amounts.matter(kg * 57, 100, 40, 0)).plus(Amounts.outward(kg * 163)), 0, .1, Shape.ball(0, .3, 0, 1.5), Dust.GREY, .9, 3);
        for (int k = 0; k * dt < f(set, "end", .3); k++) {
            double t = k * dt; if (k == 2) { w.box(0, -2, 0, 2, 0, 1, 0); w.changed(0); lab.upload(); }
            Release q = Release.of(blast, .5, 0, .5, t, t + dt); if (q != null) { given += q.amounts().soot() + q.amounts().fine() + q.amounts().coarse(); floats += q.amounts().soot() + q.amounts().fine(); }
            e.step(dt, q == null ? List.of() : List.of(q)); double[] h = e.held(null); double held = h[0] + h[1] + h[2];
            speed = Math.max(speed, e.topSpeed); if (k > 1) late = Math.max(late, e.topSpeed); div = Math.max(div, e.worstDivergence); most = Math.max(most, held); broken += e.broken;
            if (set.containsKey("log")) System.out.printf(Locale.ROOT, "t %.3f steps %d speed %.1f div %.2f held %.2f of %.2f broken %d bricks %d %s%s%n", e.time(), e.steps, e.topSpeed, e.worstDivergence, held, given, e.broken, e.bricksInUse(), java.util.Arrays.toString(e.bricksByLevel()), set.containsKey("where") ? LabFastest.of(e, 3) : "");
        }
        double[] h = e.held(null); double held = h[0] + h[1] + h[2]; boolean fails = late > 45 || div > 40 || most > 1.01 * given || broken > 0 || lost(h, floats);
        System.out.printf(Locale.ROOT, "crater: %s; air at most %.0f m/s, with the hole %.0f, divergence %.1f 1/s, held at most %.1f, at last %.1f (soot %.1f fine %.1f coarse %.1f) of %.1f m² (%+.2f %%), broken %d, %.0f s%n", fails ? "FAILS" : "holds", speed, late, div, most, held, h[0], h[1], h[2], given, 100 * (held / given - 1), broken, (System.nanoTime() - t0) / 1e9);
        e.close(); return fails;
    }

    /** Soot and fine dust, m², stay in the air; coarse dust lies down on the floor meanwhile. */
    private static boolean lost(double[] held, double floats) { return Math.abs(held[0] + held[1] - floats) > .01 * floats; }
}
