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
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import ua.zentix.destruction.run.Boxes;
import ua.zentix.destruction.run.Hull;
import ua.zentix.destruction.run.Motion;
import ua.zentix.destruction.run.Piece;

/**
 * The physics side of an event: pieces as rigid bodies, standing blocks as fixed shapes, eight blocks a side, made only where a piece
 * comes near and dropped when nothing has been there for a while. Lives in a class loader of its own
 * ({@link ua.zentix.destruction.run.Physics}): nothing else may name it or a class of Jolt.
 */
public final class Solids implements Motion {
    private static final int FIXED = 0, MOVING = 1;
    private static boolean loaded;
    /**
     * Threads that help every fall with its bodies; null where the machine has none to spare: four cores are the server's, the game's own and the laws' threads'.
     * How many they are changes nothing in what comes out: Jolt gives the same to the last bit.
     */
    private static JobSystem shared;
    private static final int HELP = Math.clamp((Runtime.getRuntime().availableProcessors() - 4) / 2, 0, 4);

    private final PhysicsSystem physics = new PhysicsSystem();
    private final BodyInterface bodies;
    private final TempAllocator scratch = new TempAllocatorMalloc();
    private final JobSystem jobs = shared == null ? new JobSystemSingleThreaded(2048) : shared;
    private final Object[] keep;
    private final Long2IntOpenHashMap sections = new Long2IntOpenHashMap();
    private final Long2ObjectOpenHashMap<int[]> used = new Long2ObjectOpenHashMap<>();
    private final LongOpenHashSet stale = new LongOpenHashSet();
    private final Boxes boxes = new Boxes();
    private final Full full;
    private final RVec3 p = new RVec3();
    private final Quat q = new Quat();
    private final Vec3 l = new Vec3(), a = new Vec3();
    private int tick;

    /** Loads the native library once; throws {@link LinkageError} if this machine cannot. */
    public static synchronized void load(java.nio.file.Path library) {
        if (loaded) return;
        System.load(library.toAbsolutePath().toString());
        JoltPhysicsObject.startCleaner();
        Jolt.registerDefaultAllocator();
        Jolt.newFactory();
        Jolt.registerTypes();
        // room for as many falls at once as there are threads for laws
        if (HELP > 0) shared = new JobSystemThreadPool(8192, 32, HELP);
        loaded = true;
    }

    public Solids(Full full, float gravity, int most) {
        this.full = full;
        var layers = new BroadPhaseLayerInterfaceTable(2, 2);
        layers.mapObjectToBroadPhaseLayer(FIXED, FIXED);
        layers.mapObjectToBroadPhaseLayer(MOVING, MOVING);
        var pairs = new ObjectLayerPairFilterTable(2);
        pairs.enableCollision(MOVING, MOVING);
        pairs.enableCollision(FIXED, MOVING);
        var wide = new ObjectVsBroadPhaseLayerFilterTable(layers, 2, pairs, 2);
        keep = new Object[]{layers, pairs, wide};
        // pieces up to three times most (Collapse), the rest for sections of standing blocks; Jolt throws when it has no room
        physics.init(most * 3 + 8192, 0, 65536, 32768, layers, wide, pairs);
        physics.setGravity(0, -gravity, 0);
        bodies = physics.getBodyInterface();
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
            for (int k = floor(z - r) >> 3; k <= floor(z + r) >> 3; k++) {
                long s = key(i, j, k);
                int[] u = used.get(s);
                if (u == null) {
                    used.put(s, new int[]{tick, i, j, k});
                    stale.add(s);
                } else u[0] = tick;
            }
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
        bodies.removeBody(s.body);
        bodies.destroyBody(s.body);
    }

    @Override
    public void read(Piece s) {
        bodies.getPositionAndRotation(s.body, p, q);
        bodies.getLinearAndAngularVelocity(s.body, l, a);
        s.at.set((float) p.xx(), (float) p.yy(), (float) p.zz());
        s.turn.set(q.getX(), q.getY(), q.getZ(), q.getW());
        s.speed.set(l.getX(), l.getY(), l.getZ());
        s.spin.set(a.getX(), a.getY(), a.getZ());
    }

    @Override
    public void speed(Piece s, org.joml.Vector3f v) {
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
        if (!stale.isEmpty()) {
            for (long s : stale) build(s);
            stale.clear();
        }
        physics.update(dt, 1, scratch, jobs);
        if (++tick % 300 == 0) {
            for (var it = used.long2ObjectEntrySet().fastIterator(); it.hasNext(); ) {
                var e = it.next();
                if (tick - e.getValue()[0] < 300) continue;
                drop(e.getLongKey());
                it.remove();
            }
        }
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
        if (jobs != shared) jobs.close();
        scratch.close();
    }
}
