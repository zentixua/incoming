package ua.zentix.incoming.work;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.strike.StrikeWorld;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.function.LongPredicate;

/**
 * While the server's thread stands and waits for one chunk, what our strikes ordered gives way to it: no new step of any other chunk begins in worlds where
 * we hold areas, and the survey of relief ({@code util/TerrainSurvey}) starts no new chunk. Nobody loses by it: with the server's thread every flight,
 * mob and player stands too.
 * <p>
 * Why it is needed. All worlds make their chunks on one small pool ({@code Util.backgroundExecutor}, processors less one), first come first served: a
 * chunk's order by ticket level holds only inside its own world. A player who steps through a portal asks for chunks nobody has made (the search for a portal,
 * then the player's own tick), and each of the dozens of steps of such a chunk stood in the pool behind the steps of the hundreds a raid had ordered in the
 * overworld. The same holds inside one world: {@code ServerChunkCache.getChunk} asks at level 33, behind every area of ours (27-32).
 * <p>
 * A step holds no other task's work: a chunk's task makes by itself whatever its neighbours still lack, and what another task has begun finishes without
 * that task. So a task may wait between two steps, as it does in vanilla's own queue. Where we hold no area, nothing changes.
 *
 * @param <T> what is held back: a chunk's generation task (tests: anything)
 */
public final class GiveWay<T> {
    /** The chunk map of a world, which holds its tasks here ({@code mixin/level/ChunkMapGiveWayMixin}). */
    public interface Holder {
        GiveWay<?> incoming$giveWay();
    }

    private record Held<T>(long chunk, T task) {}

    private final java.util.function.Consumer<T> run;
    private final Queue<Held<T>> held = new ArrayDeque<>();
    /** Chunks waited for now, innermost last: a wait runs the world's own tasks, and one of them may wait in its turn. {@link ChunkPos#INVALID_CHUNK_POS}: of another world. */
    private final LongList awaited = new LongArrayList();
    /** Whether anybody waits, for those who only ask. */
    private volatile boolean waiting;

    /** @param run starts a task again, from any thread */
    public GiveWay(java.util.function.Consumer<T> run) {
        this.run = run;
    }

    /** A task is about to go on (any thread): true if it stays here until the wait is over. */
    public synchronized boolean holds(long chunk, T task) {
        if (awaited.isEmpty() || awaited.contains(chunk)) return false;
        held.add(new Held<>(chunk, task));
        return true;
    }

    public boolean waiting() {
        return waiting;
    }

    void begin(long chunk) {
        synchronized (this) {
            awaited.add(chunk);
            waiting = true;
        }
        release(c -> c == chunk); // held back by the wait around this one
    }

    void end() {
        synchronized (this) {
            awaited.removeLong(awaited.size() - 1);
            if (!awaited.isEmpty()) return;
            waiting = false;
        }
        release(c -> true);
    }

    private void release(LongPredicate which) {
        List<T> go = new ArrayList<>();
        synchronized (this) {
            held.removeIf(h -> which.test(h.chunk) && go.add(h.task));
        }
        go.forEach(run);
    }

    /** The server's thread waits for {@code chunk} of {@code level} inside {@code wait}. */
    public static void around(ServerLevel level, long chunk, Runnable wait) {
        List<GiveWay<?>> ours = new ArrayList<>();
        for (ServerLevel l : level.getServer().getAllLevels()) {
            GiveWay<?> g = busy(l);
            if (g == null) continue;
            g.begin(l == level ? chunk : ChunkPos.INVALID_CHUNK_POS);
            ours.add(g);
        }
        try {
            wait.run();
        } finally {
            ours.forEach(GiveWay::end);
        }
    }

    /** Of a world where we hold areas. */
    private static @Nullable GiveWay<?> busy(ServerLevel level) {
        if (!level.hasData(ModAttachments.STRIKE_WORLD) || StrikeWorld.get(level).areas().size() == 0) return null;
        return of(level);
    }

    private static @Nullable GiveWay<?> of(ServerLevel level) {
        return (Object) level.getChunkSource().chunkMap instanceof Holder h ? h.incoming$giveWay() : null;
    }

    /** Whether the server's thread waits for a chunk now, with something of ours in {@code level} to hold back (any thread). */
    public static boolean waiting(ServerLevel level) {
        GiveWay<?> g = of(level);
        return g != null && g.waiting;
    }
}
