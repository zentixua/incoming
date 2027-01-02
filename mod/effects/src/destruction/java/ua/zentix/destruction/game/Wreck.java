package ua.zentix.destruction.game;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2DoubleOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Craft;
import ua.zentix.base.api.Running;
import ua.zentix.base.api.Unopened;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.destruction.api.Flown;
import ua.zentix.destruction.api.Gust;
import ua.zentix.destruction.api.Support;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Fall;
import ua.zentix.destruction.law.Frame;
import ua.zentix.destruction.law.Removals;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.run.Collapse;
import ua.zentix.destruction.run.Flying;
import ua.zentix.destruction.run.Hull;
import ua.zentix.destruction.run.Physics;
import ua.zentix.destruction.run.Piece;
import ua.zentix.destruction.run.Track;

/**
 * One running fall in the world. The laws run off the server thread, a tick of theirs at a time; between two of them the server thread
 * reads what changed and writes it to the world, as much as fits in the tick. When the laws need longer than a tick the fall goes slower
 * and the game does not.
 */
public final class Wreck {
    /** How far a building is looked at, how far its place is copied, and from where players are told of it, blocks. */
    static final int REACH = 48, SEEN = 96, TOLD = 256;
    private static final int PIECES = 3000, STEPS = 3;
    /** Ticks an event that has come to rest waits for another one in the same place. */
    private static final int LINGERS = 40;
    /** Ticks: 3 min, longer than the tallest house takes. */
    private static final int LONGEST = 3600;
    /** Ticks a shot of the world serves the next events: a salvo comes every tick. */
    private static final int FRESH = 5;
    /** What a law that was told to stop gets to come to its next block, ns. */
    static final long GRACE = 5_000_000_000L;
    /** Share of the blocks ground to bits that leave an item, unless the event says another: ore always does. */
    public static final float DROPS = .25f;
    /**
     * Things of one kind of block a fall leaves in full. The more there are the rarer the next one leaves any (one in a hundred at a hundred times as many):
     * a player gets all of a house, and a tower does not bury the server in items.
     */
    private static final int PLENTY = 512;
    /** {@code -Dzentix.falls.why=true}: the log tells of every part of a building that is let go, by what, and which event came before it. */
    private static final boolean WHY = Boolean.getBoolean("zentix.falls.why");
    private static final byte[] NOTHING = {0};
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /**
     * A change of the world, in the order the laws found it. {@code block}: its number in the event; {@code is}: what it looks like in the world
     * now, or as it will lie.
     */
    private record Change(Kind kind, int block, long at, BlockState is, @Nullable Vec3 bits) {}

    private enum Kind { LEAVES, LIES, BITS }

    private final Falls falls;
    final int id;
    final ServerLevel level;
    final BlockPos centre;
    final Cause cause;
    /** Where its events were. */
    final Set<BlockPos> places = new HashSet<>();
    private final Consequences to;
    private final BlockWriter writer;
    private final Crafts crafts = new Crafts();
    /** Blocks of craft that gave way, still to be taken out. */
    private final java.util.ArrayDeque<Crafts.Blow> aboard = new java.util.ArrayDeque<>();
    /** How far from its place an event's first blocks fly out, for craft beside it, blocks. */
    private static final double STARTS = 16;
    private final Running.Event<FallPackets.Whole> shown;
    /**
     * An event broke something here: the chunks round it stay in memory until it is over. A fall that heat or water began goes on where the
     * world is loaded anyway: a fire that brought new chunks into memory would burn on into them, and so on without end.
     */
    public boolean stays;
    /** The world round it. Others change it while this fall runs, so an event that comes later has a new one taken. */
    private Seen shot;
    private int shotAt;
    /** An event came; one of its blocks is not what the shot shows. */
    private boolean old, wrong;
    /** Cells this fall has changed, or is about to. */
    private final LongOpenHashSet mine = new LongOpenHashSet();
    /** Null: no physics on this machine, falls end at once by {@link Fall}. */
    @Nullable private final Collapse run;
    @Nullable private final Track track;
    /** What each block of the event looks like, by its number. */
    private BlockState[] looks = new BlockState[256];
    private int known;
    private volatile int early;
    /** Without physics: bits of one look. */
    private final List<Change> crumbs = new ArrayList<>();
    private List<Runnable> orders = new ArrayList<>();
    private CompletableFuture<byte[]> job;
    /** A tick found the job at work: once it ends the next one begins without waiting for a tick. */
    private boolean goesOn;
    /** Somebody came up while the laws were at work: they stop for a tick, for the players are told between a tick's laws and the next ones. */
    private boolean newcomer;
    /** When the job got its thread, 0: it waits for one; and that thread. */
    private volatile long began;
    private volatile @Nullable Thread worker;
    /** The laws are not waited for any more ({@link Seen#at}). */
    private final AtomicBoolean halted = new AtomicBoolean();
    /** The log has told of a slow job. */
    boolean slow;
    /** Its thread did not stop when told to: what the laws hold is not touched. */
    private boolean stuck;
    /** What the last job had to tell went out already, for a player who came up while it ran. */
    private boolean ahead;
    private final ArrayDeque<Change> changes = new ArrayDeque<>();
    /** Numbers of blocks the world did not give up, or that are items by now: somebody mined it, a claim closed. They neither lie down nor leave anything. */
    private final IntOpenHashSet lost = new IntOpenHashSet();
    private final List<BlockPos> edge = new ArrayList<>();
    /** Of each kind of block, how many things would have been left without {@link #PLENTY}. */
    private final Reference2DoubleOpenHashMap<Block> owed = new Reference2DoubleOpenHashMap<>();
    /** Blocks in the air by their numbers, and the cell each left ({@link Aloft}). */
    private final Int2LongOpenHashMap aloft = new Int2LongOpenHashMap();
    /** Round the pieces as the last job left them; null: there were none, or it failed. */
    private @Nullable AABB room;
    /** The pieces as the last job left them, for the save of a chunk that comes while the next is at work; what the job at work has made of them; and by block how it flies, null until a chunk asks. */
    private @Nullable Flying flying, made;
    private @Nullable Int2ObjectOpenHashMap<Flying.Way> ways;
    /** How those flew that an earlier run left in the air, until the laws have taken them up: the server may go down again before. */
    private final Int2ObjectOpenHashMap<Flying.Way> resumed = new Int2ObjectOpenHashMap<>();
    /** Chunks it took blocks from, or laid some in. */
    private final LongOpenHashSet holes = new LongOpenHashSet();
    /** Of all its events the largest share: they are one fall. */
    private float drops;
    private int idle, opens;
    private boolean broken;
    /** The laws met an error: nothing moves any more, what is in the air is laid down ({@link #layDown}), off the server thread and written in portions as ever; and that has begun. */
    private boolean settles, laid;
    // without physics: what is knocked out, what the last look found, the window it looked at
    private Removals still = new Removals(), took;
    private Fall found;
    private Seen seen;
    private int numbers, opened;
    /** Tick of its last event, weakening by fire or water too. */
    private int told;
    /** For the log and the bench: ns on the server thread and in the laws, ticks the laws were late, blocks moved. */
    long nsServer, nsLaws, nsFrame, nsPhysics, nsPieces, nsTold, nsLook, nsLoad, nsQueued, longest, worstServer, bytes;
    int late, ticks, moved, most, anew;
    /** {@link #moved} when it last came to rest. */
    private int rested;
    /** By {@link Falls#orders}, when its laws were last set to work. */
    long ordered;
    /** Ticks it has waited for its turn since. */
    private int waits;
    /** {@link #again} was asked for. */
    private boolean beside;

