package ua.zentix.incoming.client;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.map.VoxyCells;
import ua.zentix.incoming.compat.HandleFailures;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.concurrent.Executor;

/**
 * The far picture of the ruins, built by Voxy while the missile flies and kept back until the wave is there. Voxy is given the ruined blocks early and meshes them on
 * its own threads; of a held square of land the finished meshes wait here ({@code mixin/voxy/AsyncNodeManagerMixin}) and what it showed before stays on the screen. Let go, thousands of
 * them cost the moment of the burst an upload only: a city of 11 000 chunks takes every core for some twenty seconds to mesh.
 * <p>
 * A square may hold two pictures ({@link #second}): without what is new in the ruins, for the blow, and whole, for the time the front has passed ({@link #pass}). Both go section by section.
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

        boolean passed(long section, Passed by) throws Throwable {
            int l = (int) level.invokeExact(section);
            return by.test((int) x.invokeExact(section) << l + 1, (int) z.invokeExact(section) << l + 1, 2 << l);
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

    /** The newest mesh of each section, and the sections of which some eighth came or went. */
    private static final class Picture {
        final Long2ObjectOpenHashMap<Object> meshes = new Long2ObjectOpenHashMap<>();
        final LongOpenHashSet children = new LongOpenHashSet();
    }

    /** What waits for one square; {@code whole}: what came since the second picture was begun, null before. */
    private static final class Square {
        Picture first = new Picture();
        @Nullable Picture whole;
        /** All of the first is on the screen. */
        boolean shown;
        /** Or as much of it as this says; {@code gone}: where all of its houses have broken. */
        @Nullable Passed blown, gone;
        /** Whose it is: another strike's over the same land has another number ({@link #hold}). */
        int number;
        /** Chunks whose first picture came when the second was begun ({@link #late}). */
        final LongOpenHashSet late = new LongOpenHashSet();
        /** How far the front was when the second was last looked through. */
        @Nullable Passed front;
        /** Strikes whose ruins joined those of an earlier one here. */
        int joined;

        Picture newest() {
            return whole != null ? whole : first;
        }

        /** The first picture of this land is on the screen. */
        boolean out(int chunkX, int chunkZ, int chunks) {
            return shown || blown != null && blown.test(chunkX, chunkZ, chunks);
        }

        /** And no house stands there any more that is still to change: a section told that it has lost an eighth loses all under it, a tower's top as well. */
        boolean allOut(int chunkX, int chunkZ, int chunks) {
            return shown || gone != null && gone.test(chunkX, chunkZ, chunks);
        }

        /** The same of a chunk, by Voxy's smallest section. */
        boolean out(int chunkX, int chunkZ) {
            return out(chunkX & ~1, chunkZ & ~1, 2) || front != null && front.test(chunkX & ~1, chunkZ & ~1, 2);
        }
    }

    /** Whether the front has passed a square of so many chunks with this lowest corner. */
    interface Passed {
        boolean test(int chunkX, int chunkZ, int chunks);
    }

    private static final Long2ObjectOpenHashMap<Square> HELD = new Long2ObjectOpenHashMap<>();
    private static volatile @Nullable Object manager;
    private static @Nullable Calls calls;
    private static volatile boolean any;
    private static long bytes;

    private VoxyHold() {}

    public static long square(int chunkX, int chunkZ) {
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

    private static int numbers;

    /**
     * From now on what is new in this square is not shown. The number that is given back names this strike's hold of it: once another strike has begun the square anew, the first has nothing more to
     * show there, and would let go what is the other's.
     */
    static synchronized int hold(long square, @Nullable Object engine, Executor reader) {
        if (manager == null) return 0;
        Square had = HELD.get(square);
        if (had == null) {
            HELD.put(square, had = new Square());
            had.number = ++numbers;
        }
        else if (had.shown || had.blown != null) {
            // half a square that has changed: the rest goes too, for a moment without what stood there
            if (!had.shown) show(had.first, null, null, engine, reader);
            // the wave of another strike is still over it: what that one leaves is shown with the first picture of this
            had.first = had.newest();
            had.whole = null;
            had.front = null;
            had.joined++;
            had.shown = false;
            had.blown = had.gone = null;
            had.number = ++numbers;
            had.late.clear();
        }
        any = true;
        return had.number;
    }

    /** What comes for this square from now on belongs to its second picture. */
    static synchronized void second(long square) {
        Square s = HELD.get(square);
        if (s != null && s.whole == null && !s.shown && s.blown == null) s.whole = new Picture();
    }

    /**
     * This chunk's first picture comes only now, for the player has moved: where the second is begun, it goes among the first all the same, or straight to the screen if those are there. What is new
     * beside it is then seen a little early; kept back, its house would stand till the front has passed.
     */
    static synchronized void late(int chunkX, int chunkZ) {
        Square s = HELD.get(square(chunkX, chunkZ));
        if (s != null && s.whole != null) s.late.add(ChunkPos.asLong(chunkX, chunkZ));
    }

    private static boolean late(Calls c, Square s, long section) throws Throwable {
        return !s.late.isEmpty() && c.passed(section, (x, z, n) -> {
            for (long chunk : s.late) if (ChunkPos.getX(chunk) >= x && ChunkPos.getX(chunk) < x + n && ChunkPos.getZ(chunk) >= z && ChunkPos.getZ(chunk) < z + n) return true;
            return false;
        });
    }

    /** The same by Voxy's smallest section, two chunks wide: what is given for such a chunk is seen with the first picture ({@link #keeps}), and a recording has to say so. */
    private static boolean late(Square s, int chunkX, int chunkZ) {
        for (long chunk : s.late) if (ChunkPos.getX(chunk) >> 1 == chunkX >> 1 && ChunkPos.getZ(chunk) >> 1 == chunkZ >> 1) return true;
        return false;
    }

    /** For the lab: a mesh of this chunk is kept back. */
    static synchronized boolean waits(int chunkX, int chunkZ) {
        Square s = HELD.get(square(chunkX, chunkZ));
        if (s == null || calls == null) return false;
        try {
            Passed here = (x, z, n) -> n == 2 && chunkX >= x && chunkX < x + n && chunkZ >= z && chunkZ < z + n;
            if (!s.out(chunkX, chunkZ)) for (long at : s.first.meshes.keySet()) if (calls.passed(at, here)) return true;
            if (s.whole != null && !s.late.isEmpty()) for (long at : s.whole.meshes.keySet()) if (calls.passed(at, here) && late(calls, s, at)) return true;
            return false;
        } catch (Throwable t) {
            throw HandleFailures.propagate(t);
        }
    }

    /** The first picture of the square is still kept back. */
    static synchronized boolean holds(long square, int number) {
        Square s = HELD.get(square);
        return s != null && s.number == number && !s.shown;
    }

    /** What Voxy is given for a chunk now: 0 is shown when it is ready, an odd number belongs to the first picture kept back, an even one to
     * the second. Any thread. */
    public static int picture(int chunkX, int chunkZ) {
        if (!any) return 0;
        synchronized (VoxyHold.class) {
            Square s = HELD.get(square(chunkX, chunkZ));
            return s == null ? 0 : 2 * s.joined + (s.whole == null || late(s, chunkX, chunkZ) ? 1 : 2);
        }
    }

    /** Nothing kept back for this square is seen yet. */
    public static synchronized boolean hidesAll(long square) {
        Square s = HELD.get(square);
        return s != null && !s.shown && s.blown == null;
    }

    /** Whether what was given for a chunk as this {@link #picture} is still kept back. */
    public static synchronized boolean hides(int chunkX, int chunkZ, int picture) {
        Square s = HELD.get(square(chunkX, chunkZ));
        if (s == null) return false;
        if ((picture & 1) != 0 || picture <= 2 * s.joined || s.whole == null || late(s, chunkX, chunkZ)) return !s.out(chunkX, chunkZ);
        return !s.out(chunkX, chunkZ) || s.front == null || !s.front.test(chunkX, chunkZ, 1);
    }

    /** A mesh is ready; whether it stays here. Any thread. */
    public static boolean keeps(Object by, Object mesh) {
        if (!any || by != manager || SUBMITTING.get()) return false;
        synchronized (VoxyHold.class) {
            if (by != manager || calls == null) return false;
            try {
                long at = (long) calls.position.invokeExact(mesh);
                Square s = HELD.get(calls.square(at));
                if (s == null) return false;
                boolean late = late(calls, s, at);
                if (late) free(s.whole.meshes.remove(at));
                if ((late || s.whole == null) && calls.passed(at, s::out)) return false;
                free((late ? s.first : s.newest()).meshes.put(at, mesh));
                bytes += (long) calls.bytes.invokeExact(mesh);
                return true;
            } catch (Throwable t) {
                throw HandleFailures.propagate(t);
            }
        }
    }

    /** The same for a section that got or lost an eighth: a tower's top must not go before the tower. */
    public static boolean keepsChildren(Object by, Object section) {
        if (!any || by != manager || SUBMITTING.get()) return false;
        synchronized (VoxyHold.class) {
            if (by != manager || calls == null) return false;
            try {
                long at = (long) calls.key.invokeExact(section);
                Square s = HELD.get(calls.square(at));
                if (s == null) return false;
                boolean late = late(calls, s, at);
                if ((late || s.whole == null) && calls.passed(at, s::allOut)) return false;
                (late ? s.first : s.newest()).children.add(at);
                return true;
            } catch (Throwable t) {
                throw HandleFailures.propagate(t);
            }
        }
    }

    /**
     * Of the first picture, what {@code by} says is shown: the sections in which the first house is about to break. Each goes at its own time, as the front crosses a square for a second and more,
     * and where the far picture has changed our own pieces stand for its houses. What lost an eighth is told so where {@code gone} says that the last has changed.
     */
    static synchronized void blow(long square, int number, Passed by, Passed gone, @Nullable Object engine, Executor reader) {
        Square s = HELD.get(square);
        if (s == null || s.number != number || s.shown) return;
        s.blown = by;
        s.gone = gone;
        show(s.first, by, gone, engine, reader);
    }

    /** All of the first picture is shown; the second, where there is one, stays. {@code engine}: Voxy's world; {@code reader}: may read it from the disk. */
    static synchronized void blow(long square, int number, @Nullable Object engine, Executor reader) {
        Square s = HELD.get(square);
        if (s == null || s.number != number) return;
        if (s.whole == null) release(square, engine, reader);
        else if (!s.shown) {
            s.shown = true;
            show(s.first, null, null, engine, reader);
        }
    }

    /** Of the second picture, what the front has passed is shown, small sections before large ones. True: nothing is left of it. */
    static synchronized boolean pass(long square, int number, Passed by, @Nullable Object engine, Executor reader) {
        Square s = HELD.get(square);
        if (s == null || s.number != number) return true;
        if (s.whole == null) return s.shown;
        if (!s.shown && s.blown == null) return false;
        s.front = by;
        if (by.test(ChunkPos.getX(square) << SQUARE, ChunkPos.getZ(square) << SQUARE, 1 << SQUARE)) {
            release(square, engine, reader);
            return true;
        }
        // where nothing broke the first picture was not shown yet
        show(s.first, by, by, engine, reader);
        show(s.whole, by, by, engine, reader);
        return false;
    }

    /** All that waits for this square is shown. */
    static synchronized void release(long square, @Nullable Object engine, Executor reader) {
        Square s = HELD.remove(square);
        any = !HELD.isEmpty();
        if (s == null) return;
        show(s.first, null, null, engine, reader);
        if (s.whole != null) show(s.whole, null, null, engine, reader);
    }

    /** {@code by}: only the meshes of these sections, {@code told}: and the changed eighths of these; null: all. */
    private static void show(Picture p, @Nullable Passed by, @Nullable Passed told, @Nullable Object engine, Executor reader) {
        if (calls == null || manager == null) return;
        Calls c = calls;
        Object to = manager;
        LongArrayList changed = new LongArrayList();
        try {
            for (var all = p.meshes.long2ObjectEntrySet().fastIterator(); all.hasNext(); ) {
                var e = all.next();
                if (by != null && !c.passed(e.getLongKey(), by)) continue;
                Object mesh = e.getValue();
                all.remove();
                bytes -= (long) c.bytes.invokeExact(mesh);
                SUBMITTING.set(true);
                try {
                    c.submitMesh.invokeExact(to, mesh);
                } finally {
                    SUBMITTING.set(false);
                }
            }
            for (var all = p.children.iterator(); all.hasNext(); ) {
                long at = all.nextLong();
                if (told != null && !c.passed(at, told)) continue;
                all.remove();
                changed.add(at);
            }
        } catch (Throwable t) {
            throw HandleFailures.propagate(t);
        }
        if (changed.isEmpty() || engine == null) return;
        reader.execute(() -> {
            if (!VoxyCells.enter(engine)) return;
            SUBMITTING.set(true);
            try {
                for (long at : changed) children(c, to, engine, at);
            } finally {
                SUBMITTING.set(false);
                VoxyCells.leave(engine);
            }
        });
    }

    /** This thread hands over what was let go: it passes though its square still holds the second picture. */
    private static final ThreadLocal<Boolean> SUBMITTING = ThreadLocal.withInitial(() -> false);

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

    private static void drop() {
        for (Square s : HELD.values()) {
            for (Object mesh : s.first.meshes.values()) free(mesh);
            if (s.whole != null) for (Object mesh : s.whole.meshes.values()) free(mesh);
        }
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

    /** For the log. */
    static synchronized String state() {
        int meshes = 0;
        for (Square s : HELD.values()) meshes += s.first.meshes.size() + (s.whole == null ? 0 : s.whole.meshes.size());
        return HELD.size() + " far squares held with " + meshes + " meshes, " + (bytes >> 20) + " MB";
    }
}
