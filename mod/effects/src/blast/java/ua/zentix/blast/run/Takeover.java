package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Heat;
import ua.zentix.base.api.OwnExplosions;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.base.api.WorkClock;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.law.Charge;
import ua.zentix.blast.law.Water;
import ua.zentix.blast.law.Wave;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/**
 * Makes ordinary explosions, the game's and other mods', go by our laws. The explosion itself is not cancelled: a cancelled one is told
 * to clients all the same, and whoever made it waits for what it reports. In {@link ExplosionEvent.Detonate} its blocks and living
 * bodies are taken from it; everything else it pushes (primed TNT, items, arrows, carts) stays its own, or cannons would shoot
 * elsewhere. The blast is then run from a queue in the common budget of a tick: hundreds of TNT take more ticks, not longer ones.
 */
public final class Takeover {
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

    /**
     * One explosion waiting for its turn, as other mods have left it.
     *
     * @param weak   blocks that go whatever our law says
     * @param breaks blocks may go: no listener has emptied its list
     * @param shut   chunks of which every block was taken from its list
     */
    private record Waiting(Author author, Cause cause, List<LivingEntity> bodies, List<BlockPos> weak, boolean breaks, LongOpenHashSet shut) {
        Explosion x() {
            return author.x;
        }

        double kg() {
            return Charge.ofPower(x().radius());
        }
    }

    /**
     * Fronts under way in a level, and the blocks they have taken that the world still shows: destruction takes them out some ticks later, and
     * a blast in between must not find the wall that has gone.
     */
    private static final class Going {
        /** Longest wait: a place that never empties was refused, by a player who built there or by a chunk that left. */
        static final int TICKS = 200;
        final List<Front> fronts = new ArrayList<>();
        /** Heaps whose laws are counted; true: went off. */
        final List<BooleanSupplier> heaps = new ArrayList<>();
        CompletableFuture<Blast> last = CompletableFuture.completedFuture(null);
        final Long2LongOpenHashMap until = new Long2LongOpenHashMap();
        final Shown shown = new Shown();

