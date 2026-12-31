package ua.zentix.destruction.jolt;

import com.github.stephengold.joltjni.BodyCreationSettings;
import com.github.stephengold.joltjni.BodyInterface;
import com.github.stephengold.joltjni.BoxShape;
import com.github.stephengold.joltjni.BroadPhaseLayerInterfaceTable;
import com.github.stephengold.joltjni.JobSystem;
import com.github.stephengold.joltjni.JobSystemSingleThreaded;
import com.github.stephengold.joltjni.JobSystemThreadPool;
import com.github.stephengold.joltjni.Jolt;
import com.github.stephengold.joltjni.JoltPhysicsObject;
import com.github.stephengold.joltjni.ObjectLayerPairFilterTable;
import com.github.stephengold.joltjni.ObjectVsBroadPhaseLayerFilterTable;
import com.github.stephengold.joltjni.PhysicsSystem;
import com.github.stephengold.joltjni.Quat;
import com.github.stephengold.joltjni.RVec3;
import com.github.stephengold.joltjni.StaticCompoundShapeSettings;
import com.github.stephengold.joltjni.TempAllocator;
import com.github.stephengold.joltjni.TempAllocatorMalloc;
import com.github.stephengold.joltjni.Vec3;
import com.github.stephengold.joltjni.enumerate.EActivation;
import com.github.stephengold.joltjni.enumerate.EMotionType;
import com.github.stephengold.joltjni.enumerate.EOverrideMassProperties;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.List;
import java.util.function.IntConsumer;
import org.joml.Matrix3f;
import org.joml.Vector3f;
import ua.zentix.destruction.law.Column;
import ua.zentix.destruction.law.Split;
import ua.zentix.destruction.run.Boxes;
import ua.zentix.destruction.run.Hull;
import ua.zentix.destruction.run.Motion;
import ua.zentix.destruction.run.Piece;

/**
 * The physics side of an event: pieces as rigid bodies, standing blocks as fixed shapes, eight blocks a side, made only where a piece
 * can touch them in the next step and dropped soon after. Lives in a class loader of its own
 * ({@link ua.zentix.destruction.run.Physics}): nothing else may name it or a class of Jolt.
 */
public final class Solids implements Motion {
    private static final int FIXED = 0, MOVING = 1;
    private static boolean loaded;
    /**
     * Threads that help every fall with its bodies, made for the first fall with many, never where the machine has none to spare ({@link Split#help}).
     * How many they are changes nothing in what comes out: Jolt gives the same to the last bit.
     */
    private static JobSystem shared;

    private static synchronized JobSystem shared() {
        // room for as many falls at once as there are threads for laws
        if (shared == null) shared = new JobSystemThreadPool(8192, 32, Split.help());
        return shared;
    }

    /**
     * Sections of standing blocks at once. A fall sees 13 chunks each way ({@code Wreck.SEEN}), 26 by 26 sections and 48 of them up in the overworld, 32 448 in all: with what is
     * solid round that there are never more, however much falls. What pieces touch in one moment is a few hundred, so this is no more than a promise; unused room is a few bytes a body.
     */
    private static final int STANDING = 40_000;
    /** Room for craft beside them. */
    private static final int OTHERS = 1024;
    /** Steps a section stays when no piece can touch it any more: a piece that rocks on an edge would have it made anew each time. */
    private static final int KEPT = 30;

    private final PhysicsSystem physics = new PhysicsSystem();
    private final BodyInterface bodies;
    /** The same without locks, for reading between two steps, when nobody changes a body. */
    private final BodyInterface still;
    private final TempAllocator scratch = new TempAllocatorMalloc();
    private final JobSystem alone = new JobSystemSingleThreaded(2048);
    /** Pieces in a part of the work. */
    private static final int MANY = 256;
    private final Object[] keep;
    private final Long2IntOpenHashMap sections = new Long2IntOpenHashMap();
    private final Long2ObjectOpenHashMap<int[]> used = new Long2ObjectOpenHashMap<>();
    private final LongOpenHashSet stale = new LongOpenHashSet();
    private final Boxes boxes = new Boxes();
    private final Column.Full full;
    private int tick;
    /** Most sections at once so far, for the log. */
    private int most;