    /** Whose blocks these are: then the world is his to write; null: this fall's own. */
    final @Nullable Flown owner;
    /** His names of them, by number. */
    private final Int2ObjectOpenHashMap<Object> keys = new Int2ObjectOpenHashMap<>();

    Wreck(Falls falls, int id, ServerLevel level, BlockPos centre, Cause cause, @Nullable Flown owner) {
        this.owner = owner;
        this.falls = falls;
        this.id = id;
        this.level = level;
        this.centre = centre;
        this.cause = cause;
        places.add(centre);
        to = Consequences.of(cause);
        writer = BlockWriter.of(level, cause);
        shot = new Seen(level, centre, SEEN, writer, halted);
        if (Physics.ready()) {
            run = new Collapse(shot, centre.getX(), centre.getY(), centre.getZ(), REACH, PIECES, id * 31L + centre.asLong());
            run.falls = falls();
            run.guests = owner != null;
            if (WHY) run.why = s -> DestructionMod.LOG.info("Fall {} at {}, {} s: {}", id, centre.toShortString(), String.format(Locale.ROOT, "%.2f", run.time), s);
            track = new Track(run, b -> Block.getId(look(b)));
        } else {
            run = null;
            track = null;
        }
        shown = Running.start(level, FallPackets.FALL, cause, Vec3.atCenterOf(centre), TOLD, new FallPackets.Whole(centre, track == null ? NOTHING : track.whole()));
        if (track != null) shown.newcomers(this::whole);
    }

    /** Whether the law of support here says what comes down after what its events take. */
    private boolean falls() {
        return owner == null && cause.may().falls() && Support.of(level) == null;
    }

    /** Everything in the air as the players who follow the fall have it; null while the laws are at work on it: the tick does not wait for them. */
    private FallPackets.@Nullable Whole whole() {
        if (job != null && !job.isDone()) {
            newcomer = true;
            return null;
        }
        if (settles) return new FallPackets.Whole(centre, NOTHING);
        if (job != null && !ahead) {
            byte[] news = result();
            if (news == null) return new FallPackets.Whole(centre, NOTHING);
            shown.tell(FallPackets.TICK, news);
            ahead = true;
        }
        return new FallPackets.Whole(centre, track.whole());
    }

    /** What the job found; null: it failed, and this fall is over. */
    private byte @Nullable [] result() {
        try {
            return job.join();
        } catch (CompletionException e) {
            if (!broken && !halted.get()) DestructionMod.LOG.error("Destruction: the fall at {} ends early{}", centre.toShortString(), run == null || stuck ? "" : "; " + run.waits(), e.getCause());
            broken = true;
            return null;
        }
    }

    /**
     * Whether an event of {@code c} at the place belongs to this fall. Two falls in one house would each let the same blocks go, so they are one
     * whoever began it, unless claims there answer the two causes differently.
     */
    boolean takes(ServerLevel l, BlockPos p, Cause c) {
        if (owner != null || broken || settles || l != level || !c.origin().equals(cause.origin()) || !c.may().equals(cause.may()) || !shot.holds(p, REACH / 2)) return false;
        return Objects.equals(c.player(), cause.player()) && c.by() == cause.by() || shot.same(BlockWriter.of(level, c));
    }

    /** Whether blocks of his from there fly with these. */
    boolean takes(ServerLevel l, BlockPos p, Flown of) {
        return owner == of && !broken && !settles && l == level && shot.holds(p, REACH / 2);
    }

    /** Blocks of the {@link #owner}, which he has taken out of the world. Those that have lost their hold go as one piece if they touch. */
    void fly(List<Flown.Body> all) {
        idle = 0;
        told = ticks;
        old = stays = true;
        if (run == null) {
            // no physics here: each comes down where it stood, by what is under it
            for (Flown.Body b : all) {
                owner.begins(b.key());
                owner.bits(b.key(), b.from());
            }
            return;
        }
        unflown.addAll(all);
        orders.add(() -> {
            IntArrayList falls = new IntArrayList();
            for (Flown.Body b : all) {
                unflown.remove(b);
                int n = run.guest(b.from().getX(), b.from().getY(), b.from().getZ(), Materials.of(b.is()));
                look(n, b.is());
                keys.put(n, b.key());
                begun.add(b.key());
                leaving.put(b.from().asLong(), ticks);
                if (b.speed().lengthSqr() > 0) run.fly(n, (float) b.speed().x, (float) b.speed().y, (float) b.speed().z);
                else falls.add(n);
            }
            if (!falls.isEmpty()) run.falls(falls.toIntArray());
        });
    }

    /** A part of something of the {@link #owner}'s that moved. */
    void fly(Flown.Part part) {
        idle = 0;
        told = ticks;
        old = stays = true;
        // the cells it would have left had it stood straight there: numbers near those of the world
        BlockPos at = BlockPos.containing(part.at()), by = at.subtract(part.own());
        if (run == null) {
            for (Flown.Of b : part.blocks()) owner.bits(b.key(), b.own().offset(by));
            return;
        }
        Vec3 off = part.at().subtract(Vec3.atCenterOf(at));
        Flying.Way way = new Flying.Way(0, at.getX(), at.getY(), at.getZ(), (float) off.x, (float) off.y, (float) off.z, part.turn(), part.speed().toVector3f(), part.spin().toVector3f());
        orders.add(() -> {
            int n = part.blocks().size();
            int[] b = new int[n], x = new int[n], y = new int[n], z = new int[n];
            for (int i = 0; i < n; i++) {
                Flown.Of o = part.blocks().get(i);
                BlockPos p = o.own().offset(by);
                x[i] = p.getX();
                y[i] = p.getY();
                z[i] = p.getZ();
                var from = way.centre(x[i], y[i], z[i], at.getX(), at.getY(), at.getZ());
                b[i] = run.guest(at.getX() + Mth.floor(from.x), at.getY() + Mth.floor(from.y), at.getZ() + Mth.floor(from.z), Materials.of(o.is()));
                look(b[i], o.is());
                keys.put(b[i], o.key());
            }
            run.fly(way, b, x, y, z, false);
        });
    }

    /** Blocks of the {@link #owner} that are in bits: they only show. */
    void breaks(List<Flown.Bits> all) {
        idle = 0;
        told = ticks;
        old = stays = true;
        if (run == null) return;
        orders.add(() -> {
            for (Flown.Bits b : all) {
                int n = run.guest(b.from().getX(), b.from().getY(), b.from().getZ(), Materials.of(b.is()));
                look(n, b.is());
                run.breaks(n, (float) b.speed().x, (float) b.speed().y, (float) b.speed().z, b.crushed());
            }
        });
    }

