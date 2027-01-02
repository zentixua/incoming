package ua.zentix.world;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.LongFunction;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Cores;
import ua.zentix.laws.core.At;
import ua.zentix.laws.core.Bent;
import ua.zentix.laws.core.Bits;
import ua.zentix.laws.core.Engine;
import ua.zentix.laws.core.Held;
import ua.zentix.laws.core.Journal;
import ua.zentix.laws.core.Laws;
import ua.zentix.laws.core.Line;
import ua.zentix.laws.core.Loose;
import ua.zentix.laws.core.Unsaved;
import ua.zentix.laws.core.View;
import ua.zentix.laws.core.Write;
import ua.zentix.laws.core.Writer;
import ua.zentix.laws.run.Run;
import ua.zentix.laws.said.Voice;
import ua.zentix.laws.v1.Deed;

/**
 * The engine in one world. It tells it what the game and the players change, hands it land, asks claims for it and does what it has worked out; the engine itself works on threads of its own and never
 * sees the world. With nothing under way it does nothing at all. Server thread, but where a method says otherwise.
 */
final class LevelLaws implements Keeper {
    /** Threads for the laws of all worlds: as many as today's laws of blasts and falls have. */
    private static final ThreadPoolExecutor WORKERS = Cores.pool("Zentix laws", Cores.bursts(), Cores.Order.NOW);

    final ServerLevel level;
    final Names names;
    private final Deeds deeds;
    private final Substances substances;
    private final Shelf shelf;
    final Journal journal;
    final Engine engine;
    final Hand hand;
    /** Who answers mods here. */
    final Voice voice;
    /** What goes or weakens without a burst. */
    final Hold hold;
    /** Said on other threads, and heard before the tick is over. */
    private final ConcurrentLinkedQueue<Runnable> said = new ConcurrentLinkedQueue<>();
    private final Away away;
    /** Which copy of a chunk is on the disk ({@link Stamp}), and of those whose newer copy is still on its way there, which that is. Of chunks in memory. */
    private final Map<Long, Long> onDisk = new ConcurrentHashMap<>(), onWay = new ConcurrentHashMap<>();
    /** What lies about in the chunks. */
    final Things things = new Things(this);
    /** What stood at each place before this tick first changed it. Told to the engine when the tick closes, or before anything is asked that must have it. */
    private Map<BlockPos, BlockState> changes = new LinkedHashMap<>(), spare = new LinkedHashMap<>();
    /** At rest: what this very tick has changed, for who says in the same tick that it was he ({@link ua.zentix.laws.v1.Laws#touched}). */
    private final LongArrayList lately = new LongArrayList();
    private final List<BlockState> latelyWas = new ArrayList<>();
    /** Chunks in memory, by the game's number; and those the engine was told of, by its own. */
    private final LongOpenHashSet loaded = new LongOpenHashSet();
    private final Set<Long> present = new HashSet<>();
    private final Set<Long> reading = new HashSet<>();
    /** Chunks in memory the laws wait for, whose save is still on its way to the disk. */
    private final Set<Long> waits = ConcurrentHashMap.newKeySet();
    private final ConcurrentLinkedQueue<Away.Read> read = new ConcurrentLinkedQueue<>();
    private final AtomicInteger working = new AtomicInteger();
    private final AtomicLong faults = new AtomicLong();
    private final AtomicBoolean called = new AtomicBoolean();
    /** Since the world was opened. */
    private int ticks;
    /** Ticks after a start in which land that players or tickets hold is in memory again: ten seconds, a guess. */
    private static final int COMES_BACK = 200;
    /** Something is under way: else no change is worth a look. */
    private boolean goes;
    /** Land that is not in memory and has something to be written to it. With nothing else under way the engine rests until some of it is there. */
    private Set<Long> owed = Set.of();
    /** At rest: land where what was laid lies loose yet. What changes there is told when something begins, or when the world is saved. */
    private Set<Long> rubble = Set.of();
    /** Chunks that were brought forward as they were read. */
    private final Set<Long> forward = ConcurrentHashMap.newKeySet();
    /** Chunks that came from a save nobody here knows. */
    private final Set<Long> strange = ConcurrentHashMap.newKeySet();
    /** Land that was found changed since the world was opened. */
    private final Set<Long> found = new HashSet<>();
    /** The last tick before the world was opened. */
    private final long opened;
    /** Gone out of memory, and its save is not known to be sure yet: kept in {@link #onDisk} until then. */
    private final Set<Long> last = ConcurrentHashMap.newKeySet();
    /** Gone out of memory in this tick. */
    private final List<ChunkPos> left = new ArrayList<>();
    private volatile boolean closed;
    /** For the measurement: nanoseconds of the world's thread, by what they went to. */
    final long[] took = new long[Took.values().length];

