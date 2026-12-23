package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.EventHooks;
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

    /** One explosion waiting for its turn. */
    private record Waiting(Explosion explosion, List<LivingEntity> bodies) {}

    /** Kept with its level and gone with it. */
    private final Map<ServerLevel, ArrayDeque<Waiting>> queues = new WeakHashMap<>();
    private final Function<BlockState, Stuff> facts;
    private final Predicate<Explosion> ours;
    private final Blast blast = new Blast();
    /** Set while the list of blocks is offered to other mods. */
    private Explosion offered;
    /** Blasts run and their time, ns, since the start: for tests. */
    public int runs;
    public long spent, longest, law;

    /**
     * @param facts what a block is made of
     * @param ours false for an explosion that stays as its author made it
     */
    public Takeover(Function<BlockState, Stuff> facts, Predicate<Explosion> ours) {
        // one answer per state, asked thousands of times a blast
        Map<BlockState, Stuff> known = new Reference2ObjectOpenHashMap<>();
        this.facts = s -> known.computeIfAbsent(s, facts);
        this.ours = ours;
    }

    public void register(IEventBus bus) {
        bus.addListener(EventPriority.HIGHEST, this::detonate);
        bus.addListener(this::tick);
        bus.addListener((ServerAboutToStartEvent e) -> Util.backgroundExecutor().execute(Blast::warm));
    }

    private void detonate(ExplosionEvent.Detonate e) {
        Explosion x = e.getExplosion();
        if (x == offered || !(e.getLevel() instanceof ServerLevel level) || !(x.radius() > 0)
                || x.getBlockInteraction() == Explosion.BlockInteraction.TRIGGER_BLOCK || !ours.test(x)) return;
        List<LivingEntity> bodies = new ArrayList<>();
        e.getAffectedEntities().removeIf(b -> b instanceof LivingEntity body && bodies.add(body));
        e.getAffectedBlocks().clear();
        queues.computeIfAbsent(level, k -> new ArrayDeque<>()).add(new Waiting(x, bodies));
    }

    private void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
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
        double cx = x.center().x, cy = x.center().y, cz = x.center().z, kg = Charge.ofPower(x.radius());
        World world = new World(level, facts, (int) Math.floor(cx), (int) Math.floor(cy), (int) Math.floor(cz));
        boolean ground = world.at((int) Math.floor(cx), (int) Math.floor(cy - .3), (int) Math.floor(cz)).solid();
        long t0 = System.nanoTime();
        blast.run(world, cx, cy, cz, kg, 0, ground ? -1 : 0, 0, Blast.CRATER);
        t0 = System.nanoTime() - t0;
        law += t0;
        Bodies.harm(level, x, blast, w.bodies);
        if (!x.interactsWithBlocks() || blast.size == 0) return;
        // offered the way the game does: claims and other mods strike out what must stay
        List<BlockPos> list = x.getToBlow();
        x.clearToBlow();
        for (int i = 0; i < blast.size; i++) list.add(BlockPos.of(blast.place[i]));
        offered = x;
        try {
            EventHooks.onExplosionDetonate(level, x, new ArrayList<>(), x.radius() * 2);
        } finally {
            offered = null;
        }
        // until destruction moves them: gone the game's own way, with its drops and each block's own answer
        x.finalizeExplosion(false);
        x.clearToBlow();
    }
}
