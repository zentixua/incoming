package ua.zentix.matter;

import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Moving solids over the openness of the blocks: which bricks they touch, and what the card needs to draw them there ({@code solid.csh}). Nothing is
 * held on the card before the first body.
 */
final class Bodies {
    /** Bodies a step takes: the largest as the eye sees them; moments of a body's way, {@link #STRIDE} m apart, after which a step is cut; and at most, for one that is not cut. */
    static final int MOST = 64, MOMENTS = 9, REACH = 33;
    static final double STRIDE = .5;
    /** Cells of matter pushed out of a body's side at most ({@code out.csh}), and the cells round it that are looked at. */
    static final int DEEP = 4, ROUND = DEEP + 1;
    /** Least and longest time a stopped body waits for the blocks that take its place, s: their update may come some ticks after it. */
    static final double STAYS = .15, WAITS = 1;
    /** Storage buffer and texture unit of the programs with bodies. */
    static final int BUFFER = 7, UNIT = 8;
    /** Ints of a brick's entry, and of a box at a moment. */
    private static final int ENTRY = 4, BOX = 24;

    /** A body of a user: its pose is in engine coordinates, {@code when} engine time. */
    static final class Held {
        final Solid solid; Solid.Pose pose;
        /** As it was drawn last. */
        Solid.Pose shown;
        /** Engine time it was stopped; NaN: it moves on. */
        double stopped = Double.NaN;
        /** Its blocks are read: it stands no longer. */
        boolean gone;
        Held(Solid solid, Solid.Pose pose) { this.solid = solid; this.pose = pose; }
    }

    private final MatterEngine engine;
    /** Openness of the low faces that the bodies take from what the blocks leave; w: 1 inside a body. 0: none yet. */
    private int taken;
    private int buffer; private long size;
    /** Bodies of the step; those drawn last, and the bricks they touched. */
    private List<Held> all = new ArrayList<>();
    private Set<Held> drawn = none();
    private final List<Brick> touched = new ArrayList<>();
    /** Bricks whose openness was read from the blocks since the last drawing: no body is in it. */
    private final Set<Brick> opened = none();
    private double from, to;
    /** Counts of the last drawing, for checks: bodies, bricks, boxes at moments in the bricks' lists. */
    int bodies, bricks, tests;
    /** Speed of the fastest of them, m/s. */
    double fastest;
    /** Checks: the render thread's time to list the bodies, summed. */
    long nanos;

    Bodies(MatterEngine engine) { this.engine = engine; }

    private static <T> Set<T> none() { return Collections.newSetFromMap(new IdentityHashMap<>()); }

    /** Whether the programs with bodies are needed. */
    boolean on() { return !touched.isEmpty(); }

    /** Whether there is any body, near the bricks or not. */
    boolean any() { return !all.isEmpty(); }

    void close() { if (taken != 0) MatterGl.free(taken); if (buffer != 0) MatterGl.freeBuffers(buffer); }

    /** For checks: what they take of the cells' low faces, as it is on the card. */
    void taken(java.nio.FloatBuffer out) { if (taken != 0) { GL11C.glBindTexture(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, taken); GL11C.glGetTexImage(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, out); } }

    /** For checks: from a point to the nearest box, m; 0 in one. */
    double near(double x, double y, double z) {
        double least = Double.POSITIVE_INFINITY;
        for (Held h : all) { Solid.Pose p = (h.shown == null ? h.pose : h.shown).on(to); for (Solid.Box b : h.solid.boxes()) {
            org.joml.Vector3d q = new Quaterniond(p.turn).conjugate().transform(new org.joml.Vector3d(x - p.x, y - p.y, z - p.z)).sub(b.x(), b.y(), b.z()); new Quaterniond(b.turn()).conjugate().transform(q);
            least = Math.min(least, Math.sqrt(sq(Math.abs(q.x) - b.halfX()) + sq(Math.abs(q.y) - b.halfY()) + sq(Math.abs(q.z) - b.halfZ())));
        } }
        return least;
    }

    private static double sq(double over) { return over > 0 ? over * over : 0; }