    /** Whether that land is in memory. */
    boolean there(long n) {
        return loaded.contains(ChunkPos.asLong(At.cx(n), At.cz(n)));
    }

    /** Changes told. */
    long told;

    enum Took { LAND, CHANGES, CLAIMS, WRITE, TICK, FLIES, SAVING, RECORD }

    private void took(Took what, long since) {
        took[what.ordinal()] += System.nanoTime() - since;
    }

    static Path folder(ServerLevel level) {
        return DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT)).resolve("data").resolve("zentix_laws");
    }

    LevelLaws(ServerLevel level, BiFunction<Names, Substances, Run> laws) {
        this.level = level;
        Path folder = folder(level);
        names = new Names(folder.resolve("blocks"), level.getServer().getFixerUpper());
        deeds = new Deeds(folder.resolve("deeds"));
        substances = new Substances(folder.resolve("substances"));
        shelf = new Shelf(folder, names, deeds, substances);
        Run of = laws.apply(names, substances);
        engine = new Engine(of);
        journal = new Journal(shelf, of, engine);
        if (journal.older > 0) Base.LOG.warn("What the engine has saved in {} is of an older version ({}) and goes aside: what was still flying or falling when the world was closed is not there any more, all else is", level.dimension().location(), journal.older);
        // the log does not say of which version it is: a record does, so there is always one before it
        if (!shelf.has("record")) journal.record();
        deeds.keep(engine.deeds(), engine.world());
        opened = engine.world();
        voice = new Voice(new Spoken(this, deeds), engine, of.facts, deeds.said());
        hold = new Hold(level, names, this);
        hand = new Hand(level, names, deeds, things, n -> onDisk.getOrDefault(n, 0L), this);
        away = new Away(level, names, WORKERS, this::read);
        rests();
        // what was foreseen before the world closed is foreseen anew by whoever brings it
        voice.deeds(WorldLaws.AHEAD.toString()).forEach(Deed::end);
        rests();
        if (goes || !owed.isEmpty()) Base.LOG.info("The laws go on in {} at tick {}: {} chunks were being worked on when the world closed", level.dimension().location(), engine.world(), journal.unsaved.chunks().size());
    }

    /** Whether there is anything to do in this world as it is now. */
    private void rests() {
        boolean went = goes;
        owed = engine.still() ? engine.owed() : Set.of();
        // a worker may have ended the last step since the land was last let go: at rest nobody would tell of a change to it
        goes = !engine.still() || owed.stream().anyMatch(hand::near) || engine.holds();
        if (went && !goes) journal.hear(new Line.Rests());
        rubble = goes ? Set.of() : engine.rubble();
        if (went && !goes) rest = ticks;
    }

    /** The tick since which nothing is under way; after a start the first. */
    private int rest;
    /** Longer than a building stays awake ({@code Buildings.SLEEPS}). */
    private static final int ASLEEP = 200;

    /** At once on the world's thread, else before its tick is over. Any thread. */
    void soon(Runnable r) {
        if (level.getServer().isSameThread()) r.run();
        else said.add(r);
    }

    ua.zentix.laws.v1.Cause speaks(Cause cause) {
        return deeds.speaks(cause);
    }

    /** A line of the language. */
    void hear(Line l) {
        if (!goes) {
            begins();
            for (int k = 0; k < latelyWas.size(); k++) changes.putIfAbsent(BlockPos.of(lately.getLong(k)), latelyWas.get(k));
        }
        tell();
        journal.hear(l);
    }

    /** What holds from now on; at rest nothing begins for it. */
    void rule(Line.Rule r) {
        journal.hear(r);
    }

    /** Whether a mod's guard keeps this from the deed and has not been asked when it was worked out: then this land was not in memory. */
    boolean kept(Laws.Ask a) {
        return engine.answer(a) == null && voice.keeps(a);
    }

    /** Which chunks are in memory has to be known for the tick in which something comes to them: while nothing went on nobody told. */
    private void begins() {
        hand.forget();
        things.forget();
        goes = true;
        journal.hear(new Line.Rests());
        Set<Long> now = new HashSet<>();
        for (long n : loaded) now.add(At.chunk(ChunkPos.getX(n), ChunkPos.getZ(n)));
        for (long n : present) if (!now.contains(n)) journal.hear(new Line.Present(n, false));
        for (long n : now) present(n);
        present.clear();
        present.addAll(now);
        hold.begins();
    }

    /** It is there, and these saves of it are the game's with us: the one on the disk, and the one on its way there. */
    private void present(long n) {
        journal.hear(new Line.Present(n, true, onDisk.getOrDefault(n, 0L)));
        Long next = onWay.get(n);
        if (next != null) journal.hear(new Line.Present(n, true, next));
    }

    // ---- what the world tells ----

    /** Every change of a block of this world comes here, thousands in a tick. */
    void became(BlockPos at, BlockState was) {
        // at the edge of what is in memory a mod may reach over into land that waits for the rest of it
        if (!goes && !(owed.isEmpty() && rubble.isEmpty())) {
            long n = At.chunk(at.getX() >> 4, at.getZ() >> 4);
            if (owed.contains(n)) begins();
            else if (rubble.contains(n)) changes.putIfAbsent(at.immutable(), was);
        }
        if (!goes) {
            lately.add(at.asLong());
            latelyWas.add(was);
        }
        // a hand's own write is told by the writer; what follows from it beside that place is the game's
        if (goes && !hand.own(at)) changes.putIfAbsent(at.immutable(), was);
    }

    /** All changes up to now, each place once: what stood there before the tick, and what stands there now with all it keeps. */
    private void tell() {
        if (changes.isEmpty()) return;
        long began = System.nanoTime();
        // what is told may change the world again
        Map<BlockPos, BlockState> all = changes;
        changes = spare;
        spare = new LinkedHashMap<>();
        told += all.size();
        all.forEach((p, was) -> {
            if (level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null) return;
            long at = At.of(p.getX(), p.getY(), p.getZ());
            int before = names.of(was);
            Held now = hand.at(at);
            // put back within the tick: nobody could have met it. But what was built where the same block lay as rubble is no rubble, and at rest that may have taken a player a while
            if (before == now.code() && now.holds() == null && !engine.loose(at, before, engine.world() + 1)) return;
            journal.hear(new Line.Set(at, before, now, onDisk.getOrDefault(At.chunk(at), 0L)));
        });
        all.clear();
        spare = all;
        took(Took.CHANGES, began);
    }

    /** What changed on rubble while nothing was under way. A tick of its own, or the next event would find it in one with what it changes itself. */
    private void rested() {
        if (goes || changes.isEmpty()) return;
        tell();
        journal.tick();
    }

    /** In words, for whoever asks why it does not end. */
    String doing() {
        StringBuilder s = new StringBuilder();
        for (long n : engine.owed()) s.append(new ChunkPos(At.cx(n), At.cz(n))).append(hand.near(n) ? " in memory" : " away").append(hand.loaded(n) ? ", its things too; " : "; ");
        int handed = 0, begun = 0, loose = 0;
        for (Loose l : engine.loose()) {
            loose++;
            Flight f = flown.get(l.piece());
            if (f != null && f.handed) handed++;
            if (f != null && f.begun) begun++;
        }
        return s + (engine.still() ? "still, " : "") + "loose " + loose + ", handed over " + handed + ", begun " + begun + "; " + engine.doing();
    }

    Predicate<Deed> works() {
        if (!goes) return d -> false;
        Set<Long> all = engine.works(hand::near);
        return d -> all.contains(Voice.number(d));
    }

    static long chunk(ChunkPos p) {
        return At.chunk(p.x, p.z);
    }

    void loaded(LevelChunk c) {
        long n = chunk(c.getPos());
        // what was brought forward is newer than its save
        if (journal.unsaved.concerns(n)) c.setUnsaved(true);
        loaded.add(c.getPos().toLong());
        if (forward.remove(n)) Posts.asTheyStand(level, c);
        // one the game has just made has no save
        onDisk.putIfAbsent(n, 0L);
        if (goes && present.add(n)) present(n);
        if (strange.remove(n)) meets(c, n);
        voice.came(n);
    }

    Iterable<Long> land() {
        List<Long> all = new ArrayList<>(loaded.size());
        for (long n : loaded) all.add(At.chunk(ChunkPos.getX(n), ChunkPos.getZ(n)));
        return all;
    }

    void unloaded(LevelChunk c) {
        long n = chunk(c.getPos());
        loaded.remove(c.getPos().toLong());
        rested();
        if (goes) {
            tell();
            if (present.remove(n)) journal.hear(new Line.Present(n, false));
        }
        // the game saves it after this
        left.add(c.getPos());
        things.unloaded(n);
    }

    private void found(long n, long saved) {
        found.add(n);
        journal.hear(new Line.Found(n, saved, opened));
    }

    /** Whether what had been taken out of that land may be told of: null, as long as it is not in memory and nobody knows. */
    @Nullable Boolean ours(long n) {
        if (found.contains(n)) return false;
        return there(n) ? true : null;
    }

    /**
     * The world was played without the engine, or a copy from elsewhere was put in the place of this land: it counts as it is found. Each block that is not what should stand there has been changed by the game, and what
     * was still to be done to it is not done. What had been taken out of it and is not laid down yet is given up: it may stand there again, or somebody has it.
     */
    private void meets(LevelChunk c, long n) {
        View should = engine.stands(n);
        // as the land is now, in one moment with what is told of it
        found(n, onDisk.getOrDefault(n, 0L));
        int others = 0;
        if (should != null) {
            Land is = Land.of(names, c);
            int x = c.getPos().getMinBlockX(), z = c.getPos().getMinBlockZ();
            for (int s = is.low(); s < is.high(); s++) {
                if (is.empty(s) && should.empty(s)) continue;
                for (int i = 0; i < 4096; i++) {
                    int y = (s << 4) + (i >> 8), was = should.at(i & 15, y, i >> 4 & 15);
                    if (was == (is.empty(s) ? 0 : is.at(i & 15, y, i >> 4 & 15))) continue;
                    long at = At.of(x + (i & 15), y, z + (i >> 4 & 15));
                    journal.hear(new Line.Set(at, was, hand.at(at), onDisk.getOrDefault(n, 0L)));
                    others++;
                }
            }
        }
        if (others > 0) Base.LOG.warn("Chunk {} {} was changed while the engine was away: it stays as it is, {} blocks are not what was left there", c.getPos().x, c.getPos().z, others);
    }

    /** A chunk was read to come into memory. Any thread. */
    void comes(ChunkPos at, CompoundTag saved) {
        onDisk.put(chunk(at), Stamp.of(saved));
        // long before the game says that it is there, if it ever does
        last.remove(chunk(at));
    }

    /** The game has made this copy of the chunk and will write it: all that is in it has to be told first. */
    void saving(ChunkPos at, CompoundTag copy) {
        if (closed) return;
        away.saved(at);
        long n = chunk(at);
        tell();
        long stamp, began = System.nanoTime();
        if (goes || journal.unsaved.concerns(n)) {
            // until this one is written the older one is there, and a cut may leave it so
            if (!journal.unsaved.concerns(n)) journal.saving(n, onDisk.getOrDefault(n, 0L), false);
            stamp = Stamp.mark(copy);
            journal.saving(n, stamp, false);
        } else stamp = Stamp.of(copy);
        onWay.put(n, stamp);
        took(Took.SAVING, began);
    }

    @Override
    public void writing(ChunkPos at, CompoundTag chunk) {
        if (!closed && Stamp.of(chunk) > 0) journal.sure();
    }

    @Override
    public void written(ChunkPos at, CompoundTag chunk) {
        long n = chunk(at), stamp = Stamp.of(chunk);
        onDisk.replace(n, stamp);
        // somebody may wait for this very one
        if (onWay.remove(n, stamp) && waits.contains(n)) call();
    }

    @Override
    public CompoundTag read(CompoundTag saved) {
        long n = At.chunk(saved.getInt("xPos"), saved.getInt("zPos"));
        if (journal.unsaved.strange(n, Stamp.of(saved))) strange.add(n);
        Unsaved.Forward f = journal.unsaved.forward(n, Stamp.of(saved));
        if (f == null) return saved;
        if (f.whole() != null || !f.ops().isEmpty()) forward.add(n);
        List<Put> puts = new ArrayList<>();
        for (Unsaved.Op o : f.ops()) puts.add(new Put(At.x(o.at()), At.y(o.at()), At.z(o.at()), o.value().code(), Hand.tag(o.value().holds())));
        return Forward.of(saved, names, f.whole() == null ? null : Whole.read(f.whole().bytes()), puts);
    }

    // ---- a tick ----

    boolean goes() {
        return goes;
    }

    boolean closed() {
        return closed;
    }

    /** Where the game keeps what lies about. */
    SimpleRegionStorage storage() {
        return ((EntityStorage) level.entityManager.permanentStorage).simpleRegionStorage;
    }

    /** What is due, for as long as there is time. */
    void write(BooleanSupplier time) {
        flies();
        long began = System.nanoTime();
        Writer.write(journal, hand, time);
        hand.wake();
        took(Took.WRITE, began);
    }

    /** The tick is over. */
    void tick() {
        ticks++;
        for (ChunkPos p : left) if (!loaded.contains(p.toLong())) {
            // its last save may still be on its way, and is to be known for sure before what led to it is let go
            if (journal.unsaved.concerns(chunk(p))) last.add(chunk(p)); else onDisk.remove(chunk(p));
        }
        left.clear();
        things.again();
        for (Runnable r; (r = said.poll()) != null; ) r.run();
        hold.tick();
        if (goes || voice.waits()) voice.tick();
        if (!latelyWas.isEmpty()) {
            lately.clear();
            latelyWas.clear();
        }
        // asked again and again, and not as land comes: when the game says that it does, it is not to be had yet, and nobody would ever ask about the last one that was missing
        if (!goes && ticks % 10 == 0 && owed.stream().anyMatch(hand::near)) begins();
        // its clock goes on at rest too, for what a mod has said for a time and by what changes on rubble: a look at a house that is awake may have come due by that, and somebody has to work it
        if (!goes && !engine.still()) begins();
        if (!goes) {
            if (ticks - rest == ASLEEP) journal.hear(new Line.Sleeps());
            // what was built beside rubble stood there from this tick on, whoever takes it away later
            if (!changes.isEmpty()) rested();
            // only the clock goes on, for what a mod has said for a time
            else if (voice.timed()) journal.tick();
            return;
        }
        tell();
        long began = System.nanoTime();
        engine.eyes(level.players().stream().flatMapToInt(p -> IntStream.of(p.getBlockX(), p.getBlockZ())).toArray());
        journal.tick();
        kick();
        took(Took.TICK, began);
        began = System.nanoTime();
        flies();
        took(Took.FLIES, began);
        rests();
    }

    /** In the air, and with who flies them. */
    private static final class Flight {
        /** The tick in which it was handed over. */
        final int since;
        boolean begun, handed;
        /** What has become of it, not told yet. */
        @Nullable Laws.Mail end;

        Flight(int since) {
            this.since = since;
        }
    }

    private final Map<Write.Piece, Flight> flown = new HashMap<>();
    /** Ticks after which a block goes whether its piece is shown or not: whoever flies it has failed, or has no thread for it. */
    private static final int WAITS_FOR_FLIGHT = 10;
    private final Flyer.Back back = new Flyer.Back() {
        @Override
        public void begins(Loose l) {
            Flight f = flown.get(l.piece());
            if (f != null) f.begun = true;
        }

        @Override
        public void lies(Loose l, BlockPos at, BlockState as) {
            back(l, Run.landed(l, At.of(at.getX(), at.getY(), at.getZ()), names.of(as)));
        }

        @Override
        public void bits(Loose l, BlockPos at) {
            back(l, Run.shattered(l, At.of(at.getX(), at.getY(), at.getZ())));
        }

        @Override
        public void knocks(Loose l, BlockPos at, Direction face, double peak, double push, double speed) {
            // as the laws count faces: east, west, up, down, south, north
            int k = 2 * (face.getAxis() == Direction.Axis.X ? 0 : face.getAxis() == Direction.Axis.Y ? 1 : 2) + (face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 0 : 1);
            if (!closed) journal.hear(new Line.Give(0, Run.knock(l.deed(), At.of(at.getX(), at.getY(), at.getZ()), k, peak, push, speed)));
        }
    };

    private void back(Loose l, Laws.Mail said) {
        Flight f = flown.get(l.piece());
        if (f == null || closed) return;
        f.begun = true;
        // it came to its end before its block was out of its place
        f.end = said;
        if (ended(l.piece())) flown.remove(l.piece());
    }

    /** True: nothing is left to do for it. */
    private boolean ended(Write.Piece p) {
        Flight f = flown.get(p);
        if (f.end == null || !engine.flies(p)) return !engine.loose(p);
        journal.hear(new Line.Give(0, f.end));
        return true;
    }

    /** Whether that block may leave its place: its piece is shown, or none will be. */
    boolean begun(Write.Piece p) {
        if (WorldLaws.flyer == null || !engine.loose(p)) return true;
        Flight f = flown.get(p);
        return f != null && (f.begun || ticks - f.since > WAITS_FOR_FLIGHT);
    }

    /** Nobody flies it yet: it has just come loose, or it was to be kept and has left its place after all. */
    private boolean waits(Write.Piece p) {
        Flight f = flown.get(p);
        return f == null ? engine.flies(p) || hand.near(At.chunk(p.at())) : !f.handed && engine.flies(p);
    }

    /**
     * What has come loose goes to who flies it, while it still stands: it leaves its place when its piece is shown ({@link #begun}). What a claim keeps now will be kept when it is to be taken, and never flies. After a start all that was in the air
     * flies from where it stood.
     */
    private void flies() {
        Flyer by = WorldLaws.flyer;
        List<Bent> holds = engine.bent();
        if (by == null) return;
        Map<Long, List<Flyer.Body>> all = new LinkedHashMap<>();
        // the game had kept it after all, or its end was told too early
        flown.keySet().removeIf(this::ended);
        Map<Long, List<Loose>> fresh = new LinkedHashMap<>();
        for (Loose l : engine.loose()) if (waits(l.piece())) fresh.computeIfAbsent(l.deed(), d -> new ArrayList<>()).add(l);
        fresh.forEach((deed, l) -> {
            Set<BlockPos> may = new HashSet<>(hand.may(deed, l.stream().map(p -> Hand.pos(p.piece().at())).toList()));
            for (Loose p : l) {
                BlockPos at = Hand.pos(p.piece().at());
                boolean out = engine.flies(p.piece());
                Flight f = flown.computeIfAbsent(p.piece(), k -> new Flight(ticks));
                // it stays, or is another by now: the writer will find that out
                if (f.begun = out || !may.contains(at) || hand.at(p.piece().at()).code() != p.code()) if (!out) continue;
                f.handed = true;
                all.computeIfAbsent(deed, d -> new ArrayList<>()).add(new Flyer.Body(p, at, names.state(p.code()), new Vec3(p.vx(), p.vy(), p.vz()).scale(20)));
            }
        });
        all.forEach((deed, bodies) -> by.fly(level, deeds.cause(deed), bodies, back));
        broke.forEach((deed, bits) -> by.breaks(level, deeds.cause(deed), bits, back));
        broke.clear();
        Map<Long, Map<BlockPos, Float>> bent = new LinkedHashMap<>();
        for (Bent b : holds) bent.computeIfAbsent(b.deed(), d -> new LinkedHashMap<>()).put(Hand.pos(b.at()), (float) b.share());
        bent.forEach((deed, share) -> by.bends(level, deeds.cause(deed), share));
    }

    /** What went to bits where it stood since the last tick, by deed. */
    private final Map<Long, List<Flyer.Bits>> broke = new LinkedHashMap<>();

    /** It is in bits. What comes down so is shown by who flew it; what never flew is told here. */
    void broke(Write w, Held value) {
        Bits b = engine.bits(w.piece());
        if (b != null && WorldLaws.flyer != null) broke.computeIfAbsent(w.deed(), d -> new ArrayList<>()).add(new Flyer.Bits(Hand.pos(w.at()), names.state(value.code()), new Vec3(b.vx(), b.vy(), b.vz()).scale(20), b.crushed()));
    }

    /** With the game's own saving: the record takes the place of the log. */
    void saved() {
        if (closed) return;
        long began = System.nanoTime();
        hold.saved();
        rested();
        List<Long> over = last.stream().filter(n -> there(n) || !onWay.containsKey(n)).toList();
        deeds.forget(engine.deeds(), engine.world());
        Map<Long, Long> there = new HashMap<>(onDisk);
        // what is written is sure only when the disk says so
        things.saved();
        for (long n : over) {
            last.remove(n);
            if (!there(n)) onDisk.remove(n);
        }
        level.getChunkSource().chunkMap.worker.synchronize(true).thenRun(() -> there.forEach((n, stamp) -> journal.unsaved.saved(n, stamp, false)));
        if (goes || voice.timed() || !journal.unsaved.chunks().isEmpty()) journal.record();
        took(Took.RECORD, began);
    }

    /** Between two ticks, as what the laws wait for is what makes an event late: a millisecond, and again if the server still has time then. */
    private void between() {
        long until = System.nanoTime() + 1_000_000;
        if (!serve(() -> System.nanoTime() < until)) call();
    }

    /**
     * Land and answers the laws wait for; land for as long as there is time.
     *
     * @return false: there was more than time
     */
    boolean serve(BooleanSupplier time) {
        called.set(false);
        if (closed || !goes) return true;
        for (Away.Read r; (r = read.poll()) != null; ) {
            long n = chunk(r.at());
            reading.remove(n);
            // it has come into memory meanwhile, and may have changed there
            if (level.getChunkSource().getChunkNow(r.at().x, r.at().z) != null) continue;
            if (strange.remove(n)) found(n, r.stamp());
            journal.hear(new Line.Land(n, r.stamp(), null, r.land()));
        }
        List<Long> wanted = engine.wanted();
        if (!wanted.isEmpty()) tell();
        long began = System.nanoTime();
        boolean all = true;
        for (long n : wanted) {
            if (reading.contains(n)) continue;
            if (!(all = time.getAsBoolean())) break;
            hand(n);
        }
        took(Took.LAND, began);
        List<Laws.Ask> asks = engine.asked();
        began = System.nanoTime();
        if (!asks.isEmpty()) answer(asks);
        took(Took.CLAIMS, began);
        kick();
        return all;
    }

    void hand(long n) {
        ChunkPos at = new ChunkPos(At.cx(n), At.cz(n));
        LevelChunk now = level.getChunkSource().getChunkNow(at.x, at.z);
        if (now == null) {
            if (reading.add(n)) away.read(at).thenAccept(r -> {
                read.add(r);
                call();
            });
            return;
        }
        // two copies of it could be found after a cut, and only one can be told of: some milliseconds later there is one
        waits.add(n);
        if (onWay.containsKey(n)) return;
        waits.remove(n);
        Land land = Land.of(names, now);
        Whole whole = null;
        if (now.isUnsaved()) {
            List<CompoundTag> holds = new ArrayList<>();
            for (BlockPos p : now.getBlockEntitiesPos()) {
                CompoundTag one = now.getBlockEntityNbtForSaving(p, level.registryAccess());
                if (one != null) holds.add(one);
            }
            whole = new Whole(land, holds);
        }
        journal.hear(new Line.Land(n, onDisk.getOrDefault(n, 0L), whole, land));
    }

    private void answer(List<Laws.Ask> asks) {
        Map<Long, Set<BlockPos>> by = new HashMap<>();
        List<Laws.Ask> here = new ArrayList<>();
        for (Laws.Ask a : asks) {
            // a claim mod would load the chunk to answer: what is not in memory is worked as if it were allowed, and asked when it is written. After a start land that was there gets its time to come back
            if (hand.near(At.chunk(a.at()))) {
                here.add(a);
                by.computeIfAbsent(a.deed(), d -> new LinkedHashSet<>()).add(Hand.pos(a.at()));
            } else if (ticks > COMES_BACK) journal.hear(new Line.Answer(a.deed(), a.at(), a.lays(), voice.keeps(a)));
        }
        Map<Long, Set<BlockPos>> may = new HashMap<>();
        by.forEach((deed, at) -> may.put(deed, new HashSet<>(hand.may(deed, List.copyOf(at)))));
        for (Laws.Ask a : here) journal.hear(new Line.Answer(a.deed(), a.at(), a.lays(), !may.get(a.deed()).contains(Hand.pos(a.at())) || voice.keeps(a)));
    }

    // ---- workers ----

    /** The world's thread is to look in when it has time. Any thread. */
    void call() {
        if (!closed && called.compareAndSet(false, true)) level.getServer().tell(new TickTask(level.getServer().getTickCount(), this::between));
    }

    /** Any thread. */
    private void kick() {
        if (closed || working.get() >= Cores.bursts()) return;
        working.incrementAndGet();
        WORKERS.execute(() -> {
            try {
                while (!closed && engine.work()) {
                    if (!engine.wanted().isEmpty() || !engine.asked().isEmpty()) call();
                    // one answer may have let others go on
                    kick();
                }
            } catch (RuntimeException | Error e) {
                Base.LOG.error("The engine failed in {}", level.dimension().location(), e);
            } finally {
                // the engine goes on without what failed; whoever reads the log is to know of it
                if (engine.faults > faults.get() && engine.faults > faults.getAndSet(engine.faults)) Base.LOG.error("A law failed in {} ({} times by now): what it was asked about goes no further", level.dimension().location(), engine.faults, engine.fault);
                working.decrementAndGet();
            }
        });
    }

    /** For tests: which copy is on the disk, as far as is known here. */
    long mark(long chunk, boolean things) {
        return things ? this.things.mark(chunk) : onDisk.getOrDefault(chunk, 0L);
    }

    /** For tests and the log: what that land waits for. */
    String waits(long n) {
        return At.cx(n) + " " + At.cz(n) + (there(n) ? " there" : " gone") + (hand.near(n) ? " near" : "") + (things.ready(n) ? " ready" : "") + (last.contains(n) ? " last" : "") + " disk " + mark(n, false) + "/" + mark(n, true) + " way " + onWay.get(n) + ": " + journal.unsaved.of(n);
    }

    /** For the measurement: how much is kept of everything that could grow. */
    String holds() {
        return "unsaved=" + journal.unsaved.chunks().size() + " disk=" + onDisk.size() + "/" + things.copies() + " way=" + onWay.size() + " flown=" + flown.size() + " deeds=" + deeds.size() + " owed=" + engine.owed().size() + " rubble=" + rubble.size()
                + " behind=" + engine.behind() + " steps=" + engine.steps + " record=" + journal.recorded + " logged=" + journal.logged;
    }

    /** The server has saved and closed its worlds: all that runs is kept whole and goes on at the next start. */
    void close() {
        hold.saved();
        rested();
        closed = true;
        journal.record();
        journal.close();
        try (names; deeds; substances; shelf) {
            shelf.sure();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
