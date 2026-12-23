package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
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
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.OwnExplosions;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.law.Charge;
import ua.zentix.destruction.law.Stuff;

/**
 * Makes ordinary explosions, the game's and other mods', go by our laws. The explosion itself is not cancelled: a cancelled one is told
 * to clients all the same, and whoever made it waits for what it reports. In {@link ExplosionEvent.Detonate} its blocks and living
 * bodies are taken from it; everything else it pushes (primed TNT, items, arrows, carts) stays its own, or cannons would shoot
 * elsewhere. The blast is then run from a queue with a limit a tick: hundreds of TNT take more ticks, not longer ones.
 */
public final class Takeover {
    /** Most of a tick the queue takes, ns; one blast is always run. */
    private static final long LIMIT = 10_000_000;
    private static final Field FIRE = ObfuscationReflectionHelper.findField(Explosion.class, "fire");
    private static final ResourceLocation ORIGIN = Base.id("explosions");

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
        final Long2LongOpenHashMap until = new Long2LongOpenHashMap();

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
    private final Predicate<Explosion> ours;
    private final Blast blast = new Blast();
    /** Set while the list of blocks is offered to other mods. */
    private Explosion offered;
    /** Blasts run and their time, ns, since the start: for tests. */
    public int runs;
    public long spent, longest, law;

    /**
     * @param ours false for an explosion that stays as its author made it
     */
    public Takeover(Predicate<Explosion> ours) {
        this.ours = ours;
    }

    public void register(IEventBus bus) {
        bus.addListener(EventPriority.HIGHEST, this::detonate);
        bus.addListener(this::tick);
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
        queues.computeIfAbsent(level, k -> new ArrayDeque<>()).add(new Waiting(x, bodies));
    }

    private void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        Going g = going.get(level);
        if (g != null) {
            g.fronts.removeIf(f -> !f.tick());
            g.sweep(level);
        }
        ArrayDeque<Waiting> queue = queues.get(level);
        if (queue == null || queue.isEmpty()) return;
        long start = System.nanoTime(), last = start;
        do {
            run(level, queue.poll());
            long now = System.nanoTime();
            runs++;
            spent += now - last;
            longest = Math.max(longest, now - last);
            last = now;
        } while (!queue.isEmpty() && last - start < LIMIT);
    }

    /** Explosions still waiting in a level. */
    public int waiting(ServerLevel level) {
        ArrayDeque<Waiting> queue = queues.get(level);
        return queue == null ? 0 : queue.size();
    }

    private void run(ServerLevel level, Waiting w) {
        Explosion x = w.explosion;
        double kg = Charge.ofPower(x.radius());
        Going g = going.computeIfAbsent(level, k -> new Going());
        BlockPos middle = BlockPos.containing(x.center());
        Map<BlockState, Stuff> answers = known;
        World world = new World(level, s -> answers.computeIfAbsent(s, Matter::of), g.until, middle.getX(), middle.getY(), middle.getZ());
        double cx = x.center().x, cy = x.center().y, cz = x.center().z;
        boolean ground = world.stuff((int) Math.floor(cx), (int) Math.floor(cy - .3), (int) Math.floor(cz)).solid();
        long t0 = System.nanoTime();
        blast.run(world::stuff, cx, cy, cz, kg, 0, ground ? -1 : 0, 0, Blast.CRATER);
        law += System.nanoTime() - t0;
        Bodies.harm(level, x, blast, w.bodies);
        if (!x.interactsWithBlocks()) return;
        // offered the way the game does: claims and other mods take out what must stay
        List<BlockPos> list = x.getToBlow();
        x.clearToBlow();
        for (int i = 0; i < blast.size; i++) list.add(BlockPos.of(blast.place[i]));
        offered = x;
        try {
            EventHooks.onExplosionDetonate(level, x, new ArrayList<>(), x.radius() * 2);
        } finally {
            offered = null;
        }
        Entity by = x.getDirectSourceEntity();
        Cause cause = Cause.of(ORIGIN, x.getIndirectSourceEntity() instanceof Player p ? p : null, by == null ? null : by.getType(),
                new WorldRules(true, true, lights(x), true, true));
        Front front = new Front(level, x, cause, world, blast, list);
        x.clearToBlow();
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