    /** The bodies from now on. */
    void set(List<Held> now) { all = now; }

    /** The openness of a brick is that of its blocks again. */
    void opened(Brick b) { if (on() || !all.isEmpty()) opened.add(b); }

    /** Smallest across a body's box that counts: its middle size reaches half a cell. */
    static boolean counts(Solid.Box b, float cell) {
        double x = b.halfX(), y = b.halfY(), z = b.halfZ();
        return 4 * Math.max(Math.min(x, y), Math.min(Math.max(x, y), z)) >= cell;
    }

    /** The moments of a body's way between two engine times, close enough for the farthest point of it. */
    static List<Solid.Pose> way(Held h, double from, double to) {
        Solid.Pose p = h.shown == null ? h.pose : h.shown; double far = far(h.solid);
        double way = (to - from) * speed(p, far); int n = 1 + (int) Math.min(REACH - 1, Math.ceil(way / STRIDE)); if (way < 1e-6) n = 1;
        List<Solid.Pose> out = new ArrayList<>(n); for (int i = 0; i < n; i++) out.add(p.on(n == 1 ? to : from + (to - from) * i / (n - 1)));
        return out;
    }

    private static double speed(Solid.Pose p, double far) { return Math.sqrt(p.vx * p.vx + p.vy * p.vy + p.vz * p.vz) + far * Math.sqrt(p.wx * p.wx + p.wy * p.wy + p.wz * p.wz); }

    /** Parts a step from {@code now} needs: in one a body goes no farther than its moments reach. Only of those that meet a brick on their way. */
    double parts(MatterGrid grid, double now, double dt) {
        double most = 0;
        for (Held h : all) {
            Solid.Pose p = h.pose; double far = far(h.solid);
            double need = speed(p, far) * dt / (STRIDE * (MOMENTS - 1)); if (need <= Math.max(most, 1)) continue;
            Solid.Pose a = p.on(now), b = p.on(now + dt); boolean[] meets = {false};
            double[] low = {Math.min(a.x, b.x) - far, Math.min(a.y, b.y) - far, Math.min(a.z, b.z) - far}, high = {Math.max(a.x, b.x) + far, Math.max(a.y, b.y) + far, Math.max(a.z, b.z) + far};
            for (int l = 0; l < MatterGrid.LEVELS && !meets[0]; l++) { float cell = MatterGrid.ACROSS[l]; if (h.solid.boxes().stream().anyMatch(x -> counts(x, cell))) at(grid, l, low, high, ROUND, k -> meets[0] = true); }
            if (meets[0]) most = need;
        }
        return most;
    }

    /** From the body's middle to its farthest corner. */
    static double far(Solid s) { double far = 0; for (Solid.Box b : s.boxes()) far = Math.max(far, reach(b)); return far; }

    /** From the body's middle to the farthest corner of a box. */
    private static double reach(Solid.Box b) { return Math.sqrt(b.x() * b.x() + b.y() * b.y() + b.z() * b.z()) + Math.sqrt(b.halfX() * b.halfX() + b.halfY() * b.halfY() + b.halfZ() * b.halfZ()); }

    /** One box at one moment as the shader takes it, and its bounds in the world. */
    private record Placed(int first, double[] low, double[] high, Solid.Box box) {}

    /** What a drawing has: the boxes at their moments, one after the other, and those of each brick. */
    private final IntArray data = new IntArray(), lists = new IntArray();
    private static final class IntArray {
        int[] a = new int[1024]; int n;
        void add(int v) { if (n == a.length) a = Arrays.copyOf(a, 2 * n); a[n++] = v; }
        void add(double v) { add(Float.floatToRawIntBits((float) v)); }
    }

