package ua.zentix.incoming.strike;

import net.minecraft.server.level.ServerLevel;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.warhead.ExplosionStage;
import ua.zentix.incoming.work.UnitQueue;

import java.util.Arrays;
import java.util.Locale;

/**
 * Server-thread time used by conventional warhead impacts in a world tick: total (timelines, impact-lane work
 * units {@link ua.zentix.incoming.work.WorkScheduler}, deferred explosions) and by work kind. Above {@link
 * #SLOW_NANOS}, log a line (at most once per {@link #LOG_PERIOD} ticks, for {@code tools/logscan.py}): shows
 * which impact part holds the server in host gameplay, where a profiler cannot run. Unsaved, lives in {@link
 * StrikeWorld}.
 */
public final class ImpactCost {
    /** Impact work kind. */
    public enum Kind {
        /** Vanilla explosions: start ({@code ExplosionEvent.Start}, craft query) and rays. */
        RAYS("explosions: rays"),
        /** Vanilla explosions: process ray selection, block removal portions, drops, fire. */
        BLOCKS("explosions: blocks"),
        /** Blast-wave shattered glass and foliage. */
        GLASS("glass"),
        /** Debris entities. */
        DEBRIS("debris"),
        /** Other: crater, crater fuel fire, bomb cavity and roof collapse. */
        GROUND("fire and ground"),
        /** Vanilla explosions: entity collection, {@code ExplosionEvent.Detonate}, damage, knockback. */
        HITS("explosions: Detonate and damage"),
        /** Casing fragments: rays, damage, glass, chips ({@code warhead.FragmentStrike}). */
        FRAGMENTS("fragments"),
        /** What lost support falls ({@code warhead.StrikeCollapse}): snapshots, preparation, fall, landings; count: blocks fallen. */
        COLLAPSE("collapse");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** Slow impact tick: longer than an entire server tick. */
    static final long SLOW_NANOS = 50_000_000L;
    /** Minimum interval between slow-tick lines, ticks. */
    static final int LOG_PERIOD = 100;
    /**
     * Impact work queued longer than this, ticks: log (at most once per {@link #LOG_PERIOD}); salvo accumulates
     * destruction.
     */
    static final int LONG_WAIT_TICKS = 20;

    private final long[] nanos = new long[Kind.values().length];
    private final int[] counts = new int[Kind.values().length];
    /** Explosion stages per tick ({@link ExplosionStage}). */
    private final long[] rayStages = new long[ExplosionStage.values().length];
    private long total;
    private long lastLog = Long.MIN_VALUE / 2;
    private int slowSinceLog;
    private long lastWaitLog = Long.MIN_VALUE / 2;

    /**
     * Impact series (salvo): first work unit through {@link #SERIES_QUIET_TICKS} ticks without work, one summary
     * line.
     */
    static final int SERIES_QUIET_TICKS = 100;
    private long seriesStart = -1;
    private long seriesLastWork;
    private int seriesStrikes;
    private int seriesUnits;
    private long seriesNanos;
    private long seriesMaxUnit;
    private long seriesMaxTick;
    private int seriesSlowTicks;
    /** Series collapse: blocks fallen, longest collapse unit. */
    private int seriesCollapsed;
    private long seriesCollapseMax;
    private long tickUnitsNanos;

    /** Work of {@code kind} took {@code took} ns and completed {@code count} (explosions, blocks, debris). */
    public void add(Kind kind, long took, int count) {
        nanos[kind.ordinal()] += took;
        counts[kind.ordinal()] += count;
        seriesUnits++;
        seriesNanos += took;
        seriesMaxUnit = Math.max(seriesMaxUnit, took);
        tickUnitsNanos += took;
        if (kind == Kind.COLLAPSE) {
            seriesCollapsed += count;
            seriesCollapseMax = Math.max(seriesCollapseMax, took);
        }
    }

    /** Strike (blast area) released: add to series summary. */
    public void strikeDone() {
        seriesStrikes++;
    }

    /** Explosion stages per work unit, ns ({@link ExplosionStage}). */
    public void addRayStages(long[] stages) {
        for (int i = 0; i < stages.length; i++) rayStages[i] += stages[i];
    }

    /** Impact step (explosion start or timeline tick) took {@code took} ns total, including its work kinds. */
    public void step(long took) {
        total += took;
    }

    private void endSeriesTick(ServerLevel level, long now, boolean idle) {
        if (tickUnitsNanos > 0) {
            if (seriesStart < 0) seriesStart = now;
            seriesLastWork = now;
            seriesMaxTick = Math.max(seriesMaxTick, total);
            if (total > SLOW_NANOS) seriesSlowTicks++;
        }
        if (seriesStart < 0 || !idle || now - seriesLastWork < SERIES_QUIET_TICKS) return;
        Incoming.LOG.debug(String.format(Locale.ROOT,
                "Impact series summary (%s): strikes %d, units %d, total %.1f ms, longest unit %.1f ms, longest tick %.1f ms, ticks over 50 ms %d, over %d ticks; collapse: %d blocks fell, longest unit %.1f ms",
                level.dimension().location(), seriesStrikes, seriesUnits, seriesNanos / 1e6, seriesMaxUnit / 1e6, seriesMaxTick / 1e6,
                seriesSlowTicks, seriesLastWork - seriesStart + 1, seriesCollapsed, seriesCollapseMax / 1e6));
        seriesStart = -1;
        seriesStrikes = seriesUnits = seriesSlowTicks = seriesCollapsed = 0;
        seriesNanos = seriesMaxUnit = seriesMaxTick = seriesCollapseMax = 0;
    }

    /** Server tick end: log slow tick, reset counters; log long impact queue waits too. */
    void endTick(ServerLevel level, UnitQueue queue) {
        long now = level.getGameTime();
        endSeriesTick(level, now, queue.isEmpty());
        long wait = queue.oldestWaitTicks(level);
        if (wait > LONG_WAIT_TICKS && now - lastWaitLog >= LOG_PERIOD) {
            Incoming.LOG.debug("Impacts ({}): {} jobs queued, oldest waiting {} ticks", level.dimension().location(), queue.size(), wait);
            lastWaitLog = now;
        }
        if (total > SLOW_NANOS) {
            if (now - lastLog >= LOG_PERIOD) {
                StringBuilder parts = new StringBuilder();
                for (Kind k : Kind.values()) {
                    if (parts.length() > 0) parts.append(", ");
                    parts.append(k.label).append(' ').append(nanos[k.ordinal()] / 1_000_000).append(" ms (").append(counts[k.ordinal()]).append(')');
                }
                parts.append("; explosion steps [");
                for (ExplosionStage st : ExplosionStage.values()) {
                    if (st.ordinal() > 0) parts.append(", ");
                    parts.append(st.label).append(' ').append(rayStages[st.ordinal()] / 1_000_000);
                }
                parts.append(" ms]");
                Incoming.LOG.debug("Impacts ({}): {} ms in a tick — {}; queued {}; such ticks since the last line: {}",
                        level.dimension().location(), total / 1_000_000, parts, queue.size(), slowSinceLog);
                lastLog = now;
                slowSinceLog = 0;
            } else {
                slowSinceLog++;
            }
        }
        total = 0;
        tickUnitsNanos = 0;
        Arrays.fill(nanos, 0);
        Arrays.fill(counts, 0);
        Arrays.fill(rayStages, 0);
    }
}
