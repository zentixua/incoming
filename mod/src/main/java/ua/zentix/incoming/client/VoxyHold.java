package ua.zentix.incoming.client;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.compat.HandleFailures;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * The far picture of the ruins, built by Voxy while the missile flies and kept back until the wave is there. Voxy is given the ruined blocks early and meshes them on
 * its own threads; of a held square of land the finished meshes wait here ({@code mixin/voxy/AsyncNodeManagerMixin}) and what it showed before stays on the screen. Let go, thousands of
 * them cost the moment of the burst an upload only: a city of 11 000 chunks takes every core for some twenty seconds to mesh.
 */
public final class VoxyHold {
    /** Squares of 2^this chunks: one section of Voxy's coarsest level, so that no section lies in two. */
    private static final int SQUARE = 5, COARSEST = 4;
    /** More than this is not kept, bytes. */
    private static final long MOST = 512L << 20;

    /** Voxy's methods, by its class as the game loaded it. */
    private record Calls(MethodHandle submitMesh, MethodHandle submitChildren, MethodHandle position, MethodHandle bytes, MethodHandle free, MethodHandle key, MethodHandle acquire,
                         MethodHandle release, MethodHandle level, MethodHandle x, MethodHandle z) {
        static Calls of(Class<?> manager) throws ReflectiveOperationException {
            ClassLoader loader = manager.getClassLoader();
            Class<?> built = Class.forName("me.cortex.voxy.client.core.rendering.building.BuiltSection", false, loader), buffer = Class.forName("me.cortex.voxy.common.util.MemoryBuffer", false, loader);
            Class<?> section = Class.forName("me.cortex.voxy.common.world.WorldSection", false, loader), engine = Class.forName("me.cortex.voxy.common.world.WorldEngine", false, loader);
            MethodHandles.Lookup l = MethodHandles.lookup();
            Method mesh = manager.getDeclaredMethod("submitGeometryResult", built), children = manager.getDeclaredMethod("submitChildChange", section);
            mesh.setAccessible(true);
            children.setAccessible(true);
            MethodType two = MethodType.methodType(void.class, Object.class, Object.class), number = MethodType.methodType(long.class, Object.class), part = MethodType.methodType(int.class, long.class);
            return new Calls(l.unreflect(mesh).asType(two), l.unreflect(children).asType(two), l.unreflectGetter(built.getField("position")).asType(number),
                    MethodHandles.filterReturnValue(l.unreflectGetter(built.getField("geometryBuffer")).asType(MethodType.methodType(Object.class, Object.class)),
                            l.findStatic(VoxyHold.class, "size", MethodType.methodType(long.class, MethodHandle.class, Object.class))
                                    .bindTo(l.unreflectGetter(buffer.getField("size")).asType(number))),
                    l.unreflect(built.getMethod("free")).asType(MethodType.methodType(void.class, Object.class)), l.unreflectGetter(section.getField("key")).asType(number),
                    l.unreflect(engine.getMethod("acquireIfExists", long.class)).asType(MethodType.methodType(Object.class, Object.class, long.class)),
                    l.unreflect(section.getMethod("release")).asType(MethodType.methodType(void.class, Object.class)), l.unreflect(engine.getMethod("getLevel", long.class)).asType(part),
                    l.unreflect(engine.getMethod("getX", long.class)).asType(part), l.unreflect(engine.getMethod("getZ", long.class)).asType(part));
        }

        /** The square a section lies in. */
        long square(long section) throws Throwable {
            int up = COARSEST - (int) level.invokeExact(section);
            return ChunkPos.asLong((int) x.invokeExact(section) >> up, (int) z.invokeExact(section) >> up);
        }
    }

    private static long size(MethodHandle of, @Nullable Object buffer) throws Throwable {
        return buffer == null ? 0 : (long) of.invokeExact(buffer);
    }

    /** What waits for one square: the newest mesh of each section, and the sections of which some eighth came or went. */
    private static final class Square {
        final Long2ObjectOpenHashMap<Object> meshes = new Long2ObjectOpenHashMap<>();
        final LongOpenHashSet children = new LongOpenHashSet();
    }

    private static final Long2ObjectOpenHashMap<Square> HELD = new Long2ObjectOpenHashMap<>();
    private static volatile @Nullable Object manager;
    private static @Nullable Calls calls;
    private static volatile boolean any;
    private static long bytes;

    private VoxyHold() {}