    /** The matrix rows world to box, half sizes, speed at the engine's origin, spin; whether this moment is the last. */
    private Placed place(Solid.Box b, Solid.Pose p, boolean last) {
        Quaterniond q = new Quaterniond(p.turn).mul(b.turn()); Matrix3d r = new Matrix3d().set(q); org.joml.Vector3d c = p.turn.transform(new org.joml.Vector3d(b.x(), b.y(), b.z())).add(p.x, p.y, p.z);
        int first = data.n; double[] half = {b.halfX(), b.halfY(), b.halfZ()}, low = new double[3], high = new double[3];
        for (int i = 0; i < 3; i++) { double x = r.get(i, 0), y = r.get(i, 1), z = r.get(i, 2); data.add(x); data.add(y); data.add(z); data.add(-(x * c.x + y * c.y + z * c.z)); }
        for (double h : half) data.add(h); data.add(last ? 1. : 0.);
        data.add(p.vx - (p.wy * p.z - p.wz * p.y)); data.add(p.vy - (p.wz * p.x - p.wx * p.z)); data.add(p.vz - (p.wx * p.y - p.wy * p.x)); data.add(0.);
        data.add(p.wx); data.add(p.wy); data.add(p.wz); data.add(0.);
        for (int a = 0; a < 3; a++) { double w = 0; for (int i = 0; i < 3; i++) w += Math.abs(r.get(i, a)) * half[i]; double m = c.get(a); low[a] = m - w; high[a] = m + w; }
        return new Placed(first / BOX, low, high, b);
    }

    /** How large the eye sees it: its reach over its distance. */
    private static double seen(Solid.Pose at, Solid solid, float ex, float ey, float ez) {
        double volume = 0; for (Solid.Box b : solid.boxes()) volume += 8 * b.halfX() * b.halfY() * b.halfZ();
        double x = at.x - ex, y = at.y - ey, z = at.z - ez; return Math.cbrt(volume) / Math.max(Math.sqrt(x * x + y * y + z * z), 1);
    }

    /** Before the matter moves: bodies that came or went, and bricks whose blocks were read, are drawn as the step's flow already has the others. Whether speeds changed. */
    boolean before(double now, float dt) {
        for (Held h : all) h.gone |= !Double.isNaN(h.stopped) && now - h.stopped >= STAYS && (now - h.stopped > WAITS || settled(h));
        all.removeIf(h -> h.gone); boolean other = drawn.size() != all.size(); for (Held h : all) other |= !drawn.contains(h);
        // a drawing of long ago, before the air was empty, is none
        if (other || on() && to < now + dt / 2) draw(now, now + dt, false); else if (!opened.isEmpty()) draw(from, to, true); else return false;
        return on();
    }

    /** The blocks round it are read as they are now. */
    private boolean settled(Held h) {
        double[] low = {1e30, 1e30, 1e30}, high = {-1e30, -1e30, -1e30}; data.n = 0;
        for (Solid.Box b : h.solid.boxes()) { Placed p = place(b, h.pose, true); for (int a = 0; a < 3; a++) { low[a] = Math.min(low[a], p.low[a]); high[a] = Math.max(high[a], p.high[a]); } }
        boolean[] yes = {true}; for (int l = 0; l < 5; l++) { int level = l; at(engine.grid, l, low, high, 1, b -> yes[0] &= engine.blocks.current(level, b.x, b.y, b.z)); }
        return yes[0];
    }

    /** The bricks of a level whose cells, {@code round} more of them on each side, meet the box. */
    private static void at(MatterGrid grid, int l, double[] low, double[] high, int round, java.util.function.Consumer<Brick> to) {
        List<Brick> there = grid.levels.get(l); if (there.isEmpty()) return;
        double s = MatterGrid.ACROSS[l], t = MatterGrid.UP[l]; int[] a = new int[3], b = new int[3];
        for (int i = 0; i < 3; i++) { double h = i == 1 ? t : s; a[i] = (int) Math.floor((low[i] / h - round) / 16); b[i] = (int) Math.floor((high[i] / h + round) / 16); }
        if ((long) (b[0] - a[0] + 1) * (b[1] - a[1] + 1) * (b[2] - a[2] + 1) > there.size()) { for (Brick k : there) if (k.x >= a[0] && k.x <= b[0] && k.y >= a[1] && k.y <= b[1] && k.z >= a[2] && k.z <= b[2]) to.accept(k); }
        else for (int x = a[0]; x <= b[0]; x++) for (int y = a[1]; y <= b[1]; y++) for (int z = a[2]; z <= b[2]; z++) { Brick k = grid.get(l, x, y, z); if (k != null) to.accept(k); }
    }