    /** Whether all of the chunk is in its window. */
    boolean sees(ChunkPos at) {
        return shot.holds(at.getMiddleBlockPosition(0), 8);
    }

    /** Whether the places the two look at meet. */
    boolean meets(Wreck w) {
        return w != this && w.level == level && Math.abs(w.centre.getX() - centre.getX()) < 2 * SEEN && Math.abs(w.centre.getZ() - centre.getZ()) < 2 * SEEN;
    }

    /** It has come to rest, and has changed the world since it last had. */
    boolean rested() {
        if (idle != 1 || moved == rested) return false;
        rested = moved;
        return true;
    }

    /** A fall beside this one has come to rest: each saw the other's end of a bridge stand. It looks again when it rests itself: a long look would hold up what is in the air. */
    void again() {
        beside = run != null;
    }

    /** Whether one of its events was within this many blocks of a place. */
    boolean near(ServerLevel l, BlockPos at, int within) {
        if (l != level) return false;
        for (BlockPos p : places) if (p.closerThan(at, within)) return true;
        return false;
    }

    // ---- calls, server thread ----

    public void open(float items) {
        drops = Math.max(drops, items);
        opens++;
        opened = told = ticks;
        idle = 0;
        old = true;
        if (run != null) orders.add(run::open);
    }

    public void close() {
        opens = Math.max(0, opens - 1);
        if (run != null) orders.add(run::close);
    }

    public void remove(int x, int y, int z, float vx, float vy, float vz, boolean crushed) {
        doubt(x, y, z);
        if (run != null) orders.add(() -> run.remove(x, y, z, vx, vy, vz, crushed));
        else still.add(x, y, z, vx, vy, vz, crushed, false);
    }

    /** A wave has come this far ({@link Collapse#gust}). */
    void gust(ServerLevel l, Vec3 from, double near, double far, Gust by) {
        if (l != level || run == null || flying == null) return;
        // where its pieces are the laws alone know, and they may be at work; none is farther than it sees
        double at = Vec3.atCenterOf(centre).distanceTo(from);
        if (at + 2 * SEEN < near || at - 2 * SEEN >= far) return;
        orders.add(() -> run.gust(from.x - run.x0, from.y - run.y0, from.z - run.z0, near, far, by));
    }

    /** {@link ua.zentix.destruction.api.Destruction.Event#release}. */
    public void release(Collection<BlockPos> at) {
        for (BlockPos p : at) doubt(p.getX(), p.getY(), p.getZ());
        int[] all = at.stream().flatMapToInt(p -> IntStream.of(p.getX(), p.getY(), p.getZ())).toArray();
        if (run != null) orders.add(() -> run.release(all));
        else for (BlockPos p : at) still.add(p.getX(), p.getY(), p.getZ(), 0, 0, 0, false, false);
    }

    /** Those of the places that may be changed. */
    public List<BlockPos> allowed(Collection<BlockPos> at) {
        List<BlockPos> all = new ArrayList<>(at);
        if (!all.isEmpty()) writer.filter(all);
        return all;
    }

    public void loosen(int x, int y, int z) {
        if (run != null) orders.add(() -> run.loosen(x, y, z));
        else still.loosen(x, y, z);
    }

    /** {@code bears}: something may come down with it. */
    public void weakened(int x, int y, int z, float share, boolean bears) {
        drops = Math.max(drops, DROPS);
        told = ticks;
        idle = 0;
        doubt(x, y, z);
        if (run != null) orders.add(() -> run.weakened(x, y, z, share, bears));
        else if (share <= 0 && bears) still.add(x, y, z, 0, 0, 0, true, false);
    }

    /** It has gone on this long after the last event told to it, longer than anything takes to fall, and neither the laws nor the writing are behind. */
    boolean endless() {
        return ticks - told > LONGEST && job == null && changes.isEmpty();
    }

    /** One that does not end is laid down as after an error, off the server thread. False: that did not end it either. */
    boolean laysDown() {
        if (settles || run == null) return false;
        settles = true;
        told = ticks;
        idle = 0;
        shown.end();
        return true;
    }

    /** From its first block to its last, s. */
    double lasted() {
        return (ticks - idle) / 20.;
    }

    /** What it still waits for, for the log. */
    String waits() {
        return "events " + orders.size() + ", craft " + aboard.size() + ", blocks to write " + changes.size() + ", to wake " + edge.size() + ", open " + opens
                + ", laws at work " + (job != null && !job.isDone()) + (job != null && !job.isDone() || run == null ? "" : ", " + run.waits());
    }

    // ---- a tick, server thread ----

    /** Takes up what the laws found out since the last tick. False: over. */
    boolean collect() {
        long t = System.nanoTime();
        ticks++;
        if (job != null && !job.isDone()) {
            late++;
            if (!goesOn && run != null && !settles) {
                goesOn = true;
                CompletableFuture<byte[]> ends = job;
                MinecraftServer server = level.getServer();
                ends.whenComplete((news, x) -> server.tell(new TickTask(server.getTickCount(), () -> falls.goesOn(this, ends))));
            }
            if (!slow && ran() > falls.patience / 3) {
                slow = true;
                DestructionMod.LOG.warn("Destruction: one step of fall {} at {} has taken {} s so far, its laws are at {}", id, centre.toShortString(), ran() / 1_000_000_000, where());
            }
            return true;
        }
        goesOn = newcomer = false;
        if (job != null) {
            byte[] news = result();
            job = null;
            if (broken) {
                if (run == null || settles || halted.get()) {
                    abandon();
                    return false;
                }
                // the motion is over, not the fall: what it had let go still comes down
                broken = false;
                settles = true;
                untold();
                shown.end();
            } else if (run != null) take(news);
            else ends();
        }
        if (run == null && opens > 0 && ticks - opened > 20) {
            opens = 0;
            unclosed();
        }
        if (laid && changes.isEmpty()) strays(Map.of());
        boolean busy = settles && !laid || !orders.isEmpty() || !aboard.isEmpty() || !changes.isEmpty() || !edge.isEmpty() || (run == null ? still.size > 0 || opens > 0 : run.active());
        if (!busy && beside) {
            beside = false;
            busy = old = true;
            shotAt = ticks - FRESH;
            orders.add(run::again);
        }
        idle = busy ? 0 : idle + 1;
        count(t);
        return idle <= LINGERS;
    }

    /**
     * The laws have ended between two ticks, after one that waited for them: they go on at once. Waiting for the next tick a fall whose laws need 55 ms for a tick would go at half its speed; and
     * as only a tick that was missed is made up for, once, it never goes faster than the game.
     */
    void goesOn(CompletableFuture<byte[]> ended) {
        // an error is the next tick's, and one where nothing moves yet waits for its turn
        if (job != ended || settles || newcomer || !moves() || ended.isCompletedExceptionally()) return;
        long t = System.nanoTime();
        byte[] news = result();
        job = null;
        goesOn = false;
        take(news);
        count(t);
        order();
    }

