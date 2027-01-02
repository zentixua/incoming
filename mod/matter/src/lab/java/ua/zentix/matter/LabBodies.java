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
 * is found over it went through it; {@code rain}: what falls lies down on thin slabs;
 * {@code jump}: a body that is put elsewhere leaves nothing shut behind; {@code pile}: a wall of 64 bodies of up to 8 boxes that
 * overlap comes down into a heap beside a standing wall; {@code slab}: 6 x 1 x 6 m falls into a smoky hall, lies down and turns into blocks; {@code fog}: a box drives through a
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

    /** In a box; in all, with what the account says has settled or gone. */
    private static double matter(MatterEngine e, double... box) {
        double[] h = LabReads.held(e, box.length == 0 ? null : box); double in = h[0] + h[1] + h[2] + h[4]; if (box.length > 0) return in;
        e.listen(0); return in + e.settled[0] + e.settled[1] + e.dispersed(0) + e.dispersed(1);
    }

    static void run(File out, Map<String, String> set) throws Exception {
        List<String> only = set.containsKey("only") ? Arrays.asList(set.get("only").split(",")) : List.of("first", "piston", "rain", "jump", "pile", "storeys", "rest", "slab", "fog"); boolean bad = false;
        if (only.contains("first")) bad |= first(out);
        if (only.contains("piston")) bad |= piston(out, set);
        if (only.contains("rain")) bad |= rain(out);
        if (only.contains("jump")) { bad |= jump(out, false); bad |= jump(out, true); }
        if (only.contains("pile")) {
            // against one wall; and of many more than have a place, in a pit, in cells of two sizes: what drove the air to 6000 m/s when it did not give way
            Map<String, String> pit = new java.util.HashMap<>(Map.of("n", "300", "pit", "1", "one", "1", "seed", "4", "angle", ".045", "dust", "1", "end", "3")); pit.putAll(set);
            bad |= pile(out, set); if (!set.containsKey("n")) bad |= pile(out, pit);
        }
        if (only.contains("storeys")) bad |= storeys(out, set);
        if (only.contains("rest")) bad |= rest(out, set);
        if (only.contains("slab")) bad |= slab(out, set);
        if (only.contains("fog")) bad |= fog(out, set);
        if (only.contains("price")) price(out, set);
        if (bad) System.exit(1);
    }

    private static double f(Map<String, String> set, String k, double or) { return set.containsKey(k) ? Double.parseDouble(set.get(k)) : or; }

    /** Matter counts as over the slab from half a cell over its middle on. A shaft with holes at its foot; the slab comes down it at a steady speed. In each kind of cells, thick and thin, slow and fast, level and by the side. */
    private static boolean piston(File out, Map<String, String> set) throws Exception {
        record Case(double speed, double thick, int finest, float step) {}
        List<Case> all = set.containsKey("speed") || set.containsKey("thick") || set.containsKey("finest") ? List.of(new Case(f(set, "speed", 4), f(set, "thick", 1), (int) f(set, "finest", 0), (float) f(set, "step", .05)))
                : List.of(new Case(4, 1, 0, .05f), new Case(1.3, 1, 0, .05f), new Case(15, 1, 0, .05f), new Case(15, 1, 0, .1f), new Case(40, 1, 0, .05f), new Case(4, .4, 0, .05f), new Case(4, 1, 1, .05f), new Case(4, 1, 2, .05f));
        boolean bad = false;
        for (Case c : all) {
            // walls on the planes of the cells, and a cell left under the slab at the end: one cell cannot hold what is over and under it apart
            int r = c.finest == 2 ? 4 : 3; LabWorld w = new LabWorld(-32, -32, 64, 64, -8, 32); w.box(-r - 2, 0, -r - 2, r + 2, 24, r + 2, 2); w.box(-r, 0, -r, r, 24, r, 0); w.box(-r - 2, 0, -2, r + 2, 2, 2, 0);
            MatterLab lab = new MatterLab(w, 256, out); MatterEngine e = lab.engine; e.law.finest = c.finest; e.law.angle = .05f; e.eye(0, 10, -20);
            double top = 14, half = c.thick / 2, foot = Math.max(1, MatterGrid.ACROSS[c.finest]); Course course = (t, p) -> { p.y = Math.max(top - c.speed * Math.max(t - .5, 0), foot + half); p.vy = t > .5 && p.y > foot + half ? -c.speed : 0; };
            Solid slab = Solid.box(r, half, r); Bodies.Held held = new Bodies.Held(slab, pose(course, 0)); double given = 0, before = 0, most = 0, up = MatterGrid.ACROSS[c.finest] / 2; double end = .5 + (top - foot - half) / c.speed; int steps = (int) Math.ceil(Math.min(end + .3, 12) / c.step); long t0 = System.nanoTime();
            for (int k = 0; k < steps; k++) {
                double t = k * c.step; List<Release> now = k == 0 ? smoke(0, 6.5, 0, r, 5.5, r, .3, Dust.GREY) : List.of();
                if (set.containsKey("without")) e.solids(new ArrayList<>()); else { held.pose = pose(course, t + c.step); e.solids(new ArrayList<>(List.of(held))); }
                e.step(c.step, now); if (k == 0) given = matter(e);
                double y = pose(course, t + c.step).y + up; if (t < .5) before = matter(e, -r, y, -r, r, W, r);
                most = Math.max(most, matter(e, -r, y + (k == 0 ? W : 0), -r, r, W, r) - before);
                if (set.containsKey("log")) System.out.printf(Locale.ROOT, "t %.2f y %.2f over %.3f inside %.3f held %.3f div %.2f speed %.0f bricks %s%n", t + c.step, y, matter(e, -r, y - up + half, -r, r, W, r), matter(e, -r, y - up - half, -r, r, y - up + half, r), matter(e), e.worstDivergence, e.topSpeed, Arrays.toString(e.bricksByLevel()));
            }
            double held_ = matter(e); boolean fails = Math.abs(held_ / given - 1) > .01 || most > .02 * given; bad |= fails;
            System.out.printf(Locale.ROOT, "piston %.1f m/s, %.1f m thick, cells %.1f m, steps %.2f s: %s; went through it %.2f %%, held %.2f of %.2f m² (%+.2f %%), %.0f s%n", c.speed, c.thick, MatterGrid.ACROSS[c.finest], c.step, fails ? "FAILS" : "holds", 100 * most / given, held_, given, 100 * (held_ / given - 1), (System.nanoTime() - t0) / 1e9);
            if (set.containsKey("shoot")) lab.save("piston", 1);
            e.close();
        }
        return bad;
    }

    /** Matter inside a level box, in its cells that lie wholly in it. */
    private static double inside(MatterEngine e, Solid.Pose p, double hx, double hy, double hz) { double h = .25; return matter(e, p.x - hx + h, p.y - hy + h, p.z - hz + h, p.x + hx - h, p.y + hy - h, p.z + hz - h); }

    /** A hall without a front wall, smoke 6 m deep in it; the slab falls freely from 9 m, lies half a second as a body, then as blocks. The last layer under it has no way out within the step it lands in: it is in it for that one step. */
    private static boolean slab(File out, Map<String, String> set) throws Exception {
        List<java.awt.image.BufferedImage> cuts = new ArrayList<>(); boolean bad = false; MatterLab last = null; double spin = f(set, "spin", 0);
        for (boolean with : set.containsKey("one") ? new boolean[]{true} : new boolean[]{false, true}) {
            LabWorld w = new LabWorld(-32, -32, 64, 64, -8, 32); w.box(-8, 0, -7, 8, 12, 8, 2); w.box(-7, 0, -7, 7, 12, 7, 0);
            MatterLab lab = new MatterLab(w, 320, out); MatterEngine e = lab.engine; e.law.angle = .03f; float[] c = {-4, 5.5f, -21, 0, 4.2f, 0, 50}; e.eye(c[0], c[1], c[2]); if (last != null) lab.sheet.addAll(last.sheet);
            double start = .3, high = 9.5, fall = Math.sqrt(2 * (high - .5) / 9.81), rest = start + fall; Solid slab = Solid.box(3, .5, 3);
            Course course = (t, p) -> { double a = Math.clamp(t - start, 0, fall); p.y = high - 9.81 / 2 * a * a; boolean falls = t > start && t < rest; p.vy = falls ? -9.81 * a : 0; if (falls && spin != 0) { p.turn.rotationX(spin * a); p.wx = spin; } };
            Bodies.Held held = new Bodies.Held(slab, pose(course, 0)); double given = 0, most = 0, stood = 0; int blocksAt = (int) Math.ceil((rest + .5) / .05), steps = blocksAt + 10; long t0 = System.nanoTime(); boolean placed = false;
            for (int k = 0; k < steps; k++) {
                double t = k * .05; List<Release> now = k == 0 ? smoke(0, 3, 0, 7, 3, 7, .13, Dust.GREY) : List.of();
                if (k == blocksAt) { w.box(-3, 0, -3, 3, 1, 3, 2); w.changed(3); lab.upload(); held.stopped = e.time(); placed = true; }
                held.pose = pose(course, t + .05); if (with) e.solids(new ArrayList<>(held.gone ? List.of() : List.of(held)));
                e.step(.05f, now); if (k == 0) given = matter(e);
                Solid.Pose p = pose(course, t + .05); double in = inside(e, p, 3, .5, 3); if (placed) stood = Math.max(stood, in); else if (k > 0) most = Math.max(most, in);
                if (set.containsKey("log")) System.out.printf(Locale.ROOT, "t %.2f y %.2f inside %.4f over %.3f held %.3f speed %.0f bricks %d drawn %d gone %s%n", t + .05, p.y, in, matter(e, -3, p.y + .5, -3, 3, p.y + 2.5, 3), matter(e), e.topSpeed, e.bricksInUse(), e.bodies.bricks, held.gone);
                lab.boxes = placed ? new float[0] : shown(slab, p);
                for (double at : new double[]{start + .7 * fall, start + .9 * fall, rest + .35, rest + .9}) if (Math.abs(t + .05 - at) <= .025) { lab.shoot(c[0], c[1], c[2], c[3], c[4], c[5], c[6]); cuts.add(slice(e, w, placed ? null : slab, p, -8, -1, 8, 11, .13)); }
            }
            double held_ = matter(e), off = held_ / given - 1; boolean fails = with && (Math.abs(off) > .01 || spin == 0 && most > .015 * given || stood > .003 * given || !held.gone || e.bodies.on()); bad |= fails;
            System.out.printf(Locale.ROOT, "slab %s: %s; most in its place while it fell %.2f %%, from body to blocks %.2f %%; held %.2f of %.2f m² (%+.2f %%), %.0f s%n", with ? "as a body" : "unseen", !with ? "as before" : fails ? "FAILS" : "holds", 100 * most / given, 100 * stood / given, held_, given, 100 * off, (System.nanoTime() - t0) / 1e9);
            e.close(); last = lab;
        }
        last.save(set.getOrDefault("name", "slab"), 4); sheet(cuts, 4, new File(out, set.getOrDefault("name", "slab") + "-cut.png")); return bad;
    }

    /** Coarse dust and thrown grains fall on a slab at rest that closes a shaft: none comes out under it, and in the end it lies on the slab. The cells keep their size: one of a metre that a thin slab stands in gives its dust to both halves. */
    private static boolean rain(File out) throws Exception {
        boolean bad = false;
        for (double[] c : new double[][]{{.4, 0}, {1, 0}, {1, 2}}) {
            int finest = (int) c[1], r = 4; LabWorld w = new LabWorld(-32, -32, 64, 64, -8, 32); w.box(-6, 0, -6, 6, 24, 6, 2); w.box(-r, 0, -r, r, 24, r, 0); w.box(-6, 0, -2, 6, 2, 2, 0);
            MatterLab lab = new MatterLab(w, 256, out); MatterEngine e = lab.engine; e.law.finest = finest; e.law.angle = .02f; e.eye(0, 10, -20); Solid.Pose p = new Solid.Pose(); p.y = 6.3; Bodies.Held held = new Bodies.Held(Solid.box(r, c[0] / 2, r), p);
            Release dust = Release.of(Emitter.steady(new Amounts(0, 0, 40, 0, 40, 0, 0, 0, 0, 0, 0), 0, .1, Shape.column(0, 10, 0, 0, 3, 0, 2), Dust.GREY, 0, 1), 0, 0, 0, 0, .1); double given = 0, under = 0, foot = 6.3 - MatterGrid.ACROSS[finest];
            for (int k = 0; k < 100; k++) { p.when = e.time() + .05; e.solids(new ArrayList<>(List.of(held))); e.step(.05f, k == 0 ? List.of(dust) : List.of()); if (k == 0) given = all(e); under = Math.max(under, all(e, -r, 0, -r, r, foot, r)); }
            double left = all(e); boolean fails = under > .01 * given || left > .9 * given; bad |= fails;
            System.out.printf(Locale.ROOT, "piston at rest, %.1f m thick, cells %.1f m, falling dust: %s; under it %.2f %%, still in the air %.0f %%%n", c[0], MatterGrid.ACROSS[finest], fails ? "FAILS" : "holds", 100 * under / given, 100 * left / given); e.close();
        }
        return bad;
    }

    private static double all(MatterEngine e, double... box) { double[] h = LabReads.held(e, box.length == 0 ? null : box); return h[2] + h[5]; }

    /** The first body of the game comes in the middle of a step, in a wind: the programs that know bodies must know the air of that step. Only true of the first scene of a run. */
    private static boolean first(File out) throws Exception {
        LabWorld w = new LabWorld(-32, -32, 64, 64, -8, 32); MatterLab lab = new MatterLab(w, 320, out); MatterEngine e = lab.engine; e.law.angle = .03f; e.law.windX = 3; e.law.windZ = 1; e.eye(0, 5, -20); double given = 0; long broken = 0;
        Solid.Pose p = new Solid.Pose(); p.y = 3; p.vy = -2; Bodies.Held held = new Bodies.Held(Solid.box(2, 1, 2), p);
        for (int k = 0; k < 6; k++) {
            e.begin(.05f, k == 0 ? smoke(0, 5, 0, 8, 5, 6, .05, Dust.GREY) : List.of()); e.work(.5); if (k >= 1) { p.when = e.end(); e.solids(new ArrayList<>(List.of(held))); } e.work(1);
            if (k == 0) given = matter(e); broken += e.broken;
        }
        double off = matter(e) / given - 1; boolean fails = broken > 0 || !(Math.abs(off) < .01) || !(e.topSpeed < 40);
        System.out.printf(Locale.ROOT, "slab, the first of all, that comes in the middle of a step: %s; air %.0f m/s, broken %d, held %+.2f %%%n", fails ? "FAILS" : "holds", e.topSpeed, broken, 100 * off); e.close(); return fails;
    }

    /** A body is put some metres away, again and again, in steps that also read blocks anew; when it is gone every face is as open as the blocks leave it: {@code vanishes} at the first step without it, from before the matter moves, while a change of blocks beside it is still to be read. */
    private static boolean jump(File out, boolean vanishes) throws Exception {
        LabWorld w = new LabWorld(-32, -32, 64, 64, -8, 32); MatterLab lab = new MatterLab(w, 320, out); MatterEngine e = lab.engine; e.law.angle = .03f; e.eye(0, 5, -20); Bodies.Held held = new Bodies.Held(Solid.box(2, 1, 2), new Solid.Pose()); double given = 0; boolean late = false;
        for (int k = 0; k < (vanishes ? 29 : 30); k++) {
            Solid.Pose p = new Solid.Pose(); p.when = e.time() + .05; p.x = k / 3 % 2 == 0 ? -9 : 9; p.y = 3 + k / 6 % 2 * 3; p.vx = 5; held.pose = p; if (k == 28 && !vanishes) held.stopped = e.time() - 2;
            if (k % 3 == 0) { w.box(-1 + k / 3 % 3, 0, 0, k / 3 % 3, 1, 1, k % 2 == 0 ? 2 : 0); w.changed(0); }
            if (vanishes && k == 28) {
                late = !e.bodies.on(); w.box(8, 3, 0, 9, 4, 1, 2); w.changed(100); e.solids(new ArrayList<>()); e.begin(.05f, List.of()); e.work(.5); late |= e.bodies.on() || w.current(0, 0, 0, 0); e.work(1); continue;
            }
            e.solids(new ArrayList<>(List.of(held))); e.step(.05f, k == 0 ? smoke(0, 5, 0, 12, 5, 6, .05, Dust.GREY) : List.of()); if (k == 0) given = matter(e);
        }
        int wrong = 0; int x = e.ax * MatterEngine.PAD, y = e.ay * MatterEngine.PAD, z = e.az * MatterEngine.PAD; java.nio.ByteBuffer is = org.lwjgl.system.MemoryUtil.memAlloc(x * y * z * 4), should = org.lwjgl.system.MemoryUtil.memAlloc(18 * 18 * 18 * 4);
        org.lwjgl.opengl.GL11C.glBindTexture(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, e.a); org.lwjgl.opengl.GL11C.glGetTexImage(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, 0, org.lwjgl.opengl.GL11C.GL_RGBA, org.lwjgl.opengl.GL11C.GL_UNSIGNED_BYTE, is);
        for (Brick b : e.grid.at) if (b != null) {
            should.clear(); w.fill(b.level, b.x, b.y, b.z, should); int at = b.slot % e.ax * 18 + x * (b.slot / e.ax % e.ay * 18 + y * (b.slot / (e.ax * e.ay) * 18));
            for (int i = 0; i < 18 * 18 * 18; i++) if (is.getInt(4 * (at + i % 18 + x * (i / 18 % 18 + y * (i / 324)))) != should.getInt(4 * i)) wrong++;
        }
        org.lwjgl.system.MemoryUtil.memFree(is); org.lwjgl.system.MemoryUtil.memFree(should); double off = matter(e) / given - 1; boolean fails = wrong > 0 || late || !vanishes && !held.gone || Math.abs(off) > .01;
        System.out.printf(Locale.ROOT, "slab put elsewhere%s: %s; cells not as the blocks leave them: %d%s; held %+.2f %%%n", vanishes ? ", gone in the air" : "", fails ? "FAILS" : "holds", wrong, late ? ", and still shut as the matter moved" : "", 100 * off); e.close(); return fails;
    }

    /**
     * 64 pieces of a wall, up to 8 boxes of 1.1 m each, so all overlap their neighbours by .1 m. From {@code .3} s on they fall and turn at 5 to 25 m/s into a heap at the foot of a wall
     * that stands, crushed into one another, and go on grinding there; every pose is up to 50 ms old and does not say so. Whatever they shut in, the air stays about as fast as they are and no matter is made.
     */
    private static boolean pile(File out, Map<String, String> set) throws Exception {
        boolean bad = false; int n = (int) f(set, "n", 64); double end = f(set, "end", 3);
        for (boolean with : set.containsKey("one") ? new boolean[]{true} : new boolean[]{false, true}) {
            LabWorld w = new LabWorld(-48, -48, 96, 96, -8, 40); w.box(-10, 0, 3, 10, 14, 5, 2); if (set.containsKey("pit")) { w.box(-10, 0, -8, 10, 6, 3, 2); w.box(-8, 0, -6, 8, 6, 3, 0); } MatterLab lab = new MatterLab(w, 400, out); MatterEngine e = lab.engine; e.law.angle = (float) f(set, "angle", .04); e.law.finest = (int) f(set, "finest", 0); e.eye(0, 6, -24);
            java.util.Random r = new java.util.Random((int) f(set, "seed", 9)); List<Bodies.Held> all = new ArrayList<>(); double[][] a = new double[n][]; double fastest = 0, speed = 0, div = 0, most = 0, given = 0; long broken = 0;
            for (int i = 0; i < n; i++) {
                List<Solid.Box> b = new ArrayList<>(); for (int k = 0; k < 8; k++) if (k == 0 || r.nextInt(4) > 0) b.add(new Solid.Box((k & 1) - .5, (k >> 1 & 1) - .5, (k >> 2) - .5, .55, .55, .55));
                a[i] = new double[]{-7 + i % 8 * 2, 1 + i / 8 % 8 * 2, 1.9 - i / 64 * 1.9, r.nextDouble(-4, 4), r.nextDouble(-5, 0), r.nextDouble(-4, 2), r.nextDouble(-3, 3), r.nextDouble(-3, 3), r.nextDouble(-3, 3), .3 + (i % 8) * .05 + r.nextDouble(.2), r.nextDouble(.5, 3), 0};
                all.add(new Bodies.Held(new Solid(b), new Solid.Pose()));
            }
            java.util.Random late = new java.util.Random(3); long t0 = System.nanoTime(); int steps = (int) (end / .05);
            for (int k = 0; k < steps; k++) {
                for (int i = 0; i < n; i++) {
                    double[] c = a[i]; double t = Math.max(k * .05 + .05 - late.nextDouble(.05) - c[9], 0), g = 24, land = (-c[4] * -1 + Math.sqrt(c[4] * c[4] + 2 * g * Math.max(c[1] - c[10], 0))) / g; boolean lies = t >= land || c[1] <= c[10]; if (lies) t = Math.max(0, Math.min(t, land));
                    Solid.Pose p = new Solid.Pose(); p.when = e.time() + .05; p.x = c[0] + c[3] * t; p.y = Math.max(c[1] + c[4] * t - g / 2 * t * t, c[1] <= c[10] ? c[1] : c[10]); p.z = c[2] + c[5] * t; p.turn.rotationXYZ(c[6] * t, c[7] * t, c[8] * t);
                    if (t > 0 && !lies) { p.vx = c[3]; p.vy = c[4] - g * t; p.vz = c[5]; p.wx = c[6]; p.wy = c[7]; p.wz = c[8]; fastest = Math.max(fastest, Math.sqrt(p.vx * p.vx + p.vy * p.vy + p.vz * p.vz)); }
                    // in the heap they go on grinding against one another
                    if (lies && t > 0) { double q = k * .05 * 9 + i, s_ = .4; p.x += s_ * Math.sin(q); p.vx = 9 * s_ * Math.cos(q); p.z += s_ * Math.sin(1.7 * q); p.vz = 9 * 1.7 * s_ * Math.cos(1.7 * q); p.wy = 3 * Math.cos(q); }
                    all.get(i).pose = p;
                }
                if (with) e.solids(new ArrayList<>(all)); e.step(.05f, k == 0 ? smoke(0, 5, 0, 12, 5, 6, f(set, "dust", .1), Dust.GREY) : List.of()); double held = matter(e); if (k == 0) given = held;
                speed = Math.max(speed, e.topSpeed); div = Math.max(div, e.worstDivergence); most = Math.max(most, held); broken += e.broken;
                if (set.containsKey("log") && k % 4 == 3) System.out.printf(Locale.ROOT, "t %.2f speed %.0f div %.1f held %.1f bounded %d broken %d bricks %d %s tight %.2f%n", e.time(), e.topSpeed, e.worstDivergence, held, e.bounded, e.broken, e.bricksInUse(), Arrays.toString(e.bricksByLevel()), e.tight());
            }
            double bound = 2.5 * fastest + 20; boolean fails = with && (speed > bound || most > 1.01 * given || matter(e) < .97 * given || broken > 0 || e.bounded > 0); bad |= fails;
            System.out.printf(Locale.ROOT, "pile %s: %s; fastest body %.0f m/s, air %.0f, divergence %.0f 1/s, held at most %.1f, at last %.1f of %.1f m² (%+.2f %%), broken %d, held back by the net %d times, %.0f s%n", with ? "of bodies" : "unseen", !with ? "as before" : fails ? "FAILS" : "holds", fastest, speed, div, most, matter(e), given, 100 * (most / given - 1), broken, e.bounded, (System.nanoTime() - t0) / 1e9);
            if (set.containsKey("shoot")) lab.save(with ? "pile" : "pile-without", 1); e.close();
        }
        return bad;
    }

    /**
     * Storeys that come down on one another: plates of 10 x 1 x 8 m leave the ceilings they touched and land 3 m lower on floors of blocks, in an open house full of dust. What is
     * squeezed out from under them and drawn in over them stays of the order of their speed.
     */
    private static boolean storeys(File out, Map<String, String> set) throws Exception {
        LabWorld w = new LabWorld(-32, -32, 64, 64, -8, 32); for (int i = 0; i < 4; i++) w.box(-6, 4 + 5 * i, -5, 6, 5 + 5 * i, 5, 2);
        MatterLab lab = new MatterLab(w, 400, out); MatterEngine e = lab.engine; e.law.angle = .04f; e.eye(0, 9, -24); List<Bodies.Held> all = new ArrayList<>();
        for (int i = 0; i < 4; i++) all.add(new Bodies.Held(Solid.box(10, 1, 8), new Solid.Pose()));
        double fastest = 0, speed = 0, div = 0, most = 0, given = 0; long broken = 0, t0 = System.nanoTime();
        for (int k = 0; k < 32; k++) {
            for (int i = 0; i < 4; i++) {
                double t = Math.max(k * .05 - .2 - .1 * i, 0), v = 4 + 24 * t, y = 3.5 + 5 * i - 4 * t - 12 * t * t; Solid.Pose p = new Solid.Pose(); p.when = e.time(); p.y = Math.max(y, .5 + 5 * i);
                if (t > 0 && y > .5 + 5 * i) { p.vy = -v; fastest = Math.max(fastest, v); } all.get(i).pose = p;
            }
            e.solids(new ArrayList<>(all)); e.step(.05f, k == 0 ? smoke(0, 9, 0, 7, 9, 6, .1, Dust.GREY) : List.of()); double held = matter(e); if (k == 0) given = held;
            speed = Math.max(speed, e.topSpeed); div = Math.max(div, e.worstDivergence); most = Math.max(most, held); broken += e.broken;
            if (set.containsKey("log")) System.out.printf(Locale.ROOT, "t %.2f speed %.0f div %.1f held %.1f bounded %d%s%n", e.time(), e.topSpeed, e.worstDivergence, held, e.bounded, set.containsKey("where") ? LabFastest.of(e, 2) : "");
        }
        boolean fails = speed > 3.5 * fastest || most > 1.01 * given || matter(e) < .97 * given || broken > 0 || e.bounded > 0;
        System.out.printf(Locale.ROOT, "storeys: %s; fastest body %.0f m/s, air %.0f, divergence %.0f 1/s, held at most %.1f, at last %.1f of %.1f m² (%+.2f %%), broken %d, held back by the net %d times, %.0f s%n", fails ? "FAILS" : "holds", fastest, speed, div, most, matter(e), given, 100 * (most / given - 1), broken, e.bounded, (System.nanoTime() - t0) / 1e9);
        if (set.containsKey("shoot")) lab.save("storeys", 1); e.close(); return fails;
    }

    /** A large turned piece lies across uneven blocks and all but stands: .1 m/s and .1 rad/s, for 20 s, in a wind of 2 m/s. Its slits, a few hundredths of a face that change all the time, make no wind of their own. */
    private static boolean rest(File out, Map<String, String> set) throws Exception {
        double[] late = new double[2], off = new double[2]; long broken = 0; int bounded = 0, steps = (int) (f(set, "end", 20) / .05); long t0 = System.nanoTime();
        for (int with = 0; with < 2; with++) {
            LabWorld w = new LabWorld(-32, -32, 64, 64, -8, 32); java.util.Random r = new java.util.Random(2); for (int x = -7; x < 7; x++) for (int z = -5; z < 5; z++) { int h = r.nextInt(4); if (h > 0) w.box(x, 0, z, x + 1, h, z + 1, 2); }
            MatterLab lab = new MatterLab(w, 320, out); MatterEngine e = lab.engine; e.law.angle = .05f; e.law.windX = 2; e.eye(0, 5, -20); List<Solid.Box> b = new ArrayList<>(); for (int i = 0; i < 8; i++) b.add(new Solid.Box(i % 4 * 3 - 4.5, i % 3 * .5 - .5, i / 4 * 4 - 2, 1.5, .5, 2));
            Bodies.Held held = new Bodies.Held(new Solid(b), new Solid.Pose()); double given = 0;
            for (int k = 0; k < steps; k++) {
                double t = set.containsKey("still") ? 0 : k * .05; Solid.Pose p = new Solid.Pose(); p.when = e.time() + .05; p.y = 3.1 + .1 * Math.sin(t); p.vy = .1 * Math.cos(t); p.turn.rotationXYZ(.12 + .1 * Math.sin(t), .4, .15); p.wx = .1 * Math.cos(t); if (set.containsKey("still")) p.still(); held.pose = p;
                if (with == 1) e.solids(new ArrayList<>(List.of(held))); e.step(.05f, k == 0 ? smoke(0, 3, 0, 7, 3, 5, .1, Dust.GREY) : List.of()); if (k == 0) given = matter(e);
                if (k > 60) late[with] = Math.max(late[with], e.topSpeed); broken += e.broken;
                if (set.containsKey("log") && k % 20 == 19) System.out.printf(Locale.ROOT, "t %.1f %s speed %.1f div %.1f held %+.2f %% bounded %d%s%n", e.time(), with == 1 ? "with" : "without", e.topSpeed, e.worstDivergence, 100 * (matter(e) / given - 1), e.bounded, set.containsKey("where") ? LabFastest.of(e, 1) : "");
            }
            bounded += e.bounded; off[with] = matter(e) / given - 1; e.close();
        }
        boolean fails = late[1] > late[0] + 3 || off[1] > .001 || off[1] < -.02 || broken > 0 || bounded > 0;
        System.out.printf(Locale.ROOT, "rest, a piece that all but stands: %s; air past the wind after 3 s %.1f m/s, without it %.1f; held %+.2f %%, without it %+.2f %%, broken %d, held back by the net %d times, %.0f s%n", fails ? "FAILS" : "holds", late[1], late[0], 100 * off[1], 100 * off[0], broken, bounded, (System.nanoTime() - t0) / 1e9); return fails;
    }

    /** A van of two boxes, 12 m/s, through 3 m of fog. */
    private static boolean fog(File out, Map<String, String> set) throws Exception {
        List<java.awt.image.BufferedImage> cuts = new ArrayList<>(); boolean bad = false; MatterLab last = null; double speed = f(set, "speed", 12);
        for (boolean with : set.containsKey("one") ? new boolean[]{true} : new boolean[]{false, true}) {
            MatterLab lab = new MatterLab(new LabWorld(-48, -48, 96, 96, -8, 24), 320, out); MatterEngine e = lab.engine; e.law.angle = .02f; float[] c = {-17, 11, -13, 2, 0, 0, 58}; e.eye(c[0], c[1], c[2]); if (last != null) lab.sheet.addAll(last.sheet);
            Solid van = new Solid(List.of(new Solid.Box(-.75, 1.25, 0, 2.25, 1.25, 1), new Solid.Box(2.25, .75, 0, .75, .75, 1))); Course course = (t, p) -> { p.x = -19 + speed * t; p.vx = speed; };
            Bodies.Held held = new Bodies.Held(van, pose(course, 0)); double given = 0, most = 0; int steps = (int) (34 / speed / .05); long t0 = System.nanoTime(); lab.light = MatterLab.Light.DAY;
            for (int k = 0; k < steps; k++) {
                double t = k * .05; held.pose = pose(course, t + .05); if (with) e.solids(new ArrayList<>(List.of(held)));
                e.step(.05f, k == 0 ? smoke(0, 1.5, 0, 14, 1.5, 7, .08, Dust.WATER) : List.of()); if (k == 0) given = matter(e);
                Solid.Pose p = pose(course, t + .05); if (k > 0) most = Math.max(most, matter(e, p.x - 3, 0, -1, p.x + 1.5, 2.5, 1)); lab.boxes = shown(van, p);
                for (double at : new double[]{-2, 7}) if (Math.abs(p.x - at) <= speed * .025) { lab.shoot(c[0], c[1], c[2], c[3], c[4], c[5], c[6]); cuts.add(slice(e, lab.world, van, p, -16, -.5, 16, 7, .08)); }
            }
            double held_ = matter(e), off = held_ / given - 1; boolean fails = with && (Math.abs(off) > .01 || most > .003 * given); bad |= fails;
            System.out.printf(Locale.ROOT, "fog, a van %s: %s; most in its place %.2f %%; held %.2f of %.2f m² (%+.2f %%), %.0f s%n", with ? "as a body" : "unseen", !with ? "as before" : fails ? "FAILS" : "holds", 100 * most / given, held_, given, 100 * off, (System.nanoTime() - t0) / 1e9);
            e.close(); last = lab;
        }
        last.save("fog", 2); sheet(cuts, 2, new File(out, "fog-cut.png")); return bad;
    }

    /** What the card and the thread spend with {@code n=64} pieces of a house falling through one cloud, and without, on the same bricks; the last line's sum tells whether two runs are one. */
    private static void price(File out, Map<String, String> set) throws Exception {
        int n = (int) f(set, "n", 64), steps = (int) f(set, "steps", 10); MatterLab lab = new MatterLab(new LabWorld(-64, -64, 128, 128, -8, 40), 512, out); MatterEngine e = lab.engine; e.law.angle = .02f; e.eye(0, 6, -30);
        java.util.Random r = new java.util.Random(5); List<Bodies.Held> all = new ArrayList<>(); double[][] at = new double[n][];
        for (int i = 0; i < n; i++) { at[i] = new double[]{r.nextDouble(-20, 20), r.nextDouble(6, 16), r.nextDouble(-20, 20), r.nextDouble(-2, 2), r.nextDouble(-2, 2)}; all.add(new Bodies.Held(Solid.box(r.nextInt(1, 4), .5, r.nextInt(1, 4)), new Solid.Pose())); }
        for (int k = 0; k < 3; k++) e.step(.05f, k == 0 ? smoke(0, 5, 0, 20, 5, 20, .05, Dust.GREY) : List.of());
        Bodies.warm(); MatterGl.Watch watch = MatterGl.watch = new MatterGl.Watch();
        for (boolean with : new boolean[]{false, true}) {
            watch.sum(); double[] cpu = new double[steps]; int bricks = 0, touched = 0, tests = 0, bodies = 0, parts = e.steps; double had = matter(e);
            for (int k = 0; k < steps; k++) {
                double t = k * .05; if (with) { for (int i = 0; i < n; i++) { Solid.Pose p = all.get(i).pose; double[] a = at[i]; p.when = e.time() + .05; p.x = a[0]; p.y = Math.max(a[1] - 6 * t, .5); p.z = a[2]; p.vy = p.y > .5 ? -6 : 0; p.wx = p.y > .5 ? a[3] : 0; p.wz = p.y > .5 ? a[4] : 0; p.turn.rotationXYZ(a[3] * t, 0, a[4] * t); } e.solids(new ArrayList<>(all)); }
                e.step(.05f, List.of()); bricks += e.bricksInUse(); touched += e.bodies.bricks; tests += e.bodies.tests; bodies += e.bodies.bodies; cpu[k] = e.bodies.nanos / 1e6; e.bodies.nanos = 0;
            }
            Arrays.sort(cpu); Map<String, Double> ms = watch.sum(); double sum = ms.values().stream().mapToDouble(Double::doubleValue).sum(); StringBuilder b = new StringBuilder(); ms.forEach((k, v) -> b.append(String.format(Locale.ROOT, " %s %.1f", k, v / steps)));
            System.out.printf(Locale.ROOT, "price %d bodies: bricks %d, with a body %d, boxes looked at %d (a box at a moment in a group of cells), parts %.1f; a step %.0f ms on this renderer:%s; the thread lists the bodies in %.2f ms (middle step; worst %.2f); held %+.3f %%%n",
                    bodies / steps, bricks / steps, touched / steps, tests / steps, (e.steps - parts) / (double) steps, sum / steps, b, cpu[steps / 2], cpu[steps - 1], 100 * (matter(e) / had - 1));
        }
        MatterGl.watch = null; System.out.printf("price sum %08x%n", sum(e)); e.close();
    }

    /** A check sum of the matter. */
    private static int sum(MatterEngine e) {
        int x = e.ax * MatterEngine.PAD, y = e.ay * MatterEngine.PAD, z = e.az * MatterEngine.PAD; java.nio.ByteBuffer b = org.lwjgl.system.MemoryUtil.memAlloc(x * y * z * 8);
        org.lwjgl.opengl.GL11C.glBindTexture(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, e.m); org.lwjgl.opengl.GL11C.glGetTexImage(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, 0, org.lwjgl.opengl.GL11C.GL_RGBA, org.lwjgl.opengl.GL30C.GL_HALF_FLOAT, b);
        java.util.zip.CRC32 c = new java.util.zip.CRC32(); c.update(b); org.lwjgl.system.MemoryUtil.memFree(b); return (int) c.getValue();
    }

    /** The smoke in the plane z = 0 of a box, white none, black thick; brown the bodies' and the blocks' cells. */
    private static java.awt.image.BufferedImage slice(MatterEngine e, LabWorld w, Solid s, Solid.Pose p, double x0, double y0, double x1, double y1, double thick) {
        int ax = e.ax * MatterEngine.PAD, ay = e.ay * MatterEngine.PAD, az = e.az * MatterEngine.PAD, px = 24, nx = (int) ((x1 - x0) * px), ny = (int) ((y1 - y0) * px);
        java.nio.FloatBuffer v = org.lwjgl.system.MemoryUtil.memAllocFloat(ax * ay * az * 4); org.lwjgl.opengl.GL11C.glBindTexture(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, e.m);
        org.lwjgl.opengl.GL11C.glGetTexImage(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, 0, org.lwjgl.opengl.GL11C.GL_RGBA, org.lwjgl.opengl.GL11C.GL_FLOAT, v); java.awt.image.BufferedImage i = new java.awt.image.BufferedImage(nx, ny, java.awt.image.BufferedImage.TYPE_INT_RGB);
        Quaterniond back = s == null ? null : new Quaterniond(p.turn).conjugate();
        for (int k = 0; k < nx * ny; k++) {
            double x = x0 + (k % nx + .5) / px, y = y1 - (k / nx + .5) / px, z = .25, d = 0;
            for (int l = 0; l < MatterGrid.LEVELS; l++) {
                double h = MatterGrid.ACROSS[l], u = MatterGrid.UP[l]; int cx = (int) Math.floor(x / h), cy = (int) Math.floor(y / u), cz = (int) Math.floor(z / h); Brick b = e.grid.get(l, cx >> 4, cy >> 4, cz >> 4); if (b == null) continue;
                int at = 4 * (b.slot % e.ax * 18 + 1 + (cx & 15) + ax * (b.slot / e.ax % e.ay * 18 + 1 + (cy & 15) + ay * (b.slot / (e.ax * e.ay) * 18 + 1 + (cz & 15)))); d = v.get(at) + v.get(at + 1) + v.get(at + 2); break;
            }
            int g = (int) (255 * Math.exp(-1.5 * d / thick)), c = g << 16 | g << 8 | g; boolean solid = w.full((int) Math.floor(x), (int) Math.floor(y), 0);
            if (s != null) { org.joml.Vector3d q = back.transform(new org.joml.Vector3d(x - p.x, y - p.y, z - p.z)); for (Solid.Box b : s.boxes()) solid |= Math.abs(q.x - b.x()) < b.halfX() && Math.abs(q.y - b.y()) < b.halfY() && Math.abs(q.z - b.z()) < b.halfZ(); }
            i.setRGB(k % nx, k / nx, solid ? 0xB07A48 : c);
        }
        org.lwjgl.system.MemoryUtil.memFree(v); return i;
    }

    private static void sheet(List<java.awt.image.BufferedImage> all, int across, File to) throws Exception {
        int w = all.get(0).getWidth() + 8, h = all.get(0).getHeight() + 8; java.awt.image.BufferedImage s = new java.awt.image.BufferedImage(w * across, h * ((all.size() + across - 1) / across), java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < all.size(); i++) s.getGraphics().drawImage(all.get(i), i % across * w, i / across * h, null);
        javax.imageio.ImageIO.write(s, "png", to);
    }
}
