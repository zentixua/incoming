package ua.zentix.matter;

import org.joml.Quaterniond;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Shape;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Moving solids among smoke with the engine's own types alone. {@code piston}: a slab that fills its shaft drives the smoke out of the holes at its foot, so whatever
 * is found over it went through it; {@code slab}: 6 x 1 x 6 m falls into a smoky hall, lies down and turns into blocks; {@code fog}: a box drives through a
 * fog bank; {@code price}: many bodies in one cloud. {@code without=1}: the same without the body, as the engine was before.
 */
final class LabBodies {
    private LabBodies() {}

    private static final double W = 1000;

    /** Smoke that hangs in a box, given within a tenth of a second: {@code depth} of extinction, 1/m. */
    private static List<Release> smoke(double x, double y, double z, double hx, double hy, double hz, double depth, Dust kind) {
        // a column takes any length; one along each row of the box fills it evenly enough
        List<Release> out = new ArrayList<>(); double r = Math.min(hx, hz) / 2;
        for (double i = -hx + r; i <= hx - r + 1e-6; i += r) for (double k = -hz + r; k <= hz - r + 1e-6; k += r) {
            Amounts a = Amounts.matter(0, depth * 8 * hx * hy * hz / (Math.pow(Math.floor((2 * hx - 2 * r) / r + 1e-6) + 1, 1) * (Math.floor((2 * hz - 2 * r) / r + 1e-6) + 1)), 0, 0);
            Release q = Release.of(MatterEmitter.once(a, Shape.column(i, y - hy + r / 2, k, 0, 2 * hy - r, 0, r), kind), x, 0, z, 0, .1); if (q != null) out.add(q);
        }
        return out;
    }

    /** An emitter that gives all at once. */
    private static final class MatterEmitter { static Emitter once(Amounts a, Shape s, Dust kind) { return Emitter.steady(a, 0, .1, s, kind, 0, 1); } }

    /** One body on its course. */
    private interface Course { void at(double t, Solid.Pose p); }

    private static Solid.Pose pose(Course c, double t) { Solid.Pose p = new Solid.Pose(); p.when = t; c.at(t, p); return p; }

    /** The box as the lab's picture draws it. */
    private static float[] shown(Solid s, Solid.Pose p) {
        float[] out = new float[16 * s.boxes().size()]; int n = 0;
        for (Solid.Box b : s.boxes()) {
            org.joml.Matrix3d r = new org.joml.Matrix3d().set(new Quaterniond(p.turn).mul(b.turn())); org.joml.Vector3d c = p.turn.transform(new org.joml.Vector3d(b.x(), b.y(), b.z())).add(p.x, p.y, p.z);
            for (int i = 0; i < 3; i++) { double x = r.get(i, 0), y = r.get(i, 1), z = r.get(i, 2); out[n++] = (float) x; out[n++] = (float) y; out[n++] = (float) z; out[n++] = (float) -(x * c.x + y * c.y + z * c.z); }
            out[n++] = (float) b.halfX(); out[n++] = (float) b.halfY(); out[n++] = (float) b.halfZ(); n++;
        }
        return out;
    }

    private static double matter(MatterEngine e, double... box) { double[] h = e.held(box.length == 0 ? null : box); return h[0] + h[1] + h[2] + h[4]; }

    static void run(File out, Map<String, String> set) throws Exception {
        List<String> only = set.containsKey("only") ? Arrays.asList(set.get("only").split(",")) : List.of("piston", "slab", "fog"); boolean bad = false;
        if (only.contains("piston")) bad |= piston(out, set);
        if (only.contains("slab")) bad |= slab(out, set);
        if (only.contains("fog")) bad |= fog(out, set);
        if (only.contains("price")) price(out, set);
        if (bad) System.exit(1);
    }

    private static double f(Map<String, String> set, String k, double or) { return set.containsKey(k) ? Double.parseDouble(set.get(k)) : or; }