    /** Loads the native library once; throws {@link LinkageError} if this machine cannot. */
    public static synchronized void load(java.nio.file.Path library) {
        if (loaded) return;
        System.load(library.toAbsolutePath().toString());
        JoltPhysicsObject.startCleaner();
        Jolt.registerDefaultAllocator();
        Jolt.newFactory();
        Jolt.registerTypes();
        loaded = true;
    }

    public Solids(Column.Full full, float gravity, int most) {
        this.full = full;
        var layers = new BroadPhaseLayerInterfaceTable(2, 2);
        layers.mapObjectToBroadPhaseLayer(FIXED, FIXED);
        layers.mapObjectToBroadPhaseLayer(MOVING, MOVING);
        var pairs = new ObjectLayerPairFilterTable(2);
        pairs.enableCollision(MOVING, MOVING);
        pairs.enableCollision(FIXED, MOVING);
        var wide = new ObjectVsBroadPhaseLayerFilterTable(layers, 2, pairs, 2);
        keep = new Object[]{layers, pairs, wide};
        // pieces up to three times most and one (Collapse); Jolt throws when it has no room
        physics.init(most * 3 + 1 + STANDING + OTHERS, 0, 65536, 32768, layers, wide, pairs);
        physics.setGravity(0, -gravity, 0);
        bodies = physics.getBodyInterface();
        still = physics.getBodyInterfaceNoLock();
        sections.defaultReturnValue(-1);
    }

    // ---- standing blocks ----

    private static long key(int x, int y, int z) {
        return (long) (x & 0x1FFFFF) << 42 | (long) (y & 0x1FFFFF) << 21 | z & 0x1FFFFF;
    }

    @Override
    public void changed(int x, int y, int z) {
        long k = key(x >> 3, y >> 3, z >> 3);
        if (used.containsKey(k)) stale.add(k);
    }

    @Override
    public void changed() {
        stale.addAll(used.keySet());
    }

    @Override
    public void near(float x, float y, float z, float r) {
        for (int i = floor(x - r) >> 3; i <= floor(x + r) >> 3; i++) for (int j = floor(y - r) >> 3; j <= floor(y + r) >> 3; j++)
            for (int k = floor(z - r) >> 3; k <= floor(z + r) >> 3; k++) near(i, j, k);
    }

    private void near(int i, int j, int k) {
        long s = key(i, j, k);
        int[] u = used.get(s);
        if (u == null) {
            used.put(s, new int[]{tick, i, j, k});
            stale.add(s);
        } else u[0] = tick;
    }

    /**
     * By the box round its blocks, turned as it is, and not by a ball: the ball of a front thirty storeys high holds thousands of sections it cannot touch, most of them in the ground.
     */
    @Override
    public void near(List<Piece> all, float dt) {
        // sections not asked for before are taken up in the order of the pieces: they become bodies in that order
        LongArrayList[] more = new LongArrayList[Split.parts(all.size(), MANY)];
        Split.each(all.size(), MANY, (from, to, part) -> {
            LongArrayList found = more[part] = new LongArrayList();
            Matrix3f turn = new Matrix3f();
            Vector3f middle = new Vector3f(), way = new Vector3f();
            for (int k = from; k < to; k++) near(all.get(k), dt, found, turn, middle, way);
        });
        for (LongArrayList found : more) for (int c = 0; c < found.size(); c++) {
            long s = found.getLong(c);
            near((int) (s << 1 >> 43), (int) (s << 22 >> 43), (int) (s << 43 >> 43));
        }
    }

