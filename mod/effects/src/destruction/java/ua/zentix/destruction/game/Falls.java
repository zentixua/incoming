package ua.zentix.destruction.game;

import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Trace;
import ua.zentix.base.api.WorldRules;
import ua.zentix.destruction.api.Flown;
import ua.zentix.destruction.api.Gust;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.destruction.law.Bearing;
import ua.zentix.destruction.law.Frame;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Store;
import ua.zentix.destruction.run.Collapse;
import ua.zentix.destruction.run.Flying;
import ua.zentix.destruction.run.Physics;

/** All running falls of a server. */
public final class Falls {
    private static final TicketType<ChunkPos> TICKET = TicketType.create("zentix_fall", Comparator.comparingLong(ChunkPos::toLong), 100);

    private final List<Wreck> all = new ArrayList<>();
    private int ids, next;
    /** How often laws were set to work. */
    long orders;
    /** This run of the server. */
    final long run = java.util.UUID.randomUUID().getMostSignificantBits();

    private final Map<ServerLevel, Leavings> leavings = new HashMap<>();
    /** The fall that writes now: what blocks drop meanwhile is its. */
    private @Nullable Wreck writes;

    Leavings leavings(ServerLevel level) {
        return leavings.computeIfAbsent(level, Leavings::new);
    }

    /** Whatever is dropped during the work goes to the heaps of the fall instead of lying about one by one. */
    void gather(Wreck w, Runnable work) {
        Wreck before = writes;
        writes = w;
        try {
            work.run();
        } finally {
            writes = before;
        }
    }

    /** What blocks have given of themselves within {@link #whole}: the very stacks, not copies. */
    private @Nullable List<Runnable> given;

    /**
     * As {@link #gather}, for a block that gives its things and goes in one act. Some mods name the same stack among its drops and among its contents; in the game whoever takes it second empties it for the first, so
     * what it gave is counted only when it is gone.
     */
    void whole(Wreck w, Runnable work) {
        List<Runnable> all = given = new ArrayList<>();
        try {
            gather(w, work);
        } finally {
            given = null;
        }
        all.forEach(Runnable::run);
    }

    /** What a block gives of itself. */
    public void drops(BlockDropsEvent e) {
        if (writes == null || e.getLevel() != writes.level || e.getDrops().isEmpty()) return;
        List<ItemStack> things = new ArrayList<>();
        for (ItemEntity i : e.getDrops()) things.add(i.getItem());
        e.getDrops().clear();
        Wreck of = writes;
        BlockState state = e.getState();
        Vec3 at = Vec3.atCenterOf(e.getPos());
        Runnable leaves = () -> of.left(state, things.stream().filter(i -> !i.isEmpty()).map(ItemStack::copy).toList(), at);
        if (given != null) given.add(leaves);
        else leaves.run();
    }

    /** What was inside something, as it spills: all of it. */
    public void joins(EntityJoinLevelEvent e) {
        // by its own class: an item another mod has made something more of is its own
        if (writes == null || e.getLevel() != writes.level || e.getEntity().getClass() != ItemEntity.class || leavings(writes.level).laying()) return;
        ItemEntity i = (ItemEntity) e.getEntity();
        // somebody's own, or marked by a mod: it is not one of many
        if (i.getOwner() != null || !i.getPersistentData().isEmpty()) return;
        ItemStack all = i.getItem().copy();
        // whoever still holds it must not find the things in it a second time
        i.discard();
        e.setCanceled(true);
        leavings(writes.level).lay(all, i.position());
    }

    private record Left(ServerLevel level, LevelChunk chunk, int tick) {}

    /** Chunks read with blocks that an earlier run left in the air. */
    private final List<Left> left = new ArrayList<>();

    /** A chunk has been read. */
    public void read(ServerLevel level, LevelChunk c) {
        if (Aloft.waits(c, run)) left.add(new Left(level, c, level.getServer().getTickCount()));
    }

    public void forget(ServerLevel level) {
        leavings.remove(level);
        worn.remove(level);
        left.removeIf(l -> l.level == level);
    }

    /** How a block of a running fall flies now; null: it is not known. */
    Flying.@Nullable Way way(int fall, int block) {
        for (Wreck w : all) if (w.id == fall) return w.way(block);
        return null;
    }