    /**
     * After a failure that leaves no other end: what the laws had changed by then is written, what is in the air goes to bits, nothing is left half done. Of a fall that was let go
     * the last step is not told, so the world's own count ({@link #aloft}) says what is in the air: a piece that settled in that step is no piece any more.
     */
    private void abandon() {
        if (owner != null) {
            gives();
            return;
        }
        if (run != null && !stuck && !halted.get()) untold();
        while (write()) {}
        Map<Integer, Vec3> at = new HashMap<>();
        if (run != null && !stuck) for (Piece p : run.pieces) for (int i = 0; i < p.block.length; i++) if (p.block[i] < known) {
            Vector3f c = p.centre(i, new Vector3f());
            at.put(p.block[i], new Vec3(run.x0 + c.x, run.y0 + c.y, run.z0 + c.z));
        }
        if (cause.may().rubbleStays()) strays(at);
        else at.forEach((b, p) -> bits(b, look(b), p));
        while (write()) {}
    }

    /** What the world has given up and nobody has a place for goes to bits, where it is or where it stood. */
    private void strays(Map<Integer, Vec3> at) {
        for (int b : aloft.keySet().toIntArray()) bits(b, look(b), at.getOrDefault(b, Vec3.atCenterOf(BlockPos.of(aloft.get(b)))));
    }

    /** What the step that failed had changed by then: a building it let go must not stay in the world, standing on nothing. */
    private void untold() {
        looks();
        take(NOTHING);
    }

    /** The looks of the blocks that left since. */
    private void looks() {
        for (; known < run.count; known++) if (owner == null) look(known, shot.state(run.fromX[known], run.fromY[known], run.fromZ[known]));
    }

    private void unclosed() {
        DestructionMod.LOG.warn("Destruction: an event at {} was never closed by its caller; closed after a second", centre.toShortString());
    }

    private void count(long since) {
        long t = System.nanoTime() - since;
        nsServer += t;
        worstServer = Math.max(worstServer, t);
    }

    /** An event broke something here, or something is under way: it does not wait for others. */
    boolean moves() {
        return stays || flying != null || settles || !changes.isEmpty();
    }

    /** Its laws wait for a thread. */
    boolean queued() {
        return job != null && !job.isDone() && began == 0;
    }

    /** There is something for its laws to do, and they are not at it. */
    boolean wants() {
        return job == null && idle == 0;
    }

    /** It is not its turn: that is no fall without end. */
    void waited() {
        told = ticks;
        waits++;
    }

    /** Sets the laws to work on the next tick of the fall; after the players have been told of this one. */
    void order() {
        if (job != null || idle > 0) return;
        ordered = ++falls.orders;
        long t = System.nanoTime();
        begin();
        count(t);
    }

    private void begin() {
        if (run == null) {
            // the next look is at the place as the last one left it
            if (opens > 0 || still.size == 0 || !changes.isEmpty() || !edge.isEmpty()) return;
            Removals r = still;
            still = new Removals();
            Seen at = look();
            laws(() -> {
                look(at, r);
                return NOTHING;
            });
            return;
        }
        refresh();
        if (settles) {
            laid = true;
            laws(layDown());
            return;
        }
        List<Hull> hulls = List.of();
        if (!run.pieces.isEmpty()) hulls = crafts.near(level, run, room());
        // blocks knocked out now fly at once, and one may start right beside a craft
        else if (!orders.isEmpty()) hulls = crafts.near(level, run, begins());
        else crafts.none();
        List<Hull> near = hulls;
        List<Runnable> now = orders;
        orders = new ArrayList<>();
        // this tick is its turn
        int waited = Math.max(0, waits - 1);
        waits = 0;
        ahead = false;
        laws(() -> {
            long t = System.nanoTime();
            boolean due = run.due();
            run.passes(waited * STEPS * Collapse.DT);
            for (Runnable r : now) r.run();
            run.hulls(near);
            // blocks knocked out leave the world before the long look at what stood on them
            run.wait = !due && run.due();
            for (int i = 0; i < STEPS; i++) run.step();
            if (run.wait) early += run.left.size();
            long since = System.nanoTime();
            looks();
            byte[] news = track.tick(STEPS * Collapse.DT);
            made = run.pieces.isEmpty() ? null : run.flying();
            if (made != null) room = around(run);
            nsTold += System.nanoTime() - since;
            nsLaws += t = System.nanoTime() - t;
            longest = Math.max(longest, t);
            nsFrame = run.nsFrame;
            nsPieces = run.nsPieces;
            nsLook = run.nsLook;
            nsLoad = run.nsLoad;
            nsPhysics = run.nsPhysics;
            anew = run.looks;
            return news;
        });
    }

    private void laws(Supplier<byte[]> work) {
        laws(w -> WorkBudget.background("fall", w), work);
    }

    /** Sets the laws to work on a thread of {@code on}. */
    private void laws(Function<Supplier<byte[]>, CompletableFuture<byte[]>> on, Supplier<byte[]> work) {
        began = 0;
        worker = null;
        room = null;
        long asked = System.nanoTime();
        job = on.apply(() -> {
            if (halted.get()) throw new IllegalStateException("the fall was let go");
            worker = Thread.currentThread();
            began = System.nanoTime();
            nsQueued += began - asked;
            return work.get();
        });
    }

    /** How long the job is at work already, ns; 0 while there is none or it waits for a thread. */
    long ran() {
        long since = began;
        return since == 0 || job == null || job.isDone() ? 0 : System.nanoTime() - since;
    }

    /** What the laws do right now, for the log. */
    private String where() {
        Thread t = worker;
        return t == null ? "nothing yet" : Arrays.stream(t.getStackTrace()).limit(8).map(e -> e.getFileName() + ":" + e.getLineNumber()).collect(Collectors.joining(" < "));
    }

    /** Round every place an event of this fall was at. */
    private AABB begins() {
        AABB all = new AABB(centre);
        for (BlockPos p : places) all = all.minmax(new AABB(p));
        return all.inflate(STARTS);
    }

    /** A block of an event that is not as the shot shows it, and not by this fall: the shot is out of date. */
    private void doubt(int x, int y, int z) {
        if (!wrong && !mine.contains(BlockPos.asLong(x, y, z)) && !shot.current(level, x, y, z)) wrong = true;
    }

    /** Before an event is worked in: a new look at the world, if others may have changed it. No job runs now. */
    private void refresh() {
        boolean now = wrong || old && ticks - shotAt >= FRESH;
        old = false;
        if (!now) return;
        // others changed the place in this very tick, after somebody's copy of it
        if (wrong) BlockWindow.stale(level);
        wrong = false;
        shotAt = ticks;
        Seen was = shot, after = shot = new Seen(level, centre, SEEN, writer, halted);
        LongOpenHashSet owed = new LongOpenHashSet();
        for (Change c : changes) if (c.kind != Kind.BITS) owed.add(c.at);
        // the owner takes his blocks out when he is told that they fly, a tick or two after they have left here
        leaving.values().removeIf(t -> ticks - t > FRESH + 20);
        owed.addAll(leaving.keySet());
        orders.addFirst(() -> {
            run.refresh(after, (x, y, z, b) -> owed.contains(BlockPos.asLong(x, y, z)) || b >= 0 && after.state(x, y, z).is(look(b).getBlock()));
            was.old();
        });
    }

