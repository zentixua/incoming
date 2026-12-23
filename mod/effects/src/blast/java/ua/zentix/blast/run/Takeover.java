package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.lang.reflect.Field;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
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
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent;
import ua.zentix.base.api.BlockWindow;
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
    private static final Field FIRE = ObfuscationReflectionHelper.findField(Explosion.class, "fire");
    /** Heat that reaches surfaces as light and hot gas, J a kilogram: a tenth of the charge's; at three metres from a TNT it lights leaves and wool, not planks (est.). */
    private static final double HEAT = 4.6e5;
    /** It lights nothing beyond so many radii of the ball (est.). */
    private static final double LIGHTS = 3;

    /** One explosion waiting for its turn. */
    private record Waiting(Explosion explosion, List<LivingEntity> bodies) {}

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
    /** Set while the list of blocks is offered to other mods. */
    private Explosion offered;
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
        bus.addListener(EventPriority.HIGHEST, this::detonate);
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

    private void detonate(ExplosionEvent.Detonate e) {
        Explosion x = e.getExplosion();
        if (x == offered || !(e.getLevel() instanceof ServerLevel level) || !(x.radius() > 0)
                || x.getBlockInteraction() == Explosion.BlockInteraction.TRIGGER_BLOCK || OwnExplosions.is(x) || !ours.test(x)) return;
        List<LivingEntity> bodies = new ArrayList<>();
        e.getAffectedEntities().removeIf(b -> b instanceof LivingEntity body && bodies.add(body));
        e.getAffectedBlocks().clear();
        Quiet.make(x);
        queues.computeIfAbsent(level, k -> new ArrayDeque<>()).add(new Waiting(x, bodies));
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

    private void run(ServerLevel level, Waiting w) {
        Explosion x = w.explosion;
        Going g = going.computeIfAbsent(level, k -> new Going());
        BlockPos middle = BlockPos.containing(x.center());
        Map<BlockState, Stuff> answers = known;
        World world = new World(level, s -> answers.computeIfAbsent(s, Matter::of), g.until, middle.getX(), middle.getY(), middle.getZ());
        if (x.interactsWithBlocks() && world.at(middle.getX(), middle.getY(), middle.getZ()).getFluidState().isEmpty()) {
            Heap heap = Heap.round(world, middle);
            if (!heap.blocks.isEmpty()) {
                List<BlockPos> list = new ArrayList<>();
                for (long l : heap.blocks) list.add(BlockPos.of(l));
                list = offer(level, x, list);
                heap.blocks.clear();
                for (BlockPos p : list) if (level.getBlockState(p).is(Blocks.TNT)) heap.blocks.add(p.asLong());
            }
            if (!heap.blocks.isEmpty()) {
                together(level, x, heap, g);
                return;
            }
        }
        double cx = x.center().x, cy = x.center().y, cz = x.center().z;
        boolean ground = world.stuff((int) Math.floor(cx), (int) Math.floor(cy - .3), (int) Math.floor(cz)).solid();
        long t0 = System.nanoTime();
        blast.run(world::stuff, cx, cy, cz, Charge.ofPower(x.radius()), 0, ground ? -1 : 0, 0, Blast.CRATER);
        law += System.nanoTime() - t0;
        Bodies.harm(level, x, x.center(), x.radius(), blast, w.bodies);
        if (Water.in(world::stuff, cx, cy, cz)) Bodies.swimmers(level, x, world::stuff, Charge.ofPower(x.radius()));
        Cause cause = cause(level, x);
        Shown.Seen seen = seen(world, world::stuff, x.center(), Charge.ofPower(x.radius()), x.interactsWithBlocks() && blast.contact.size > 0);
        g.shown.add(cause, x.center(), seen);
        heat(level, x.center(), seen, cause);
        if (x.interactsWithBlocks()) goes(level, x, cause, world, blast, g);
    }

    /** Before the front takes a block: what burns must still be there. Water leaves none of it. */
    private static void heat(ServerLevel level, Vec3 at, Shown.Seen s, Cause cause) {
        if (s.water() > 0) return;
        double ball = Shown.BALL * Math.cbrt(s.kg());
        Consequences.of(cause).heat(level, new Heat.Pulse(at, HEAT * s.kg(), Shown.burns(s.kg()), LIGHTS * ball), cause);
    }

    /** What lies under it, and how far. */
    private static Shown.Seen seen(BlockWindow window, Cells cells, Vec3 at, double kg, boolean digs) {
        int x = BlockPos.containing(at).getX(), y = BlockPos.containing(at).getY(), z = BlockPos.containing(at).getZ();
        if (Water.in(cells, at.x, at.y, at.z)) {
            double deep = Water.depth(cells, at.x, at.y, at.z);
            int floor = y;
            while (y - floor < LOOKS && Water.in(cells, at.x, floor - .5, at.z)) floor--;
            return new Shown.Seen((float) kg, (float) -deep, (float) (deep + at.y - floor), false, window.at(x, y, z));
        }
        for (int k = 0; k < LOOKS; k++) {
            Stuff s = cells.at(x, y - k, z);
            // over water it dries the air like anywhere, but throws no dust
            if (s.solid() || Water.in(cells, at.x, y - k + .5, at.z)) return new Shown.Seen((float) kg, (float) Math.max(0, at.y - (y - k + 1)), 0, digs, window.at(x, y - k, z));
        }
        return new Shown.Seen((float) kg, LOOKS, 0, false, Blocks.AIR.defaultBlockState());
    }

    /** A heap's blast is too much for a tick: its laws run on a shared thread, over a shot of the world. The heap stands until they are done. */
    private void together(ServerLevel level, Explosion x, Heap heap, Going g) {
        heap.middle();
        double kg = Charge.ofPower(x.radius()) + heap.blocks.size() * Charge.ofPower(Heap.POWER);
        BlockPos middle = BlockPos.containing(heap.x, heap.y, heap.z);
        // no other blast of these ticks may count this TNT again
        for (long l : heap.blocks) g.until.put(l, level.getGameTime() + Going.TICKS);
        BlockWindow.Shot shot = BlockWindow.shot(level, new BoundingBox(middle).inflatedBy(Wave.FURTHEST + 2));
        BlockWindow left = BlockWindow.without(shot, new LongOpenHashSet(g.until.keySet()));
        Vec3 at = new Vec3(heap.x, heap.y, heap.z);
        Map<BlockState, Stuff> now = known;
        Shown.Seen seen = seen(left, (a, b, c) -> now.computeIfAbsent(left.at(a, b, c), Matter::of), at, kg, true);
        CompletableFuture<Blast> laws = WorkBudget.background(() -> {
            Map<BlockState, Stuff> answers = new Reference2ObjectOpenHashMap<>();
            Cells cells = (a, b, c) -> left.known(a, b, c) ? answers.computeIfAbsent(left.at(a, b, c), Matter::of) : Stuff.UNKNOWN;
            boolean ground = cells.at(middle.getX(), middle.getY() - 1, middle.getZ()).solid();
            Blast big = new Blast();
            big.run(cells, heap.x, heap.y, heap.z, kg, 0, ground ? -1 : 0, 0, Blast.CRATER);
            return big;
        });
        g.last = laws;
        g.heaps.add(() -> {
            if (!laws.isDone()) return false;
            for (long l : heap.blocks) {
                BlockPos p = BlockPos.of(l);
                if (level.isLoaded(p) && level.getBlockState(p).is(Blocks.TNT)) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                g.until.remove(l);
            }
            Bodies.harm(level, x, at, Math.cbrt(kg / Charge.PER_POWER), laws.join(), level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, 2 * Wave.FURTHEST, 2 * Wave.FURTHEST, 2 * Wave.FURTHEST)));
            Cause cause = cause(level, x);
            g.shown.add(cause, at, seen);
            heat(level, at, seen, cause);
            goes(level, x, cause, left, laws.join(), g);
            return true;
        });
    }

    /** Asks claims and other mods, the way the game does, what of the list may go. */
    private List<BlockPos> offer(ServerLevel level, Explosion x, List<BlockPos> places) {
        List<BlockPos> list = x.getToBlow();
        x.clearToBlow();
        list.addAll(places);
        offered = x;
        try {
            EventHooks.onExplosionDetonate(level, x, new ArrayList<>(), x.radius() * 2);
            return new ArrayList<>(list);
        } finally {
            offered = null;
            x.clearToBlow();
        }
    }

    private Cause cause(ServerLevel level, Explosion x) {
        Entity by = x.getDirectSourceEntity();
        return Cause.of(origin, x.getIndirectSourceEntity() instanceof Player p ? p : null, by == null ? null : by.getType(), new WorldRules(true, true, lights(x) || level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK), true, true));
    }

    private void goes(ServerLevel level, Explosion x, Cause cause, BlockWindow window, Blast blast, Going g) {
        List<BlockPos> list = new ArrayList<>(blast.size);
        for (int i = 0; i < blast.size; i++) list.add(BlockPos.of(blast.place[i]));
        list = offer(level, x, list);
        Front front = new Front(level, x, cause, lights(x), window, blast, list);
        front.each(p -> g.until.put(p, level.getGameTime() + Going.TICKS));
        if (front.tick()) g.fronts.add(front);
    }

    private static boolean lights(Explosion x) {
        try {
            return FIRE.getBoolean(x);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
