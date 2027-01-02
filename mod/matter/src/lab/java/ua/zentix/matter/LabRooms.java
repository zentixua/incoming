package ua.zentix.matter;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Shape;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Blocks that shut air in and blocks that change under it, with the engine's own types alone. {@code ground}: an even wind over open ground is the same in the lowest
 * cells of every new brick. {@code house}: hot gas is made in a shut house in the first
 * hundredths of a second; its walls stand for a second, then break block by block, and rubble fills cells full of smoke. {@code crater}: gas is made on open ground
 * while a hole of a few blocks opens under it, which the coarse cells hardly see. {@code falls}: big pieces of houses come down through their own dust across the edges of the levels. {@code apart}, only by name, for it takes nine minutes: an old cloud 3 km away and ten blasts along a row of houses that break, in 192 bricks.
 */
final class LabRooms {
    private LabRooms() {}

    private static double f(Map<String, String> set, String k, double or) { return set.containsKey(k) ? Double.parseDouble(set.get(k)) : or; }

    static void run(File out, Map<String, String> set) throws Exception {
        List<String> only = set.containsKey("only") ? List.of(set.get("only").split(",")) : List.of("ground", "house", "crater", "falls"); boolean bad = false;
        if (only.contains("ground")) bad |= ground(out, set);
        if (only.contains("house")) bad |= house(out, set);
        if (only.contains("crater")) bad |= crater(out, set);
        if (only.contains("apart")) bad |= apart(out, set);
        if (only.contains("born")) bad |= born(out, set);
        if (only.contains("thin")) bad |= thin(out, set);
        if (only.contains("street")) bad |= street(out, set);
        if (only.contains("falls")) bad |= falls(out, set);
        if (only.contains("far")) { bad |= far(out, set, false); bad |= far(out, set, true); }
        if (bad) System.exit(1);
    }

    /**
     * New bricks take the wind of their parents, whose shut faces under the ground hold none: mixed in, they took more than half of it. And where the ground cuts the
     * tallest cells above their middle ({@code at} 65: a flat world's), all bricks were born in half the wind. Either shear rolled a rising ball over.
     * Cells on the ground have the mean of the wind's profile over the part of them above it.
     */
    private static boolean ground(File out, Map<String, String> set) throws Exception {
        boolean fails = false; float wind = (float) f(set, "wind", 6);
        for (int at : set.containsKey("at") ? new int[]{(int) f(set, "at", 0)} : new int[]{0, 65}) {
            LabWorld w = new LabWorld(-64, -64, 128, 128, at - 16, at + 32); w.hills = (x, z) -> at; MatterLab lab = new MatterLab(w, (int) f(set, "bricks", 200), out); MatterEngine e = lab.engine;
            e.vast = true; e.law.ground = at; e.law.windX = wind; e.law.angle = (float) f(set, "angle", .06); e.eye(-10, at + 5, -40); lab.upload(); double most = 0; for (double[] a : e.gusts.a) java.util.Arrays.fill(a, 0); long t0 = System.nanoTime();
            for (int k = 0; k < 10; k++) {
                e.step(.1f, k > 0 ? List.of() : List.of(new Release(6, at + 3, 6, Shape.ball(0, 0, 0, 12), new Amounts(100, 100, 0, 0, 0, 0, 0, 0, 0, 0, 0), wind, 0, Dust.GREY, false)));
                double off = low(e, at, wind); most = Math.max(most, off);
                if (set.containsKey("log")) System.out.printf(Locale.ROOT, "ground %d t %.1f bricks %s: the lowest cells %.3f off%n", at, e.time(), java.util.Arrays.toString(e.bricksByLevel()), off);
            }
            boolean bad = !(most > 0 && most < .02); fails |= bad;
            System.out.printf(Locale.ROOT, "ground at %d: %s; the lowest cells are at most %.3f of their wind off, %.0f s%n", at, bad ? "FAILS" : "holds", most, (System.nanoTime() - t0) / 1e9); e.close();
        }
        return fails;
    }

