package ua.zentix.matter;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.base.api.Wind;
import ua.zentix.incoming.client.matter.Detonated;

import net.minecraft.world.phys.Vec3;

import javax.imageio.ImageIO;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * A study, no check (docs/design/burst-ahead.md): a burst's air kept as a record and played back in place of the solved one, and what the passes read. The burst is the game's, as in {@link LabMushroom}.
 * {@code record=dir} keeps the air every step carries the matter with; {@code play=dir} carries it with that instead: {@code from=} the finest level taken of the record, {@code every=} seconds between two kept solutions,
 * {@code smooth=1} read evenly between the cells (else so that no air is made or lost), {@code detail=1} what the live air has finer than that is laid over it, {@code until=} s: solved from then on.
 * {@code cost=1}: what each pass costs the card, once a second ({@code -Dlab.w=2560 -Dlab.h=1600}: the frame's size); with the shaders of tools/matter_lab/reads.py what it reads.
 * {@code shots=} seconds: the matter on an even grid ({@code grid=} m, 128 cells a side) and a picture, into the out folder.
 */
final class LabAhead implements MatterEngine.Watch {
    private static final int PAD = MatterEngine.PAD, CELLS = PAD * PAD * PAD;

    /** The air at one time: by level and place 18³ cells of four half floats. */
    private record Air(float time, List<Map<Long, short[]>> by) {}

    private final MatterEngine e; private final File record, play; private final int from; private final double every, until; private final boolean smooth, detail;
    private final int w, h, d; private final ShortBuffer u; private final ByteBuffer a;
    private int kept; private Air one, two; private final TreeMap<Float, File> files = new TreeMap<>(); private double worked; private int played;

    private LabAhead(MatterEngine e, Map<String, String> set) throws IOException {
        this.e = e; record = set.containsKey("record") ? new File(set.get("record")) : null; play = set.containsKey("play") ? new File(set.get("play")) : null; from = (int) LabScenes.f(set, "from", 0); every = LabScenes.f(set, "every", 0); until = LabScenes.f(set, "until", 1e9f);
        smooth = LabScenes.f(set, "smooth", 0) > 0; detail = LabScenes.f(set, "detail", 0) > 0; w = e.ax * PAD; h = e.ay * PAD; d = e.az * PAD; u = MemoryUtil.memAllocShort(4 * w * h * d); a = MemoryUtil.memAlloc(4 * w * h * d);
        if (record != null) record.mkdirs(); if (record != null || play != null) e.watch = this;
        if (play != null) {
            TreeMap<Float, File> all = new TreeMap<>(); for (File f : play.listFiles((x, n) -> n.endsWith(".air"))) all.put(Float.parseFloat(f.getName().replace(".air", "")), f);
            float last = Float.NEGATIVE_INFINITY; for (var x : all.entrySet()) if (x.getKey() >= last + every - 1e-3 || x.getKey().equals(all.lastKey())) { files.put(x.getKey(), x.getValue()); last = x.getKey(); }
            System.out.printf(Locale.ROOT, "%d of %d solutions of the record are used%n", files.size(), all.size());
        }
    }

    @Override public void after(String pass, int m, int n) {
        if (!pass.equals("still")) return;
        // here the matter is about to go with the air of the step before
        int bound = GL11C.glGetInteger(GL12C.GL_TEXTURE_BINDING_3D); GL42C.glMemoryBarrier(GL42C.GL_ALL_BARRIER_BITS); long t0 = System.nanoTime();
        try { if (record != null) keep(); if (play != null && e.time < until) put(); } catch (IOException x) { throw new java.io.UncheckedIOException(x); }
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, bound); worked += (System.nanoTime() - t0) / 1e9;
    }

    private void read() { GL11C.glPixelStorei(GL11C.GL_PACK_ALIGNMENT, 1); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, e.u); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL30C.GL_HALF_FLOAT, u); }

    private int texel(Brick b, int x, int y, int z) { return 4 * (b.slot % e.ax * PAD + x + w * (b.slot / e.ax % e.ay * PAD + y + h * (b.slot / (e.ax * e.ay) * PAD + z))); }

    private short[] cells(Brick b) {
        short[] s = new short[4 * CELLS]; for (int z = 0; z < PAD; z++) for (int y = 0; y < PAD; y++) u.get(texel(b, 0, y, z), s, 4 * PAD * (y + PAD * z), 4 * PAD); return s;
    }

    private void keep() throws IOException {
        read(); try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(new File(record, String.format(Locale.ROOT, "%.4f.air", e.time))), 1 << 20))) {
            byte[] raw = new byte[8 * CELLS]; o.writeInt(e.bricksInUse());
            for (Brick b : e.grid.at) if (b != null) { int kids = 0; for (int i = 0; i < 8; i++) if (b.child[i] != null) kids |= 1 << i; for (int v : new int[]{b.level, b.x, b.y, b.z, kids}) o.writeInt(v); ByteBuffer.wrap(raw).asShortBuffer().put(cells(b)); o.write(raw); }
        }
        kept++;
    }

    private static Air none(float time) { List<Map<Long, short[]>> by = new ArrayList<>(); for (int l = 0; l < MatterGrid.LEVELS; l++) by.add(new HashMap<>()); return new Air(time, by); }

    private static Air load(float time, File f) throws IOException {
        Air r = none(time); try (DataInputStream i = new DataInputStream(new BufferedInputStream(new FileInputStream(f), 1 << 20))) {
            byte[] raw = new byte[8 * CELLS]; for (int n = i.readInt(); n > 0; n--) { int l = i.readInt(), x = i.readInt(), y = i.readInt(), z = i.readInt(); i.readInt(); i.readFully(raw); short[] s = new short[4 * CELLS]; ByteBuffer.wrap(raw).asShortBuffer().get(s); r.by.get(l).put(MatterGrid.key(x, y, z), s); } }
        return r;
    }

    private static float half(short[] s, int x, int y, int z, int k) { return Float.float16ToFloat(s[4 * (x + 1 + PAD * (y + 1 + PAD * (z + 1))) + k]); }

    /** What the record says of the speed along {@code k} (3: of the gas made) at a place, from cells of level {@code l} up; not a number: it has no brick there. */
    private float at(Air r, int l, double x, double y, double z, int k) {
        for (; l < MatterGrid.LEVELS; l++) {
            double[] p = {x / MatterGrid.ACROSS[l], y / MatterGrid.UP[l], z / MatterGrid.ACROSS[l]}; int[] c = new int[3]; for (int i = 0; i < 3; i++) c[i] = (int) Math.floor(p[i] + 1e-6);
            Map<Long, short[]> by = r.by.get(l); short[] s = by.get(MatterGrid.key(c[0] >> 4, c[1] >> 4, c[2] >> 4)); boolean back = false;
            if (s == null && k < 3 && p[k] - c[k] < 1e-5) { c[k]--; back = true; s = by.get(MatterGrid.key(c[0] >> 4, c[1] >> 4, c[2] >> 4)); }        // the face is the high one of a brick
            if (s == null) continue;
            int i = c[0] & 15, j = c[1] & 15, n = c[2] & 15; if (k == 3) return half(s, i, j, n, 3);
            if (!smooth) { double f = back ? 1 : Math.clamp(p[k] - c[k], 0, 1); float lo = half(s, i, j, n, k), hi = half(s, i + (k == 0 ? 1 : 0), j + (k == 1 ? 1 : 0), n + (k == 2 ? 1 : 0), k); return (float) (lo + (hi - lo) * f); }
            double[] q = {p[0] - (c[0] & ~15) - .5, p[1] - (c[1] & ~15) - .5, p[2] - (c[2] & ~15) - .5}; q[k] += .5; int[] g = new int[3]; double[] f = new double[3]; for (int v = 0; v < 3; v++) { g[v] = Math.clamp((int) Math.floor(q[v]), -1, 15); f[v] = Math.clamp(q[v] - g[v], 0, 1); }
            double sum = 0; for (int v = 0; v < 8; v++) sum += (f(v & 1, f[0])) * f(v >> 1 & 1, f[1]) * f(v >> 2, f[2]) * half(s, g[0] + (v & 1), g[1] + (v >> 1 & 1), g[2] + (v >> 2), k); return (float) sum;
        }
        return Float.NaN;
    }

    private static double f(int side, double f) { return side == 0 ? 1 - f : f; }

    /** The solutions of the record round this time, and how far it is from the first to the second. */
    private float between() throws IOException {
        var lo = files.floorEntry(e.time + 1e-4f); if (lo == null) lo = files.firstEntry(); var hi = files.higherEntry(lo.getKey()); if (hi == null) hi = lo;
        if (one == null || one.time != lo.getKey()) one = two != null && two.time == lo.getKey() ? two : load(lo.getKey(), lo.getValue());
        if (two == null || two.time != hi.getKey()) two = hi == lo ? one : load(hi.getKey(), hi.getValue());
        return hi == lo ? 0 : Math.clamp((e.time - one.time) / (two.time - one.time), 0, 1);
    }

    private void put() throws IOException {
        float share = between(); read(); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, e.a); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, a);
        Air live = null; if (detail) { live = none(e.time); for (Brick b : e.grid.at) if (b != null) live.by.get(b.level).put(MatterGrid.key(b.x, b.y, b.z), cells(b)); }
        Air mine = live; List<Brick> all = new ArrayList<>(); for (Brick b : e.grid.at) if (b != null) all.add(b);
        all.parallelStream().forEach(b -> {
            int l = Math.max(b.level, from); double cx = MatterGrid.ACROSS[b.level], cy = MatterGrid.UP[b.level];
            for (int z = 0; z < PAD; z++) for (int y = 0; y < PAD; y++) for (int x = 0; x < PAD; x++) {
                int t = texel(b, x, y, z);
                for (int k = 0; k < 4; k++) {
                    if (k < 3 && a.get(t + k) == 0) { u.put(t + k, (short) 0); continue; }
                    double px = (b.x * 16 + x - 1 + (k == 0 ? 0 : .5)) * cx, py = (b.y * 16 + y - 1 + (k == 1 ? 0 : .5)) * cy, pz = (b.z * 16 + z - 1 + (k == 2 ? 0 : .5)) * cx;
                    float v = at(one, l, px, py, pz, k), v2 = share > 0 ? at(two, l, px, py, pz, k) : v; if (Float.isNaN(v)) v = v2; if (Float.isNaN(v2)) v2 = v; if (Float.isNaN(v)) continue; v += (v2 - v) * share;
                    if (mine != null && b.level < from) { float c = at(mine, l, px, py, pz, k); if (!Float.isNaN(c)) v += Float.float16ToFloat(mine.by.get(b.level).get(MatterGrid.key(b.x, b.y, b.z))[4 * (x + PAD * (y + PAD * z)) + k]) - c; }
                    u.put(t + k, Float.floatToFloat16(v));
                }
            }
        });
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 1); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, e.u); GL12C.glTexSubImage3D(GL12C.GL_TEXTURE_3D, 0, 0, 0, 0, w, h, d, GL11C.GL_RGBA, GL30C.GL_HALF_FLOAT, u); played++;
    }

    /** All matter of the finest cells there are on an even grid of 128 cells a side, its middle over the burst and its foot on the ground: extinction, 1/m. */
    private static void grid(MatterEngine e, File to, double x0, double y0, double z0, double cell) throws IOException {
        int n = 128, w = e.ax * PAD, h = e.ay * PAD, d = e.az * PAD; double[] sum = new double[n * n * n]; FloatBuffer v = MemoryUtil.memAllocFloat(4 * w * h * d);
        for (int half = 0; half < 2; half++) {
            GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, half == 0 ? e.m : e.n); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, v);
            for (Brick b : e.grid.at) if (b != null) {
                double cx = MatterGrid.ACROSS[b.level], cy = MatterGrid.UP[b.level]; int up = b.level == 0 ? 1 : MatterGrid.ratioUp(b.level - 1);
                for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    if (b.child[(x >> 3) + 2 * (y * up >> 4) + 4 * (z >> 3)] != null) continue;
                    int k = 4 * (b.slot % e.ax * PAD + 1 + x + w * (b.slot / e.ax % e.ay * PAD + 1 + y + h * (b.slot / (e.ax * e.ay) * PAD + 1 + z))); double q = v.get(k) + v.get(k + 1) + (half == 0 ? v.get(k + 2) : 0); if (q <= 0) continue;
                    double[] lo = {((b.x * 16 + x) * cx - x0) / cell + n / 2., ((b.y * 16 + y) * cy - y0) / cell, ((b.z * 16 + z) * cx - z0) / cell + n / 2.}, hi = {lo[0] + cx / cell, lo[1] + cy / cell, lo[2] + cx / cell};
                    for (int c = Math.max((int) Math.floor(lo[2]), 0); c < Math.min(hi[2], n); c++) for (int s = Math.max((int) Math.floor(lo[1]), 0); s < Math.min(hi[1], n); s++) for (int r = Math.max((int) Math.floor(lo[0]), 0); r < Math.min(hi[0], n); r++)
                        sum[r + n * (s + n * c)] += q * (Math.min(hi[0], r + 1) - Math.max(lo[0], r)) * (Math.min(hi[1], s + 1) - Math.max(lo[1], s)) * (Math.min(hi[2], c + 1) - Math.max(lo[2], c));
                }
            }
        }
        MemoryUtil.memFree(v); ByteBuffer b = ByteBuffer.allocate(4 * sum.length); for (double q : sum) b.putFloat((float) q); java.nio.file.Files.write(to.toPath(), b.array());
    }

    /** The counts of the shaders that tools/matter_lab/reads.py has made count, by their number; null: these do not. */
    private static final class Reads {
        private final int buffer; private final List<String> names; private final long[] last;
        private Reads(List<String> names) { this.names = names; last = new long[names.size()]; buffer = GL15C.glGenBuffers(); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, buffer); GL15C.glBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, 1024, GL15C.GL_DYNAMIC_COPY); take(); }
        static Reads of() throws IOException { try (var i = LabAhead.class.getResourceAsStream("/assets/matter/shaders/reads.txt")) { return i == null ? null : new Reads(List.of(new String(i.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim().split("\n"))); } }

        /** Reads since the last call, by pass. */
        Map<String, Long> take() {
            GL42C.glMemoryBarrier(GL42C.GL_ALL_BARRIER_BITS); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, buffer); IntBuffer b = MemoryUtil.memAllocInt(256); GL15C.glGetBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, b); Map<String, Long> r = new TreeMap<>();
            for (int i = 0; i < last.length; i++) { long v = Integer.toUnsignedLong(b.get(2 * i)) + (Integer.toUnsignedLong(b.get(2 * i + 1)) << 32); if (v > 0) r.put(names.get(i), v); }
            MemoryUtil.memFree(b); GL43C.glClearBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, (ByteBuffer) null); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 13, buffer); return r;
        }
    }

    private static String line(String head, Map<String, Long> m, double by) { StringBuilder b = new StringBuilder(head); m.forEach((k, v) -> b.append(String.format(Locale.ROOT, " %s=%.3f", k, v / 1e6 / by))); return b.toString(); }

    static void run(File out, Map<String, String> set) throws Exception {
        for (String k : List.of("record", "play", "from", "every", "until", "smooth", "detail", "grid", "eyex")) if (set.containsKey(k)) System.out.println("NOT THE GAME'S: " + k + "=" + set.get(k));
        Detonated of = LabMushroom.burst(set); var d = of.d(); float end = LabScenes.f(set, "end", 10), far = LabScenes.f(set, "dist", 900), stand = LabScenes.f(set, "stand", 30); int base = (int) Math.round(d.groundY());
        // the camera stands still at dist=; eyex= moves only the eye that the cells go by, as another player's
        double x = d.burst().x, z = d.burst().z; Vec3 cam = new Vec3(x, base + stand, z - far), eye = cam.add(LabScenes.f(set, "eyex", 0), 0, 0); int ox = Matter.origin(cam.x), oz = Matter.origin(cam.z); float X = (float) (x - ox), Z = (float) (z - oz);
        MatterLab lab = new MatterLab(LabMushroom.land(set, X, Z, ox, oz, base, d.yieldKt(), d.scale(), of.earth()), (int) LabScenes.f(set, "slots", MatterSettings.MEDIUM.bricks()), out); MatterEngine e = lab.engine;
        LabPlay play = new LabPlay(lab, eye); LabPlay.Air air = play.air; Matter matter = play.matter; LabMushroom.Aged aged = new LabMushroom.Aged(); play.ticks = aged::tick; java.util.function.DoubleSupplier age = () -> aged.at(play.part());
        air.stirred = ago -> Detonated.stirred(d, age.getAsDouble() - ago); air.wind(new Wind(d.windDir(), d.windSpeed()));
        of.give((s, at, ground, seed, kept) -> matter.add(s, at, ground, 0, seed).wide().clock(age), () -> 1, a -> a, () -> of.sea()); play.begin(ox, oz, 0);
        LabAhead ahead = new LabAhead(e, set); Reads reads = Reads.of(); MatterGl.Watch ms = LabScenes.f(set, "cost", 0) > 0 ? MatterGl.watch = new MatterGl.Watch() : null; double cell = LabScenes.f(set, "grid", 32); float look = LabScenes.f(set, "look", 700), wide = LabScenes.f(set, "crop", 75);
        String[] shots = set.getOrDefault("shots", "").split(","); int shot = 0, steps = 0, second = 1; long t0 = System.nanoTime(); lab.light = MatterLab.Light.of(set.getOrDefault("light", "morning")); int refused = 0;
        for (float t = 0; t < end - 1e-3; ) {
            int was = e.steps; float dt = play.step(); if (dt == 0) break; t = e.time(); steps += e.steps - was;
            float[] c = {X, base + stand, Z - far, X, base + look, Z, wide};
            if ((reads != null || ms != null) && t >= second - 1e-3) {
                String now = String.format(Locale.ROOT, "t=%.2f", t), head = String.format(Locale.ROOT, " %s steps %d of %.2f s, bricks %d %s, tight %.2f, refused %d; a step", now, steps, dt, e.bricksInUse(), java.util.Arrays.toString(e.bricksByLevel()), e.tight(), e.grid.refused - refused);
                if (reads != null) System.out.println(line("READS" + head + ", millions:", reads.take(), steps)); if (ms != null) System.out.println(LabBench.line("COST" + head + ", ms", ms.sum(), steps));
                play.lit(1); lab.shine(lab.lamps); lab.relight = false; if (reads != null) System.out.println(line("READS " + now + " light, millions:", reads.take(), 1)); if (ms != null) System.out.println(LabBench.line("COST " + now + " light, ms", ms.sum(), 1));
                int n = ms == null ? 1 : 20; e.picture.since(0); lab.screen().forget(); for (int k = 0; k < 5 + n; k++) { if (k == 5) { if (reads != null) reads.take(); if (ms != null) { ms.sum(); MatterGl.mark(null); } } lab.frame(c, k == 0 ? null : c, k, 0, false); }
                String size = String.format(Locale.ROOT, " %s a frame of %d x %d", now, lab.width, lab.height); if (reads != null) System.out.println(line("READS" + size + ", millions:", reads.take(), n)); if (ms != null) { System.out.println(LabBench.line("COST" + size + ", ms", ms.sum(), n)); MatterGl.mark(null); }
                steps = 0; second++; refused = e.grid.refused;
            }
            if (e.steps % 10 == 0) lab.log(String.format(Locale.ROOT, "tight %.2f %.0f s, record %.1f s,", e.tight(), (System.nanoTime() - t0) / 1e9, ahead.worked));
            if (shot < shots.length && !shots[shot].isEmpty() && t >= Float.parseFloat(shots[shot]) - 1e-3) {
                String name = shots[shot++]; grid(e, new File(out, name + ".grid"), X, base, Z, cell); play.lit(1); lab.frames = 8; ImageIO.write(lab.shoot(c[0], c[1], c[2], c[3], c[4], c[5], c[6]), "png", new File(out, name + ".png"));
            }
        }
        System.out.printf(Locale.ROOT, "ahead: %d solutions kept, %d played, %.0f s%n", ahead.kept, ahead.played, (System.nanoTime() - t0) / 1e9);
    }
}
