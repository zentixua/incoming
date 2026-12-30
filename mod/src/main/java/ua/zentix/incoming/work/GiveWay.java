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
import java.util.concurrent.CompletableFuture;
import java.util.function.LongPredicate;

/**
 * While the server's thread stands and waits for one chunk, all other chunks of the worlds where we hold areas give way to it, those of players there too:
 * none begins a new step, and the survey of relief ({@code util/TerrainSurvey}) starts no new chunk there. With the server's thread every flight, mob and
 * player stands, so what is late by it is late for nobody in game time.
 * <p>
 * Why it is needed. All worlds make their chunks on one small pool ({@code Util.backgroundExecutor}, processors less one), first come first served: a
 * chunk's order by ticket level holds only inside its own world. A player who steps through a portal asks for chunks nobody has made (the search for a portal,
 * then the player's own tick), and each of the dozens of steps of such a chunk stood in the pool behind the steps of the hundreds a raid had ordered in the
 * overworld. The same holds inside one world: {@code ServerChunkCache.getChunk} asks at level 33, behind every area of ours (27-32).
 * <p>
 * A step holds no other task's work: a chunk's task makes by itself whatever its neighbours still lack, and what another task has begun finishes without
 * that task. So a task may wait between two steps, as it does in vanilla's own queue. What is in the pool already goes on. Where we hold no area, nothing changes.
 */
public final class GiveWay {
    /** The chunk map of a world, which holds this ({@code mixin/level/ChunkMapGiveWayMixin}). */
    public interface Holder {
        GiveWay incoming$giveWay();
    }

    private record Held(long chunk, CompletableFuture<Void> over) {}

    private final Queue<Held> held = new ArrayDeque<>();
    /** Chunks waited for now, innermost last: a wait runs the world's own tasks, and one of them may wait in its turn. {@link ChunkPos#INVALID_CHUNK_POS}: of another world. */
    private final LongList awaited = new LongArrayList();
    /** Whether anybody waits, for those who only ask. */
    private volatile boolean waiting;
    /** Steps held back since the world's start: for tests. */
    private int steps;

    /** The next step of a chunk is about to begin (any thread): what it must wait for first, null if it may go on. */
    public @Nullable CompletableFuture<Void> hold(long chunk) {
        if (!waiting) return null;
        synchronized (this) {
            if (awaited.isEmpty() || awaited.contains(chunk)) return null;
            CompletableFuture<Void> over = new CompletableFuture<>();
            held.add(new Held(chunk, over));
            steps++;
            return over;
        }
    }

    public boolean waiting() {
        return waiting;
    }

    /** Steps held back since the world's start: for tests. */
    public synchronized int steps() {
        return steps;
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
        List<CompletableFuture<Void>> go = new ArrayList<>();
        synchronized (this) {
            held.removeIf(h -> which.test(h.chunk) && go.add(h.over));
        }
        go.forEach(f -> f.complete(null));
    }

    /** The server's thread waits for {@code chunk} of {@code level} inside {@code wait}. */
    public static void around(ServerLevel level, long chunk, Runnable wait) {
        List<GiveWay> ours = new ArrayList<>();
        for (ServerLevel l : level.getServer().getAllLevels()) {
            GiveWay g = busy(l);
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
    private static @Nullable GiveWay busy(ServerLevel level) {
        if (!level.hasData(ModAttachments.STRIKE_WORLD) || StrikeWorld.get(level).areas().size() == 0) return null;
        return of(level);
    }

    public static @Nullable GiveWay of(ServerLevel level) {
        return (Object) level.getChunkSource().chunkMap instanceof Holder h ? h.incoming$giveWay() : null;
    }

    /** Whether the server's thread waits for a chunk now, with something of ours in {@code level} to hold back (any thread). */
    public static boolean waiting(ServerLevel level) {
        GiveWay g = of(level);
        return g != null && g.waiting;
    }
}
