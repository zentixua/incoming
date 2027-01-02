package ua.zentix.fire.inside;

import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.fire.law.Cell;
import ua.zentix.fire.law.Fire;

/**
 * The law at work beside the tick, and the world as it has it there: copies of sections, which the server thread hands over. While {@link #runs} all of the law
 * is its thread's. The server thread gets it back between two units of a step ({@link #stop}), microseconds later, and the step goes on afterwards.
 */
final class Beside {
    /** What a law tells of a cell, in the order it does; the server thread carries it out. */
    enum Told {CHANGED, BURNS, GONE, FAINT, FORGOTTEN, OUT}

    interface Hears {
        void hear(Told what, Cell c);
    }

    /** Sections handed over in one unit of the tick's work. */
    private static final int PORTION = 64;
    /** A law that is not answered so long gives its thread back, s: the game is paused or closing. The place it asked for is as one not in memory. */
    private static final long PATIENCE = 5;

    /** A chunk as it was when the step began. {@code ready}: those round it are in memory too. */
    private record Stands(@Nullable LevelChunk chunk, boolean ready) {}

    private final ServerLevel level;
    private final BiomeManager climate;

    // ---- the law's thread reads them; the server thread changes them while no law runs or it waits ----
    private final Long2ObjectOpenHashMap<Stands> chunks = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<BlockWindow.Shot> shots = new Long2ObjectOpenHashMap<>();
    private long chunkAt, shotAt;
    private @Nullable Stands chunk;
    private BlockWindow.@Nullable Shot shot;
    /** Whether the step under way has been given what it will ask for. */
    private volatile boolean given;

    // ---- the job ----
    private @Nullable CompletableFuture<Void> job;
    /** The law is a job's. Set before there is one: its thread may be at work before the server thread has it in hand. */
    private boolean runs;
    /** Whoever sets it first has the job: its thread, or a tick that would not wait for one. */
    private AtomicBoolean begun = new AtomicBoolean();
    private volatile boolean halted, over;
    /** Nobody answered it. */
    private boolean left;
    /** The tick from which on this step waits for a thread, -1: it has one, or was at work on one last; one taken back before it had its world has not worked yet; and the last tick a copy was let go of in. */
    private int since = -1, changed = -1;
    private int steps;
    private final List<Cell> told = new ArrayList<>();
    private final ByteArrayList what = new ByteArrayList();
    /** Outside calls that need no answer: they are the law's when it is the server thread's again. */
    private final List<Runnable> orders = new ArrayList<>();

    // ---- what the law waits for ----
    private volatile boolean asks;
    private final LongLinkedOpenHashSet columns = new LongLinkedOpenHashSet(), sections = new LongLinkedOpenHashSet();

    Beside(ServerLevel level) {
        this.level = level;
        climate = level.getBiomeManager().withDifferentSource((x, y, z) -> {
            LevelChunk c = stands(x >> 2, z >> 2).chunk;
            return c == null ? level.getUncachedNoiseBiome(x, y, z) : c.getNoiseBiome(x, y, z);
        });
    }

    // ---- the server thread's ----

    boolean runs() {
        return runs;
    }