    private void near(Piece s, float dt, LongArrayList found, Matrix3f turn, Vector3f middle, Vector3f way) {
        // how far a block of it comes in the step, and a little for what a blow in it adds
        float more = .5f + (s.speed.length() + s.spin.length() * s.radius) * dt;
        turn.set(s.turn);
        turn.transform(s.mid, middle).add(s.at);
        // of the sides of the box: how far they reach along x, y, z
        float ex = more + reach(turn.m00(), turn.m10(), turn.m20(), s.half), ey = more + reach(turn.m01(), turn.m11(), turn.m21(), s.half), ez = more + reach(turn.m02(), turn.m12(), turn.m22(), s.half);
        for (int i = floor(middle.x - ex) >> 3; i <= floor(middle.x + ex) >> 3; i++) for (int j = floor(middle.y - ey) >> 3; j <= floor(middle.y + ey) >> 3; j++)
            for (int k = floor(middle.z - ez) >> 3; k <= floor(middle.z + ez) >> 3; k++) {
                // and how far a section reaches along the sides of the box: apart along one of them, they do not meet
                turn.transformTranspose(way.set(i * 8 + 4, j * 8 + 4, k * 8 + 4).sub(middle));
                if (Math.abs(way.x) > s.half.x + more + 4 * (Math.abs(turn.m00()) + Math.abs(turn.m01()) + Math.abs(turn.m02()))) continue;
                if (Math.abs(way.y) > s.half.y + more + 4 * (Math.abs(turn.m10()) + Math.abs(turn.m11()) + Math.abs(turn.m12()))) continue;
                if (Math.abs(way.z) > s.half.z + more + 4 * (Math.abs(turn.m20()) + Math.abs(turn.m21()) + Math.abs(turn.m22()))) continue;
                long at = key(i, j, k);
                int[] u = used.get(at);
                if (u != null) u[0] = tick;
                else found.add(at);
            }
    }

    private static float reach(float x, float y, float z, Vector3f half) {
        return Math.abs(x) * half.x + Math.abs(y) * half.y + Math.abs(z) * half.z;
    }

    private static int floor(float v) {
        return (int) Math.floor(v);
    }

    private void drop(long s) {
        int old = sections.remove(s);
        if (old < 0) return;
        bodies.removeBody(old);
        bodies.destroyBody(old);
    }

    private void build(long s) {
        drop(s);
        int[] u = used.get(s);
        if (u == null) return;
        int bx = u[1] << 3, by = u[2] << 3, bz = u[3] << 3;
        boxes.open(8, 8, 8);
        for (int y = 0; y < 8; y++) for (int z = 0; z < 8; z++) for (int x = 0; x < 8; x++) if (full.at(bx + x, by + y, bz + z)) boxes.put(x, y, z);
        boxes.cover();
        if (boxes.size == 0) return;
        var body = new BodyCreationSettings();
        shape(body, 0, 0, 0, 0);
        if (boxes.size == 1) {
            int[] b = boxes.at;
            body.setPosition(new RVec3(bx + b[0] + b[3] / 2f, by + b[1] + b[4] / 2f, bz + b[2] + b[5] / 2f));
        } else body.setPosition(new RVec3(bx, by, bz));
        body.setMotionType(EMotionType.Static);
        body.setObjectLayer(FIXED);
        body.setFriction(.55f);
        sections.put(s, bodies.createAndAddBody(body, EActivation.DontActivate));
    }

    /** Shape of the boxes, shrunk by {@code gap} on every side, moved by the given way; one standing box alone lies round its own middle. */
    private void shape(BodyCreationSettings body, float mx, float my, float mz, float gap) {
        int[] b = boxes.at;
        boolean middle = Math.abs(b[0] + b[3] / 2f + mx) + Math.abs(b[1] + b[4] / 2f + my) + Math.abs(b[2] + b[5] / 2f + mz) < 1e-3f;
        if (boxes.size == 1 && (middle || gap == 0)) {
            body.setShape(new BoxShape(b[3] / 2f - gap, b[4] / 2f - gap, b[5] / 2f - gap));
            return;
        }
        var all = new StaticCompoundShapeSettings();
        for (int i = 0; i < boxes.size; i++) {
            int o = i * 6;
            all.addShape(b[o] + b[o + 3] / 2f + mx, b[o + 1] + b[o + 4] / 2f + my, b[o + 2] + b[o + 5] / 2f + mz,
                    new BoxShape(b[o + 3] / 2f - gap, b[o + 4] / 2f - gap, b[o + 5] / 2f - gap));
        }
        body.setShape(all.create().get().getPtr());
    }

