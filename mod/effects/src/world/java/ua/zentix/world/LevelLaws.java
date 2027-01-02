package ua.zentix.world;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongMaps;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Cores;
import ua.zentix.laws.core.At;
import ua.zentix.laws.core.Engine;
import ua.zentix.laws.core.Held;
import ua.zentix.laws.core.Journal;
import ua.zentix.laws.core.Laws;
import ua.zentix.laws.core.Line;
import ua.zentix.laws.core.Unsaved;
import ua.zentix.laws.core.Writer;

/**
 * The engine in one world. It tells it what the game and the players change, hands it land, asks claims for it and does what it has worked out; the engine itself works on threads of its own and never
 * sees the world. With nothing under way it does nothing at all. Server thread, but where a method says otherwise.
 */
final class LevelLaws implements Keeper, AutoCloseable {
    /** Threads for the laws of all worlds: as many as today's laws of blasts and falls have. */
    private static final ThreadPoolExecutor WORKERS = Cores.pool("Zentix laws", Cores.laws(), Cores.Order.NOW);

    final ServerLevel level;
    private final Names names;
    private final Deeds deeds;
    private final Shelf shelf;
    final Journal journal;
    private final Engine engine;
    private final Hand hand;
    private final Away away;
    /** Which save each chunk in memory was last written as or read from ({@link Stamp}). */
    private final Long2LongMap stamps = Long2LongMaps.synchronize(new Long2LongOpenHashMap());
    /** What stood at each place before this tick first changed it. Told to the engine when the tick closes, or before anything is asked that must have it. */
    private final Map<BlockPos, BlockState> changes = new LinkedHashMap<>();
    private final Set<Long> reading = new HashSet<>();
    private final ConcurrentLinkedQueue<Away.Read> read = new ConcurrentLinkedQueue<>();
    private final AtomicInteger working = new AtomicInteger();
    private final AtomicBoolean asked = new AtomicBoolean();
    private boolean writing;
    private volatile boolean closed;

