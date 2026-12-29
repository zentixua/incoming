package ua.zentix.matter;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.channels.Channels;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the engine costs the card and whether a change of its shaders kept the solution, from saved states: before and after start at
 * the same bricks. {@code state=a.state view=near}: the picture's time by pass over {@code frames=60}, then the step's over
 * {@code steps=20} after {@code warm=0} that are not counted (a program's first run is its compiling), with the settings of the run that saved the state for what its strikes still give. {@code keep=dir} writes the solution
 * after the first and the last step and the picture; {@code against=dir} says how far this one is from those. {@code play=2}: as many
 * seconds of the game's frames ({@code fps=60}) from the state, each with its share of a step: what a frame costs, its worst ones too.
 */
final class LabBench {
    private LabBench() {}

    static String line(String head, Map<String, Double> ms, double n) {
        StringBuilder b = new StringBuilder(head); double all = 0; for (double v : ms.values()) all += v / n;
        b.append(String.format(Locale.ROOT, " %.2f =", all)); ms.forEach((k, v) -> b.append(String.format(Locale.ROOT, " %s %.2f", k, v / n))); return b.toString();
    }

    /**
     * The march and the front volume with each set of switches of {@code march=now,BOUND,BOUND+HID_.1}, on one state that stands still, in turn and
     * twice over (a card's clock moves), and how far each picture is from the first one's. The time shown is the middle between two solutions; {@code alone=1}: one
     * alone, {@code since=} s after it. SAME: every ray sees the same solution; NOSHORT: no pair of phases that is renewed soon; NOFOLD: no shade of the detail on the way to the sun;
     * PLAIN: no detail.
     */
    private static void marches(MatterLab lab, String scene, String name, Map<String, String> set) throws Exception {
        MatterEngine e = lab.engine; String[] all = set.get("march").split(","); int frames = (int) LabScenes.f(set, "frames", 40); float past = LabScenes.f(set, "since", .02f);        // the game draws between two solutions
        e.picture.shine(lab.light.to()[0], lab.light.to()[1], lab.light.to()[2], List.of()); lab.relight = false; e.picture.since(past);
        // the game shows a moment between two solutions: half the rays see one, half the other
        if (!set.containsKey("alone")) { e.step(.05f, List.of()); e.picture.shine(lab.light.to()[0], lab.light.to()[1], lab.light.to()[2], List.of()); e.picture.at(e.picture.to() - .025); }
        for (String v : set.getOrDefault("view", "near").split(",")) {
            float[] c = LabScenes.camera(scene, v, 0); double[][] ms = new double[all.length][4], apart = new double[all.length][]; java.awt.image.BufferedImage first = null; e.eye(c[0], c[1], c[2]);
            for (int round = 0; round < 2; round++) for (int m = 0; m < all.length; m++) {
                e.picture.march(all[m].equals("now") ? new String[0] : all[m].split("\\+")); lab.screen().forget();
                for (int k = 0; k < 16; k++) lab.frame(c, k == 0 ? null : c, k, 0, false);
                MatterGl.watch.sum(); for (int k = 0; k < frames; k++) lab.frame(c, c, 16 + k, 0, false);
                Map<String, Double> t = MatterGl.watch.sum(); ms[m][2 * round] = t.get("march") / frames; ms[m][2 * round + 1] = t.get("front") / frames;
                if (round == 0) { var i = lab.frame(c, c, 16 + frames, 0, true); if (first == null) first = i; apart[m] = new double[]{LabScenes.apart(i, first)}; if (set.containsKey("save")) javax.imageio.ImageIO.write(i, "png", new File(lab.out, name + v + "-" + m + ".png")); }
            }
            for (int m = 0; m < all.length; m++) System.out.printf(Locale.ROOT, "MARCH %s%s %-40s march %.3f %.3f front %.3f %.3f ms, picture %.2f of 255 from the first%n", name, v, all[m], ms[m][0], ms[m][2], ms[m][1], ms[m][3], apart[m][0]);
        }
    }

    static void run(File out, Map<String, String> set) throws Exception {
        File file = new File(set.get("state")); LabState.Head h = LabState.head(file); LabWorld w = LabScenes.world(h.scene());
        MatterLab lab = new MatterLab(w, h.slots(), out); MatterEngine e = lab.engine; String name = file.getName().replace(".state", "") + "-";
        lab.width = (int) LabScenes.f(set, "width", 2560); lab.height = lab.width * 9 / 16; float dt = LabScenes.f(set, "dt", .05f);
        LabState.load(e, file); e.law.windX = LabScenes.f(set, "wind", 3); e.law.windZ = 1; e.law.angle = LabScenes.f(set, "angle", .011f); e.law.few = (int) LabScenes.f(set, "few", 0);
        LabStrikes strikes = new LabStrikes(set, w, false); strikes.begin(e);
        e.picture.sparse = (int) LabScenes.f(set, "sparse", e.picture.sparse);
        MatterGl.Watch watch = MatterGl.watch = new MatterGl.Watch();
        if (set.containsKey("march")) { marches(lab, h.scene(), name, set); return; }
        if (set.containsKey("play")) { play(lab, h.scene(), strikes, name, set); return; }
        for (String v : set.getOrDefault("view", "near").split(",")) {
            float[] c = LabScenes.camera(h.scene(), v, 0); e.eye(c[0], c[1], c[2]); int frames = (int) LabScenes.f(set, "frames", 60);
            String move = set.getOrDefault("move", "still"); lab.screen().forget();
            for (int k = 0; k < 20; k++) lab.frame(at(c, move, k - 20), k == 0 ? null : at(c, move, k - 21), k, 1 / 60f, false);
            watch.sum(); for (int k = 0; k < frames; k++) lab.frame(at(c, move, k), at(c, move, k - 1), 20 + k, 1 / 60f, false);
            System.out.println(line("picture " + name + v + " " + move + " bricks=" + e.bricksInUse() + " ms:", watch.sum(), frames));
            if (frames > 0) picture(lab, c, out, name + v, set);
        }
        if (set.containsKey("facts")) facts(e);
        if (set.containsKey("binary")) for (String p : set.get("binary").split(",")) {
            int id = MatterGl.program(p).id, len = org.lwjgl.opengl.GL20C.glGetProgrami(id, org.lwjgl.opengl.GL41C.GL_PROGRAM_BINARY_LENGTH); java.nio.ByteBuffer b = org.lwjgl.BufferUtils.createByteBuffer(len);
            org.lwjgl.opengl.GL41C.glGetProgramBinary(id, new int[1], new int[1], b); byte[] a = new byte[len]; b.get(0, a); java.nio.file.Files.write(new File(out, p + ".bin").toPath(), a);
        }
        int steps = (int) LabScenes.f(set, "steps", 20); List<Double> each = new ArrayList<>(); Map<String, Double> all = new java.util.TreeMap<>(); double cpu = 0; int parts = 0;
        for (int k = (int) LabScenes.f(set, "warm", 0); k > 0; k--) { e.step(dt, strikes.now(e, dt)); e.picture.shine(lab.light.to()[0], lab.light.to()[1], lab.light.to()[2], List.of()); GL11C.glFinish(); watch.sum(); }
        for (int k = 0; k < steps; k++) {
            GL11C.glFinish(); long t0 = System.nanoTime(); int was = e.steps;
            e.step(dt, strikes.now(e, dt)); cpu += (System.nanoTime() - t0) / 1e6; e.picture.shine(lab.light.to()[0], lab.light.to()[1], lab.light.to()[2], List.of()); parts += e.steps - was;
            Map<String, Double> ms = watch.sum(); each.add(ms.values().stream().mapToDouble(Double::doubleValue).sum()); ms.forEach((p, x) -> all.merge(p, x, Double::sum));
            if (k == 0 || k == steps - 1) solution(e, name + (k + 1), set);
        }
        if (steps == 0) return;
        List<Double> sorted = new ArrayList<>(each); Collections.sort(sorted);
        System.out.println(line("step " + name + " bricks=" + e.bricksInUse() + java.util.Arrays.toString(e.bricksByLevel()) + " ms:", all, steps));
        System.out.printf(Locale.ROOT, "step %s median %.2f worst %.2f ms, %.1f parts, calls %.2f ms on the CPU (it waits for the reading)%n", name, sorted.get(steps / 2), sorted.get(steps - 1), (double) parts / steps, cpu / steps);
        lab.log(name);
        System.out.printf(Locale.ROOT, "memory on the card: %d bricks, %.0f MB%n", e.grid.slots, MatterGl.held() / 1048576.);
        int[] on = new int[8 * e.grid.slots], n = new int[e.grid.deep], held = new int[e.grid.deep], near = new int[e.grid.deep]; org.lwjgl.opengl.GL15C.glBindBuffer(org.lwjgl.opengl.GL43C.GL_SHADER_STORAGE_BUFFER, e.live); org.lwjgl.opengl.GL15C.glGetBufferSubData(org.lwjgl.opengl.GL43C.GL_SHADER_STORAGE_BUFFER, 0, on);
        for (Brick b : e.grid.at) if (b != null) { int s = 8 * b.slot; n[b.level] += Integer.bitCount(on[s + 4]) + Integer.bitCount(on[s + 5]); held[b.level] += Integer.bitCount(on[s]) + Integer.bitCount(on[s + 1]); if (on[s + 3] != 0) near[b.level]++; }
        System.out.println("step " + name + " blocks with matter " + java.util.Arrays.toString(held) + ", awake " + java.util.Arrays.toString(n) + ", bricks near them " + java.util.Arrays.toString(near));
    }

    /**
     * A raid's soot three ways, once a second for {@code end=20} s: what the strikes gave, what the card's own sum says (the log's) and the
     * whole volume read back. {@code many=30 over=10 radius=100 slots=640 angle=.03 eye=0:40:200}; {@code most}: seconds it may take itself; {@code hills=20}: ground
     * up to so many metres high; {@code sway=2}: the eye goes four times as far and comes back, so many seconds each: cells are made and given up all the time.
     */
    static void sums(File out, Map<String, String> set) throws Exception {
        LabWorld w = LabScenes.world("open"); float hills = LabScenes.f(set, "hills", 0), sway = LabScenes.f(set, "sway", 0);
        // houses, trees and slopes: every height between is met
        if (hills > 0) w.hills = (x, z) -> (int) (hills * (.5 - .3 * Math.cos(x * .11) - .2 * Math.cos(z * .17 + x * .03))) + (Math.floorMod(x * 7 + z * 13, 11) < 3 ? 3 : 0);
        MatterLab lab = new MatterLab(w, (int) LabScenes.f(set, "slots", 640), out); MatterEngine e = lab.engine;
        e.law.windX = LabScenes.f(set, "wind", 3); e.law.windZ = 1; e.law.angle = LabScenes.f(set, "angle", .03f); LabStrikes strikes = new LabStrikes(set, w, false); strikes.begin(e);
        String[] c = set.getOrDefault("eye", "0:40:200").split(":"); e.wait = true; float ex = Float.parseFloat(c[0]), ey = Float.parseFloat(c[1]), ez = Float.parseFloat(c[2]); e.eye(ex, ey, ez);
        double told = 0, worst = 0;
        for (long t0 = System.nanoTime(); e.time() < LabScenes.f(set, "end", 20) && System.nanoTime() - t0 < LabScenes.f(set, "most", 1e9f) * 1e9; ) {
            if (sway > 0) { float far = e.time() % (2 * sway) < sway ? 1 : 4; e.eye(ex * far, ey * far, ez * far); }
            if (e.time() >= told + 1) {
                double[] h = e.held(); e.listen(0); told = e.time(); worst = Math.max(worst, Math.abs(e.totals[0] / h[0] - 1));
                System.out.printf(Locale.ROOT, "SUM t=%.2f bricks %d %s tight %.2f refused %d: given %.0f, by the card %.0f, read back %.0f = %.1f %% of given%n", told, e.bricksInUse(), java.util.Arrays.toString(e.bricksByLevel()), e.tight(), e.grid.refused, e.given, e.totals[0], h[0], 100 * h[0] / e.given);
            }
            float dt = strikes.early(e.time(), (float) Matter.EARLY) ? .05f : .1f; e.step(dt, strikes.now(e, dt));
        }
        System.out.printf(Locale.ROOT, "SUM the card's sum is off by at most %.2f %%%n", 100 * worst);
    }

    /** Frames as {@code Matter.advance} and {@code MatterDraw.draw} make them; nothing waits for the card but a frame for the second before it. */
    private static void play(MatterLab lab, String scene, LabStrikes strikes, String name, Map<String, String> set) {
        MatterEngine e = lab.engine; MatterGl.Watch watch = MatterGl.watch; float fps = LabScenes.f(set, "fps", 60); int frames = Math.round(LabScenes.f(set, "play", 2) * fps), early = Math.round(fps / 4); float calm = LabScenes.f(set, "calm", (float) Matter.EARLY);
        String v = set.getOrDefault("view", "near"), move = set.getOrDefault("move", "still"); float[] c = LabScenes.camera(scene, v, 0); e.eye(c[0], c[1], c[2]); e.wait = false;
        double start = e.end(), shown = start; Clock clock = new Clock(lab, dt -> strikes.now(e, e.end(), dt)); java.util.ArrayDeque<Long> ahead = new java.util.ArrayDeque<>(); int busy = (int) LabScenes.f(set, "busy", 0); MatterCalls.on = LabScenes.f(set, "calls", 1) > 0; MatterCalls.every = 1e9; long cpu = 0; int bricks = 0;
        for (int k = 0; k < frames + early; k++) {
            if (k == early) MatterCalls.clear();
            MatterCalls.begin(); long t0 = System.nanoTime(); double now = start + k / (double) fps; MatterGl.mark(null);
            clock.frame(now, 1 / fps, strikes.early(e.end(), calm) ? .05f : .1f); double at = e.picture.at(); lab.frame(at(c, move, k), at(c, move, k - 1), k, (float) Math.max(at - shown, 0), false); shown = at; MatterCalls.end(l -> { });
            // a shader pack's own work: the same picture again
            for (int i = 0; i < busy; i++) lab.frame(at(c, move, k), at(c, move, k), k, 0, false);
            watch.frame(); cpu += System.nanoTime() - t0; bricks += e.bricksInUse();
            ahead.add(org.lwjgl.opengl.GL32C.glFenceSync(org.lwjgl.opengl.GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0)); GL11C.glFlush();
            if (ahead.size() > 2) { long f = ahead.poll(); org.lwjgl.opengl.GL32C.glClientWaitSync(f, org.lwjgl.opengl.GL32C.GL_SYNC_FLUSH_COMMANDS_BIT, 1_000_000_000L); org.lwjgl.opengl.GL32C.glDeleteSync(f); }
        }
        MatterCalls.sums(l -> System.out.println("PLAY " + name + v + " busy=" + busy + " " + l)); MatterCalls.on = false;
        List<Map<String, Double>> all = watch.frames().subList(early, frames + early); Map<String, Double> sum = new java.util.TreeMap<>(); List<Double> each = new ArrayList<>(); double picture = 0;
        for (var f : all) { double ms = 0; for (var p : f.entrySet()) { ms += p.getValue(); sum.merge(p.getKey(), p.getValue(), Double::sum); if (List.of("place", "march", "front", "wide", "resolve", "composite").contains(p.getKey())) picture += p.getValue(); } each.add(ms); }
        // what the dearest frames spent it on
        List<Integer> dear = new ArrayList<>(); for (int i = 0; i < frames; i++) dear.add(i); dear.sort((x, y) -> Double.compare(each.get(y), each.get(x)));
        StringBuilder worst = new StringBuilder(); for (int i : dear.subList(0, 4)) {
            worst.append(String.format(Locale.ROOT, "PLAY %s%s dear frame %d: %.2f =", name, v, i, each.get(i)));
            all.get(i).entrySet().stream().sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).limit(9).forEach(p -> worst.append(String.format(Locale.ROOT, " %s %.2f", p.getKey(), p.getValue()))); worst.append('\n');
        }
        // how even the frames are that share a step: the mean without the picture's passes, by frames since a solution was lit
        double[] by = new double[4]; int[] of = new int[4]; int since = 3;
        for (int i = 0; i < frames; i++) { since = all.get(i).containsKey("light") ? 0 : Math.min(since + 1, 3); double ms = each.get(i); for (String p : List.of("place", "march", "front", "wide", "resolve", "composite")) ms -= all.get(i).getOrDefault(p, 0d); by[since] += ms; of[since]++; }
        System.out.printf(Locale.ROOT, "PLAY %s%s step's part of the frame that lights a solution, 1st, 2nd and later after:", name, v); for (int i = 0; i < 4; i++) System.out.printf(Locale.ROOT, " %.2f", by[i] / Math.max(of[i], 1)); System.out.printf(" ms; works %s%n", e.costs);
        Collections.sort(each); double mean = each.stream().mapToDouble(Double::doubleValue).sum() / frames;
        System.out.printf(Locale.ROOT, "PLAY %s%s %s | a frame %.2f ms (picture %.2f, step and light %.2f) | half under %.2f, 95 of 100 under %.2f, worst %.2f | bricks %d | calls %.2f ms%n", name, v, move, mean, picture / frames, mean - picture / frames,
                each.get(frames / 2), each.get(frames * 95 / 100), each.get(frames - 1), bricks / (frames + early), cpu / 1e6 / (frames + early));
        System.out.println(line("PLAY " + name + v + " by pass:", sum, frames)); System.out.print(worst); lab.log("PLAY " + name);
    }

    /** By level: bricks, eighths, and of the eighths those finer bricks hold, those without matter or grains over a depth of 1e-6, 1e-5 and 1e-4 a cell, those with no more than that and calm air. */
    private static void facts(MatterEngine e) {
        int x = e.ax * MatterEngine.PAD, y = e.ay * MatterEngine.PAD, z = e.az * MatterEngine.PAD; FloatBuffer[] v = new FloatBuffer[3]; int[] of = {e.m, e.n, e.u};
        for (int i = 0; i < 3; i++) { v[i] = org.lwjgl.system.MemoryUtil.memAllocFloat(x * y * z * 4); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, of[i]); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, v[i]); }
        for (int l = 0; l < e.grid.deep; l++) {
            int[] n = new int[8];
            for (Brick b : e.grid.levels.get(l)) {
                n[0]++; float whole = 0;
                for (int o = 0; o < 8; o++) {
                    n[1]++; int up = l == 0 ? 1 : MatterGrid.ratioUp(l - 1); if (b.child[(o & 1) + 2 * (up == 1 ? 0 : o >> 1 & 1) + 4 * (o >> 2)] != null) n[2]++;
                    float most = 0, heat = 0;
                    for (int c = 0; c < 512; c++) {
                        int s = b.slot, at = 4 * (s % e.ax * 18 + 1 + (c & 7) + 8 * (o & 1) + x * (s / e.ax % e.ay * 18 + 1 + (c >> 3 & 7) + 8 * (o >> 1 & 1) + y * (s / (e.ax * e.ay) * 18 + 1 + (c >> 6) + 8 * (o >> 2))));
                        most = Math.max(most, v[0].get(at) + v[0].get(at + 1) + v[0].get(at + 2) + v[1].get(at) + v[1].get(at + 1)); heat = Math.max(heat, Math.abs(v[0].get(at + 3)));
                    }
                    most *= MatterGrid.ACROSS[l]; whole = Math.max(whole, most); if (most < 1e-6) n[3]++; if (most < 1e-5) n[4]++; if (most < 1e-4) n[5]++; if (most < 1e-4 && heat < .01) n[6]++;
                }
                if (whole < 1e-5) n[7]++;
            }
            System.out.printf("facts level %d: bricks %d, whole ones without matter %d; eighths %d, covered %d, empty by 1e-6 %d, 1e-5 %d, 1e-4 %d, cold too %d%n", l, n[0], n[7], n[1], n[2], n[3], n[4], n[5], n[6]);
        }
        for (FloatBuffer b : v) org.lwjgl.system.MemoryUtil.memFree(b);
    }

    private static float[] at(float[] c, String move, int k) {
        float[] r = c.clone(); if (move.equals("still")) return r;
        double a = k / 60., dx = c[3] - c[0], dz = c[5] - c[2];                      // a radian a second
        r[3] = (float) (c[0] + dx * Math.cos(a) - dz * Math.sin(a)); r[5] = (float) (c[2] + dx * Math.sin(a) + dz * Math.cos(a)); return r;
    }

    private static void picture(MatterLab lab, float[] c, File out, String name, Map<String, String> set) throws Exception {
        MatterGl.Watch w = MatterGl.watch; MatterGl.watch = null; lab.screen().forget(); BufferedImage i = null;
        for (int k = 0; k < 32; k++) i = lab.frame(c, k == 0 ? null : c, k, 0, k == 31);
        MatterGl.watch = w; ImageIO.write(i, "png", new File(out, name + ".png"));
        if (set.containsKey("against")) System.out.printf(Locale.ROOT, "picture %s: %.3f of 255 from the one before%n", name, LabScenes.apart(i, ImageIO.read(new File(set.get("against"), name + ".png"))));
        if (set.containsKey("keep")) ImageIO.write(i, "png", new File(set.get("keep"), name + ".png"));
    }

    /** The volumes of the solution, brick by brick, their aprons left out: keeps them or compares. */
    private static void solution(MatterEngine e, String name, Map<String, String> set) throws IOException {
        if (!set.containsKey("keep") && !set.containsKey("against")) return;
        int x = e.ax * MatterEngine.PAD, y = e.ay * MatterEngine.PAD, z = e.az * MatterEngine.PAD, n = x * y * z * 4;
        FloatBuffer all = org.lwjgl.system.MemoryUtil.memAllocFloat(n); java.nio.ByteBuffer raw = org.lwjgl.system.MemoryUtil.memByteBuffer(all).order(java.nio.ByteOrder.nativeOrder()), was = null;
        String[] what = {"matter", "grains", "velocity"}; int[] of = {e.m, e.n, e.u};
        for (int v = 0; v < 3; v++) {
            GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, of[v]); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, all);
            if (set.containsKey("keep")) try (var o = new FileOutputStream(new File(set.get("keep"), name + "-" + what[v] + ".raw"))) { DataOutputStream d = new DataOutputStream(o); for (Brick b : e.grid.at) d.writeInt(b == null ? -1 : b.level); d.flush(); var ch = o.getChannel(); raw.clear(); while (raw.hasRemaining()) ch.write(raw); }
            if (!set.containsKey("against")) continue;
            if (was == null) was = org.lwjgl.system.MemoryUtil.memAlloc(n * 4);
            int[] level = new int[e.grid.slots];
            try (var i = new FileInputStream(new File(set.get("against"), name + "-" + what[v] + ".raw"))) { byte[] head = i.readNBytes(4 * level.length); DataInputStream d = new DataInputStream(new java.io.ByteArrayInputStream(head)); for (int k = 0; k < level.length; k++) level[k] = d.readInt(); was.clear(); var ch = Channels.newChannel(i); while (was.hasRemaining() && ch.read(was) >= 0) ; }
            FloatBuffer old = was.clear().order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer(); double[] sq = new double[4], own = new double[4], most = new double[4], sum = new double[4], sum0 = new double[4]; int other = 0;
            for (int s = 0; s < level.length; s++) {
                Brick b = e.grid.at[s]; if ((b == null ? -1 : b.level) != level[s]) { other++; continue; }
                if (b == null) continue;
                double cell = MatterGrid.ACROSS[b.level] * MatterGrid.ACROSS[b.level] * MatterGrid.UP[b.level];
                for (int c = 0; c < 4096; c++) {
                    int at = 4 * (s % e.ax * 18 + 1 + (c & 15) + x * (s / e.ax % e.ay * 18 + 1 + (c >> 4 & 15) + y * (s / (e.ax * e.ay) * 18 + 1 + (c >> 8))));
                    for (int k = 0; k < 4; k++) { double p = all.get(at + k), q = old.get(at + k); sq[k] += (p - q) * (p - q); own[k] += q * q; most[k] = Math.max(most[k], Math.abs(p - q)); if (b.kids == 0) { sum[k] += p * cell; sum0[k] += q * cell; } }
                }
            }
            StringBuilder l = new StringBuilder(String.format(Locale.ROOT, "%s %s: %d bricks differ; off by, of its own size | at most | sum now/before:", name, what[v], other));
            for (int k = 0; k < 4; k++) l.append(String.format(Locale.ROOT, "  %.2e | %.3g | %.5f", Math.sqrt(sq[k] / Math.max(own[k], 1e-30)), most[k], sum[k] / (Math.abs(sum0[k]) < 1e-30 ? 1 : sum0[k])));
            System.out.println(l);
        }
        org.lwjgl.system.MemoryUtil.memFree(all); if (was != null) org.lwjgl.system.MemoryUtil.memFree(was);
    }

    /** Moves a lab's matter to each frame's moment as {@code Matter.advance} and {@code MatterDraw.draw} do where the frames share a step: what is measured here is the card, and the game's own clock would lengthen the steps of one that is slow. */
    static final class Clock {
        private final MatterLab lab; private final java.util.function.Function<Float, List<Release>> gives; private double begun;
        Clock(MatterLab lab, java.util.function.Function<Float, List<Release>> gives) { this.lab = lab; this.gives = gives; if (Double.isNaN(lab.engine.picture.to())) { if (lab.engine.time() == 0) lab.engine.picture.rest(0); else shine(); } }

        private void shine() { float[] s = lab.light.to(); lab.engine.picture.shine(s[0], s[1], s[2], List.of()); }

        /** A step nobody sees, but the picture has it. */
        void unseen(float step) { MatterEngine e = lab.engine; e.step(step, gives.apply(step)); shine(); begun = e.end(); e.picture.at(e.end()); }

        /** To {@code t}, engine time, in a frame of {@code frame} s with steps of {@code step}; true: another solution came. */
        boolean frame(double t, float frame, float step) {
            MatterEngine e = lab.engine; MatterPicture p = e.picture; boolean single = frame < step; lab.relight = false;
            if (Pairs.free(single, e.busy(), e.time() != p.to() && e.bricksInUse() > 0)) while (Pairs.begins(t, e.end(), Pairs.lead(single, frame, step))) { begun = t; List<Release> now = gives.apply(step); e.begin(step, now); if (single) break; }
            e.work(single ? Pairs.worked(t, frame, begun, e.end() - step) : 1);
            boolean due = !e.busy() && Pairs.due(t, p.to(), e.time()); if (due) shine(); p.at(Math.min(t, p.to() + 2 * step)); return due;
        }
    }
}