    // ---- pieces ----

    @Override
    public void add(Piece s) {
        int x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0, x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1;
        for (int k = 0; k < s.block.length; k++) {
            x0 = Math.min(x0, s.lx[k]);
            y0 = Math.min(y0, s.ly[k]);
            z0 = Math.min(z0, s.lz[k]);
            x1 = Math.max(x1, s.lx[k]);
            y1 = Math.max(y1, s.ly[k]);
            z1 = Math.max(z1, s.lz[k]);
        }
        boxes.open(x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1);
        for (int k = 0; k < s.block.length; k++) boxes.put(s.lx[k] - x0, s.ly[k] - y0, s.lz[k] - z0);
        boxes.cover();
        var body = new BodyCreationSettings();
        // lattice: a block's centre lies at whole numbers
        shape(body, x0 - .5f - s.cx, y0 - .5f - s.cy, z0 - .5f - s.cz, s.block.length > 1 ? .03f : .08f);
        body.setMotionType(EMotionType.Dynamic);
        body.setObjectLayer(MOVING);
        body.setPosition(new RVec3(s.at.x, s.at.y, s.at.z));
        body.setRotation(new Quat(s.turn.x, s.turn.y, s.turn.z, s.turn.w));
        body.setLinearVelocity(s.speed.x, s.speed.y, s.speed.z);
        body.setAngularVelocity(s.spin.x, s.spin.y, s.spin.z);
        body.setFriction(.5f);
        body.setRestitution(.05f);
        body.setLinearDamping(.02f);
        body.setAngularDamping(.25f);
        body.setOverrideMassProperties(EOverrideMassProperties.CalculateInertia);
        body.getMassPropertiesOverride().setMass(s.mass);
        s.body = bodies.createAndAddBody(body, EActivation.Activate);
    }

    @Override
    public void remove(Piece s) {
        if (s.body == -1) return;
        bodies.removeBody(s.body);
        bodies.destroyBody(s.body);
        s.body = -1;
    }

    @Override
    public void read(List<Piece> all, IntConsumer then) {
        Split.each(all.size(), MANY, (from, to, part) -> {
            RVec3 p = new RVec3();
            Quat q = new Quat();
            Vec3 l = new Vec3(), a = new Vec3();
            for (int k = from; k < to; k++) {
                read(all.get(k), p, q, l, a);
                then.accept(k);
            }
        });
    }

    private void read(Piece s, RVec3 p, Quat q, Vec3 l, Vec3 a) {
        still.getPositionAndRotation(s.body, p, q);
        still.getLinearAndAngularVelocity(s.body, l, a);
        s.at.set((float) p.xx(), (float) p.yy(), (float) p.zz());
        s.turn.set(q.getX(), q.getY(), q.getZ(), q.getW());
        s.speed.set(l.getX(), l.getY(), l.getZ());
        s.spin.set(a.getX(), a.getY(), a.getZ());
    }

    @Override
    public void speed(Piece s, Vector3f v) {
        bodies.setLinearVelocity(s.body, new Vec3(v.x, v.y, v.z));
    }

    // ---- bodies of others ----

