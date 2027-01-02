package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.Became;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Heat;
import ua.zentix.base.api.Material;
import ua.zentix.base.api.Trace;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.base.api.WorkClock;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.BlastMod;
import ua.zentix.blast.api.Detonation;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.law.Charge;
import ua.zentix.blast.law.Fireball;
import ua.zentix.blast.law.Reach;
import ua.zentix.blast.law.Water;
import ua.zentix.blast.law.Wave;
import ua.zentix.blast.law.Worn;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Opening;
import ua.zentix.destruction.law.Stream;
import ua.zentix.destruction.law.Warm;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.world.WorldLaws;

/**
 * All blasts of the server, whoever asked for them: one queue in the common budget of a tick, so hundreds take more ticks, not longer ones, and one
 * memory of what is broken but still stands, so none finds a wall another has taken.
 */
public final class Blasts {
    public static final Blasts ALL = new Blasts();

    /** Of the tick's common budget the queue takes at most, and leaves to those behind it: what a blast breaks must fall. Before them all. */
    private static final WorkBudget.Share SHARE = new WorkBudget.Share(.5, .3, false);
    private static final int ORDER = -10;
    /** Farthest looked down for the ground, blocks. */
    private static final int LOOKS = 24;
    /** From so many kg on (twice a creeper's power over TNT's) the laws take milliseconds: they run beside the tick. */
    private static final double BIG = Charge.ofPower(5);
    /** Heat that reaches surfaces as light and hot gas, J a kilogram: a tenth of the charge's; at three metres from a TNT it lights leaves and wool, not planks (est.). */
    private static final double HEAT = 4.6e5;
    /** It lights nothing beyond so many radii of the ball (est.). */
    private static final double LIGHTS = 3;
    /** Fuel is strewn over so many metres for the cube root of its kilograms (est.). */
    private static final double STREWN = 1.5;
    /** Speed of what a body has knocked out on its way in, m/s (est.). */
    private static final double PIERCED = 8;

    /**
     * One blast.
     *
     * @param bodies whom it may reach; null: looked for when it goes off
     * @param weak   blocks that go whatever our law says
     * @param breaks blocks may go
     * @param lights where the game would lay its fire when the blocks have gone; empty: it lights nothing, or the game does it
     * @param shut   chunks closed to it
     * @param order  a charge asked for by its kilograms; null: an explosion of the game
     */
    record Waiting(Author author, Cause cause, Vec3 at, double kg, @Nullable List<LivingEntity> bodies, List<BlockPos> weak, boolean breaks, List<BlockPos> lights, LongOpenHashSet shut, @Nullable Order order) {
        Explosion x() {
            return author.x;
        }

        /** One scale for all that goes off on a face, or a block of TNT would dig the pit of a charge ten times its size; below ground the law digs wide enough. */
        double crater() {
            return order != null && order.what.deep() > 0 ? 1 : Blast.CRATER;
        }

        /** The game's own chance for an explosion of the game: all, or with the decay one of its radius. A charge by its kilograms leaves it to destruction. */
        float items() {
            return order != null ? -1 : x().getBlockInteraction() == Explosion.BlockInteraction.DESTROY_WITH_DECAY ? Math.min(1, 1 / Math.max(1, x().radius())) : 1;
        }
    }

    record Order(Detonation what, Consumer<Detonation.Answer> then, Runnable gone) {}

    /** Told when the world no longer shows the blocks of a front, nor those {@code shared} of its hole that an earlier charge has taken. */
    private record Emptying(@Nullable Front front, long[] shared, Runnable then) {}

    /**
     * Fronts under way in a level, and the blocks they have taken that the world still shows: destruction takes them out some ticks later, and
     * a blast in between must not find the wall that has gone.
     */
    static final class Going {
        /** Longest wait: a place that never empties was refused, by a player who built there or by a chunk that left. */
        static final int TICKS = 200;
        final List<Front> fronts = new ArrayList<>();
        /** Blasts whose laws are counted beside the tick; true: counted, they go on in the queue. */
        final List<BooleanSupplier> beside = new ArrayList<>();
        /** Craft that still lose what bursts have taken of them: seconds, and nobody waits for them. True: over. */
        final List<BooleanSupplier> aboard = new ArrayList<>();
        /** Charges asked for in this tick. */
        List<Waiting> asked = new ArrayList<>();
        /** The craft round those, by the new law: as they lay when it was asked. */
        final Map<Waiting, Crafts> crafts = new IdentityHashMap<>();
        CompletableFuture<?> last = CompletableFuture.completedFuture(null);
        final List<Emptying> emptying = new ArrayList<>();
        final Long2LongOpenHashMap until = new Long2LongOpenHashMap();
        final Shown shown = new Shown();
        final Bursts bursts;
        final Gases gases;
        /** What the charges of this tick whose blocks the law of bursts says have told of: none of them tells of a block another has told of. */
        final LongOpenHashSet heard = new LongOpenHashSet();
        /** What blasts counted one after another read alike, until one of them or a new tick changes it: {@link #until}'s places, and the cracks far round a place. */
        private @Nullable LongOpenHashSet taken;
        private @Nullable Cells worn;
        private Vec3 round = Vec3.ZERO;

        /** Lit TNT that has gone off in this tick. */
        private long tick;
        private int lit;

        Going(Blasts blasts, ServerLevel level) {
            gases = new Gases(level);
            bursts = new Bursts(blasts, level, gases);
        }

        void take(long p, long until) {
            this.until.put(p, until);
            changed();
        }

