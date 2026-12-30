package ua.zentix.base.inside;

import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.util.profiling.metrics.MetricCategory;

import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * A passive observer of vanilla's existing profiler sections, installed only for one server tick.
 * Level events bracket simulation but include ChunkMap's optional autosave. Only a chunk_unload section with
 * no unload work required without hasTime is excluded; pending futures alone do not keep it in the reserve.
 * No section name suppliers are evaluated, no stacks/paths are allocated, and only section boundaries read time.
 */
public final class TickTiming implements ProfilerFiller {
    final TickReserve reserve = new TickReserve();
    private final LongSupplier time;
    private ProfilerFiller previous, installed;
    private Unloads unloads = Unloads.NONE;
    private long started, unloadStarted, optionalNanos;
    /** Depth of the running chunk_unload section, −1: none; chunks it found to drop; unload callbacks it must run. */
    private int depth, unloadDepth = -1, drops;
    private boolean overdue;
    private int chunkUnloadSections;
    private boolean unloadDebt;
    boolean active;

    public TickTiming() {
        this(Util::getNanos);
    }

    /** Controlled clock for policy tests; this observer never changes the supplied hasTime signal. */
    public TickTiming(LongSupplier time) {
        this.time = time;
    }

    /** What {@code ChunkMap.processUnloads} works on in the world that ticks now. */
    public interface Unloads {
        Unloads NONE = new Unloads() {
            @Override public int drops() { return 0; }
            @Override public boolean overdue() { return false; }
        };

        /** Chunks waiting to be dropped, those generation still holds included. */
        int drops();

        /** More callbacks wait than vanilla leaves for a tick with time. */
        boolean overdue();
    }

    void begin(MinecraftServer server) {
        begin();
        active = true;
        previous = server.getProfiler();
        installed = ProfilerFiller.tee(previous, this);
        server.profiler = installed;
    }

    public void begin() {
        started = time.getAsLong();
        optionalNanos = 0;
        depth = 0;
        unloadDepth = -1;
        chunkUnloadSections = 0;
        unloadDebt = false;
        active = false;
    }

    void level(ServerLevel level) {
        var map = level.getChunkSource().chunkMap;
        level(new Unloads() {
            @Override public int drops() { return map.toDrop.size(); }
            @Override public boolean overdue() { return TickTiming.overdue(map.unloadQueue); }
        });
    }

    void level(Unloads unloads) {
        this.unloads = unloads;
    }

    /** As processUnloads with hasTime=false: it runs what is over 2000. A walk of the queue, for it knows no size of its own, no further than it must. */
    static boolean overdue(Iterable<?> unloadQueue) {
        int queued = 0;
        for (Object ignored : unloadQueue) if (++queued > 2000) return true;
        return false;
    }

    void finish(MinecraftServer server, long ownNanos) {
        if (server.profiler == installed) server.profiler = previous;
        if (server.tickRateManager().runsNormally() && !server.tickRateManager().isSprinting()) {
            reserve.observe(mandatoryNanos(ownNanos));
        }
        previous = installed = null;
        active = false;
        unloads = Unloads.NONE;
    }

    public long mandatoryNanos(long ownNanos) {
        return Math.max(0, time.getAsLong() - started - optionalNanos - ownNanos);
    }

    public long optionalNanos() {
        return optionalNanos;
    }

    /** Actual vanilla sections seen this tick, also exposed to the short native integration test. */
    public int chunkUnloadSections() {
        return chunkUnloadSections;
    }

    public boolean hasUnloadDebt() {
        return unloadDebt;
    }

    @Override public void push(String name) {
        depth++;
        if (unloadDepth < 0 && "chunk_unload".equals(name)) {
            chunkUnloadSections++;
            unloadDepth = depth;
            drops = unloads.drops();
            overdue = unloads.overdue();
            unloadStarted = time.getAsLong();
        }
    }

    @Override public void push(Supplier<String> name) { depth++; }

    @Override public void pop() {
        if (unloadDepth >= 0 && depth == unloadDepth) {
            // vanilla passes over chunks that generation holds and drops up to 200 others with time or without: fewer are left when there was one
            if (overdue || unloads.drops() < drops) unloadDebt = true;
            else optionalNanos += time.getAsLong() - unloadStarted;
            unloadDepth = -1;
        }
        depth--;
    }

    @Override public void popPush(String name) { pop(); push(name); }
    @Override public void popPush(Supplier<String> name) { pop(); push(name); }
    @Override public void startTick() {}
    @Override public void endTick() {}
    @Override public void markForCharting(MetricCategory category) {}
    @Override public void incrementCounter(String name, int increment) {}
    @Override public void incrementCounter(Supplier<String> name, int increment) {}
}