    /** How far the cells on the ground are from the wind's mean over their part above it, the worst brick without children, a share of that wind. */
    private static double low(MatterEngine e, int at, double wind) {
        int pad = MatterEngine.PAD, ax = e.ax, ay = e.ay; java.nio.FloatBuffer v = org.lwjgl.system.MemoryUtil.memAllocFloat(ax * pad * ay * pad * e.az * pad * 4); double most = 0;
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, e.u); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, v);
        for (Brick b : e.grid.at) {
            if (b == null || !java.util.Arrays.stream(b.child).allMatch(java.util.Objects::isNull)) continue; int y = (int) Math.floor(at / MatterGrid.UP[b.level]) - 16 * b.y; if (y < 0 || y > 15) continue; double up = (y + 1 + 16 * b.y) * MatterGrid.UP[b.level] - at, sum = 0;
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) { sum += v.get(4 * (b.slot % ax * pad + 1 + x + ax * pad * (b.slot / ax % ay * pad + 1 + y + ay * pad * (b.slot / (ax * ay) * pad + 1 + z)))); }
            double off = Math.abs(sum / 256 / (wind * ua.zentix.matter.source.WindProfile.mean(0, up, 0)) - 1); most = Double.isFinite(off) ? Math.max(most, off) : 1e9;
        }
        org.lwjgl.system.MemoryUtil.memFree(v); return most;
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
            e.step(.05f, q == null ? List.of() : List.of(q)); double[] h = LabReads.held(e, null); double held = h[0] + h[1] + h[2]; heat = Math.max(heat, h[3]);
            speed = Math.max(speed, e.topSpeed); if (t > .5) late = Math.max(late, e.topSpeed); div = Math.max(div, e.worstDivergence); most = Math.max(most, held); broken += e.broken;
            if (set.containsKey("log")) System.out.printf(Locale.ROOT, "%s t %.3f steps %d speed %.1f div %.2f held %.2f of %.2f heat %.0f broken %d bricks %d %s%s%n", LabFastest.pressure(e, new double[]{0.25, 3.25, 0.25}, new double[]{2.25, 1.25, 2.25}, new double[]{-6.25, 1.25, 0.25}), e.time(), e.steps, e.topSpeed, e.worstDivergence, held, given, h[3], e.broken, e.bricksInUse(), java.util.Arrays.toString(e.bricksByLevel()), set.containsKey("where") ? LabFastest.of(e, 3) : "");
        }
        double[] h = LabReads.held(e, null); double held = h[0] + h[1] + h[2]; boolean fails = late > 40 || most > 1.01 * given || broken > 0 || lost(h, floats);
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
            e.step(dt, q == null ? List.of() : List.of(q)); double[] h = LabReads.held(e, null); double held = h[0] + h[1] + h[2];
            speed = Math.max(speed, e.topSpeed); if (k > 1) late = Math.max(late, e.topSpeed); div = Math.max(div, e.worstDivergence); most = Math.max(most, held); broken += e.broken;
            if (set.containsKey("log")) System.out.printf(Locale.ROOT, "t %.3f steps %d speed %.1f div %.2f held %.2f of %.2f broken %d bricks %d %s%s%n", e.time(), e.steps, e.topSpeed, e.worstDivergence, held, given, e.broken, e.bricksInUse(), java.util.Arrays.toString(e.bricksByLevel()), set.containsKey("where") ? LabFastest.of(e, 3) : "");
        }
        double[] h = LabReads.held(e, null); double held = h[0] + h[1] + h[2]; boolean fails = late > 60 || div > 60 || most > 1.01 * given || broken > 0 || lost(h, floats);
        System.out.printf(Locale.ROOT, "crater: %s; air at most %.0f m/s, with the hole %.0f, divergence %.1f 1/s, held at most %.1f, at last %.1f (soot %.1f fine %.1f coarse %.1f) of %.1f m² (%+.2f %%), broken %d, %.0f s%n", fails ? "FAILS" : "holds", speed, late, div, most, held, h[0], h[1], h[2], given, 100 * (held / given - 1), broken, (System.nanoTime() - t0) / 1e9);
        e.close(); return fails;
    }

    /** An old cloud {@code away} metres off holds bricks of its own; then a row of blasts at the eye breaks a row of houses, with fewer bricks than all of that asks for. */
    private static boolean apart(File out, Map<String, String> set) throws Exception {
        LabWorld w = new LabWorld(-64, -64, 128, 128, -8, 32); int houses = 5; for (int i = 0; i < houses; i++) { int x = -44 + 20 * i; w.box(x - 4, 0, -4, x + 5, 6, 5, 2); w.box(x - 3, 0, -3, x + 4, 5, 4, 0); }
        MatterLab lab = new MatterLab(w, (int) f(set, "bricks", 192), out); MatterEngine e = lab.engine; e.law.angle = (float) f(set, "angle", .011); double kg = f(set, "kg", 12), away = f(set, "away", -3072), old = f(set, "old", 1);
        Emitter blast = Emitter.steady(Amounts.heat(kg * 1.31e6).plus(Amounts.gas(kg * .7)).plus(Amounts.matter(kg * 57, 100, 40, 0)).plus(Amounts.outward(kg * 163)), 0, .1, Shape.ball(0, .7, 0, 1.5), Dust.GREY, .9, 3);
        double given = 0, floats = 0, speed = 0, div = 0, most = 0, late = 0; long broken = 0, t0 = System.nanoTime(); Random r = new Random(5); int gap = (int) f(set, "gap", 5), blasts = (int) f(set, "blasts", 10); lab.upload();
        for (int k = 0; k * .05 < f(set, "end", 5); k++) {
            double t = k * .05; boolean here = t >= old; e.eye((float) (here ? 0 : away) - 20, 4, -40); List<Release> now = new ArrayList<>(); int first = (int) Math.ceil(old / .05);
            for (int i = 0; i < 4; i++) { Release q = Release.of(blast, away + 30 * i, 0, 0, t, t + .05); if (q != null) now.add(q); }
            for (int i = 0; i < blasts; i++) {
                double from = (first + i * gap) * .05, age = t - from; int x = -44 + 20 * (i % houses), z = i < houses ? 0 : -7; if (age < -1e-6) continue;
                Release q = Release.of(blast, x, 0, z, age, age + .05); if (q != null) now.add(q);
                if (k == first + i * gap + 1) { w.box(x, -2, z, x + 2, 0, z + 1, 0); w.box(x - 4, 0, -4, x + 5, 4, -3, 0); w.changed(1); lab.upload(); }
                if (k == first + i * gap + 8) { for (int n = 0; n < 40; n++) { int a = x - 5 + r.nextInt(11), b = r.nextInt(6), c = -5 + r.nextInt(11); w.box(a, b, c, a + 1, b + 1, c + 1, n % 2 == 0 ? 0 : 2); } w.changed(1); lab.upload(); }
            }
            for (Release q : now) { given += q.amounts().soot() + q.amounts().fine() + q.amounts().coarse(); floats += q.amounts().soot() + q.amounts().fine(); }
            e.step(.05f, now); double[] h = LabReads.held(e, null); double held = h[0] + h[1] + h[2];
            speed = Math.max(speed, e.topSpeed); if (k > first + blasts * gap + 10) late = Math.max(late, e.topSpeed); div = Math.max(div, e.worstDivergence); most = Math.max(most, (h[0] + h[1]) / Math.max(floats, 1)); broken += e.broken;
            if (set.containsKey("log")) System.out.printf(Locale.ROOT, "t %.2f speed %.1f div %.2f soot %.0f fine %.0f of %.0f coarse %.0f read %.0f tight %.1f refused %d broken %d %s%s%n", e.time(), e.topSpeed, e.worstDivergence, h[0], h[1], floats, h[2], e.totals[0] + e.totals[1] + e.totals[2], e.tight(), e.grid.refused, e.broken, java.util.Arrays.toString(e.bricksByLevel()), set.containsKey("where") ? LabFastest.of(e, 2) : "");
        }
        double[] h = LabReads.held(e, null); boolean fails = late > 60 || most > 1.01 || broken > 0 || lost(h, floats);
        System.out.printf(Locale.ROOT, "apart: %s; air at most %.0f m/s, half a second after the last blast %.0f, divergence %.1f 1/s, soot and fine dust held at most %.3f of what was given, at last %.3f, broken %d, %.0f s%n", fails ? "FAILS" : "holds", speed, late, div, most, (h[0] + h[1]) / floats, broken, (System.nanoTime() - t0) / 1e9);
        e.close(); return fails;
    }

    /** Smoke and dust hang among houses while the eye goes away and comes back, so bricks are made and given up all the time; their blocks are known {@code late} steps after they are asked for. */
    private static boolean born(File out, Map<String, String> set) throws Exception {
        LabWorld w = new LabWorld(-64, -64, 128, 128, -8, 32); w.late = (int) f(set, "late", 2);
        for (int i = 0; i < 9; i++) { int x = -26 + 18 * (i % 3), z = -26 + 18 * (i / 3); w.box(x, 0, z, x + 11, 7, z + 10, 2); w.box(x + 1, 0, z + 1, x + 10, 6, z + 9, 0); w.box(x + 4, 0, z, x + 6, 2, z + 1, 0); w.box(x + 3, -3, z - 4, x + 7, 0, z - 2, 0); }
        MatterLab lab = new MatterLab(w, (int) f(set, "bricks", 160), out); MatterEngine e = lab.engine; e.law.windX = (float) f(set, "windx", 1); e.law.windZ = .5f; e.law.angle = (float) f(set, "angle", .03); lab.upload(); Balance balance = new Balance(e); long t0 = System.nanoTime();
        for (int k = 0; e.time() < f(set, "end", 4); k++) {
            e.eye(-10, 5, -40); e.law.angle = (float) (k / (int) f(set, "beat", 25) % 2 == 0 ? .03 : .12);
            e.step(.1f, k > 0 ? List.of() : List.of(new Release(6, 5, 6, Shape.ball(0, 0, 0, 16), new Amounts(1000, 1000, 200, 0, 0, 0, 0, 0, 0, 0, 0), 0, 7, Dust.GREY, false)));
            if (k % (int) f(set, "tell", 10) == 9) balance.print(String.format(Locale.ROOT, "t %.2f (%.0f s) bricks %s tight %.1f", e.time(), (System.nanoTime() - t0) / 1e9, java.util.Arrays.toString(e.bricksByLevel()), e.tight()), (int) f(set, "most", 8));
        }
        double[] h = LabReads.held(e); boolean fails = Math.abs(h[0] - 1000) > 10 || Math.abs(h[1] - 1000) > 10;
        System.out.printf(Locale.ROOT, "born: %s; soot %.1f, fine dust %.1f of 1000 m2, %.0f s%n", fails ? "FAILS" : "holds", h[0], h[1], (System.nanoTime() - t0) / 1e9);
        balance.close(); e.close(); return fails;
    }

    /** Old smoke in the coarsest cells, millionths of a square metre in a cubic one: what is read of it against the sum of the cells themselves. */
    private static boolean thin(File out, Map<String, String> set) throws Exception {
        double least = 9, most = 0;
        for (double[] of : new double[][] {{f(set, "soot", 20000), f(set, "size", 600)}, {1000, 400}}) {
            MatterLab lab = new MatterLab(new LabWorld(-64, -64, 128, 128, -8, 32), (int) f(set, "bricks", 160), out); MatterEngine e = lab.engine; e.law.windX = 3.4f; e.law.windZ = -3; e.law.angle = .5f; e.eye(0, 10, 0); lab.upload();
            for (int k = 0; e.time() < f(set, "end", 2); k++) {
                e.step(.1f, k > 0 ? List.of() : List.of(new Release(6, (float) of[1] / 2, 6, Shape.ball(0, 0, 0, (float) of[1]), new Amounts(of[0], of[0], 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, 7, Dust.GREY, false)));
                if (k % 10 != 9) continue;
                double[] h = LabReads.held(e); double read = e.totals[0] / h[0]; least = Math.min(least, read); most = Math.max(most, read);
                System.out.printf(Locale.ROOT, "thin t %.1f bricks %s: soot %.0f of %.0f, read %.0f%n", e.time(), java.util.Arrays.toString(e.bricksByLevel()), h[0], of[0], e.totals[0]);
            }
            e.close();
        }
        boolean fails = !(least > .99 && most < 1.01);
        System.out.printf(Locale.ROOT, "thin: %s; soot read %.3f to %.3f of what the cells hold%n", fails ? "FAILS" : "holds", least, most);
        return fails;
    }

    /** A tower of nine storeys and four houses; charges against them, walls that break, then only fires that smoke before them, in too few bricks. What every pass makes and loses. */
    private static boolean street(File out, Map<String, String> set) throws Exception {
        LabWorld w = new LabWorld(-64, -64, 128, 128, -8, 40); w.late = (int) f(set, "late", 2); w.box(-16, 0, 6, 17, 36, 19, 2); for (int y = 0; y < 9; y++) for (int x = 0; x < 4; x++) w.box(-15 + 8 * x, 4 * y, 7, -8 + 8 * x, 4 * y + 3, 18, 0);
        for (int y = 0; y < 9; y++) for (int x = 0; x < 8; x++) w.box(-14 + 4 * x, 4 * y + 1, 6, -12 + 4 * x, 4 * y + 3, 7, 0);
        for (int i = 0; i < 4; i++) { int x = -30 + 16 * i; w.box(x, 0, -18, x + 11, 7, -8, 2); w.box(x + 1, 0, -17, x + 10, 6, -9, 0); w.box(x + 4, 0, -18, x + 6, 2, -17, 0); }
        MatterLab lab = new MatterLab(w, (int) f(set, "bricks", 192), out); MatterEngine e = lab.engine; e.law.windX = (float) f(set, "windx", 3.4); e.law.windZ = (float) f(set, "windz", -3); e.law.angle = (float) f(set, "angle", .02); e.eye(-52, 16, -60); lab.upload();
        double kg = f(set, "kg", 25), told = 0, given = 0, floats = 0; int charges = (int) f(set, "charges", 16), gap = (int) f(set, "gap", 5); Random r = new Random((long) f(set, "seed", 7)); long t0 = System.nanoTime(); Balance balance = new Balance(e);
        Emitter blast = Emitter.steady(Amounts.heat(kg * 1.31e6).plus(Amounts.gas(kg * .7)).plus(Amounts.matter(kg * 57, kg * 60, kg * 40, 0)).plus(Amounts.outward(kg * 163)), 0, .1, Shape.ball(0, 0, 0, 1.5), Dust.GREY, .9, 3);
        Emitter fire = Emitter.steady(Amounts.heat(6e6).plus(Amounts.matter(3000, 600, 0, 0)), .2, 60, Shape.ball(0, 1, 0, 1.5), Dust.GREY, .5, 1);
        for (int k = 0; e.time() < f(set, "end", 20); k++) {
            double t = e.time(); float dt = k < charges * gap + 20 ? .05f : .1f; List<Release> now = new ArrayList<>(); boolean broke = false;
            for (int i = 0; i < charges; i++) {
                double age = t - i * gap * .05; if (age < -1e-3) continue; boolean tower = i % 2 == 0; int x = tower ? -14 + i * 29 / charges : -26 + i / 2 % 4 * 16, y = tower ? 2 + i * 4 % 28 : 1, z = tower ? 5 : -19;
                Release q = Release.of(blast, x + .5, y + .5, z, Math.max(age, 0), age + dt); if (q != null) now.add(q);
                if (i % 4 < 2) { q = Release.of(fire, x + .5, tower ? 0 : 1, z, Math.max(age, 0), age + dt); if (q != null) now.add(q); }
                if (k == i * gap + 1) { w.box(x - 2, y - 1, z, x + 3, y + 3, z + 4, 0); broke = true; }
                if (k == i * gap + 6) { for (int n = 0; n < 60; n++) { int a = x - 7 + r.nextInt(15), b = r.nextInt(tower ? 34 : 7), c = z - 4 + r.nextInt(12); w.box(a, b, c, a + 1, b + 1, c + 1, 0); w.box(a, 0, c - 6, a + 1, 1, c - 5, 2); } broke = true; }
            }
            if (broke) { w.changed(1); lab.upload(); }
            for (Release q : now) { given += q.amounts().soot(); floats += q.amounts().fine(); }
            e.step(dt, now);
            if (e.time() >= told + f(set, "tell", 2) - 1e-3) { told = e.time(); balance.print(String.format(Locale.ROOT, "t %.2f (%.0f s) given %.0f/%.0f speed %.0f div %.1f bricks %s tight %.1f", told, (System.nanoTime() - t0) / 1e9, given, floats, e.topSpeed, e.worstDivergence, java.util.Arrays.toString(e.bricksByLevel()), e.tight()), (int) f(set, "most", 8)); }
        }
        double held = LabReads.held(e)[0]; boolean fails = held > 1.001 * given || e.broken > 0;
        System.out.printf(Locale.ROOT, "street: %s; soot held %.0f of %.0f m2, broken %d%n", fails ? "FAILS" : "holds", held, given, e.broken); balance.close(); e.close(); return fails;
    }

    /**
     * Houses fall one after another, each with its dust and the air it drives out, big pieces of them come down through it ({@code bodies=0}: none), and steps of
     * {@code step} s come among those of half of it, as when a card falls behind. In so few bricks the pieces lie across the edges of the levels. Fine dust held against given at every step; {@code balance=1}: what each pass makes and loses.
     */
    private static boolean falls(File out, Map<String, String> set) throws Exception {
        LabWorld w = new LabWorld(-64, -64, 128, 128, -8, 40); w.late = (int) f(set, "late", 1); Random r = new Random((long) f(set, "seed", 7)); int many = (int) f(set, "many", 9);
        for (int i = 0; i < 9; i++) { int x = -36 + 24 * (i % 3), z = -36 + 24 * (i / 3); w.box(x, 0, z, x + 16, 16, z + 14, 2); for (int y = 0; y < 4; y++) for (int a = 0; a < 2; a++) w.box(x + 1 + 8 * a, 4 * y, z + 1, x + 7 + 8 * a, 4 * y + 3, z + 13, 0); w.box(x + 3, 0, z, x + 5, 3, z + 1, 0); }
        MatterLab lab = new MatterLab(w, (int) f(set, "bricks", 110), out); MatterEngine e = lab.engine; e.law.windX = 3.4f; e.law.windZ = -2; e.law.angle = (float) f(set, "angle", .02); e.eye(-60, 12, -60); lab.upload(); long t0 = System.nanoTime();
        double given = 0, most = 0, least = 0, volume = f(set, "volume", 600), radius = Math.cbrt(3 * volume / (4 * Math.PI)), fall = f(set, "fall", 8), s_ = Math.sqrt(2 * fall / 9.81), push = Math.PI * radius * radius * fall * .5 * 9.81 * s_, fine = f(set, "fine", 60) * volume, told = 0;
        Emitter dust = Emitter.of(Amounts.matter(0, fine, fine * .4, 0).plus(Amounts.outward(push)), .3 * s_, 1.8 * s_, 8, new Emitter.Course() {
            @Override public double share(double q) { return q * q * (3 - 2 * q); }
            @Override public ua.zentix.matter.source.Shape shape(double q) { return Shape.ring(0, 0, radius * (1 + .5 * q), Math.max(.5, .3 * fall)); }
        }, Dust.GREY, .8, 5);
        Balance balance = set.containsKey("balance") ? new Balance(e) : null; double[] from = new double[many]; for (int i = 0; i < many; i++) from[i] = i * f(set, "gap", .15); int[] floor = new int[many]; java.util.Arrays.fill(floor, 16);
        Solid[] solids = new Solid[54]; for (int i = 0; i < 54; i++) solids[i] = i % 6 == 0 ? Solid.box(4, 2.5, 4) : i % 6 < 3 ? Solid.box(4, .5, 3) : Solid.box(2.5, 1.5, 2.5);
        for (int k = 0; e.time() < f(set, "end", 2.5); k++) {
            double t = e.time(); float step = (float) f(set, "step", .1), dt = set.containsKey("even") || k % (int) f(set, "every", 3) != 0 ? step / 2 : step; List<Release> now = new ArrayList<>(); boolean broke = false;
            for (int i = 0; i < many; i++) {
                int h = i % 9, x = -36 + 24 * (h % 3), z = -36 + 24 * (h / 3); double age = t - from[i]; Release q = Release.of(dust, x + 4 + i / 9 * 3, 1, z + 7, age, age + dt); if (q != null) now.add(q);
                int top = (int) Math.max(3, 16 - 4.9 * Math.max(age, 0) * Math.max(age, 0)); if (top < floor[i]) { w.box(x, top, z, x + 16, floor[i], z + 14, 0); floor[i] = top; for (int n = 0; n < 60; n++) { int a = x - 2 + r.nextInt(20), b = r.nextInt(4), c = z - 2 + r.nextInt(18); w.box(a, b, c, a + 1, b + 1, c + 1, n % 2 == 0 ? 2 : 0); } broke = true; }
            }
            if (broke) { w.changed(1); lab.upload(); }
            if (f(set, "bodies", 1) > 0) {
                // walls and floors that tip out and come down, some in one piece as big as a storey
                List<Bodies.Held> held = new ArrayList<>(); for (int i = 0; i < Math.min(many, 9); i++) for (int n = 0; n < 6; n++) {
                    double age = t + dt - from[i] - n * .15; if (age < 0) continue; int x = -36 + 24 * (i % 3), z = -36 + 24 * (i / 3); double tall = 4 + 2 * n, down = Math.min(4.9 * age * age, tall - 1); boolean lies = down >= tall - 1;
                    Solid.Pose p = new Solid.Pose(); p.x = x + 3 + 5 * (n % 3); p.z = z + 3 + 8 * (n / 3) + (lies ? 0 : 1.5 * age); p.y = tall - down + 1; p.vy = lies ? 0 : -9.8 * age; p.vz = lies ? 0 : 1.5; p.when = t + dt; p.turn.rotateX(Math.min(age, 1.2) * .5); p.wx = lies || age > 1.2 ? 0 : .5; if (age < 6) held.add(new Bodies.Held(solids[i * 6 + n], p));
                }
                e.solids(held);
            }
            for (Release q : now) given += q.amounts().fine();
            e.step(dt, now); e.listen(0); double off = given == 0 ? 0 : (LabReads.held(e)[1] + e.settled[1] + e.dispersed(1)) / given - 1; most = Math.max(most, off); least = Math.min(least, off);
            if (k % 10 == 9) System.out.printf(Locale.ROOT, "falls t %.2f (%.0f s) dt %.3f bricks %s speed %.0f div %.1f: fine dust %.0f of %.0f, %+.2f %%%n", e.time(), (System.nanoTime() - t0) / 1e9, dt, java.util.Arrays.toString(e.bricksByLevel()), e.topSpeed, e.worstDivergence, given * (1 + off), given, 100 * off);
            if (balance != null) { for (Release q : now) told += q.amounts().fine(); if (k % 5 == 4) { balance.print(String.format(Locale.ROOT, "step %d given %.0f", k, told), 6); told = 0; } }
        }
        double[] is = LabReads.held(e); double y = is[10] / Math.max(is[0] + is[1], 1e-9), high = Math.sqrt(Math.max(is[14] / Math.max(is[0] + is[1], 1e-9) - y * y, 0)), wide = Math.sqrt(is[13] / Math.max(is[0] + is[1], 1e-9)); System.out.printf(Locale.ROOT, "falls: the middle of the dust %.2f m high, spread up %.2f, across %.1f m%n", y, high, wide);
        boolean fails = most > 5e-4 || least < -5e-4 || e.broken > 0; System.out.printf(Locale.ROOT, "falls: %s; fine dust held %+.3f to %+.3f %% off what was given, %.0f s%n", fails ? "FAILS" : "holds", 100 * least, 100 * most, (System.nanoTime() - t0) / 1e9);
        if (balance != null) balance.close(); e.close(); return fails;
    }

    /**
     * Houses on uneven ground, old smoke that lies over them, some in their rooms, and a fire by the eye, which goes 3 km away, half way back and home, so the fine levels are dropped and made again; {@code guess}: meanwhile the place is not loaded and new bricks take flat ground of that height for it. Their blocks are known {@code late} steps after
     * they are asked for ({@code shut}: smoke only in rooms without a door, and no fire, so that no coarse brick knows of it): a parent and the brick made of it may say otherwise how much air there is. Held against given at every step.
     */
    private static boolean far(File out, Map<String, String> set, boolean shut) throws Exception {
        LabWorld w = new LabWorld(-128, -128, 256, 256, -8, 40); w.late = shut ? 0 : (int) f(set, "late", 3); Random r = new Random((long) f(set, "seed", 5));
        for (int z = -128; z < 128; z += 4) for (int x = -128; x < 128; x += 4) w.box(x, 0, z, x + 4, (int) (3 + 3 * Math.sin(x * .05) * Math.cos(z * .07) + r.nextInt(2)), z + 4, 1);
        for (int i = 0; i < 9; i++) { int x = -40 + 30 * (i % 3), z = -40 + 30 * (i / 3), y = (int) w.height(x + 5, z + 5); w.box(x, 0, z, x + 11, y + 7, z + 10, 2); w.box(x + 1, y, z + 1, x + 10, y + 6, z + 9, 0); if (!shut) w.box(x + 4, y, z, x + 6, y + 2, z + 1, 0); }
        MatterLab lab = new MatterLab(w, (int) f(set, "bricks", 128), out); MatterEngine e = lab.engine; e.law.windX = 3.4f; e.law.windZ = -2; e.law.angle = (float) f(set, "angle", .02); lab.upload(); long t0 = System.nanoTime();
        double given = 0, floats = 0, most = 0, worst = 0, before = 0; Balance balance = set.containsKey("balance") ? new Balance(e) : null; int[] ends = {(int) f(set, "near", 8), (int) f(set, "away", 9), (int) f(set, "half", 5), (int) f(set, "back", 5)}; for (int i = 1; i < 4; i++) ends[i] += ends[i - 1]; float[] eyes = {-30, -3000, -(float) f(set, "eye", 400), -30}; String[] where = {"near", "away", "half way", "back"};
        Emitter fire = Emitter.steady(Amounts.heat(6e6).plus(Amounts.matter(3000, 600, 0, 0)), 0, 60, Shape.ball(0, 1, 0, 1.5), Dust.GREY, .5, 1);
        // dust the wave of a blast lifts, m2 from each m2
        if (!shut) e.wave(new ua.zentix.matter.source.Front(new double[]{1, 60}, new double[]{0, .3}, new double[]{.1, .1}, new double[]{6, 6}, List.of(Dust.EARTH), new double[][]{{f(set, "lift", .3), f(set, "lift", .3)}}, new double[][]{{0, 0}}, new double[][]{{0, 0}}, new double[2], 1), 0, 0, 0, 5);
        for (int k = 0, at = 0; k < ends[3]; k++) {
            if (k == ends[0] && set.containsKey("guess")) w.leave((int) f(set, "guess", 0)); if (k == ends[2]) w.arrive(); while (k >= ends[at]) at++;
            e.eye(eyes[at], 20, -30); List<Release> now = new ArrayList<>(); double t = e.time(); float dt = .1f; if (k == 0 && !shut) now.add(new Release(0, 8, 0, Shape.ball(0, 0, 0, 40), new Amounts(20000, 20000, 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, 7, Dust.GREY, false));
            if (k == w.late + 2) for (int i = 0; i < 9; i++) { float x = -34.5f + 30 * (i % 3), z = -35 + 30 * (i / 3); now.add(new Release(x, w.height(x, z) - 4, z, Shape.ball(0, 0, 0, 1.5), new Amounts(300, 300, 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, 8 + i, Dust.GREY, false)); } if (!shut) now.add(Release.of(fire, eyes[at] + 40, 8, 8, t, t + dt));
            for (Release q : now) { given += q.amounts().soot(); floats += q.amounts().fine(); }
            e.step(dt, now); double[] h = LabReads.held(e); double dust = k < ends[0] - 1 ? h[1] : floats + e.raised, off = given == 0 ? 0 : Math.max(h[0] / given, h[1] / dust) - 1, low = given == 0 ? 0 : Math.min(h[0] / given, h[1] / dust) - 1; most = Math.max(most, off); worst = Math.min(worst, low);
            if (Math.abs(h[0] / given - 1 - before) > .001 || k + 1 == ends[at]) System.out.printf(Locale.ROOT, "far step %d t %.2f (%.0f s) eye %s bricks %s: soot %.0f of %.0f, fine dust %.0f of %.0f, %.0f of it raised%n", k, e.time(), (System.nanoTime() - t0) / 1e9, where[at], java.util.Arrays.toString(e.bricksByLevel()), h[0], given, h[1], dust, e.raised);
            if (balance != null) { if (Math.abs(h[0] / given - 1 - before) > .001) balance.print("step " + k, 6); else { balance.passes.clear(); balance.places.clear(); } } before = h[0] / given - 1;
        }
        boolean fails = most > .01 || worst < -.01; System.out.printf(Locale.ROOT, "far%s: %s; soot and fine dust held %+.2f to %+.2f %% off what was given, %.0f s%n", shut ? ", shut rooms" : "", fails ? "FAILS" : "holds", 100 * worst, 100 * most, (System.nanoTime() - t0) / 1e9);
        if (balance != null) balance.close(); e.close(); return fails;
    }

    /** Soot and fine dust, m², stay in the air; coarse dust lies down on the floor meanwhile. */
    private static boolean lost(double[] held, double floats) { return Math.abs(held[0] + held[1] - floats) > .01 * floats; }
}
