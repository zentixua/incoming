package ua.zentix.incoming.entity;

import java.util.Arrays;
import java.util.function.DoubleUnaryOperator;

/**
 * The clock by which a client shows what flies: the server tick shown now, behind the last one heard of. Of an entity it hears by its positions
 * ({@link ArrivalQueue}), of a far flight by its packets ({@code client.flight.FarPath}): one law, so what passes from one to the other goes on, and what
 * flies side by side stays so. What comes unevenly is waited for behind a small buffer and shown at an even pace: snapshot interpolation (Y. Bernier, "Latency
 * Compensating Methods in Client/Server In-game Protocol Design", Valve 2001; G. Fiedler, "Snapshot Interpolation", 2014), and past the last heard of by prediction.
 * <p>
 * It moves at the server's rate whatever came this tick, a little faster when further behind than it keeps, a little slower when nearer; through a stall at
 * the rate before it, and never backward.
 */
public final class Playout {
    public static final int MAX_QUEUE = 40, MAX_DEBT = 4, MAX_PREDICT = 20;
    /** What is left after a tick of what a prediction was wrong by, once the true place is known. */
    public static final double EASE = 0.8;
    /** Server ticks the clock keeps behind the last received position: arrival jitter over the internet (60–250 ms). */
    static final double LAG = 2;
    /**
     * On the last dive none, counted before the tick's step, so a tick goes by prediction past that position: the server sends none for the tick it detonates in, and the blast is
     * shown as it comes. With a lag the body flew into its own fireball. The dive is straight enough for a tick of prediction to err by less than a block.
     */
    static final double DIVE_LAG = 0;
    /** Share of the server rate by which the clock speeds up or slows down per tick of distance from what it keeps. */
    static final double PULL = 0.05;
    /** The same, for what it is late by, of an entity that came into view in its last dive: it has ten ticks or so to be at the target with its blast. */
    static final double HURRY = 0.1;
    /** Least and most of the server rate the clock runs at while it pulls. */
    static final double SLOWEST = 0.95, FASTEST = 1.5;
    /**
     * Client ticks over which the server's rate is counted: long against a tick's jitter and a stall (a tick
     * without a position counted over a few ticks slows the projectile by a fifth for them).
     */
    static final int RATE_TICKS = 200;
    /**
     * So many server ticks more or fewer than client ticks tell of the line, not of the server: what a late packet held back comes within the count or just before it.
     * Taken for the server's rate, a tenth too fast, they kept the clock two ticks ahead of its lag for as long as they were counted.
     */
    static final int UNEVEN = 10;
    /**
     * A server is no faster than this to its clients but by an operator's word ({@code /tick rate}): less is one that makes up for a pause, and is even again in a moment. Taken for
     * its rate, the clock ran out past the last news and stood, over and over. The pull alone follows it.
     */
    static final double CATCHES_UP = 1.5;

    /** The server tick shown, fractional; NaN: not started. */
    double shown = Double.NaN;
    /** Server ticks per client tick, as they were heard of ({@link #RATE_TICKS}), at the last word of the server; 1 within {@link #UNEVEN}. */
    private double rate = 1;
    /** Client ticks counted, up to {@link #RATE_TICKS}. */
    private int ticks;
    /**
     * The clock is predicting through a stall: from the second tick running without news until the late news
     * passes it (it may come over several ticks).
     */
    private boolean stalled;
    /** The server's rate when the stall began: the quiet ticks are no measure of it (the late burst makes them up). */
    private double pace = 1;
    /** Server ticks heard of in each of the last {@link #RATE_TICKS} client ticks, and their sum. */
    private final double[] counts = new double[RATE_TICKS];
    private double counted;
    private int countAt;
    /** Client ticks running with no news; word of the server running with none between. */
    private int quiet, steady;
    private boolean stall;

    /** What it keeps behind what it hears of an entity: none on the last dive. */
    public static double lag(boolean diving) {
        return diving ? DIVE_LAG : LAG;
    }

    public double shown() {
        return shown;
    }

    /** Server ticks per client tick, at most one. */
    public double rate() {
        return Math.clamp(rate, 0, 1);
    }

    public void show(double tick) {
        shown = tick;
    }

    /** The other's connection is this one's too: its rate and what stands of it now. */
    public void share(Playout other) {
        rate = other.rate;
        pace = other.pace;
        ticks = other.ticks;
        System.arraycopy(other.counts, 0, counts, 0, RATE_TICKS);
        counted = other.counted;
        countAt = other.countAt;
        quiet = other.quiet;
        steady = other.steady;
        stalled = other.stalled;
    }

    /** Whether it was quiet for longer than a prediction lasts. */
    boolean lost() {
        return quiet > MAX_PREDICT;
    }

    /** No stall any more: it begins at another place. */
    void settle() {
        stalled = false;
    }

    /** After a quiet spell the rate is counted anew: the spell is no measure of it. */
    void restart() {
        stalled = false;
        rate = pace = 1;
        ticks = 0;
        counted = 0;
        Arrays.fill(counts, 0);
    }

    /** A client tick in which {@code came} server ticks were heard of, the last one {@code newest}; {@code word}: from the server, not as those a packet stands for till the next. */
    public void count(double came, double newest, boolean word) {
        quiet = came > 0 ? 0 : quiet + 1;
        // server ticks missed: a slow server is quiet between two of its ticks
        double missed = quiet * rate();
        if (missed >= 1) steady = 0;
        else if (word) steady++;
        stall = missed >= 2 || (stalled && steady < 2 && !Double.isNaN(shown) && newest < shown);
        // the server's rate: what came per client tick over the last RATE_TICKS (a stall's burst makes up its quiet ticks)
        counted += came - counts[countAt];
        counts[countAt] = came;
        countAt = (countAt + 1) % RATE_TICKS;
        if (ticks < RATE_TICKS) ticks++;
        if (word) {
            double heard = counted / ticks;
            rate = Math.abs(counted - ticks) <= UNEVEN || heard > 1 && heard < CATCHES_UP || heard > 1 && ticks < RATE_TICKS / 4 ? 1 : heard;
        }
        if (!stalled || word) pace = rate;
    }

    /** Goes on by that client tick: {@code keeps} ticks behind {@code newest} (by the tick shown), {@code ahead} ticks nearer to the limit of its prediction than it says; {@code hurries}: {@link #HURRY}. */
    public void go(double newest, DoubleUnaryOperator keeps, double ahead, boolean hurries) {
        double behind = newest - shown, was = shown;
        if (behind > MAX_QUEUE) shown = newest - keeps.applyAsDouble(newest);
        // through a stall the server's projectile flies on at its rate: no pull toward what has not come
        else {
            double lag = keeps.applyAsDouble(shown);
            shown += stall ? pace : Math.max(rate, 0) * Math.clamp(1 + (hurries && behind > lag ? HURRY : PULL) * (behind - lag), SLOWEST, FASTEST);
            // the lag a released entity gives up on its way to its own clock
            shown += Math.max(0, lag - keeps.applyAsDouble(shown));
        }
        // else the clock runs no more than MAX_DEBT past the last news (a slower server); a clock already past that
        // holds where it is (a hitch without a burst): never backward
        shown = Math.min(shown, Math.max(newest + (stall ? MAX_PREDICT : MAX_DEBT) - ahead, was));
    }

    /** The tick is over: whether it stood in a stall is known to the next. */
    public void ticked() {
        stalled = stall;
    }
}