        void changed() {
            taken = null;
            worn = null;
        }

        /** Not to be written to: laws read it on other threads. */
        LongOpenHashSet taken() {
            if (taken == null) taken = new LongOpenHashSet(until.keySet());
            return taken;
        }

        /** Cracks round a place, as far as a wave goes. One look serves the charges beside each other, if others wait. */
        Cells cracks(ServerLevel level, Vec3 at, boolean others) {
            if (worn != null && Math.max(Math.abs(at.x - round.x), Math.max(Math.abs(at.y - round.y), Math.abs(at.z - round.z))) <= Wave.FURTHEST) return worn;
            if (!others) return Blasts.cracks(level, at, Wave.FURTHEST + 2);
            round = at;
            return worn = Blasts.cracks(level, at, 2 * Wave.FURTHEST + 2);
        }

        List<Emptying> emptied() {
            if (emptying.isEmpty()) return List.of();
            List<Emptying> out = new ArrayList<>();
            emptying.removeIf(m -> {
                if (m.front != null && m.front.stands(until::containsKey)) return false;
                for (long p : m.shared) if (until.containsKey(p)) return false;
                out.add(m);
                return true;
            });
            return out;
        }

        /** Forgets what the world shows as gone: what comes to lie there next is a block again. */
        void sweep(ServerLevel level) {
            changed();
            if (until.isEmpty()) return;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            // tens of thousands of places in a few chunks
            Long2ObjectOpenHashMap<LevelChunk> chunks = new Long2ObjectOpenHashMap<>();
            for (var i = until.long2LongEntrySet().fastIterator(); i.hasNext(); ) {
                var e = i.next();
                p.set(e.getLongKey());
                LevelChunk chunk = chunks.computeIfAbsent(ChunkPos.asLong(p), c -> level.getChunkSource().getChunkNow(ChunkPos.getX(c), ChunkPos.getZ(c)));
                if (chunk == null || e.getLongValue() < level.getGameTime() || chunk.getBlockState(p).isAir()) i.remove();
            }
        }
    }

    /** By level, until it unloads. */
    private final Map<ServerLevel, ArrayDeque<Runnable>> queues = new IdentityHashMap<>();
    private final Map<ServerLevel, Going> going = new IdentityHashMap<>();
    private final Blast blast = new Blast();
    /** Blasts run and their time, ns, since the start: for tests. */
    public int runs;
    public long spent, longest, law;

    /** The law of bursts is met by the compiler for so long at the start, ns. */
    private static final long WARM = 15_000_000_000L;

    /** Longest wait for the laws when the server stops, ns. */
    private static final long LAST = 20_000_000_000L;

    private Blasts() {}

    /** Once, at setup. */
    public void register(IEventBus bus) {
        bus.addListener(this::tick);
        WorkBudget.lane(Base.id("blast"), ORDER, SHARE, new Turn());
        Became.listen((level, at, was, is) -> Sight.changes++);
        Became.listenWritten((level, chunk) -> Sight.changes++);
        // after the mods, which may ask for their last charges, before destruction
        bus.addListener(EventPriority.LOW, (ServerStoppingEvent e) -> finish());
        if (Bursts.on) Aboard.listen(bus);
        Falling falling = new Falling();
        WorldLaws.flies(falling);
        Destruction.supports(new Holding());
        bus.addListener((ServerStoppedEvent e) -> falling.forget());
        WorldLaws.leaves((level, cause, at, is) -> {
            Going g = going.get(level);
            Destruction.drop(level, cause, is, at, g == null ? -1 : g.bursts.items(cause));
        });
        WorldLaws.onBurst((level, at, substance, kg, cause, spoken, given) -> {
            if (Bursts.on) going(level).bursts.other(at, kg, cause);
        });
        bus.addListener(EventPriority.LOWEST, (EntityJoinLevelEvent e) -> {
            if (Bursts.on && e.getLevel() instanceof ServerLevel level) going(level).bursts.fuses.joins(e.getEntity());
        });
        bus.addListener((LevelEvent.Unload e) -> {
            if (!(e.getLevel() instanceof ServerLevel level)) return;
            queues.remove(level);
            going.remove(level);
        });
        // after destruction's table, which this one is made of
        bus.addListener(EventPriority.LOW, (TagsUpdatedEvent e) -> Matter.forget());
        bus.addListener(EventPriority.LOW, (DataMapsUpdatedEvent e) -> Matter.forget());
        bus.addListener((ServerAboutToStartEvent e) -> WorkBudget.background("blast", () -> {
            Blast.warm();
            if (Bursts.on && ModList.get().isLoaded("sable")) Aboard.warm();
            if (Bursts.on) Stream.warm(System.nanoTime() + WARM / 8);
            if (Bursts.on) warm(0, System.nanoTime() + WARM);
            return null;
        }));
    }

    /** House by house, so that whoever has real work for these threads has his turn between two. */
    private static void warm(int house, long until) {
        WorkBudget.background("blast", () -> {
            Warm.up(house);
            if (System.nanoTime() < until) warm(house + 1, until);
            return null;
        });
    }

    void add(ServerLevel level, Waiting w) {
        queue(level).add(() -> run(level, w));
    }

    /** One more lit TNT goes off. How many have in this tick, with it. */
    int lit(ServerLevel level) {
        Going g = going(level);
        if (g.tick != level.getGameTime()) g.lit = 0;
        g.tick = level.getGameTime();
        return ++g.lit;
    }