    private Seen look() {
        if (seen == null && ticks < FRESH && !wrong) return seen = shot;
        if (wrong) BlockWindow.stale(level);
        wrong = false;
        return seen = shot = new Seen(level, centre, SEEN, writer, halted);
    }

    private void look(Seen at, Removals r) {
        took = r;
        found = falls() ? Fall.after(at, r, REACH) : null;
    }

    private void look(int block, BlockState s) {
        if (block >= looks.length) looks = java.util.Arrays.copyOf(looks, Math.max(block + 1, looks.length * 2));
        looks[block] = s;
    }

    private BlockState look(int block) {
        return looks[block];
    }

    /** Reads what the laws changed, tells the players, queues the world's part of it. */
    private void take(byte[] news) {
        if (run.late) {
            run.late = false;
            opens = 0;
            unclosed();
        }
        flying = made;
        resumed.clear();
        made = null;
        ways = null;
        most = Math.max(most, run.pieces.size());
        if (!ahead && !settles) shown.tell(FallPackets.TICK, news);
        ahead = false;
        bytes += news.length;
        blows();
        aboard();
        if (owner != null) {
            tells();
            run.taken();
            return;
        }
        carried();
        // from the cell it left: at the end of a fall it may lie again by now
        for (int i = 0; i < run.left.size(); i++) {
            int b = run.left.getInt(i);
            moves(new Change(Kind.LEAVES, b, BlockPos.asLong(run.leftX(i), run.leftY(i), run.leftZ(i)), look(b), null));
        }
        for (Collapse.Rest r : run.rests) {
            BlockState s = look(r.block()), lies = Materials.lies(s, r.turn(), r.block());
            look(r.block(), lies);
            lies(r.block(), r.x(), r.y(), r.z(), s, lies);
        }
        for (Collapse.Crumb c : run.crumbs) bits(c.block(), look(c.block()), new Vec3(run.x0 + c.x(), run.y0 + c.y(), run.z0 + c.z()));
        run.taken();
    }

    /** Of the {@link #owner}: what has begun to fly and he has not been told of, and places whose blocks he may not have taken out yet, with the tick. */
    private final Queue<Object> begun = new ConcurrentLinkedQueue<>();
    private final Set<Flown.Body> unflown = ConcurrentHashMap.newKeySet();
    private final Map<Long, Integer> leaving = new ConcurrentHashMap<>();

    /** Of blocks whose end is not known the owner is told that they are bits, where they stood. */
    private void gives() {
        for (Object key; (key = begun.poll()) != null; ) owner.begins(key);
        keys.forEach((b, key) -> owner.bits(key, run == null || stuck ? centre : from(b)));
        keys.clear();
        // handed over, and its laws failed before they came to them
        for (Flown.Body b : unflown) {
            owner.begins(b.key());
            owner.bits(b.key(), b.from());
        }
        unflown.clear();
    }

    /** What has become of the owner's blocks since the last tick. */
    private void tells() {
        for (Object key; (key = begun.poll()) != null; ) owner.begins(key);
        moved += run.rests.size() + run.crumbs.size();
        for (Collapse.Knock s : run.knocks) owner.knocks(keys.get(s.block()), new BlockPos(s.x(), s.y(), s.z()), Direction.fromDelta(s.dx(), s.dy(), s.dz()), s.peak(), s.push(), s.speed());
        for (Collapse.Rest r : run.rests) {
            BlockState lies = Materials.lies(look(r.block()), r.turn(), r.block());
            look(r.block(), lies);
            Object key = keys.remove(r.block());
            // none: as of crumbs, he knows its end already
            if (key != null) owner.lies(key, new BlockPos(r.x(), r.y(), r.z()), lies);
        }
        for (Collapse.Crumb c : run.crumbs) {
            Object key = keys.remove(c.block());
            // none: he knew it was in bits
            if (key != null) owner.bits(key, BlockPos.containing(run.x0 + c.x(), run.y0 + c.y(), run.z0 + c.z()));
        }
    }

    private void lies(int block, int x, int y, int z, BlockState was, BlockState lies) {
        if (cause.may().rubbleStays()) moves(new Change(Kind.LIES, block, BlockPos.asLong(x, y, z), lies, null));
        else bits(block, was, new Vec3(x + .5, y + .5, z + .5));
    }

    private void moves(Change c) {
        mine.add(c.at);
        changes.add(c);
    }

    private void bits(int block, BlockState s, Vec3 at) {
        changes.add(new Change(Kind.BITS, block, 0, s, at));
    }

    /** Tells whoever follows this mod's events which block went where: fire goes along. */
    private void carried() {
        if (to == Consequences.NONE) return;
        Int2IntOpenHashMap by = new Int2IntOpenHashMap();
        for (Piece p : run.born) if (p.parent == 0) for (int b : p.block) by.put(b, p.id);
        for (int b : run.left) if (by.containsKey(b)) to.moved(level, from(b), null, by.get(b), cause);
        for (Collapse.Crumb c : run.crumbs) to.moved(level, from(c.block()), null, -1, cause);
        for (Collapse.Rest r : run.rests) to.moved(level, from(r.block()), new BlockPos(r.x(), r.y(), r.z()), 0, cause);
    }

    private BlockPos from(int block) {
        return new BlockPos(run.fromX[block], run.fromY[block], run.fromZ[block]);
    }

    /** The end of a fall without motion. */
    private void ends() {
        Map<Long, Integer> by = new HashMap<>();
        Set<Long> stays = new HashSet<>();
        if (found != null) for (int[] c : found.lies) stays.add(BlockPos.asLong(c[3], c[4], c[5]));
        // what an event throws has no way to fly here: it goes to bits, and leaves items as such
        for (int i = 0; i < took.size; i++) if (!by.containsKey(BlockPos.asLong(took.x[i], took.y[i], took.z[i]))) gone(took.x[i], took.y[i], took.z[i], true, by);
        if (found != null) {
            for (int[] c : found.fell) gone(c[0], c[1], c[2], !stays.contains(BlockPos.asLong(c[0], c[1], c[2])), by);
            for (int[] c : found.lies) {
                Integer n = by.get(BlockPos.asLong(c[3], c[4], c[5]));
                BlockState s = seen.state(c[3], c[4], c[5]);
                if (n == null) continue;
                lies(n, c[0], c[1], c[2], s, Materials.lies(s, new Quaternionf(), n));
                to.moved(level, new BlockPos(c[3], c[4], c[5]), new BlockPos(c[0], c[1], c[2]), 0, cause);
            }
        }
        changes.addAll(crumbs);
        crumbs.clear();
    }