    /** What an earlier run left goes on once the building round it is there. On a machine without the physics what flew lies down first, one chunk a tick, or a building would be judged with half its rubble in place. */
    private void resume() {
        boolean flies = !Physics.ready() && left.stream().anyMatch(l -> Aloft.flies(l.chunk) && ready(l));
        for (int i = 0; i < left.size(); i++) {
            Left l = left.get(i);
            ChunkPos p = l.chunk.getPos();
            // it left again, and is read again another time
            if (l.level.getChunkSource().getChunkNow(p.x, p.z) != l.chunk) {
                left.remove(i--);
                continue;
            }
            if (!ready(l) || flies && !Aloft.flies(l.chunk)) continue;
            if (flies) {
                DestructionMod.LOG.info("Destruction: {} blocks that were falling when the server went down lie down at {}", Aloft.lay(l.level, l.chunk), p);
                return;
            }
            // only once the building round it can be seen: what is not in memory holds. The chunk keeps its places till then
            if ((l.level.getServer().getTickCount() + i) % EVERY != 0 || !seen(l.level, p)) continue;
            // all of one fall together, as it was one: a building is judged by all it has lost, in one look, and from the same middle
            BlockPos centre = Aloft.centre(l.chunk);
            WorldRules rules = Aloft.rules(l.chunk);
            List<Left> of = left.stream().filter(m -> m.level == l.level && Aloft.centre(m.chunk).equals(centre) && Aloft.rules(m.chunk).equals(rules)).toList();
            int now = l.level.getServer().getTickCount();
            if (now - l.tick < LATE && of.stream().anyMatch(m -> now - m.tick < SOON || !seen(l.level, m.chunk.getPos()))) continue;
            Cause on = Cause.of(Base.id("fall"), null, null, rules);
            // one under way takes it only if it sees all of it: beyond its window everything holds
            Wreck runs = all.stream().filter(w -> w.takes(l.level, centre, on) && of.stream().allMatch(m -> w.sees(m.chunk.getPos()))).findFirst().orElse(null);
            // the next time then
            if (runs != null && runs.works()) continue;
            Wreck w = runs != null ? runs : begin(l.level, centre, on);
            w.places.add(centre);
            Long2ObjectOpenHashMap<BlockState> holes = new Long2ObjectOpenHashMap<>();
            List<Aloft.One> flown = new ArrayList<>();
            for (Left m : of) {
                ChunkPos q = m.chunk.getPos();
                if (l.level.getChunkSource().getChunkNow(q.x, q.z) != m.chunk || !seen(l.level, q)) continue;
                left.remove(m);
                holes.putAll(Aloft.cut(m.chunk));
                flown.addAll(Aloft.flown(m.chunk));
            }
            if (!flown.isEmpty()) DestructionMod.LOG.info("Destruction: {} blocks that were falling when the server went down fall on at {}", flown.size(), centre.toShortString());
            w.resume(holes, flown);
            return;
        }
    }

    private static boolean ready(Left l) {
        return BlockWriter.of(l.level, Cause.of(Base.id("fall"), null, null, WorldRules.ALL)).ready(l.chunk.getPos().getMiddleBlockPosition(0));
    }

    /** Ticks: how often it is asked, after the last chunk of a fall came how long the next is waited for, and the longest wait for those that stay at the edge of what is in memory. */
    private static final int EVERY = 20, SOON = 40, LATE = 400;

    private static boolean seen(ServerLevel level, ChunkPos at) {
        int far = Wreck.REACH >> 4;
        for (int z = -far; z <= far; z++) for (int x = -far; x <= far; x++) if (level.getChunkSource().getChunkNow(at.x + x, at.z + z) == null) return false;
        return true;
    }

    /** For tests: {@link Wreck#early} of the fall there. */
    public int early(ServerLevel level, BlockPos at) {
        for (Wreck w : all) if (w.near(level, at, 1)) return w.early();
        return 0;
    }

    /** For tests: as if the server had crashed now and the world were read again: falls there are forgotten. Returns blocks that were in the air. */
    public int crash(ServerLevel level, BlockPos at) {
        int n = 0;
        for (int i = all.size() - 1; i >= 0; i--) {
            if (!all.get(i).near(level, at, Wreck.REACH)) continue;
            Wreck w = all.get(i);
            ChunkPos c = new ChunkPos(w.centre);
            for (int z = c.z - 6; z <= c.z + 6; z++) for (int x = c.x - 6; x <= c.x + 6; x++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                n += Aloft.again(level, chunk);
                read(level, chunk);
            }
            all.remove(w);
            w.crash();
        }
        return n;
    }

    /** The running fall the event belongs to, or a new one. */
    public Wreck at(ServerLevel level, BlockPos at, Cause cause) {
        for (Wreck w : all) if (w.takes(level, at, cause)) {
            w.places.add(at.immutable());
            return w;
        }
        return begin(level, at, cause);
    }