        /** Forgets what the world shows as gone: what comes to lie there next is a block again. */
        void sweep(ServerLevel level) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (var i = until.long2LongEntrySet().fastIterator(); i.hasNext(); ) {
                var e = i.next();
                p.set(e.getLongKey());
                LevelChunk chunk = level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
                if (chunk == null || e.getLongValue() < level.getGameTime() || chunk.getBlockState(p).isAir()) i.remove();
            }
        }
    }

    /** By level, until it unloads. */
    private final Map<ServerLevel, ArrayDeque<Waiting>> queues = new IdentityHashMap<>();
    /** One answer per state, asked thousands of times a blast. Never cleared but replaced: in a single-player game the client's thread tells of new data too. */
    private volatile Map<BlockState, Stuff> known = new Reference2ObjectOpenHashMap<>();
    private final Map<ServerLevel, Going> going = new IdentityHashMap<>();
    private final ResourceLocation origin;
    private final Predicate<Explosion> ours;
    private final Blast blast = new Blast();
    /** The explosion whose event is under way, and its blocks before any listener. */
    private Explosion asked;
    private List<BlockPos> first = List.of();
    /** Blasts run and their time, ns, since the start: for tests. */
    public int runs;
    public long spent, longest, law;

    /**
     * @param origin whose they are: {@link Consequences} of that mod get their heat
     * @param ours false for an explosion that stays as its author made it
     */
    public Takeover(ResourceLocation origin, Predicate<Explosion> ours) {
        this.origin = origin;
        this.ours = ours;
    }

    public void register(IEventBus bus) {
        bus.addListener(EventPriority.HIGHEST, this::before);
        // claims have had their say of blocks and bodies
        bus.addListener(EventPriority.LOWEST, this::detonate);
        bus.addListener(this::tick);
        WorkBudget.lane(origin, ORDER, SHARE, new Turn());
        bus.addListener((LevelEvent.Unload e) -> {
            if (!(e.getLevel() instanceof ServerLevel level)) return;
            queues.remove(level);
            going.remove(level);
        });
        bus.addListener((TagsUpdatedEvent e) -> known = new Reference2ObjectOpenHashMap<>());
        bus.addListener((DataMapsUpdatedEvent e) -> known = new Reference2ObjectOpenHashMap<>());
        bus.addListener((ServerAboutToStartEvent e) -> Util.backgroundExecutor().execute(Blast::warm));
    }

    private boolean takes(ExplosionEvent.Detonate e) {
        Explosion x = e.getExplosion();
        return e.getLevel() instanceof ServerLevel && x.radius() > 0 && x.getBlockInteraction() != Explosion.BlockInteraction.TRIGGER_BLOCK && !OwnExplosions.is(x) && ours.test(x);
    }

    private void before(ExplosionEvent.Detonate e) {
        if (!takes(e)) return;
        asked = e.getExplosion();
        first = List.copyOf(e.getAffectedBlocks());
    }

    private void detonate(ExplosionEvent.Detonate e) {
        Explosion x = e.getExplosion();
        if (!(e.getLevel() instanceof ServerLevel level) || !takes(e)) return;
        List<LivingEntity> bodies = new ArrayList<>();
        e.getAffectedEntities().removeIf(b -> b instanceof LivingEntity body && bodies.add(body));
        List<BlockPos> blocks = e.getAffectedBlocks(), was = asked == x ? first : List.of();
        LongOpenHashSet shut = new LongOpenHashSet();
        for (BlockPos p : was) shut.add(ChunkPos.asLong(p));
        for (BlockPos p : blocks) shut.remove(ChunkPos.asLong(p));
        Author author = new Author(x);
        queues.computeIfAbsent(level, k -> new ArrayDeque<>())
                .add(new Waiting(author, cause(level, x), bodies, author.weak(level, blocks), x.interactsWithBlocks() && (was.isEmpty() || !blocks.isEmpty()), shut));
        blocks.clear();
        asked = null;
        first = List.of();
        Quiet.make(x);
    }

    private void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        Going g = going.get(level);
        if (g != null) {
            g.fronts.removeIf(f -> !f.tick());
            for (int i = g.heaps.size() - 1; i >= 0; i--) if (g.heaps.get(i).getAsBoolean()) g.heaps.remove(i);
            g.sweep(level);
        }
    }

    /** Runs what waits, in the time all heavy work shares; one blast a tick at least. */
    private final class Turn implements WorkBudget.Lane {
        /** One server runs in a game at a time; what it holds are measurements, not the world's state. */
        private final WorkClock clock = WorkClock.decaying(.5);

        @Override
        public boolean pending(MinecraftServer server) {
            for (ArrayDeque<Waiting> q : queues.values()) if (!q.isEmpty()) return true;
            return false;
        }

        @Override
        public WorkClock clock(MinecraftServer server) {
            return clock;
        }

        @Override
        public void work(MinecraftServer server, List<ServerLevel> levels, WorkClock clock) {
            for (ServerLevel level : levels) {
                ArrayDeque<Waiting> queue = queues.get(level);
                while (queue != null && !queue.isEmpty() && clock.canStart()) {
                    long began = clock.begin();
                    run(level, queue.poll());
                    long took = clock.end(began);
                    runs++;
                    spent += took;
                    longest = Math.max(longest, took);
                }
            }
        }

        @Override
        public void after(MinecraftServer server, List<ServerLevel> levels) {
            for (var e : going.entrySet()) e.getValue().shown.tick(e.getKey());
        }
    }

    /** Explosions still waiting in a level. */
    public int waiting(ServerLevel level) {
        ArrayDeque<Waiting> queue = queues.get(level);
        return queue == null ? 0 : queue.size();
    }

    /** Waits for the laws of the last heap: for tests, whose ticks do not wait for the clock. */
    public void await(ServerLevel level) {
        Going g = going.get(level);
        if (g != null) g.last.join();
    }

    private World world(ServerLevel level, Going g, BlockPos middle) {
        Map<BlockState, Stuff> answers = known;
        return new World(level, s -> answers.computeIfAbsent(s, Matter::of), g.until, middle.getX(), middle.getY(), middle.getZ());
    }

    private void run(ServerLevel level, Waiting w) {
        Going g = going.computeIfAbsent(level, k -> new Going());
        Vec3 at = w.x().center();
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
                beside(level, w, new Vec3(heap.x, heap.y, heap.z), w.kg() + heap.blocks.size() * Charge.ofPower(Heap.POWER), heap.blocks, g);
                return;
            }
        }
        if (w.kg() > BIG) {
            beside(level, w, at, w.kg(), null, g);
            return;
        }
        long t0 = System.nanoTime();
        blast.run(world::stuff, at.x, at.y, at.z, w.kg(), 0, grounded(world::stuff, at) ? -1 : 0, 0, Blast.CRATER);
        law += System.nanoTime() - t0;
        done(level, w, at, w.kg(), w.bodies, seen(world, world::stuff, at, w.kg()), world, blast, g);
    }

    private static boolean grounded(Cells cells, Vec3 at) {
        return cells.at(Mth.floor(at.x), Mth.floor(at.y - .3), Mth.floor(at.z)).solid();
    }

    /** What the laws have said goes into the world. */
    private void done(ServerLevel level, Waiting w, Vec3 at, double kg, List<LivingEntity> bodies, Shown.Seen seen, BlockWindow window, Blast blast, Going g) {
        Bodies.harm(level, w.author, at, Math.cbrt(kg / Charge.PER_POWER), blast, bodies);
        World world = world(level, g, BlockPos.containing(at));
        if (Water.in(world::stuff, at.x, at.y, at.z)) Bodies.swimmers(level, w.author, world::stuff, kg, BlockWriter.of(level, w.cause));
        seen = seen.digs(w.breaks && blast.contact.size > 0);
        g.shown.add(w.cause, at, seen);
        heat(level, at, seen, w.cause);
        if (w.breaks) goes(level, w, window, blast, g);
    }

    /** Before the front takes a block: what burns must still be there. Water leaves none of it. */
    private static void heat(ServerLevel level, Vec3 at, Shown.Seen s, Cause cause) {
        if (s.water() > 0) return;
        double ball = Shown.BALL * Math.cbrt(s.kg());
        Consequences.of(cause).heat(level, new Heat.Pulse(at, HEAT * s.kg(), Shown.burns(s.kg()), LIGHTS * ball), cause);
    }

    /** What lies under it, and how far. */
    private static Shown.Seen seen(BlockWindow window, Cells cells, Vec3 at, double kg) {
        int x = BlockPos.containing(at).getX(), y = BlockPos.containing(at).getY(), z = BlockPos.containing(at).getZ();
        // lava takes a blast as water does, but throws no column of it
        if (Water.in(cells, at.x, at.y, at.z) && window.at(x, y, z).getFluidState().is(FluidTags.WATER)) {
            double deep = Water.depth(cells, at.x, at.y, at.z);
            int floor = y;
            while (y - floor < LOOKS && Water.in(cells, at.x, floor - .5, at.z)) floor--;
            return new Shown.Seen((float) kg, (float) -deep, (float) (deep + at.y - floor), false, window.at(x, y, z));
        }
        for (int k = 0; k < LOOKS; k++) {
            Stuff s = cells.at(x, y - k, z);
            // over water it dries the air like anywhere, but throws no dust
            if (s.solid() || Water.in(cells, at.x, y - k + .5, at.z)) return new Shown.Seen((float) kg, (float) Math.max(0, at.y - (y - k + 1)), 0, false, window.at(x, y - k, z));
        }
        return new Shown.Seen((float) kg, LOOKS, 0, false, Blocks.AIR.defaultBlockState());
    }

    /**
     * A blast too much for a tick: its laws run on a shared thread, over a shot of the world.
     *
     * @param heap TNT that goes with it and stands until they are done; null: none
     */
    private void beside(ServerLevel level, Waiting w, Vec3 at, double kg, @Nullable LongArrayList heap, Going g) {
        // no other blast of these ticks may count this TNT again
        if (heap != null) for (long l : heap) g.until.put(l, level.getGameTime() + Going.TICKS);
        BlockWindow.Shot shot = BlockWindow.shot(level, new BoundingBox(BlockPos.containing(at)).inflatedBy(Wave.FURTHEST + 2));
        BlockWindow left = BlockWindow.without(shot, new LongOpenHashSet(g.until.keySet()));
        Map<BlockState, Stuff> now = known;
        Shown.Seen seen = seen(left, (a, b, c) -> now.computeIfAbsent(left.at(a, b, c), Matter::of), at, kg);
        CompletableFuture<Blast> laws = WorkBudget.background(() -> {
            Map<BlockState, Stuff> answers = new Reference2ObjectOpenHashMap<>();
            Cells cells = (a, b, c) -> left.known(a, b, c) ? answers.computeIfAbsent(left.at(a, b, c), Matter::of) : Stuff.UNKNOWN;
            Blast big = new Blast();
            big.run(cells, at.x, at.y, at.z, kg, 0, grounded(cells, at) ? -1 : 0, 0, Blast.CRATER);
            return big;
        });
        g.last = laws;
        g.heaps.add(() -> {
            if (!laws.isDone()) return false;
            if (heap != null) for (long l : heap) {
                BlockPos p = BlockPos.of(l);
                if (level.isLoaded(p) && level.getBlockState(p).is(Blocks.TNT)) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                g.until.remove(l);
            }
            done(level, w, at, kg, heap == null ? w.bodies : Bodies.round(level, w.x(), at, Wave.FURTHEST, BlockWriter.of(level, w.cause)), seen, left, laws.join(), g);
            return true;
        });
    }

    /** Leaves of the list what claims, other listeners and the author let go. */
    private static void allowed(ServerLevel level, Waiting w, List<BlockPos> places) {
        places.removeIf(p -> w.shut.contains(ChunkPos.asLong(p)));
        BlockWriter.of(level, w.cause).filter(places);
        w.author.spare(level, places);
    }

    private Cause cause(ServerLevel level, Explosion x) {
        Entity by = x.getDirectSourceEntity();
        return Cause.of(origin, x.getIndirectSourceEntity() instanceof Player p ? p : null, by == null ? null : by.getType(), new WorldRules(x.interactsWithBlocks(), x.interactsWithBlocks(), Author.lights(x) || x.interactsWithBlocks() && level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK), true, true));
    }

    private void goes(ServerLevel level, Waiting w, BlockWindow window, Blast blast, Going g) {
        List<BlockPos> list = new ArrayList<>(blast.size);
        for (int i = 0; i < blast.size; i++) list.add(BlockPos.of(blast.place[i]));
        allowed(level, w, list);
        list.addAll(w.weak);
        Front front = new Front(level, w.x(), w.cause, window, blast, list, places -> allowed(level, w, places));
        front.each(p -> g.until.put(p, level.getGameTime() + Going.TICKS));
        if (front.tick()) g.fronts.add(front);
    }
}
