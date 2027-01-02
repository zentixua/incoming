package ua.zentix.incoming.work;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.base.api.WorkClock;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.grid.Blackouts;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.nuclear.world.NuclearWorld;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.strike.StrikeWorld;

import java.util.List;

/**
 * Incoming's lanes in the libraries' common budget of a server tick ({@link WorkBudget}), sized by {@code performance.work_ms_per_tick}.
 * Nuclear background workers ({@code RuinWorkers}) are outside the server-thread clock.
 */
public final class WorkScheduler {
    /** Immediately visible impacts: explosions, glass, debris and bomb rubble ({@link StrikeWorld#impacts}), with their light. */
    static final ResourceLocation IMPACT = Incoming.id("impact");
    /** Nuclear fronts, light, ruins and craters ({@link NuclearStrikes#work}) follow the wave. */
    static final ResourceLocation NUCLEAR = Incoming.id("nuclear");
    /** Background blackout work ({@link Blackouts#work}). */
    static final ResourceLocation GRID = Incoming.id("grid");

    /**
     * Blackout cap, also reserved by the nuclear lane while grid work waits. Lamps incur additional lighting and
     * client section rebuild costs outside this clock. Their pace comes from grid.cascade_speed, not this budget.
     * At the default 30-ms budget this preserves the former 4-ms limit.
     */
    static final double GRID_SHARE = 2.0 / 15.0;

    /** Impacts leave a third while other lanes wait, so a blackout does not wait for the whole salvo. */
    static final WorkBudget.Share IMPACT_SHARE = new WorkBudget.Share(1, 1.0 / 3.0, true);
    static final WorkBudget.Share NUCLEAR_SHARE = new WorkBudget.Share(1, GRID_SHARE, false);
    static final WorkBudget.Share GRID_ONLY = new WorkBudget.Share(GRID_SHARE, 0, false);

    /**
     * Nuclear preparation cap within its lane. An ICBM flight gives it at least 90 seconds; server-thread snapshots
     * and disk reads should not displace ongoing destruction. At 30 ms this preserves the former 8-ms limit.
     */
    public static final double PREP_SHARE = 4.0 / 15.0;

    /** Every 600 ticks: server time/max, lane time, early-window count, early/late impact time and unload-debt count. */
    private static final int REPORT_TICKS = 600;
    private static final long[] WINDOW = new long[10];

    private WorkScheduler() {}

    /** At mod construction. */
    public static void register() {
        WorkBudget.perTick(() -> IncomingConfig.SERVER.workBudgetMs.get() * 1_000_000L);
        WorkBudget.lane(IMPACT, 0, IMPACT_SHARE, new WorkBudget.Lane() {
            @Override public boolean pending(MinecraftServer server) { return impactsWait(server); }
            @Override public WorkClock clock(MinecraftServer server) { return impactClock(server); }
            @Override public void work(MinecraftServer server, List<ServerLevel> levels, WorkClock clock) { workImpacts(levels, clock); }

            @Override
            public void after(MinecraftServer server, List<ServerLevel> levels) {
                for (ServerLevel level : levels) {
                    if (level.hasData(ModAttachments.STRIKE_WORLD)) StrikeWorld.get(level).endImpactTick(level);
                }
            }
        });
        WorkBudget.lane(NUCLEAR, 100, NUCLEAR_SHARE, new WorkBudget.Lane() {
            @Override public boolean pending(MinecraftServer server) { return NuclearStrikes.pending(server); }
            @Override public WorkClock clock(MinecraftServer server) { return NuclearWorld.clock(server); }
            @Override public void work(MinecraftServer server, List<ServerLevel> levels, WorkClock clock) { NuclearStrikes.work(levels, clock); }
        });
        WorkBudget.lane(GRID, 200, GRID_ONLY, new WorkBudget.Lane() {
            @Override public boolean pending(MinecraftServer server) { return Blackouts.pending(server); }
            @Override public WorkClock clock(MinecraftServer server) { return Blackouts.clock(server); }
            @Override public void work(MinecraftServer server, List<ServerLevel> levels, WorkClock clock) { Blackouts.work(server, levels, clock); }
        });
    }

    /**
     * When vanilla's saving and unloading of chunks leaves this tick to the rest of it, by {@link net.minecraft.Util#getNanos} ({@code AutosavePaceMixin}); {@link Long#MAX_VALUE}: as vanilla has it.
     * Three fifths of a tick at most are kept from it: a faster tick rate makes ticks shorter than the strikes' part.
     */
    public static long savingEnds(MinecraftServer server) {
        // a server that stops, by a crash too, has nothing else to do, and a sprint has no end of a tick
        if (!server.isRunning() || server.isStopped() || server.tickRateManager().isSprinting() || !strikesSeen(server)) return Long.MAX_VALUE;
        return server.getNextTickTime() - Math.min(totalNanos(), server.tickRateManager().nanosecondsPerTick() * 3 / 5);
    }