    static long square(int chunkX, int chunkZ) {
        return ChunkPos.asLong(chunkX >> SQUARE, chunkZ >> SQUARE);
    }

    /** Voxy began to draw. */
    public static synchronized void began(Object now) {
        drop();
        try {
            calls = Calls.of(now.getClass());
            manager = now;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            Incoming.LOG.warn("Voxy: far ruins cannot be made ready before a wave ({})", e.toString());
        }
    }

    /** Voxy stopped drawing. */
    public static synchronized void ended(Object was) {
        if (manager != was) return;
        drop();
        manager = null;
    }

    static synchronized boolean room() {
        return manager != null && bytes < MOST;
    }

    /** From now on what is new in this square is not shown. */
    static synchronized void hold(long square) {
        if (manager == null || HELD.containsKey(square)) return;
        HELD.put(square, new Square());
        any = true;
    }

    static synchronized boolean holds(long square) {
        return HELD.containsKey(square);
    }

    /** A mesh is ready; whether it stays here. Any thread. */
    public static boolean keeps(Object by, Object mesh) {
        if (!any || by != manager) return false;
        synchronized (VoxyHold.class) {
            if (by != manager || calls == null) return false;
            try {
                long at = (long) calls.position.invokeExact(mesh);
                Square s = HELD.get(calls.square(at));
                if (s == null) return false;
                free(s.meshes.put(at, mesh));
                bytes += (long) calls.bytes.invokeExact(mesh);
                return true;
            } catch (Throwable t) {
                throw HandleFailures.propagate(t);
            }
        }
    }

    /** The same for a section that got or lost an eighth: a tower's top must not go before the tower. */
    public static boolean keepsChildren(Object by, Object section) {
        if (!any || by != manager) return false;
        synchronized (VoxyHold.class) {
            if (by != manager || calls == null) return false;
            try {
                long at = (long) calls.key.invokeExact(section);
                Square s = HELD.get(calls.square(at));
                if (s != null) s.children.add(at);
                return s != null;
            } catch (Throwable t) {
                throw HandleFailures.propagate(t);
            }
        }
    }

    /** All that waits for this square is shown. {@code engine}: Voxy's world; {@code reader}: may read it from the disk. */
    static synchronized void release(long square, @Nullable Object engine, Executor reader) {
        Square s = HELD.remove(square);
        any = !HELD.isEmpty();
        if (s == null || calls == null || manager == null) return;
        Calls c = calls;
        Object to = manager;
        try {
            for (Object mesh : s.meshes.values()) {
                bytes -= (long) c.bytes.invokeExact(mesh);
                c.submitMesh.invokeExact(to, mesh);
            }
        } catch (Throwable t) {
            throw HandleFailures.propagate(t);
        }
        if (s.children.isEmpty() || engine == null) return;
        long[] children = s.children.toLongArray();
        reader.execute(() -> {
            for (long at : children) children(c, to, engine, at);
        });
    }

    private static void children(Calls c, Object to, Object engine, long at) {
        if (to != manager) return;
        try {
            Object section = (Object) c.acquire.invokeExact(engine, at);
            if (section == null) return;
            try {
                c.submitChildren.invokeExact(to, section);
            } finally {
                c.release.invokeExact(section);
            }
        } catch (Throwable t) {
            // the world was left meanwhile
            Incoming.LOG.debug("Voxy: far section not told of what it lost", t);
        }
    }

    /** What waits is of a strike that will not come. */
    static synchronized void forget(long square) {
        Square s = HELD.get(square);
        if (s == null) return;
        for (Object mesh : s.meshes.values()) free(mesh);
        s.meshes.clear();
    }

    private static void drop() {
        for (Square s : HELD.values()) for (Object mesh : s.meshes.values()) free(mesh);
        HELD.clear();
        any = false;
        bytes = 0;
    }

    private static void free(@Nullable Object mesh) {
        if (mesh == null || calls == null) return;
        try {
            bytes -= (long) calls.bytes.invokeExact(mesh);
            calls.free.invokeExact(mesh);
        } catch (Throwable t) {
            throw HandleFailures.propagate(t);
        }
    }

    static synchronized List<Long> squares() {
        return new ArrayList<>(HELD.keySet());
    }

    /** For the log. */
    static synchronized String state() {
        int meshes = 0;
        for (Square s : HELD.values()) meshes += s.meshes.size();
        return HELD.size() + " far squares held with " + meshes + " meshes, " + (bytes >> 20) + " MB";
    }
}