    /** The boxes near each brick, of the bodies the step takes; {@code again}: where they were drawn last, so that no brick is left with a body that has gone ({@link #data}, {@link #bodies}). */
    IdentityHashMap<Brick, List<Integer>> list(MatterGrid grid, double from, double to, boolean again, float ex, float ey, float ez) {
        data.n = lists.n = 0; bodies = tests = 0; fastest = 0;
        IdentityHashMap<Brick, List<Integer>> near = new IdentityHashMap<>();
        List<Held> order = new ArrayList<>(all); if (order.size() > MOST) order.sort(java.util.Comparator.comparingDouble(h -> -seen(again && h.shown != null ? h.shown : h.pose, h.solid, ex, ey, ez)));
        for (Held h : order) {
            if (bodies == MOST) break;
            if (!again || h.shown == null) h.shown = h.pose;
            boolean[] any = {false}; List<Solid.Pose> way = way(h, from, to);
            for (int i = 0; i < way.size(); i++) for (Solid.Box b : h.solid.boxes()) {
                Placed p = place(b, way.get(i), i == way.size() - 1); boolean[] here = {false};
                for (int l = 0; l < MatterGrid.LEVELS; l++) if (counts(b, MatterGrid.ACROSS[l])) at(grid, l, p.low, p.high, ROUND, k -> { near.computeIfAbsent(k, x -> new ArrayList<>()).add(p.first); here[0] = true; });
                if (here[0]) any[0] = true; else data.n -= BOX;
            }
            if (any[0]) { bodies++; double far = far(h.solid); fastest = Math.max(fastest, speed(h.shown, far)); }
        }
        return near;
    }

    private static final MatterBlocks OPEN = new MatterBlocks() {
        @Override public boolean full(int x, int y, int z) { return false; }
        @Override public float height(float x, float z) { return 0; }
        @Override public ua.zentix.matter.source.Dust kind(float x, float z) { return ua.zentix.matter.source.Dust.GREY; }
        @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
        @Override public boolean fill(int level, int bx, int by, int bz, ByteBuffer out) { return true; }
    };

    /** Lists a body once where nobody waits: the first time takes as long as some frames, for its classes are loaded then. */
    static void warm() {
        Bodies b = new Bodies(null); MatterGrid grid = new MatterGrid(64, OPEN); grid.make(0, 0, 0, 0); List<Held> many = new ArrayList<>();
        for (int i = 0; i <= MOST; i++) { Solid.Pose p = new Solid.Pose(); p.x = i % 8; p.vy = -9; p.wx = 1; many.add(new Held(Solid.box(2, .5, 1), p)); }
        b.set(many); for (int i = 0; i < 3; i++) for (Brick k : b.list(grid, 0, .05, false, 0, 0, 0).keySet()) b.touched.add(k);
        b.touched.sort(java.util.Comparator.comparingInt(k -> k.slot));
    }

    /** After the air was moved: the bodies on their way of the coming step. */
    void after(double now, float dt) { if (on() || !all.isEmpty()) draw(now, now + dt, false); }