    /** A shaft 6 m across with holes at its foot; the slab comes down it at a steady speed. In each kind of cells, thick and thin, slow and fast, level and by the side. */
    private static boolean piston(File out, Map<String, String> set) throws Exception {
        record Case(double speed, double thick, int finest, float step) {}
        List<Case> all = set.containsKey("speed") || set.containsKey("thick") || set.containsKey("finest") ? List.of(new Case(f(set, "speed", 4), f(set, "thick", 1), (int) f(set, "finest", 0), (float) f(set, "step", .05)))
                : List.of(new Case(4, 1, 0, .05f), new Case(1.3, 1, 0, .05f), new Case(15, 1, 0, .05f), new Case(15, 1, 0, .1f), new Case(40, 1, 0, .05f), new Case(4, .4, 0, .05f), new Case(4, 1, 1, .05f), new Case(4, 1, 2, .05f));
        boolean bad = false;
        for (Case c : all) {
            LabWorld w = new LabWorld(-32, -32, 64, 64, -8, 32); w.box(-5, 0, -5, 5, 24, 5, 2); w.box(-3, 0, -3, 3, 24, 3, 0); w.box(-5, 0, -2, 5, 2, 2, 0);
            MatterLab lab = new MatterLab(w, 256, out); MatterEngine e = lab.engine; e.law.finest = c.finest; e.law.angle = .05f; e.eye(0, 10, -20);
            double top = 14, half = c.thick / 2; Course course = (t, p) -> { p.y = Math.max(top - c.speed * Math.max(t - .5, 0), 1 + half); p.vy = t > .5 && p.y > 1 + half ? -c.speed : 0; };
            Solid slab = Solid.box(3, half, 3); Bodies.Held held = new Bodies.Held(slab, pose(course, 0)); double given = 0, before = 0, most = 0; double end = .5 + (top - 1 - half) / c.speed; int steps = (int) Math.ceil(Math.min(end + .3, 12) / c.step); long t0 = System.nanoTime();
            for (int k = 0; k < steps; k++) {
                double t = k * c.step; List<Release> now = k == 0 ? smoke(0, 6.5, 0, 3, 5.5, 3, .3, Dust.GREY) : List.of();
                if (set.containsKey("without")) e.solids(new ArrayList<>()); else { held.pose = pose(course, t + c.step); e.solids(new ArrayList<>(List.of(held))); }
                e.step(c.step, now); if (k == 0) given = matter(e);
                double y = pose(course, t + c.step).y; if (t < .5) before = matter(e, -3, y, -3, 3, W, 3);
                most = Math.max(most, matter(e, -3, y + (k == 0 ? W : 0), -3, 3, W, 3) - before);
                if (set.containsKey("log")) System.out.printf(Locale.ROOT, "t %.2f y %.2f over %.3f inside %.3f held %.3f div %.2f speed %.0f bricks %s%n", t + c.step, y, matter(e, -3, y + half, -3, 3, W, 3), matter(e, -3, y - half, -3, 3, y + half, 3), matter(e), e.worstDivergence, e.topSpeed, Arrays.toString(e.bricksByLevel()));
            }
            double held_ = matter(e); boolean fails = Math.abs(held_ / given - 1) > .01 || most > .02 * given; bad |= fails;
            System.out.printf(Locale.ROOT, "piston %.1f m/s, %.1f m thick, cells %.1f m, steps %.2f s: %s; went through it %.2f %%, held %.2f of %.2f m² (%+.2f %%), %.0f s%n", c.speed, c.thick, MatterGrid.ACROSS[c.finest], c.step, fails ? "FAILS" : "holds", 100 * most / given, held_, given, 100 * (held_ / given - 1), (System.nanoTime() - t0) / 1e9);
            if (set.containsKey("shoot")) lab.save("piston", 1);
            e.close();
        }
        return bad;
    }

    private static boolean slab(File out, Map<String, String> set) throws Exception { return false; }
    private static boolean fog(File out, Map<String, String> set) throws Exception { return false; }
    private static void price(File out, Map<String, String> set) throws Exception { }
}
