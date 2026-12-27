package ua.zentix.together;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;
import ua.zentix.together.api.*;
import ua.zentix.together.blast.Burst;
import ua.zentix.together.destruction.Wreck;
import ua.zentix.together.fire.Blaze;

/** One event in the world: a blast, what falls after it and what burns. The parts meet only here and through {@link Consequences}. Server thread, but {@link #model}. */
public final class Site {
    /** The sites by event: the wiring finds its own by the cause. */
    static final Map<UUID, Site> SITES = new HashMap<>();
    static {
        Consequences.register(Together.ID, new Consequences() {
            @Override public void heat(Heat h, Cause c) { SITES.get(c.event()).blaze.heat(h); }
            @Override public void weakened(BlockPos at, float left, Cause c) { SITES.get(c.event()).wreck.weakened(at, left); }
            @Override public void moved(BlockPos from, @Nullable BlockPos to, int piece, Cause c) { SITES.get(c.event()).blaze.moved(from, to, piece); }
        });
    }
    public final ServerLevel level; public final Blocks.Shot shot; public final Wreck wreck; public final Blaze blaze; public final Running running = new Running(); public final BlockWriter writer;
    public final Cause cause; public @Nullable Burst burst;

    public Site(ServerLevel level, BoundingBox box, long seed, int threads) {
        this.level = level; cause = new Cause(new UUID(seed, 1), Together.ID, null, WorldRules.ALL); SITES.put(cause.event(), this);
        shot = Blocks.shot(level, box); wreck = new Wreck(shot, cause, seed, threads); writer = new BlockWriter(level, cause);
        blaze = new Blaze(level, cause, writer, wreck::looks, seed);
    }
    public void detonate(Vec3 at, double kg) { burst = Burst.detonate(at, kg, cause, shot, wreck, writer); running.start(blaze); }
    /** The heavy part: one 1/60 s of falling, any one thread. */
    public void model() { wreck.sim.step(); }
    /** Puts into the world what the model did; the changes, for a client of the same game. */
    public List<Wreck.Change> apply() { var c = wreck.drain(); for (var x : c) writer.set(x.at(), x.state()); return c; }
}