    /** Blocks that burnt through in this tick: whoever told of them takes them out of the world only after the last of them. */
    private final Map<ServerLevel, LongOpenHashSet> burnt = new HashMap<>();

    /** What is left of blocks that fire or water has weakened, while they stand: a fall that begins later has to know of it. */
    private final Map<ServerLevel, Long2FloatOpenHashMap> worn = new HashMap<>();
    /** So many of them that hang together are told to a fall that begins. */
    private static final int TOGETHER = 4096;
    /** And to one that goes on, for each block that burns through. */
    private static final int BESIDE = 64;

    /** Another block stands there now. */
    public void became(ServerLevel level, BlockPos at) {
        Long2FloatOpenHashMap here = worn.get(level);
        if (here != null) here.remove(at.asLong());
    }

    private void tellWorn(Wreck w, ServerLevel level, BlockPos at, int most) {
        Long2FloatOpenHashMap here = worn.get(level);
        if (here == null || here.isEmpty()) return;
        LongOpenHashSet seen = new LongOpenHashSet();
        ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(at));
        while (!next.isEmpty() && seen.size() < most) {
            BlockPos from = next.poll();
            for (BlockPos q : BlockPos.betweenClosed(from.offset(-1, -1, -1), from.offset(1, 1, 1))) {
                float left = q.distManhattan(from) > 2 ? 0 : here.get(q.asLong());
                if (left <= 0 || !seen.add(q.asLong())) continue;
                w.weakened(q.getX(), q.getY(), q.getZ(), left, true);
                next.add(q.immutable());
            }
        }
    }

    /**
     * Heat or water took strength from a block. One that bears nothing asks for no look at the house, and no fall begins for one that stands on, weaker: a burning town has hundreds
     * of shelves, and a look at a city block takes seconds in which nothing else is decided.
     */
    public void weakened(ServerLevel level, BlockPos at, float left, Cause cause) {
        Long2FloatOpenHashMap here = worn.computeIfAbsent(level, k -> new Long2FloatOpenHashMap());
        if (left > 0) here.put(at.asLong(), left);
        else here.remove(at.asLong());
        Wreck runs = null;
        for (Wreck w : all) if (w.takes(level, at, cause)) {
            runs = w;
            break;
        }
        if (left > Collapse.WEAK && runs == null) return;
        LongOpenHashSet gone = burnt.computeIfAbsent(level, k -> new LongOpenHashSet());
        // a little weaker nothing gives, whatever it bears
        Cells stand = (x, y, z) -> {
            if (level.isOutsideBuildHeight(y)) return y < level.getMinBuildHeight() ? Stuff.UNKNOWN : Stuff.AIR;
            LevelChunk c = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            return c == null ? Stuff.UNKNOWN : gone.contains(BlockPos.asLong(x, y, z)) ? Stuff.AIR : Materials.of(c.getBlockState(new BlockPos(x, y, z)));
        };
        boolean bears = left > Collapse.WEAK || Bearing.bears(stand, at.getX(), at.getY(), at.getZ()) || left > 0 && left <= Frame.EATEN && Bearing.byEdgesAlone(stand, at.getX(), at.getY(), at.getZ());
        if (left <= 0) gone.add(at.asLong());
        else if (!bears && runs == null) return;
        // one that goes on may not have been told of what stood on this
        if (left <= 0 && runs != null) tellWorn(runs, level, at, BESIDE);
        at(level, at, cause).weakened(at.getX(), at.getY(), at.getZ(), left, bears);
    }

    /** Blocks that their owner has taken out of the world fly until they rest. */
    public void fly(ServerLevel level, Cause cause, List<Flown.Body> bodies, Flown owner) {
        by(level, cause, bodies, Flown.Body::from, owner).forEach(Wreck::fly);
    }

    public void fly(ServerLevel level, Cause cause, Flown.Part part, Flown owner) {
        by(level, cause, List.of(part), p -> BlockPos.containing(p.at()), owner).forEach((w, l) -> l.forEach(w::fly));
    }

    /** What is in bits as it leaves the world. */
    public void breaks(ServerLevel level, Cause cause, List<Flown.Bits> bits, Flown owner) {
        by(level, cause, bits, Flown.Bits::from, owner).forEach(Wreck::breaks);
    }

    /** Each to a fall of its owner near it, or to one that begins with it. */
    private <B> Map<Wreck, List<B>> by(ServerLevel level, Cause cause, List<B> all, Function<B, BlockPos> from, Flown owner) {
        Map<Wreck, List<B>> by = new LinkedHashMap<>();
        for (B b : all) {
            Wreck of = null;
            for (Wreck w : this.all) if (w.takes(level, from.apply(b), owner)) {
                of = w;
                break;
            }
            by.computeIfAbsent(of != null ? of : begin(level, from.apply(b), cause, owner), k -> new ArrayList<>()).add(b);
        }
        by.forEach((w, l) -> w.places.add(from.apply(l.getFirst())));
        return by;
    }

    private Wreck begin(ServerLevel level, BlockPos at, Cause cause) {
        return begin(level, at, cause, null);
    }

    private Wreck begin(ServerLevel level, BlockPos at, Cause cause, @Nullable Flown owner) {
        Wreck w = new Wreck(this, ++ids, level, at.immutable(), cause, owner);
        all.add(w);
        tellWorn(w, level, at, TOGETHER);
        if (Trace.on()) Trace.write("fall", Vec3.atCenterOf(at), w.id, all.size(), "its number, falls under way: %s", cause.brief(level));
        return w;
    }

    public boolean busy(ServerLevel level, BlockPos at, int within) {
        for (Wreck w : all) if (w.near(level, at, within)) return true;
        return false;
    }

    public void gust(ServerLevel level, Vec3 from, double near, double far, Gust by) {
        for (Wreck w : all) w.gust(level, from, near, far, by);
    }

    /** Whether the fall still goes on. */
    public boolean runs(Wreck w) {
        return all.contains(w);
    }

    /** Before the lanes of the tick. */
    public void tick(MinecraftServer server) {
        burnt.clear();
        if (server.getTickCount() % 100 == 0) leavings.values().forEach(Leavings::tidy);
        for (int i = 0; i < all.size(); i++) {
            Wreck w = all.get(i);
            if (w.stays && w.ticks % 40 == 0) hold(w);
            if (w.collect()) {
                if (w.rested()) for (Wreck beside : all) if (beside.meets(w)) beside.again();
                if (!w.endless()) continue;
                DestructionMod.LOG.warn("Destruction: the fall at {} does not end by itself and is laid down as it is; it waits for: {}", w.centre.toShortString(), w.waits());
                if (Trace.on()) Trace.write("fall.end", Vec3.atCenterOf(w.centre), w.id, w.moved, "its number, blocks moved: it did not end by itself and is laid down as it is; %s", w.waits());
                if (w.laysDown()) continue;
                all.remove(i--);
                w.finish(System.nanoTime() + patience);
                continue;
            }
            w.closes();
            all.remove(i--);
            if (Trace.on()) Trace.write("fall.end", Vec3.atCenterOf(w.centre), w.id, w.moved, "its number, blocks moved: %.1f s, %d pieces at most; server %.1f ms, worst %.2f; laws %.1f ms (frame %.1f, of it %.1f in %d looks and %.1f in loads, physics %.1f, pieces %.1f, telling %.1f, longest %.1f; they waited %.1f for a thread), late %d ticks", w.lasted(), w.most,
                    w.nsServer / 1e6, w.worstServer / 1e6, w.nsLaws / 1e6, w.nsFrame / 1e6, w.nsLook / 1e6, w.anew, w.nsLoad / 1e6, w.nsPhysics / 1e6, w.nsPieces / 1e6, w.nsTold / 1e6, w.longest / 1e6, w.nsQueued / 1e6, w.late);
            DestructionMod.LOG.debug("Fall {} at {}: {} ticks, {} blocks moved, {} pieces at most; server {} ms, worst portion {}; laws {} ms (frame {}, of it {} in {} looks and {} in loads, physics {}, pieces {}, telling {}, longest {}), late {} ticks; {} KB told", w.id, w.centre.toShortString(), w.ticks, w.moved, w.most,
                    w.nsServer / 1_000_000, w.worstServer / 1e6, w.nsLaws / 1_000_000, w.nsFrame / 1_000_000, w.nsLook / 1_000_000, w.anew, w.nsLoad / 1_000_000, w.nsPhysics / 1_000_000, w.nsPieces / 1_000_000, w.nsTold / 1_000_000, w.longest / 1_000_000, w.late, w.bytes / 1024);
        }
        // after the loop: the laws that have ended may be handed more
        if (!left.isEmpty()) resume();
        if (all.isEmpty()) {
            Store.KEPT.clear();
            return;
        }
        // between two ticks: players who came up have been told how things stand by then
        server.tell(new TickTask(server.getTickCount(), this::order));
    }

    /**
     * The laws have few threads, and a look at a house holds one for long. So what an event broke goes first; of falls that fire or water began, and of which nothing moves yet, one at a
     * time is looked at, by turns, and none while an event has waited for a thread since the last tick.
     */
    private void order() {
        boolean busy = false;
        for (Wreck w : all) busy |= w.moves() ? w.queued() : w.works();
        for (Wreck w : all) if (w.moves()) w.order();
        Wreck turn = null;
        for (Wreck w : all) if (!w.moves() && w.wants()) {
            w.waited();
            if (turn == null || w.ordered < turn.ordered) turn = w;
        }
        if (!busy && turn != null) turn.order();
    }

    /** Between two ticks: the laws of a fall ended after a tick had found them at work. */
    void goesOn(Wreck w, CompletableFuture<byte[]> ended) {
        if (all.contains(w)) w.goesOn(ended);
    }

    /**
     * What is in memory round the fall stays there. Nothing is loaded and nothing begins to tick for it: a block that ticks beside a chunk still being
     * made waits for that chunk, and the server with it.
     */
    private static void hold(Wreck w) {
        ChunkPos c = new ChunkPos(w.centre);
        int far = (Wreck.SEEN >> 4) + 1;
        for (int z = c.z - far; z <= c.z + far; z++) for (int x = c.x - far; x <= c.x + far; x++) {
            if (w.level.getChunkSource().getChunkNow(x, z) == null) continue;
            ChunkPos p = new ChunkPos(x, z);
            w.level.getChunkSource().addRegionTicket(TICKET, p, 0, p);
        }
    }

    /** A unit of the lane: a few blocks of one fall, the next time of another. */
    public boolean write() {
        for (int i = 0; i < all.size(); i++) if (all.get(next++ % all.size()).write()) return true;
        return false;
    }

    /** Ends the falls within this many blocks at once, without the rest of their motion. */
    public void finish(ServerLevel level, BlockPos at, int within) {
        finish(w -> w.near(level, at, within));
    }

    /** Ends all falls of a level, or of every level if null. */
    public void finish(@Nullable ServerLevel level) {
        finish(w -> level == null || w.level == level);
    }

    /**
     * How long the end of falls waits for laws at work, ns: far more than any fall that ends needs, and with everything below about two minutes, less than those who run
     * servers give one to stop. A step that takes a third of it is told in the log. Tests set less.
     */
    public long patience = 30_000_000_000L;

    /** First for the steps under way, all together: one that does not end holds a thread the others may be waiting for. Then each comes down, and has time of its own whatever the one before it took. */
    private void finish(Predicate<Wreck> which) {
        List<Wreck> ends = new ArrayList<>(all.stream().filter(which).toList().reversed());
        long until = System.nanoTime() + 2 * patience;
        for (Wreck w : ends) while (!w.ended(Math.min(until, System.nanoTime() + 50_000_000)) && System.nanoTime() < until) for (Wreck b : ends) if (b.ran() > patience) b.halt();
        until = System.nanoTime() + patience;
        for (Wreck w : ends) {
            all.remove(w);
            w.finish(Math.max(until, System.nanoTime() + patience / 3));
        }
    }

    /** For tests: how many blocks of the fall there the world has given up and not got back. */
    public int aloft(ServerLevel level, BlockPos at) {
        for (Wreck w : all) if (w.near(level, at, 1)) return w.aloft();
        return 0;
    }

    /** The same of all falls within so many blocks. */
    public int aloft(ServerLevel level, BlockPos at, int within) {
        return all.stream().filter(w -> w.near(level, at, within)).mapToInt(Wreck::aloft).sum();
    }

    /** For tests: how high the blocks in the air there are on average. */
    public double height(ServerLevel level, BlockPos at, int within) {
        return all.stream().filter(w -> w.near(level, at, within)).mapToDouble(Wreck::height).sum() / Math.max(1, aloft(level, at, within));
    }

    /** For tests: whether the log has told of a step of the fall there that takes too long. */
    public boolean slow(ServerLevel level, BlockPos at) {
        for (Wreck w : all) if (w.near(level, at, 1)) return w.slow;
        return false;
    }

    /** For tests: the motion of the fall there meets an error at its next piece. */
    public void spoil(ServerLevel level, BlockPos at) {
        for (Wreck w : all) if (w.near(level, at, 1)) w.spoil();
    }

    /** For tests: the law of the fall there goes on for ever from now on. */
    public void stick(ServerLevel level, BlockPos at) {
        for (Wreck w : all) if (w.near(level, at, 1)) w.stick();
    }
}