    static Path folder(ServerLevel level) {
        return DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT)).resolve("data").resolve("zentix_laws");
    }

    LevelLaws(ServerLevel level, Function<Names, Laws> laws) {
        this.level = level;
        Path folder = folder(level);
        names = new Names(folder.resolve("blocks"), level.getServer().getFixerUpper());
        deeds = new Deeds(folder.resolve("deeds"));
        shelf = new Shelf(folder, names, deeds);
        Laws of = laws.apply(names);
        engine = new Engine(of);
        journal = new Journal(shelf, of, engine);
        hand = new Hand(level, names, deeds);
        away = new Away(level, names, WORKERS, this::read);
        kick();
    }

    /** Something is given, or said to come: nothing follows within this call. */
    void give(Cause cause, long in, Function<Long, Laws.Mail> gift) {
        tell();
        journal.hear(new Line.Give(in, gift.apply(deeds.of(cause))));
        kick();
    }

    // ---- what the world tells ----

    /** Every change of a block of this world comes here, thousands in a tick. */
    void became(BlockPos at, BlockState was, BlockState is) {
        // a hand's own write is told by the writer; what follows from it beside that place is the game's
        if (hand.own(at) || engine.idle()) return;
        changes.putIfAbsent(at.immutable(), was);
    }

    /** All changes up to now, each place once: what stood there before the tick, and what stands there now with all it keeps. */
    private void tell() {
        if (changes.isEmpty()) return;
        Map<BlockPos, BlockState> all = new LinkedHashMap<>(changes);
        changes.clear();
        all.forEach((p, was) -> {
            long at = At.of(p.getX(), p.getY(), p.getZ());
            LevelChunk c = level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
            if (c == null) return;
            int before = names.of(was);
            Held now = hand.at(at);
            // put back within the tick: nobody could have met it
            if (before == now.code() && now.holds() == null) return;
            journal.hear(new Line.Set(at, before, now, stamp(c.getPos())));
        });
    }

    private long stamp(ChunkPos c) {
        return stamps.getOrDefault(c.toLong(), 0);
    }

    void loaded(LevelChunk c) {
        if (engine.idle() && !journal.unsaved.concerns(At.chunk(c.getPos().x, c.getPos().z))) return;
        journal.hear(new Line.Present(At.chunk(c.getPos().x, c.getPos().z), true));
        kick();
    }

    void unloaded(LevelChunk c) {
        if (!engine.idle()) {
            tell();
            journal.hear(new Line.Present(At.chunk(c.getPos().x, c.getPos().z), false));
        }
        stamps.remove(c.getPos().toLong());
    }

    /** Which save a chunk that comes into memory is. Any thread. */
    void comes(ChunkPos at, CompoundTag saved) {
        stamps.put(at.toLong(), Stamp.of(saved));
    }

    /** The game has made this copy of the chunk and will write it: all that is in it has to be told first. */
    void saving(ChunkPos at, CompoundTag copy) {
        away.saved(at);
        long c = At.chunk(at.x, at.z);
        tell();
        if (!engine.idle() || journal.unsaved.concerns(c)) {
            long stamp = Stamp.mark(copy);
            stamps.put(at.toLong(), stamp);
            journal.saving(c, stamp);
        } else {
            stamps.put(at.toLong(), Stamp.of(copy));
        }
    }

    @Override
    public void writing(ChunkPos at, CompoundTag chunk) {
        if (Stamp.of(chunk) > 0) journal.sure();
    }

    @Override
    public CompoundTag read(CompoundTag saved) {
        long c = At.chunk(saved.getInt("xPos"), saved.getInt("zPos"));
        if (!journal.unsaved.concerns(c)) return saved;
        Unsaved.Forward f = journal.unsaved.forward(c, Stamp.of(saved));
        if (f == null) return saved;
        List<Put> puts = new ArrayList<>();
        for (Unsaved.Op o : f.ops()) if (!o.item()) puts.add(new Put(At.x(o.at()), At.y(o.at()), At.z(o.at()), o.now().code(), Hand.tag(o.now().holds())));
        return Forward.of(saved, names, puts);
    }

    // ---- a tick ----

    /** What is due, for as long as there is time. */
    void work(BooleanSupplier time) {
        if (engine.idle()) return;
        tell();
        serve();
        Writer.write(journal, hand, time);
        hand.wake();
    }

    /** The tick is over. */
    void close(boolean record) {
        if (engine.idle() && !engine.holds()) return;
        tell();
        journal.tick();
        if (record) journal.record();
        kick();
    }

    /** Land and answers the laws wait for. In a tick and, as what they wait for is what makes an event late, between two ticks as well. */
    private void serve() {
        asked.set(false);
        if (closed) return;
        boolean any = false;
        for (Away.Read r; (r = read.poll()) != null; any = true) {
            long c = At.chunk(r.at().x, r.at().z);
            reading.remove(c);
            // it has come into memory meanwhile, and may have changed there
            if (level.getChunkSource().getChunkNow(r.at().x, r.at().z) == null) journal.hear(new Line.Land(c, r.stamp(), null, r.ground()));
        }
        List<Long> wanted = engine.wanted();
        if (!wanted.isEmpty()) {
            tell();
            for (long c : wanted) {
                ChunkPos at = new ChunkPos(At.cx(c), At.cz(c));
                LevelChunk now = level.getChunkSource().getChunkNow(at.x, at.z);
                if (now != null) {
                    journal.hear(new Line.Land(c, stamp(at), null, Ground.of(names, now)));
                    any = true;
                } else if (reading.add(c)) away.read(at).thenAccept(r -> {
                    read.add(r);
                    call();
                });
            }
        }
        List<Laws.Ask> asks = engine.asked();
        if (!asks.isEmpty()) {
            answer(asks);
            any = true;
        }
        if (any) kick();
    }

    private void answer(List<Laws.Ask> asks) {
        Map<Long, List<BlockPos>> by = new HashMap<>();
        for (Laws.Ask a : asks) by.computeIfAbsent(a.deed(), d -> new ArrayList<>()).add(Hand.pos(a.at()));
        by.forEach((deed, at) -> {
            Set<BlockPos> may = new HashSet<>(hand.may(deed, at));
            for (BlockPos p : at) journal.hear(new Line.Answer(deed, At.of(p.getX(), p.getY(), p.getZ()), !may.contains(p)));
        });
    }

    // ---- workers ----

    /** The world's thread is to look in when it has time. Any thread. */
    private void call() {
        if (!closed && asked.compareAndSet(false, true)) level.getServer().execute(this::serve);
    }

    /** Any thread. */
    private void kick() {
        if (closed || working.get() >= Cores.laws()) return;
        working.incrementAndGet();
        WORKERS.execute(() -> {
            try {
                while (!closed && engine.work()) {
                    if (!engine.wanted().isEmpty() || !engine.asked().isEmpty()) call();
                    // one answer may have let others go on
                    kick();
                }
            } catch (RuntimeException | Error e) {
                Base.LOG.error("A law failed in {}; what was given goes no further", level.dimension().location(), e);
            } finally {
                working.decrementAndGet();
            }
        });
    }

    /** The world closes after its last save: all that runs is kept whole and goes on at the next start. */
    @Override
    public void close() {
        closed = true;
        journal.record();
        journal.close();
        shelf.close();
        deeds.close();
        names.close();
    }
}