    private void gone(int x, int y, int z, boolean bits, Map<Long, Integer> by) {
        BlockState s = seen.state(x, y, z);
        if (s.isAir()) return;
        long at = BlockPos.asLong(x, y, z);
        by.put(at, ++numbers);
        moves(new Change(Kind.LEAVES, numbers, at, s, null));
        if (!bits) return;
        // after all have left, or each would wait for the write of its own
        crumbs.add(new Change(Kind.BITS, numbers, 0, s, new Vec3(x + .5, y + .5, z + .5)));
        to.moved(level, new BlockPos(x, y, z), null, -1, cause);
    }

    // ---- the world ----

    /** Writes a few changes; false: nothing waits. */
    boolean write() {
        if (!aboard.isEmpty()) {
            long t = System.nanoTime();
            Crafts.Blow b = aboard.peek();
            int n = Math.min(32, b.broken().size());
            List<BlockPos> some = b.broken().subList(0, n);
            falls.gather(this, () -> writer.brokenOn(b.id(), b.seen(), some));
            some.clear();
            if (b.broken().isEmpty()) aboard.poll();
            count(t);
            return true;
        }
        ways = null;
        if (changes.isEmpty()) {
            if (edge.isEmpty()) return false;
            // what stood by a block that is gone hears of it once all are gone: torches drop, water and sand run
            int n = Math.min(64, edge.size());
            List<BlockPos> some = edge.subList(edge.size() - n, edge.size());
            falls.gather(this, () -> writer.wake(some));
            some.clear();
            return !edge.isEmpty();
        }
        long t = System.nanoTime();
        var portion = new BlockWriter.Portion();
        List<Change> in = new ArrayList<>();
        List<BlockPos> done = new ArrayList<>();
        IntOpenHashSet blocks = new IntOpenHashSet();
        LongOpenHashSet cells = new LongOpenHashSet();
        // changes follow each other: the chunks round a block are asked for once and not for each of its neighbours
        long asked = ChunkPos.INVALID_CHUNK_POS;
        boolean ready = false;
        for (int i = 0; i < 64 && !changes.isEmpty(); i++) {
            Change c = changes.peek();
            // what became of the block or the cell a moment ago is known only when the portion is written
            if (blocks.contains(c.block) || c.kind != Kind.BITS && cells.contains(c.at)) break;
            changes.poll();
            if (lost.contains(c.block)) continue;
            if (c.kind == Kind.BITS) {
                landed(c.block);
                drop(c.is, c.bits);
                continue;
            }
            BlockPos p = BlockPos.of(c.at);
            // the ticket holds the chunks of a running fall; one that is gone all the same keeps what it had
            if (ChunkPos.asLong(p) != asked) {
                asked = ChunkPos.asLong(p);
                ready = writer.ready(p);
            }
            BlockState there = ready ? level.getBlockState(p) : AIR;
            if (c.kind == Kind.LEAVES) {
                // somebody changed the place since: it is theirs now
                if (!ready || there.getBlock() != c.is.getBlock()) {
                    lost.add(c.block);
                    continue;
                }
                var held = BlockWriter.held(level, p);
                BlockState then = there.getFluidState().createLegacyBlock();
                // a part of a machine gives the whole of it, so the other parts are gone before they are looked at
                if (there.hasBlockEntity()) {
                    falls.whole(this, () -> {
                        spill(there, p);
                        done.addAll(writer.leaves(p, there, then, held));
                    });
                } else portion.add(p, there, then, held);
            } else if (ready && there.canBeReplaced() && lifted(p, c.is)) portion.add(p, there, c.is);
            else {
                refused(c);
                continue;
            }
            in.add(c);
            blocks.add(c.block);
            cells.add(c.at);
        }
        if (!in.isEmpty()) {
            if (portion.size() > 0) falls.gather(this, () -> done.addAll(writer.set(portion)));
            moved += done.size();
            edge.addAll(done);
            LongOpenHashSet went = new LongOpenHashSet();
            for (BlockPos p : done) went.add(p.asLong());
            Support by = owner == null ? Support.of(level) : null;
            if (by != null) by.took(level, in.stream().filter(c -> c.kind == Kind.LEAVES && went.contains(c.at)).map(c -> BlockPos.of(c.at)).toList(), cause);
            for (Change c : in) if (went.contains(c.at)) {
                landed(c.block);
                if (c.kind == Kind.LIES || Materials.of(c.is).form() != Stuff.Form.CROWN) {
                    holes.add(ChunkPos.asLong(BlockPos.of(c.at)));
                    Aloft.hole(level, falls, this, c.at, c.kind == Kind.LIES ? AIR : c.is, cause.may());
                }
                // where nothing stays as rubble, nothing is owed
                if (c.kind != Kind.LEAVES || !cause.may().rubbleStays() || c.is.hasBlockEntity()) continue;
                aloft.put(c.block, c.at);
                Aloft.leaves(level, falls, this, c.block, BlockPos.of(c.at), c.is, cause.may());
            }
            if (done.size() < in.size()) {
                for (BlockPos p : done) cells.remove(p.asLong());
                for (Change c : in) if (cells.contains(c.at)) refused(c);
            }
        }
        count(t);
        return !changes.isEmpty() || !edge.isEmpty();
    }