    /** A new step: chunks are asked for anew. */
    void next() {
        given = false;
        chunk = null;
        shot = null;
        since = -1;
        none();
        // most stand only round what burns, are never read and so have no age by the law
        steps++;
        shots.keySet().removeIf(this::due);
        LongOpenHashSet here = new LongOpenHashSet(), not = new LongOpenHashSet();
        chunks.replaceAll((at, was) -> {
            int x = ChunkPos.getX(at), z = ChunkPos.getZ(at);
            boolean ready = true;
            for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) ready &= there(x + i, z + k, here, not);
            return new Stands(level.getChunkSource().getChunkNow(x, z), ready);
        });
        // one that has gone is asked about while something burns at its edge, and a question costs a tick: let go of now and then, or a server at war keeps every chunk that ever burnt
        chunks.long2ObjectEntrySet().removeIf(e -> e.getValue().chunk == null && due(e.getLongKey()));
    }

    /** Once in 60 steps, each at a step of its own. */
    private boolean due(long at) {
        return (steps + (at * 0x9E3779B97F4A7C15L >>> 59)) % 60 == 0;
    }

    /** For tests. */
    boolean knows(ChunkPos at) {
        return chunks.containsKey(at.toLong());
    }

    private boolean there(int x, int z, LongOpenHashSet here, LongOpenHashSet not) {
        long at = ChunkPos.asLong(x, z);
        if (here.contains(at)) return true;
        if (not.contains(at)) return false;
        boolean is = level.getChunkSource().getChunkNow(x, z) != null;
        (is ? here : not).add(at);
        return is;
    }

    /** The step is done: what changes from now on is copied when the next one asks. */
    void rest() {
        given = false;
        none();
    }

    /** Sets the law to work on the rest of its step. */
    void start(Fire fire) {
        AtomicBoolean mine = begun = new AtomicBoolean();
        halted = over = left = false;
        runs = true;
        if (since < 0) since = level.getServer().getTickCount();
        job = WorkBudget.background("fire", () -> {
            if (!mine.compareAndSet(false, true)) return null;
            try {
                if (!given) given = look(fire);
                while (!halted && !left && !fire.work()) {}
            } finally {
                synchronized (this) {
                    over = true;
                    notifyAll();
                }
            }
            return null;
        });
    }

    /** No thread took the step up for so many ticks, however often it was given and taken back: all are busy with falls. */
    boolean waits(int ticks) {
        return since >= 0 && !(runs && begun.get()) && level.getServer().getTickCount() - since >= ticks;
    }

    /** Takes the law back, at the end of the unit it is at; its thread has not begun: at once. */
    void stop(Hears to) {
        if (!runs) return;
        synchronized (this) {
            halted = true;
            // one that has only asked for its world begins again when it is all there
            notifyAll();
        }
        // it never began: nothing will come of it
        if (begun.compareAndSet(false, true)) {
            job = CompletableFuture.completedFuture(null);
            over = true;
        } else if (given) {
            since = -1;
        }
        while (!over) {
            if (given) serve(Integer.MAX_VALUE);
            await();
        }
        done(to);
    }

    /** Until the law asks for something or has ended. */
    synchronized void await() {
        while (runs && !over && !(asks && (given || !halted))) {
            try {
                wait();
            } catch (InterruptedException e) {
                // the server is told to end: a unit is short, and nothing else may touch the law before
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /** Takes up what the law has done; false: it is still at it, and got what it waits for. */
    boolean collect(Hears to) {
        if (!over) return false;
        if (given) since = -1;
        done(to);
        return true;
    }

    private void done(Hears to) {
        CompletableFuture<Void> was = job;
        job = null;
        runs = false;
        // what failed in the law fails the tick, as if it had been done there
        if (was != null) was.join();
        for (int i = 0; i < told.size(); i++) to.hear(Told.values()[what.getByte(i)], told.get(i));
        told.clear();
        what.clear();
        List<Runnable> now = List.copyOf(orders);
        orders.clear();
        now.forEach(Runnable::run);
    }

    /** Does it now, or as soon as the law is the server thread's again. */
    void after(Runnable order) {
        if (!runs) order.run();
        else orders.add(order);
    }

    /** Gives the law what it waits for, so many sections; true: it waits for more. */
    boolean serve() {
        return serve(PORTION);
    }

    private boolean serve(int most) {
        return asks && give(most);
    }

    private synchronized boolean give(int most) {
        if (!asks) return false;
        // others may have copied the section in this tick, before the block became another
        if (changed == level.getServer().getTickCount()) BlockWindow.stale(level);
        changed = -1;
        for (long at : columns) stand(ChunkPos.getX(at), ChunkPos.getZ(at));
        columns.clear();
        for (int i = 0; i < most && !sections.isEmpty(); i++) {
            long at = sections.removeFirstLong();
            int x = SectionPos.x(at), y = SectionPos.y(at), z = SectionPos.z(at);
            if (shots.containsKey(at) || !stand(x, z).ready) continue;
            if (level.getChunkSource().getChunkNow(x, z) == null) {
                // it left since the step began. A copy of it would be all air, and without a word the law would ask again for every block
                chunks.put(ChunkPos.asLong(x, z), new Stands(stand(x, z).chunk, false));
                chunk = null;
            } else {
                shots.put(at, BlockWindow.shot(level, new BoundingBox(x << 4, y << 4, z << 4, (x << 4) + 15, (y << 4) + 15, (z << 4) + 15)));
            }
        }
        if (!sections.isEmpty()) return true;
        asks = false;
        notifyAll();
        return false;
    }

    private Stands stand(int x, int z) {
        long at = ChunkPos.asLong(x, z);
        Stands s = chunks.get(at);
        if (s != null) return s;
        LongOpenHashSet here = new LongOpenHashSet();
        boolean ready = true;
        for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) ready &= there(x + i, z + k, here, here);
        chunks.put(at, s = new Stands(level.getChunkSource().getChunkNow(x, z), ready));
        return s;
    }

    /** A chunk of the step under way or the last one, also when it is on its way out of memory. */
    @Nullable LevelChunk chunk(int x, int z) {
        Stands s = chunks.get(ChunkPos.asLong(x, z));
        return s == null ? null : s.chunk;
    }

    /** A block there is another: its section is copied anew. */
    void forget(int x, int y, int z) {
        long at = SectionPos.asLong(x >> 4, y >> 4, z >> 4);
        if (at == shotAt) shot = null;
        // a step that goes on needs it again: handed over before it does, or it would wait a tick for each, and where a town comes down it never got on
        drop(at);
        changed = level.getServer().getTickCount();
    }

    private void drop(long section) {
        if (shots.remove(section) != null && given) asks = sections.add(section) | asks;
    }

    /** The same of a whole chunk, and whether it is in memory. */
    void forget(int chunkX, int chunkZ) {
        shot = null;
        chunk = null;
        chunks.remove(ChunkPos.asLong(chunkX, chunkZ));
        for (int y = level.getMinSection(); y < level.getMaxSection(); y++) drop(SectionPos.asLong(chunkX, y, chunkZ));
        changed = level.getServer().getTickCount();
    }

    void clear() {
        none();
        shot = null;
        chunk = null;
        chunks.clear();
        shots.clear();
    }

    private void none() {
        asks = false;
        columns.clear();
        sections.clear();
    }

    // ---- the law's thread ----

    void tell(Told of, Cell c) {
        told.add(c);
        what.add((byte) of.ordinal());
    }

    boolean ready(int x, int z) {
        return stands(x >> 4, z >> 4).ready;
    }

    /** Null: its chunk is not ready. */
    @Nullable BlockState at(int x, int y, int z) {
        long at = SectionPos.asLong(x >> 4, y >> 4, z >> 4);
        BlockWindow.Shot s = shot;
        if (s == null || at != shotAt) {
            if (!ready(x, z)) return null;
            s = shots.get(at);
            if (s == null) {
                near(x >> 4, y >> 4, z >> 4);
                ask();
                s = shots.get(at);
                if (s == null) return null;
            }
            shot = s;
            shotAt = at;
        }
        return s.at(x, y, z);
    }

    /** Nothing stands over it there; a height that is just becoming another is told of like any change. */
    int top(int x, int z) {
        LevelChunk c = stands(x >> 4, z >> 4).chunk;
        return c == null ? Integer.MAX_VALUE : c.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
    }

    BiomeManager climate() {
        return climate;
    }

    private Stands stands(int x, int z) {
        long at = ChunkPos.asLong(x, z);
        if (chunk != null && at == chunkAt) return chunk;
        Stands s = chunks.get(at);
        if (s == null) {
            columns.add(at);
            ask();
            s = chunks.get(at);
            if (s == null) return new Stands(null, false);
        }
        chunkAt = at;
        return chunk = s;
    }

    private void near(int x, int y, int z) {
        for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) for (int j = -1; j <= 1; j++) want(x + i, y + j, z + k);
    }

    private void want(int x, int y, int z) {
        long at = SectionPos.asLong(x, y, z);
        if (shots.containsKey(at)) return;
        Stands s = chunks.get(ChunkPos.asLong(x, z));
        if (s == null || s.ready) sections.add(at);
    }

    /** Asks at once for all a step is likely to look at: a tick goes by with each question. Flames reach and glow into the sections round theirs. False: it was stopped first. */
    private boolean look(Fire fire) {
        LongOpenHashSet round = new LongOpenHashSet(), own = new LongOpenHashSet();
        for (Cell c : fire.active()) {
            int x = c.x >> 4, y = c.y >> 4, z = c.z >> 4;
            long at = SectionPos.asLong(x, y, z);
            if (c.stage() == Cell.Stage.BURNS) {
                if (round.add(at)) near(x, y, z);
                continue;
            }
            if (own.add(at)) want(x, y, z);
            // its sides
            for (int i = -1; i <= 1; i += 2) {
                if (c.x + i >> 4 != x && own.add(SectionPos.asLong(x + i, y, z))) want(x + i, y, z);
                if (c.y + i >> 4 != y && own.add(SectionPos.asLong(x, y + i, z))) want(x, y + i, z);
                if (c.z + i >> 4 != z && own.add(SectionPos.asLong(x, y, z + i))) want(x, y, z + i);
            }
        }
        if (!sections.isEmpty()) ask();
        return !asks && !left;
    }

    private void ask() {
        if (left) {
            columns.clear();
            sections.clear();
            return;
        }
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(PATIENCE);
        synchronized (this) {
            asks = true;
            notifyAll();
            while (asks && (given || !halted)) {
                long ms = TimeUnit.NANOSECONDS.toMillis(until - System.nanoTime());
                if (ms <= 0) {
                    left = true;
                    none();
                    break;
                }
                try {
                    wait(ms);
                } catch (InterruptedException e) {
                    throw new IllegalStateException("the laws are closed", e);
                }
            }
        }
    }
}