    /** It does not fall here: its owner sees to that. Standing blocks hold it, so one that lies on the ground is crushed and not pushed through. */
    @Override
    public void put(Hull h) {
        if (h.changed || h.body == -1) {
            remove(h);
            h.changed = false;
            boxes.open(1, 1, 1);
            h.boxes(boxes);
            var all = new StaticCompoundShapeSettings();
            int[] b = boxes.at;
            float s = h.scale(), gap = .03f;
            var m = h.mid();
            for (int i = 0; i < boxes.size; i++) {
                int o = i * 6;
                all.addShape((b[o] + b[o + 3] / 2f - m.x()) * s, (b[o + 1] + b[o + 4] / 2f - m.y()) * s, (b[o + 2] + b[o + 5] / 2f - m.z()) * s,
                        new BoxShape(b[o + 3] / 2f * s - gap, b[o + 4] / 2f * s - gap, b[o + 5] / 2f * s - gap));
            }
            var body = new BodyCreationSettings();
            body.setShape(all.create().get().getPtr());
            body.setMotionType(EMotionType.Dynamic);
            body.setObjectLayer(MOVING);
            body.setFriction(.5f);
            body.setGravityFactor(0);
            body.setLinearDamping(0);
            body.setAllowSleeping(false);
            body.setOverrideMassProperties(EOverrideMassProperties.CalculateInertia);
            body.getMassPropertiesOverride().setMass(h.mass());
            h.body = bodies.createAndAddBody(body, EActivation.Activate);
        }
        var at = h.at();
        var turn = h.turn();
        var v = h.speed();
        bodies.setPositionAndRotation(h.body, new RVec3(at.x(), at.y(), at.z()), new Quat(turn.x(), turn.y(), turn.z(), turn.w()), EActivation.Activate);
        bodies.setLinearVelocity(h.body, new Vec3(v.x(), v.y(), v.z()));
        bodies.setAngularVelocity(h.body, new Vec3(0, 0, 0));
    }

    @Override
    public void read(Hull h) {
        RVec3 p = new RVec3();
        Quat q = new Quat();
        Vec3 l = new Vec3(), a = new Vec3();
        bodies.getPositionAndRotation(h.body, p, q);
        bodies.getLinearAndAngularVelocity(h.body, l, a);
        h.at().set((float) p.xx(), (float) p.yy(), (float) p.zz());
        h.turn().set(q.getX(), q.getY(), q.getZ(), q.getW());
        h.speed().set(l.getX(), l.getY(), l.getZ());
    }

    @Override
    public void remove(Hull h) {
        if (h.body == -1) return;
        bodies.removeBody(h.body);
        bodies.destroyBody(h.body);
        h.body = -1;
    }

    @Override
    public void step(float dt) {
        if (tick % KEPT == 0) sweep(KEPT);
        for (var it = stale.iterator(); it.hasNext(); ) {
            long s = it.nextLong();
            // what no piece can touch now is not worth making anew
            if (used.containsKey(s) && used.get(s)[0] < tick) {
                drop(s);
                used.remove(s);
            } else {
                if (sections.size() >= STANDING && !sections.containsKey(s)) {
                    sweep(1);
                    // it waits for the next step: a piece that sinks into it a little is pushed out again
                    if (sections.size() >= STANDING) continue;
                }
                build(s);
            }
            it.remove();
        }
        most = Math.max(most, sections.size());
        // for a few bodies the helpers would wake later than the work is done
        boolean lent = physics.getNumBodies() - sections.size() > MANY && Split.lend();
        try {
            physics.update(dt, 1, scratch, lent ? shared() : alone);
        } finally {
            if (lent) Split.back();
        }
        tick++;
    }

    /** Drops the sections no piece could touch for this many steps. */
    private void sweep(int steps) {
        for (var it = used.long2ObjectEntrySet().fastIterator(); it.hasNext(); ) {
            var e = it.next();
            if (tick - e.getValue()[0] < steps) continue;
            drop(e.getLongKey());
            it.remove();
        }
    }

    @Override
    public String holds() {
        return "bodies " + physics.getNumBodies() + " of " + physics.getMaxBodies() + ", sections of standing blocks " + sections.size() + ", at most " + most;
    }

    @Override
    public void close() {
        for (int b : sections.values()) {
            bodies.removeBody(b);
            bodies.destroyBody(b);
        }
        sections.clear();
        used.clear();
        java.util.Objects.requireNonNull(keep);
        physics.close();
        alone.close();
        scratch.close();
    }
}