    /** Whoever is where rubble comes to rest gets on top of it. False: there is no room over it or a craft is here, so nothing may lie here. */
    private boolean lifted(BlockPos p, BlockState lies) {
        var shape = lies.getCollisionShape(level, p);
        if (shape.isEmpty()) return true;
        // a craft may have come here since the laws saw it
        for (BlockPos b : Craft.plotBlocksAt(level, Vec3.atCenterOf(p))) if (!level.getBlockState(b).isAir()) return false;
        AABB full = shape.bounds().move(p);
        List<Entity> in = new ArrayList<>();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, full, v -> v.isAlive() && !v.isSpectator())) {
            Entity body = e.getRootVehicle();
            // a seat on a craft is where the craft keeps its blocks, not where one sees it
            if (Craft.isInPlot(level, body.position())) return false;
            double up = full.maxY - body.getY();
            if (up <= 0 || in.contains(body)) continue;
            if (!level.noCollision(body, body.getBoundingBox().move(0, up, 0))) return false;
            in.add(body);
        }
        for (Entity body : in) body.teleportRelative(0, full.maxY - body.getY(), 0);
        return true;
    }

    /** The world does not take the change: a block that stays where it was is no rubble, rubble without a place is an item. */
    private void refused(Change c) {
        if (c.kind == Kind.LIES) drop(c.is, Vec3.atCenterOf(BlockPos.of(c.at)));
        landed(c.block);
        lost.add(c.block);
    }

    private void landed(int block) {
        if (aloft.containsKey(block)) Aloft.lies(level, id, block, aloft.remove(block));
    }

    /** How a block in the air flies, as the world has it now: one that has come down and is still to be written is on its last step. */
    Flying.@Nullable Way way(int block) {
        if (ways == null) {
            ways = new Int2ObjectOpenHashMap<>(resumed);
            for (int i = 0; flying != null && i < flying.pieces.length; i++) {
                Flying.Way way = null;
                int[] of = flying.pieces[i].block;
                for (int k = 0; k < of.length; k++) if (aloft.containsKey(of[k])) {
                    long at = aloft.get(of[k]);
                    if (way == null) way = flying.way((long) id << 32 | flying.pieces[i].id, i, k, BlockPos.getX(at), BlockPos.getY(at), BlockPos.getZ(at));
                    ways.put(of[k], way);
                }
            }
            for (Change c : changes) if (c.kind != Kind.LEAVES && aloft.containsKey(c.block)) {
                BlockPos from = BlockPos.of(aloft.get(c.block));
                Vec3 to = (c.kind == Kind.LIES ? Vec3.atCenterOf(BlockPos.of(c.at)) : c.bits).subtract(Vec3.atCenterOf(from));
                ways.put(c.block, new Flying.Way((long) id << 32 | -c.block & 0xFFFFFFFFL, from.getX(), from.getY(), from.getZ(), (float) to.x, (float) to.y, (float) to.z, new Quaternionf(), new Vector3f(), new Vector3f()));
            }
        }
        return ways.get(block);
    }

    /** For tests: how many blocks were told to the world before the long look at what stood on them began. */
    int early() {
        return early;
    }

    int aloft() {
        return aloft.size();
    }

    /** For tests: the motion meets an error at the next piece. */
    void spoil() {
        orders.add(run::spoil);
        idle = 0;
    }

    /** For tests: the heights of all that is in the air, in one sum. */
    double height() {
        double sum = 0;
        for (var e : aloft.int2LongEntrySet()) {
            int x = BlockPos.getX(e.getLongValue()), y = BlockPos.getY(e.getLongValue()), z = BlockPos.getZ(e.getLongValue());
            Flying.Way way = way(e.getIntKey());
            sum += way == null ? y : way.centre(x, y, z, x, y, z).y + y;
        }
        return sum;
    }

    /** For tests: a law that never ends. */
    void stick() {
        orders.add(() -> {
            for (int y = 0; ; y++) shot.at(centre.getX(), y, centre.getZ());
        });
        idle = 0;
    }

    /** For tests: the fall is gone, and nothing it owed is written. */
    void crash() {
        halted.set(true);
        if (job != null) result();
        if (run != null) run.free();
        shown.end();
    }

    /**
     * A thing with something inside falls out as an item with what it keeps; the rest of its contents spill as it goes. Loot nobody has opened yet stays
     * in the item ({@link Unopened}).
     */
    private void spill(BlockState s, BlockPos p) {
        if (!writer.may(p)) return;
        falls.gather(this, () -> {
            if (Unopened.falls(level, p) || !level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) return;
            Block.dropResources(s, level, p, level.getBlockEntity(p), cause.player(level), ItemStack.EMPTY);
        });
    }

    /** Bits of a block: some leave an item. */
    private void drop(BlockState s, Vec3 at) {
        drop(falls, level, owed, s, at, drops);
    }

    /** @param owed by kind, what the event would have left so far */
    static void drop(Falls falls, ServerLevel level, Reference2DoubleOpenHashMap<Block> owed, BlockState s, Vec3 at, double share) {
        if (s.isAir() || s.hasBlockEntity() || !level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) return;
        if (!leaves(level, owed, s, share)) return;
        LootParams.Builder b = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, at).withParameter(LootContextParams.TOOL, ItemStack.EMPTY);
        for (ItemStack i : s.getDrops(b)) falls.leavings(level).lay(i, at);
    }

    /** Whether one more block of the kind leaves its things, of which the event would leave this share. Ore always does. */
    private static boolean leaves(ServerLevel level, Reference2DoubleOpenHashMap<Block> owed, BlockState s, double share) {
        if (s.is(Tags.Blocks.ORES)) return true;
        double all = owed.addTo(s.getBlock(), share) + share;
        return level.random.nextDouble() < share * Math.min(1, PLENTY / all);
    }

    /** What a block that this fall let go gives of itself, a torch, a carpet, a chest: a thing with an inside gives all of it, for some keep there what they hold. */
    void left(BlockState s, List<ItemStack> things, Vec3 at) {
        boolean leaves = s.hasBlockEntity() || leaves(level, owed, s, 1);
        for (ItemStack i : things) if (leaves || !i.getComponentsPatch().isEmpty()) falls.leavings(level).lay(i, at);
    }

    /** Where the pieces are now. */
    private AABB room() {
        return room != null ? room : (room = around(run));
    }

    private static AABB around(Collapse run) {
        float x0 = 1e9f, y0 = 1e9f, z0 = 1e9f, x1 = -1e9f, y1 = -1e9f, z1 = -1e9f;
        for (Piece p : run.pieces) {
            x0 = Math.min(x0, p.at.x - p.radius);
            y0 = Math.min(y0, p.at.y - p.radius);
            z0 = Math.min(z0, p.at.z - p.radius);
            x1 = Math.max(x1, p.at.x + p.radius);
            y1 = Math.max(y1, p.at.y + p.radius);
            z1 = Math.max(z1, p.at.z + p.radius);
        }
        return new AABB(x0, y0, z0, x1, y1, z1).move(run.x0, run.y0, run.z0);
    }

    /** What the pieces did to craft: these are pushed, and lose the blocks that did not bear it; Sable makes of the rest what it will. */
    private void aboard() {
        for (Crafts.Blow b : crafts.blows()) {
            if (b.speed().lengthSqr() > 1e-6) Craft.push(b.sub(), b.at(), b.speed());
            if (!b.broken().isEmpty()) aboard.add(b);
        }
    }

    /** Pieces hit whoever is in their way: by speed and weight. Game numbers. */
    private void blows() {
        if (run.pieces.isEmpty()) return;
        AABB box = room().inflate(1);
        Vector3f c = new Vector3f();
        DamageSource harms = cause.damage(level, DamageTypes.FALLING_BLOCK);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, v -> v.isAlive() && !v.isSpectator())) {
            AABB b = e.getBoundingBox().move(-run.x0, -run.y0, -run.z0).inflate(.45);
            Vec3 m = b.getCenter();
            for (Piece p : run.pieces) {
                float far = p.radius + 2.5f, speed = p.speed.length();
                if (speed < 4 || p.at.distanceSquared((float) m.x, (float) m.y, (float) m.z) > far * far) continue;
                boolean hit = false;
                for (int k = 0; k < p.size() && !hit; k++) {
                    p.centre(k, c);
                    hit = b.contains(c.x, c.y, c.z);
                }
                if (!hit) continue;
                float harm = Math.min(40, (speed - 3) * Math.min(3, .8f + (float) Math.sqrt(p.mass) * .3f));
                if (e.hurt(harms, harm))
                    e.push(p.speed.x * .02, Math.max(0, p.speed.y) * .02, p.speed.z * .02);
                break;
            }
        }
    }

    // ---- the end ----

    /** Waits for the job until then; true: there is none, or it has ended. */
    boolean ended(long until) {
        while (job != null && !job.isDone()) {
            if (System.nanoTime() - until >= 0) return false;
            LockSupport.parkNanos(1_000_000);
        }
        return true;
    }

    /** The laws of this fall are not waited for any longer: they stop at the next block they ask for. */
    void halt() {
        if (job == null || job.isDone() || halted.get()) return;
        DestructionMod.LOG.warn("Destruction: fall {} at {} is let go, its laws have not come to an end in {} s; what is in the air goes to bits; they are at {}", id, centre.toShortString(), ran() / 1_000_000_000, where());
        halted.set(true);
    }

    /** What the job found, let go after {@code until}; null: nothing will come of it, and this fall is over. */
    private byte @Nullable [] last(long until) {
        // one told to stop already has had its time: the others need theirs
        if (!ended(halted.get() ? System.nanoTime() : until)) {
            halt();
            stuck = !ended(System.nanoTime() + GRACE);
        }
        byte[] news = stuck ? null : result();
        job = null;
        if (news != null) return news;
        if (stuck && began != 0) DestructionMod.LOG.warn("Destruction: the thread of fall {} does not stop", id);
        abandon();
        free();
        return null;
    }

    /** A thread of its own: at a stop the shared ones may be busy with what nobody needs any more. */
    private static CompletableFuture<byte[]> apart(Supplier<byte[]> work) {
        return CompletableFuture.supplyAsync(work, r -> {
            Thread t = new Thread(r, "Zentix last falls");
            t.setDaemon(true);
            t.start();
        });
    }

    /** The end without motion, for a thread of the laws: what is in the air or will not stand comes down at once ({@link Collapse#finish}). */
    private Supplier<byte[]> layDown() {
        List<Runnable> now = orders;
        orders = new ArrayList<>();
        return () -> {
            for (Runnable r : now) r.run();
            run.wait = false;
            run.finish();
            made = null;
            looks();
            return NOTHING;
        };
    }

    /** The server stops or the world closes: what is in the air comes down now. {@code until}: by {@link System#nanoTime}, later the laws are not waited for. */
    void finish(long until) {
        if (job != null) {
            byte[] news = last(until);
            if (news == null) return;
            if (run != null) take(news);
            else ends();
        }
        if (run != null) {
            refresh();
            laws(Wreck::apart, layDown());
            if (last(until) == null) return;
            take(NOTHING);
        } else if (still.size > 0) {
            while (write()) {}
            Seen at = look();
            Removals r = still;
            laws(Wreck::apart, () -> {
                look(at, r);
                return NOTHING;
            });
            if (last(until) == null) return;
            ends();
        }
        while (write()) {}
        // laid down after an error, and that failed as well
        if (run != null) strays(Map.of());
        while (write()) {}
        over();
        free();
    }

    /** It has come to its end: a server that starts again has nothing to go on with. */
    void over() {
        for (long c : holes) Aloft.over(level, id, c);
        holes.clear();
    }

    /** It came to rest by itself, or broke off: then the next run looks at what it left. */
    void closes() {
        if (owner != null) gives();
        if (!broken) over();
        free();
    }

    /** Far glass has gone ({@code was}: what stood in each place): what it alone held comes down. */
    void unheld(Map<BlockPos, BlockState> was) {
        if (was.isEmpty() || !cause.may().falls()) return;
        idle = 0;
        told = ticks;
        stays = true;
        drops = Math.max(drops, DROPS);
        int[] at = new int[was.size() * 3];
        Stuff[] of = new Stuff[was.size()];
        int n = 0;
        for (var e : was.entrySet()) {
            at[n * 3] = e.getKey().getX();
            at[n * 3 + 1] = e.getKey().getY();
            at[n * 3 + 2] = e.getKey().getZ();
            of[n++] = Materials.of(e.getValue());
        }
        if (run != null) orders.add(() -> run.unheld(at, of));
        else {
            Seen now = new Seen(level, centre, SEEN, writer, halted);
            Map<BlockPos, Stuff> glass = new HashMap<>();
            was.forEach((p, s) -> glass.put(p, Materials.of(s)));
            Cells before = (x, y, z) -> {
                Stuff s = glass.get(new BlockPos(x, y, z));
                return s != null ? s : now.at(x, y, z);
            };
            Frame.each(Frame.beside(now, before, (x, y, z) -> !glass.containsKey(new BlockPos(x, y, z)), (x, y, z) -> false, at, null), (x, y, z) -> still.add(x, y, z, 0, 0, 0, true, false));
        }
    }

    /** Its laws are at work: nothing may be handed to them but by {@link #orders}. */
    boolean works() {
        return job != null;
    }

    /** A fall that went down with its server goes on: what was in the air flies on, and what hangs beside the places it emptied comes down. Only while its laws are not at work. */
    void resume(Long2ObjectOpenHashMap<BlockState> places, List<Aloft.One> flown) {
        if (run == null) return;
        idle = 0;
        told = ticks;
        old = stays = true;
        drops = Math.max(drops, DROPS);
        Map<Flying.Way, List<Aloft.One>> bodies = new LinkedHashMap<>();
        for (Aloft.One o : flown) bodies.computeIfAbsent(o.way(), k -> new ArrayList<>()).add(o);
        bodies.forEach((way, of) -> {
            BlockPos first = of.getFirst().at();
            // saved without its way, it falls from where it stood
            Flying.Way on = way != null ? way : new Flying.Way(0, first.getX(), first.getY(), first.getZ(), 0, 0, 0, new Quaternionf(), new Vector3f(), new Vector3f());
            int[] b = new int[of.size()], x = b.clone(), y = b.clone(), z = b.clone();
            for (int i = 0; i < b.length; i++) {
                Aloft.One o = of.get(i);
                x[i] = o.at().getX();
                y[i] = o.at().getY();
                z[i] = o.at().getZ();
                b[i] = run.enlist(on, x[i], y[i], z[i], Materials.of(o.is()));
                look(b[i], o.is());
                // the server may go down again before they lie
                aloft.put(b[i], o.at().asLong());
                resumed.put(b[i], on);
                Aloft.leaves(level, falls, this, b[i], o.at(), o.is(), cause.may());
            }
            orders.add(() -> run.fly(on, b, x, y, z, way != null));
        });
        known = run.count;
        ways = null;
        if (!falls()) return;
        // it may go down again before it has moved anything
        int[] at = new int[places.size() * 3];
        Stuff[] was = new Stuff[places.size()];
        int n = 0;
        for (var e : places.long2ObjectEntrySet()) {
            BlockPos p = BlockPos.of(e.getLongKey());
            holes.add(ChunkPos.asLong(p));
            Aloft.hole(level, falls, this, p.asLong(), e.getValue(), cause.may());
            at[n * 3] = p.getX();
            at[n * 3 + 1] = p.getY();
            at[n * 3 + 2] = p.getZ();
            was[n++] = Materials.of(e.getValue());
        }
        orders.add(() -> run.resume(at, was));
    }

    void free() {
        for (int b : aloft.keySet().toIntArray()) landed(b);
        if (run != null && !stuck) run.free();
        shown.end();
    }
}