    /** Bodies in the largest first, as many as a step takes, of those that touch a brick; by brick the boxes near it. */
    private void draw(double from, double to, boolean again) {
        long began = System.nanoTime();
        this.from = from; this.to = to;
        IdentityHashMap<Brick, List<Integer>> near = list(engine.grid, from, to, again, engine.eyeX, engine.eyeY, engine.eyeZ);
        drawn = none(); drawn.addAll(all); if (near.isEmpty() && !on()) { opened.clear(); return; }
        List<Brick> work = new ArrayList<>(); Set<Brick> seen = none();
        for (List<Brick> of : again ? List.of(new ArrayList<>(opened)) : List.of(touched, new ArrayList<>(near.keySet()), new ArrayList<>(opened))) for (Brick b : of) if (engine.grid.at[b.slot] == b && seen.add(b)) work.add(b);
        work.sort(java.util.Comparator.comparingInt(b -> b.slot));
        List<Brick> was = List.copyOf(touched); touched.clear(); for (Brick b : near.keySet()) touched.add(b); touched.sort(java.util.Comparator.comparingInt(b -> b.slot));
        for (Brick b : was) if (engine.grid.at[b.slot] == b && !near.containsKey(b)) engine.flag(b, false);
        for (Brick b : touched) engine.flag(b, true);
        bricks = touched.size();
        if (work.isEmpty()) { opened.clear(); if (!on()) wipe(); return; }
        nanos += System.nanoTime() - began; if (taken == 0) {
            MatterGl.forgetErrors(); taken = MatterGl.volume(GL11C.GL_RGBA8, engine.ax * MatterEngine.PAD, engine.ay * MatterEngine.PAD, engine.az * MatterEngine.PAD, false); MatterGl.check("moving solids");
        }
        began = System.nanoTime(); int boxes = (work.size() * ENTRY), list = boxes + data.n;
        IntArray head = new IntArray();
        for (Brick b : work) { List<Integer> of = near.getOrDefault(b, List.of()); head.add(b.slot); head.add(list + lists.n); head.add(of.size()); head.add(opened.contains(b) ? 1 : 0); for (int i : of) lists.add(boxes + i * BOX); tests += of.size(); }
        nanos += System.nanoTime() - began; send(head); opened.clear();
        MatterGl.Program q = engine.solid; q.use();
        MatterGl.write(0, engine.u, MatterGl.RGBA16F); MatterGl.write(1, engine.a, GL11C.GL_RGBA8); MatterGl.write(2, taken, GL11C.GL_RGBA8);
        GL43C.glDispatchCompute(work.size() * 27, 1, 1); MatterGl.barrier(); MatterGl.mark("solid");
        if (!on()) wipe();
    }

    /** No body is left: a slot taken by another brick meanwhile must not keep the shadow of one. */
    private void wipe() { if (taken == 0) return; MatterStream.after(); MatterGl.wipe(taken, GL11C.GL_RGBA8, engine.ax * MatterEngine.PAD, engine.ay * MatterEngine.PAD, engine.az * MatterEngine.PAD); }

    private void send(IntArray head) {
        int n = head.n + data.n + lists.n; long bytes = 4L * n;
        if (bytes > size) { size = Math.max(bytes, 2 * size); if (buffer == 0) buffer = GL15C.glGenBuffers(); MatterGl.buffer(buffer, GL43C.GL_SHADER_STORAGE_BUFFER, size, GL15C.GL_DYNAMIC_DRAW); }
        ByteBuffer b = engine.stream.room((int) bytes); IntBuffer i = b.asIntBuffer(); i.put(head.a, 0, head.n).put(data.a, 0, data.n).put(lists.a, 0, lists.n);
        MatterStream.after(); engine.stream.to(buffer, 0, 0, (int) bytes); bind();
    }

    /** What the programs with bodies read. */
    void bind() { if (taken != 0) MatterGl.read(UNIT, taken); if (buffer != 0) GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, BUFFER, buffer); }

    /**
     * After the matter moved: what rounding left inside a body goes out through its nearest side. The bricks are those of the last drawing.
     *
     * @param m,n     the matter
     * @param scratch a volume nobody needs now
     */
    void out(int m, int n, int scratch) {
        MatterGl.Program q = engine.out; q.use(); MatterGl.read(0, engine.u); MatterGl.read(1, engine.a); MatterGl.read(2, scratch);
        List<Brick> on = touched; IntArray head = new IntArray(); for (Brick b : on) if (engine.grid.at[b.slot] == b) { head.add(b.slot); head.add(0); head.add(0); head.add(0); }
        int groups = head.n / ENTRY; if (groups == 0) return; data.n = lists.n = 0; send(head);
        MatterGl.write(0, m, MatterGl.RGBA16F); MatterGl.write(1, n, MatterGl.RGBA16F); MatterGl.write(2, scratch, MatterGl.RGBA16F);
        for (int w = 0; w < 3; w++) { q.i("WHAT", w); GL43C.glDispatchCompute(groups * 8, 1, 1); MatterGl.barrier(); }
        MatterGl.mark("out");
    }
}