    /** A charge of this tick: those of one tick are all counted over the world as it stands at its end, and only then break it. */
    void ask(ServerLevel level, Waiting w) {
        Going g = going(level);
        g.asked.add(w);
        // where craft lie now, when the charge's place is right: at the tick's end a fast one is a block further
        Crafts crafts = Bursts.on ? Crafts.round(level, w.at, w.kg, w.order.what.pierced(), w.crater()) : null;
        if (crafts != null) g.crafts.put(w, crafts);
    }

    private Going going(ServerLevel level) {
        return going.computeIfAbsent(level, k -> new Going(this, k));
    }

    private ArrayDeque<Runnable> queue(ServerLevel level) {
        return queues.computeIfAbsent(level, k -> new ArrayDeque<>());
    }

    private void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        Going g = going.get(level);
        if (g != null) {
            g.fronts.removeIf(f -> !f.tick());
            for (int i = g.beside.size() - 1; i >= 0; i--) if (g.beside.get(i).getAsBoolean()) g.beside.remove(i);
            g.aboard.removeIf(BooleanSupplier::getAsBoolean);
            g.sweep(level);
            // what is told may ask for more
            for (Emptying m : g.emptied()) m.then.run();
            if (!g.asked.isEmpty()) salvo(level, g);
        }
    }

    /** Runs what waits, in the time all heavy work shares; one blast a tick at least. */
    private final class Turn implements WorkBudget.Lane {
        /** One server runs in a game at a time; what it holds are measurements, not the world's state. */
        private final WorkClock clock = WorkClock.decaying(.5);

        @Override
        public boolean pending(MinecraftServer server) {
            for (ArrayDeque<Runnable> q : queues.values()) if (!q.isEmpty()) return true;
            return false;
        }

        @Override
        public WorkClock clock(MinecraftServer server) {
            return clock;
        }

        @Override
        public void work(MinecraftServer server, List<ServerLevel> levels, WorkClock clock) {
            for (ServerLevel level : levels) {
                ArrayDeque<Runnable> queue = queues.get(level);
                while (queue != null && !queue.isEmpty() && clock.canStart()) {
                    long began = clock.begin();
                    queue.poll().run();
                    long took = clock.end(began);
                    runs++;
                    spent += took;
                    longest = Math.max(longest, took);
                }
            }
        }

        @Override
        public void after(MinecraftServer server, List<ServerLevel> levels) {
            for (var e : going.entrySet()) {
                e.getValue().shown.tick(e.getKey());
                e.getValue().bursts.tick(e.getValue());
                e.getValue().gases.tick();
                if (e.getValue().beside.isEmpty() && queue(e.getKey()).isEmpty()) e.getValue().heard.clear();
            }
        }
    }

    /** Explosions still waiting in a level. */
    public int waiting(ServerLevel level) {
        ArrayDeque<Runnable> queue = queues.get(level);
        return queue == null ? 0 : queue.size();
    }

    /** Bursts that still take something of craft, or may: for tests. */
    public int aboard(ServerLevel level) {
        return going(level).aboard.size();
    }

    /** Waits for the laws counted beside the tick: for tests, whose ticks do not wait for the clock. Not for a salvo, which goes on from tick to tick. */
    public void await(ServerLevel level) {
        Going g = going.get(level);
        if (g != null) g.last.join();
    }

    /** Whether the law of bursts still has to say what goes, and what it has said of late: for tests. */
    public Bursts bursts(ServerLevel level) {
        return going(level).bursts;
    }

    /** Everything asked for and under way ends now, but its fire: a stopping server must not save half a blast. Destruction ends its falls after this. */
    public void finish() {
        long until = System.nanoTime() + LAST;
        for (boolean more = true; more; ) {
            more = false;
            for (ServerLevel level : Set.copyOf(going.keySet())) {
                Going g = going.get(level);
                if (!g.asked.isEmpty()) salvo(level, g);
                for (int i = g.beside.size() - 1; i >= 0; i--) if (g.beside.get(i).getAsBoolean()) g.beside.remove(i);
                g.aboard.removeIf(BooleanSupplier::getAsBoolean);
                if (!g.beside.isEmpty() || !g.aboard.isEmpty()) LockSupport.parkNanos(500_000);
            }
            for (ArrayDeque<Runnable> queue : List.copyOf(queues.values())) while (!queue.isEmpty()) queue.poll().run();
            for (Going g : going.values()) {
                for (Front f : g.fronts) f.finish();
                g.fronts.clear();
                more |= !g.beside.isEmpty() || !g.aboard.isEmpty() || !g.asked.isEmpty();
            }
            for (ArrayDeque<Runnable> queue : queues.values()) more |= !queue.isEmpty();
            if (more && System.nanoTime() > until) {
                BlastMod.LOG.error("Blasts have not ended within {} s of the stop: the rest is dropped", LAST / 1_000_000_000);
                return;
            }
        }
    }

    World world(ServerLevel level, Going g, BlockPos middle) {
        return new World(level, g.until, middle.getX(), middle.getY(), middle.getZ());
    }

    private void run(ServerLevel level, Waiting w) {
        Going g = going(level);
        Vec3 at = w.at;
        BlockPos middle = BlockPos.containing(at);
        World world = world(level, g, middle);
        if (w.breaks && world.at(middle.getX(), middle.getY(), middle.getZ()).getFluidState().isEmpty()) {
            Heap heap = Heap.round(world, middle);
            if (!heap.blocks.isEmpty()) {
                List<BlockPos> list = new ArrayList<>();
                for (long l : heap.blocks) list.add(BlockPos.of(l));
                allowed(level, w, list);
                heap.blocks.clear();
                for (BlockPos p : list) if (level.getBlockState(p).is(Blocks.TNT)) heap.blocks.add(p.asLong());
            }
            if (!heap.blocks.isEmpty()) {
                heap.middle();
                beside(level, w, new Vec3(heap.x, heap.y, heap.z), Charge.held(w.kg + heap.blocks.size() * Charge.ofPower(Heap.POWER)), heap.blocks, null, g);
                return;
            }
        }
        Crafts crafts = Crafts.round(level, at, w.kg, List.of(), w.crater());
        if (crafts != null) crafts.early = g.bursts.aboard();
        if (w.kg > BIG || crafts != null) {
            beside(level, w, at, w.kg, null, crafts, g);
            return;
        }
        long t0 = System.nanoTime();
        Cells cells = Worn.of(world::stuff, cracks(level, at, Wave.reach(1.8 * w.kg) + 2));
        Blast blast = Bursts.on ? new Blast() : this.blast;
        blast.run(cells, at.x, at.y, at.z, w.kg, 0, grounded(world::stuff, at) ? -1 : 0, 0, w.crater());
        law += System.nanoTime() - t0;
        done(level, w, at, w.kg, seen(world, world::stuff, at, w.kg), world, blast, g);
        g.gases.hulls(w, Map.of());
        blast.free();
    }

    /** The cracks round a place as they are now; read on any thread. Server thread. */
    private static Cells cracks(ServerLevel level, Vec3 at, int reach) {
        return Destruction.cracked(level, new BoundingBox(BlockPos.containing(at)).inflatedBy(reach), Worn.NONE);
    }

    static boolean grounded(Cells cells, Vec3 at) {
        return cells.at(Mth.floor(at.x), Mth.floor(at.y - Blast.LIES), Mth.floor(at.z)).solid();
    }

    /** What the laws have said; null and a line in the log: they have failed. */
    private static @Nullable Blast answer(CompletableFuture<Blast> laws, Waiting w) {
        try {
            return laws.join();
        } catch (CompletionException | CancellationException e) {
            BlastMod.LOG.error("The laws of a blast of {} kg at {} have failed", w.kg, w.at, e);
            return null;
        }
    }

    private void done(ServerLevel level, Waiting w, Vec3 at, double kg, Shown.Seen seen, BlockWindow window, Blast blast, Going g) {
        List<BlockPos> blocks = reaches(level, w, at, kg, seen, blast, g);
        if (!w.breaks) return;
        if (Bursts.takes(level, blast, kg)) {
            for (BlockPos p : blocks) g.heard.add(p.asLong());
            g.bursts.add(w, at, blast, window, () -> {});
        }
        else goes(level, w, blocks, window, blast, g);
    }

    /**
     * Wave, heat and picture go into the world; the wave is not asked after this.
     *
     * @return blocks that will go
     */
    private List<BlockPos> reaches(ServerLevel level, Waiting w, Vec3 at, double kg, Shown.Seen seen, Blast blast, Going g) {
        List<BlockPos> blocks = new ArrayList<>();
        // what an earlier one has taken by now is not there twice
        if (w.breaks) for (int i = 0; i < blast.size; i++) if (!g.until.containsKey(blast.place[i]) && !g.heard.contains(blast.place[i])) blocks.add(BlockPos.of(blast.place[i]));
        allowed(level, w, blocks);
        List<? extends Entity> bodies = w.bodies != null && at.equals(w.at) ? w.bodies : Bodies.round(level, w.x(), at, Bodies.far(Math.max(kg, blast.wave.from()[3]), Math.cbrt(kg / Charge.PER_POWER)), w.order != null, BlockWriter.of(level, w.cause));
        if (w.order != null) bodies = told(level, w, blocks, bodies);
        if (Trace.on()) Trace.write("blast", at, kg, blast.out, "kg, kg of it in the open: %s%s, %d blocks, %d bodies; players: %s", w.cause.brief(level), w.cause.by() != null || w.x().getDirectSourceEntity() == null ? "" : " (" + w.x().getDirectSourceEntity().getType().getDescriptionId() + ")", blocks.size(), bodies.size(),
                level.players().stream().map(p -> p.getScoreboardName() + " " + Math.round(p.getEyePosition().distanceTo(at)) + " m").collect(Collectors.joining(", ")));
        World world = world(level, g, BlockPos.containing(at));
        boolean wet = Water.in(world::stuff, at.x, at.y, at.z), later = w.breaks && Bursts.takes(level, blast, kg);
        List<Stream.Opens> walls = later ? null : walls(blast, blocks);
        // as far as whoever may take bodies out has been asked
        double asked = w.bodies != null && at.equals(w.at) ? 2 * w.x().radius() : Bodies.far(Math.max(kg, blast.wave.from()[3]), Math.cbrt(kg / Charge.PER_POWER));
        bodies(level, w, at, blast, world, bodies, asked, g, wet, walls);
        if (blast.inside instanceof Blast in) bodies(level, w, new Vec3(in.x, in.y, in.z), in, world, bodies, asked, g, false, walls == null ? null : walls.stream().filter(o -> !shaft(w, blast, o)).toList());
        // the game's own explosion has told of itself already
        if (w.order != null) level.gameEvent(w.x().getDirectSourceEntity(), GameEvent.EXPLODE, at);
        if (wet) Bodies.swimmers(level, w.author, world::stuff, kg, BlockWriter.of(level, w.cause));
        if (blast.out > .1) {
            // in the ground, however deep; what a wall loses is no crater
            Direction into = w.order == null ? null : w.order.what.into();
            seen = seen.of(blast.out, w.breaks && blast.contact.size > 0 ? into == null ? Blast.dug(blast.out, seen.high()) : into == Direction.DOWN ? 1 : 0 : 0, seen.water() > 0 ? 1 : blast.wave.away());
            if (w.order == null || w.order.what.shown()) g.shown.add(w.cause, at, seen, false);
            heat(level, at, seen, w.cause);
        }
        // nobody else knows of it, so it is shown whoever shows the charge itself
        if (blast.inside instanceof Blast in && in.out > .1) {
            Vec3 there = new Vec3(in.x, in.y, in.z);
            Shown.Seen s = seen(world, world::stuff, there, in.out).of(in.out, 0, in.wave.away());
            g.shown.add(w.cause, there, s, true);
            heat(level, there, s, w.cause);
        }
        boolean ours = w.breaks && Bursts.takes(level, blast, kg);
        // its front goes as far as a pane breaks
        Far far = ours ? null : Far.of(level, at, blast, w.breaks, 0);
        if (far != null) Destruction.sweep(level, far, w.cause);
        if (w.order != null && w.order.what.fuel() > 0)
            Consequences.of(w.cause).heat(level, new Heat.Fall(Heat.Fuel.LIQUID, w.order.what.fuel(), at, STREWN * Math.cbrt(w.order.what.fuel())), w.cause);
        return blocks;
    }

    /** What its front does to them now, and its gas, if it is shut in, when that has been worked. */
    private static void bodies(ServerLevel level, Waiting w, Vec3 at, Blast blast, World world, List<? extends Entity> bodies, double asked, Going g, boolean wet, @Nullable List<Stream.Opens> walls) {
        double[] from = blast.wave.from();
        if (blast.wave.radius() == 0) return;
        LongOpenHashSet hole = new LongOpenHashSet();
        for (int i = 0; i < blast.contact.size; i++) hole.add(BlockPos.asLong(blast.contact.x[i], blast.contact.y[i], blast.contact.z[i]));
        Hulls hulls = Hulls.near(level, w.at, Crafts.reach(w.kg));
        Cells land = hulls.over(kept(w, hole.isEmpty() ? world::stuff : (x, y, z) -> hole.contains(BlockPos.asLong(x, y, z)) ? Stuff.AIR : world.stuff(x, y, z)));
        List<Bodies.Struck> struck = bodies.isEmpty() ? List.of() : Bodies.harm(new Bodies.Burst(level, w.author, at, Math.cbrt(blast.out / Charge.PER_POWER)), from, land, hulls.none() ? world::top : (x, z) -> Integer.MAX_VALUE, () -> {
            hole.addAll(g.taken());
            BoundingBox box = new BoundingBox(BlockPos.containing(at)).inflatedBy((int) Math.ceil(Reach.far(from[3])) + 2);
            return hulls.over(kept(w, new Sections(BlockWindow.without(BlockWindow.shot(level, box), hole), box)));
        }, bodies, g.beside);
        if (!wet) g.gases.add(w, at, blast.out, struck, asked, g::taken, walls, hulls);
    }

    /** To the front a wall that may not break is one that never does: who stands behind it is safe. */
    private static Cells kept(Waiting w, Cells land) {
        if (w.breaks && w.shut.isEmpty()) return land;
        return (x, y, z) -> {
            Stuff s = land.at(x, y, z);
            return s != Stuff.UNKNOWN && s.solid() && (!w.breaks || w.shut.contains(ChunkPos.asLong(x >> 4, z >> 4))) ? FIRM : s;
        };
    }

    private static final Stuff FIRM = Stuff.of(Material.FIRM, 1).even();

    /** The way a body has made to the cave its charge went off in is narrower than a block: nothing comes out by it. */
    private static boolean shaft(Waiting w, Blast blast, Stream.Opens o) {
        if (w.order != null && w.order.what.pierced().contains(new BlockPos(o.x(), o.y(), o.z()))) return true;
        for (int i = 0; i < blast.contact.size; i++) if (blast.contact.x[i] == o.x() && blast.contact.y[i] == o.y() && blast.contact.z[i] == o.z()) return true;
        return false;
    }

    private static List<Stream.Opens> walls(Blast blast, List<BlockPos> goes) {
        LongOpenHashSet may = new LongOpenHashSet();
        for (BlockPos p : goes) may.add(p.asLong());
        List<Stream.Opens> l = new ArrayList<>();
        for (int i = 0; i < blast.size; i++) if (may.contains(blast.place[i])) l.add(new Stream.Opens(BlockPos.getX(blast.place[i]), BlockPos.getY(blast.place[i]), BlockPos.getZ(blast.place[i]), blast.seconds[i]));
        return l;
    }

    /** Other mods hear of a charge as of any explosion, and may take blocks and bodies out. A chunk where they leave one standing is closed to all that follows from it. */
    private static List<Entity> told(ServerLevel level, Waiting w, List<BlockPos> blocks, List<? extends Entity> bodies) {
        List<BlockPos> list = w.x().getToBlow();
        list.addAll(blocks);
        List<Entity> all = new ArrayList<>(bodies);
        EventHooks.onExplosionDetonate(level, w.x(), all, 2 * w.x().radius());
        if (!list.equals(blocks)) {
            Set<BlockPos> left = new HashSet<>(list);
            BlockWriter writer = BlockWriter.of(level, w.cause);
            // one that is gone was thrown or dropped by the listener itself: that protects nothing
            for (BlockPos p : blocks) if (!left.contains(p) && !level.getBlockState(p).isAir()) writer.close(p);
            // a refusal goes by chunk: what the listener left beside the block it took stays too
            list.removeIf(writer::closed);
        }
        blocks.clear();
        blocks.addAll(list);
        return all;
    }

    private void salvo(ServerLevel level, Going g) {
        Salvo salvo = new Salvo(level, g, g.asked);
        g.asked = new ArrayList<>();
        g.beside.add(salvo::step);
        salvo.step();
    }

    /**
     * Charges of one tick. Each reaches bodies as soon as it is counted, and its wave is forgotten; blocks go when all are counted. A few at a time:
     * a strong wave takes twenty megabytes.
     */
    private final class Salvo {
        private static final int AT_ONCE = 8;

        private record Counted(Waiting w, BlockWindow left, Shown.Seen seen, @Nullable Crafts crafts, CompletableFuture<Blast> laws) {}

        private final ServerLevel level;
        private final Going g;
        private final List<Counted> all = new ArrayList<>();
        private final List<Supplier<CompletableFuture<Blast>>> laws = new ArrayList<>();
        private final List<Runnable> breaks = new ArrayList<>();
        private int begun, queued, reached;

        Salvo(ServerLevel level, Going g, List<Waiting> asked) {
            this.level = level;
            this.g = g;
            LongOpenHashSet gone = g.taken();
            Cells worn = null;
            Vec3 round = Vec3.ZERO;
            for (Waiting w : asked) {
                Detonation d = w.order.what;
                Vec3 at = w.at, way = d.way();
                // one look at the cracks serves the charges beside each other
                if (worn == null || Math.max(Math.abs(at.x - round.x), Math.max(Math.abs(at.y - round.y), Math.abs(at.z - round.z))) > Wave.FURTHEST) worn = cracks(level, round = at, 2 * Wave.FURTHEST + 2);
                Cells cracks = worn;
                BoundingBox box = new BoundingBox(BlockPos.containing(at)).inflatedBy(Wave.FURTHEST + 2);
                // roofs come down round the charge, not round the place it went in at
                if (d.into() != null && d.deep() > 0) {
                    int far = (int) Math.ceil(Opening.shaken(w.kg)) + 2;
                    BlockPos in = BlockPos.containing(at.add(Vec3.atLowerCornerOf(d.into().getNormal()).scale(d.deep())));
                    box = new BoundingBox(Math.min(box.minX(), in.getX() - far), Math.min(box.minY(), in.getY() - far), Math.min(box.minZ(), in.getZ() - far),
                            Math.max(box.maxX(), in.getX() + far), Math.max(box.maxY(), in.getY() + far), Math.max(box.maxZ(), in.getZ() + far));
                }
                BoundingBox within = box;
                BlockWindow left = BlockWindow.without(BlockWindow.shot(level, box), gone);
                // a wall that is protected has no hole
                List<BlockPos> through = new ArrayList<>(w.breaks ? d.pierced() : List.of());
                if (!through.isEmpty()) allowed(level, w, through);
                LongOpenHashSet holes = new LongOpenHashSet();
                for (BlockPos p : through) holes.add(p.asLong());
                BlockWindow pierced = holes.isEmpty() ? left : BlockWindow.without(left, holes);
                Shown.Seen seen = seen(pierced, (a, b, c) -> Matter.of(pierced.at(a, b, c)), at, w.kg);
                CompletableFuture<Blast> answer = new CompletableFuture<>();
                Crafts crafts = Bursts.on ? g.crafts.remove(w) : Crafts.round(level, at, w.kg, d.pierced(), w.crater());
                if (crafts != null) crafts.early = g.bursts.aboard();
                // with craft beside it a building has to know of them before it is asked
                else g.bursts.strikes(w);
                all.add(new Counted(w, left, seen, crafts, answer));
                laws.add(() -> WorkBudget.background("blast", () -> {
                    Blast big = count(d, at, w.kg, w.crater(), left, pierced, holes, within, cracks, crafts != null);
                    if (crafts != null) crafts.count(big, new Sections(left, within), way);
                    return big;
                }));
            }
            g.last = CompletableFuture.allOf(all.stream().map(Counted::laws).toArray(CompletableFuture[]::new));
        }

        /** Once a tick; true: over. */
        boolean step() {
            for (; begun < all.size() && begun - reached < AT_ONCE; begun++) {
                CompletableFuture<Blast> to = all.get(begun).laws;
                laws.set(begun, null).get().whenComplete((b, e) -> {
                    if (e == null) to.complete(b);
                    else to.completeExceptionally(e);
                });
            }
            // in the order they were asked for: which of two takes a block must not depend on the machine
            for (; queued < begun && all.get(queued).laws.isDone(); queued++) {
                Counted c = all.get(queued);
                queue(level).add(() -> reach(c));
            }
            return queued == all.size();
        }

        private void reach(Counted c) {
            Waiting w = c.w;
            Blast blast = answer(c.laws, w);
            if (blast == null) breaks.add(() -> {
                g.bursts.fails(w);
                w.order.then.accept(Detonation.Answer.REFUSED);
            });
            else {
                boolean other = w.breaks && Bursts.takes(level, blast, w.kg);
                long[] shared = w.breaks && !other ? Arrays.stream(blast.place, 0, blast.size).filter(g.until::containsKey).toArray() : new long[0];
                List<BlockPos> blocks = reaches(level, w, w.at, w.kg, c.seen, blast, g);
                blast.free();
                if (c.crafts != null) c.crafts.go(level, w, other ? g.bursts.craft : null, g.aboard, g.gases);
                else g.gases.hulls(w, Map.of());
                if (!other) for (BlockPos p : blocks) g.take(p.asLong(), level.getGameTime() + Going.TICKS);
                if (other) for (BlockPos p : blocks) g.heard.add(p.asLong());
                if (other) breaks.add(() -> {
                    w.order.then.accept(Detonation.Answer.WENT_OFF);
                    g.bursts.add(w, w.at, blast, c.left, w.order.gone);
                });
                else breaks.add(() -> {
                    g.bursts.fails(w);
                    Front front = w.breaks ? goes(level, w, blocks, c.left, blast, g) : null;
                    w.order.then.accept(Detonation.Answer.WENT_OFF);
                    if (front == null && shared.length == 0) w.order.gone.run();
                    else g.emptying.add(new Emptying(front, shared, w.order.gone));
                });
            }
            if (++reached == all.size()) queue(level).addAll(breaks);
        }
    }

    /**
     * One charge by the laws. Any thread.
     *
     * @param left  the land as it stands, {@code pierced}: without the {@code holes} the body made on its way in
     * @param craft a craft is near: the face may be its own
     */
    static Blast count(Detonation d, Vec3 at, double kg, double crater, BlockWindow left, BlockWindow pierced, LongOpenHashSet holes, BoundingBox within, Cells cracks, boolean craft) {
        Direction into = d.into();
        Cells there = new Sections(left, within), open = holes.isEmpty() ? there : new Sections(pierced, within);
        // the shaft a body has made in what it stands in is its way in, not a hollow: behind the face all is as it was
        Cells cells = Worn.of(into == null || holes.isEmpty() ? open : (a, b, c) -> into.getStepX() * (a + .5 - at.x) + into.getStepY() * (b + .5 - at.y) + into.getStepZ() * (c + .5 - at.z) > 0 ? there.at(a, b, c) : open.at(a, b, c), cracks);
        Blast big = new Blast();
        if (into == null) big.run(cells, at.x, at.y, at.z, kg, 0, grounded(cells, at) ? -1 : 0, 0, crater);
        else if (craft && !face(cells, at, into)) {
            // the face is a craft's: to the world the charge hangs in the air, where it has got to
            Vec3 in = at.add(Vec3.atLowerCornerOf(into.getNormal()).scale(d.deep()));
            big.run(cells, in.x, in.y, in.z, kg, 0, 0, 0, crater);
        }
        else big.run(cells, at.x, at.y, at.z, kg, into.getStepX(), into.getStepY(), into.getStepZ(), d.deep(), crater);
        if (!holes.isEmpty()) {
            for (long l : holes) big.pierced(BlockPos.getX(l), BlockPos.getY(l), BlockPos.getZ(l), d.way().x * PIERCED, d.way().y * PIERCED, d.way().z * PIERCED);
            big.sort();
        }
        return big;
    }

    /** Whether the world has something behind a face. */
    private static boolean face(Cells cells, Vec3 at, Direction into) {
        for (double k = 0; k < .8; k += .2) if (cells.at(Mth.floor(at.x + k * into.getStepX()), Mth.floor(at.y + k * into.getStepY()), Mth.floor(at.z + k * into.getStepZ())).solid()) return true;
        return false;
    }

    /** Before the front takes a block: what burns must still be there. Water leaves none of it. */
    private static void heat(ServerLevel level, Vec3 at, Shown.Seen s, Cause cause) {
        if (s.water() > 0) return;
        double ball = Fireball.BALL * Math.cbrt(s.kg());
        Consequences.of(cause).heat(level, new Heat.Pulse(at, HEAT * s.kg(), Fireball.burns(s.kg()), LIGHTS * ball), cause);
    }

    /** A charge that is on its way: {@link Bursts#ahead}. */
    public void ahead(ServerLevel level, Object who, Detonation d, int ticks) {
        if (Bursts.on && d.cause().may().breaks()) going(level).bursts.ahead(who, d, Ordered.open(d), ticks);
    }

    /** One that was on its way will not go off: {@link Bursts#off}. */
    public void off(ServerLevel level, Object who) {
        if (Bursts.on) going(level).bursts.off(who);
    }

    /** What lies under it, and how far. */
    private static Shown.Seen seen(BlockWindow window, Cells cells, Vec3 at, double kg) {
        int x = BlockPos.containing(at).getX(), y = BlockPos.containing(at).getY(), z = BlockPos.containing(at).getZ();
        // lava takes a blast as water does, but throws no column of it
        if (Water.in(cells, at.x, at.y, at.z) && window.at(x, y, z).getFluidState().is(FluidTags.WATER)) {
            double deep = Water.depth(cells, at.x, at.y, at.z);
            int floor = y;
            while (y - floor < LOOKS && Water.in(cells, at.x, floor - .5, at.z)) floor--;
            return new Shown.Seen((float) kg, (float) -deep, (float) (deep + at.y - floor), 0, window.at(x, y, z), 1);
        }
        for (int k = 0; k < LOOKS; k++) {
            Stuff s = cells.at(x, y - k, z);
            // over water it dries the air like anywhere, but throws no dust
            if (s.solid() || Water.in(cells, at.x, y - k + .5, at.z)) return new Shown.Seen((float) kg, (float) Math.max(0, at.y - (y - k + 1)), 0, 0, window.at(x, y - k, z), 1);
        }
        return new Shown.Seen((float) kg, LOOKS, 0, 0, Blocks.AIR.defaultBlockState(), 1);
    }

    /**
     * A blast too much for a tick: its laws run on a shared thread, over a shot of the world.
     *
     * @param heap TNT that goes with it and stands until they are done; null: none
     */
    private void beside(ServerLevel level, Waiting w, Vec3 at, double kg, @Nullable LongArrayList heap, @Nullable Crafts known, Going g) {
        // no other blast of these ticks may count this TNT again
        if (heap != null) for (long l : heap) g.take(l, level.getGameTime() + Going.TICKS);
        BoundingBox box = new BoundingBox(BlockPos.containing(at)).inflatedBy(Wave.FURTHEST + 2);
        BlockWindow left = BlockWindow.without(BlockWindow.shot(level, box), g.taken());
        Crafts crafts = known != null ? known : Crafts.round(level, at, kg, List.of(), w.crater());
        if (crafts != null) crafts.early = g.bursts.aboard();
        Cells cracks = g.cracks(level, at, waiting(level) > 0);
        Shown.Seen seen = seen(left, (a, b, c) -> Matter.of(left.at(a, b, c)), at, kg);
        CompletableFuture<Blast> laws = WorkBudget.background("blast", () -> {
            Cells cells = Worn.of(new Sections(left, box), cracks);
            Blast big = new Blast();
            big.run(cells, at.x, at.y, at.z, kg, 0, grounded(cells, at) ? -1 : 0, 0, w.crater());
            if (crafts != null) crafts.count(big, cells, Vec3.ZERO);
            return big;
        });
        g.last = laws;
        g.beside.add(() -> {
            if (!laws.isDone()) return false;
            queue(level).add(() -> {
                Blast blast = answer(laws, w);
                if (heap != null) for (long l : heap) {
                    BlockPos p = BlockPos.of(l);
                    if (blast != null && level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) != null && level.getBlockState(p).is(Blocks.TNT)) {
                        // at the edge of the land in memory the neighbours are not asked: that would load the chunk they are in
                        int flags = held(level, p) ? Block.UPDATE_CLIENTS : Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
                        BlockWriter.changing(level, () -> BlockWriter.logged(level, p, () -> w.cause, () -> level.setBlock(p, Blocks.AIR.defaultBlockState(), flags)));
                    }
                    g.until.remove(l);
                    g.changed();
                }
                if (blast == null) return;
                // by the new law a building has to know of the craft in it before it is asked
                if (Bursts.on && crafts != null) crafts.go(level, w, w.breaks && Bursts.takes(level, blast, kg) ? g.bursts.craft : null, g.aboard, g.gases);
                done(level, w, at, kg, seen, left, blast, g);
                blast.free();
                // its craft may have had nothing to wait for and have answered before the gas asked
                if (!Bursts.on && crafts != null) crafts.go(level, w, null, g.aboard, g.gases);
                else if (crafts == null || crafts.answered()) g.gases.hulls(w, Map.of());
            });
            return true;
        });
    }

    /** Whether all that may react to a change here is in memory: the blocks beside it, and what wire beside it asks in its turn. */
    private static boolean held(ServerLevel level, BlockPos p) {
        for (int x = -2; x <= 2; x += 2) for (int z = -2; z <= 2; z += 2) if (level.getChunkSource().getChunkNow(p.getX() + x >> 4, p.getZ() + z >> 4) == null) return false;
        return true;
    }

    /** Leaves of the list what claims, other listeners and the author let go. */
    static void allowed(ServerLevel level, Waiting w, List<BlockPos> places) {
        places.removeIf(p -> w.shut.contains(ChunkPos.asLong(p)));
        BlockWriter.of(level, w.cause).filter(places);
        w.author.spare(level, places);
    }

    /**
     * Part of what the law of bursts has said ({@link Bursts}) goes.
     *
     * @param falls what loses its hold by it may fall as ever: nothing is built here; else that law has said what does
     * @param first the burst's first part: its fire and what goes whatever a law says come with it
     * @param gone  told when the last of it has left the world
     */
    void goes(ServerLevel level, Waiting w, boolean first, boolean falls, BlockWindow window, Blast part, Runnable gone) {
        Going g = going(level);
        List<BlockPos> blocks = new ArrayList<>();
        for (int i = 0; i < part.size; i++) if (!g.until.containsKey(part.place[i])) blocks.add(BlockPos.of(part.place[i]));
        allowed(level, w, blocks);
        WorldRules may = w.cause.may();
        Cause cause = new Cause(w.cause.event(), w.cause.origin(), w.cause.player(), w.cause.by(), new WorldRules(may.breaks(), may.glass(), may.burns(), may.rubbleStays(), falls && may.falls()));
        Front front = goes(level, new Waiting(w.author, cause, w.at, w.kg, null, first ? w.weak : List.of(), true, first ? w.lights : List.of(), w.shut, w.order), blocks, window, part, g);
        g.emptying.add(new Emptying(front, new long[0], gone));
    }

    private Front goes(ServerLevel level, Waiting w, List<BlockPos> list, BlockWindow window, Blast blast, Going g) {
        list.addAll(w.weak);
        Front front = new Front(level, w.x(), w.cause, window, blast, w.items(), list, places -> allowed(level, w, places), w.lights);
        g.changed();
        front.each(p -> g.take(p, level.getGameTime() + Going.TICKS));
        if (front.tick()) g.fronts.add(front);
        return front;
    }
}