    /** Whether any world of the server has seen an order since it was loaded. */
    public static boolean strikesSeen(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) if (level.hasData(ModAttachments.STRIKE_WORLD)) return true;
        return false;
    }

    private static boolean impactsWait(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.hasData(ModAttachments.STRIKE_WORLD) && !StrikeWorld.get(level).impacts().isEmpty()) return true;
        }
        return false;
    }

    /** One impact clock per server, attached to the overworld. */
    public static WorkClock impactClock(MinecraftServer server) {
        return server.overworld().getData(ModAttachments.IMPACT_CLOCK);
    }

    /** Decay the estimate each tick so one slow explosion does not limit the queue to one unit indefinitely. */
    public static WorkClock newImpactClock() {
        return WorkClock.decaying(0.5);
    }

    /** Replace the impact clock for tests; restore {@link #newImpactClock} afterwards. */
    public static void useImpactClock(MinecraftServer server, WorkClock clock) {
        server.overworld().setData(ModAttachments.IMPACT_CLOCK, clock);
    }

    /** Common tick budget in nanoseconds. */
    public static long totalNanos() {
        return WorkBudget.perTick();
    }

    /** Blackout cap within the common budget, in nanoseconds ({@link #GRID_SHARE}). */
    public static long gridCapNanos() {
        return (long) (totalNanos() * GRID_SHARE);
    }

    /** Nuclear preparation cap, in nanoseconds ({@link #PREP_SHARE}). */
    public static long prepCapNanos() {
        return (long) (totalNanos() * PREP_SHARE);
    }

    /** Alternate after a full world rotation, so even world counts cannot lock a world's service priority. */
    static boolean lightFirst(int tick, int worlds) { return (Math.floorDiv(tick, worlds) & 1) == 0; }

    private static void workImpacts(List<ServerLevel> levels, WorkClock impact) {
        for (ServerLevel level : levels) {
            // Both queues retain committed world edits. Alternate first service so continuous impacts cannot
            // starve lighting and accumulate its chunk leases indefinitely. They still share one clock.
            boolean lightFirst = lightFirst(level.getServer().getTickCount(), levels.size());
            if (lightFirst && level.tickRateManager().runsNormally()) BlockLighting.work(level, impact);
            if (level.tickRateManager().runsNormally() && level.hasData(ModAttachments.STRIKE_WORLD)) {
                StrikeWorld.get(level).workImpacts(level, impact);
            }
            if (!lightFirst && level.tickRateManager().runsNormally()) BlockLighting.work(level, impact);
        }
    }

    /**
     * Every 600 ticks with work: server tick time from its first event to its last, lane time and the remainder. Early-window and
     * mandatory-unload percentages use all ticks in this report; early/late impact averages use the same denominator.
     * After the lanes of the tick.
     */
    public static void onServerTickEnd(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        WorkBudget.Spent hits = WorkBudget.spent(server, IMPACT);
        long impact = hits.nanos(), nuclear = WorkBudget.spent(server, NUCLEAR).nanos(), grid = WorkBudget.spent(server, GRID).nanos();
        // the game's own tick times end before this event, in which ruins, scars and far copies work
        long began = ChunkLoadPace.of(server).began(), last = began == 0 ? 0 : net.minecraft.Util.getNanos() - began;
        WINDOW[0]++;
        WINDOW[1] += last;
        WINDOW[2] = Math.max(WINDOW[2], last);
        WINDOW[3] += impact;
        WINDOW[4] += nuclear;
        WINDOW[5] += grid;
        if (hits.early()) WINDOW[6]++;
        WINDOW[7] += hits.before();
        WINDOW[8] += Math.max(0, impact - hits.before());
        if (WorkBudget.unloadDebt(server)) WINDOW[9]++;
        if (WINDOW[0] < REPORT_TICKS) return;
        long n = WINDOW[0];
        String pace = ChunkLoadPace.of(server).report();
        if (WINDOW[3] + WINDOW[4] + WINDOW[5] > 0) {
            Incoming.LOG.debug("Mod work over 30 s: server tick avg {} ms (max {}), of which mod lanes avg — "
                            + "impacts {}, nuke {}, blackout {} ms; the rest (the game, other mods, ours outside the lanes) {} ms; "
                            + "impact early window {}% of ticks, early avg {} ms, late avg {} ms; mandatory unload debt {}% of ticks; {}",
                    ms(WINDOW[1] / n), ms(WINDOW[2]), ms(WINDOW[3] / n), ms(WINDOW[4] / n), ms(WINDOW[5] / n),
                    ms(Math.max(0, WINDOW[1] - WINDOW[3] - WINDOW[4] - WINDOW[5]) / n),
                    percent(WINDOW[6], n), ms(WINDOW[7] / n), ms(WINDOW[8] / n), percent(WINDOW[9], n), pace);
        }
        java.util.Arrays.fill(WINDOW, 0);
    }

    private static String ms(long nanos) {
        return String.format(java.util.Locale.ROOT, "%.1f", nanos / 1e6);
    }

    private static String percent(long ticks, long total) {
        return String.format(java.util.Locale.ROOT, "%.1f", ticks * 100.0 / total);
    }
}
