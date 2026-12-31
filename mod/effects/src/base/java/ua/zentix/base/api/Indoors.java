package ua.zentix.base.api;

/**
 * How far the air under a roof is counted, and how a place too large for that passes into the open. The nearest places count whole. Each one after them
 * is open by a part of a face, the same for all, so a room lets go of what fills it the sooner the larger it is; where the count ends, all of it has left before it
 * could spread over the room, which is what the open air does. So there is no size at which a room stops being one. One law for all that fills a room, gas of a
 * blast or smoke of a fire.
 */
public final class Indoors {
    /** Rooms up to this many blocks of air are never open by their size alone. */
    public static final int WHOLE = 6000;
    /** Part of an opening that what flows through it fills. */
    public static final double DISCHARGE = .6;
    /** Part of the count that is whole (not physical: how long the passage is). */
    private static final double SURE = .625;
    /** Times as long as pressure takes to even out over a room, that it must take to empty: all of it is a room, a part less of it is none (est.). */
    private static final double EVEN = 4, LEAVES = 3;

    /** Blocks of air that are counted, the nearest; what is further is open. */
    public final int most;
    /** Of those, the ones that count whole, and what each further one is open by, m². */
    public final int sure;
    public final double opens;

    private Indoors(int most, int sure) {
        this.most = most;
        this.sure = sure;
        // all that is counted, shut on every side, holds nothing any more
        opens = most > sure ? EVEN / LEAVES / DISCHARGE * Math.pow(most, 2 / 3.0) / (most - sure) : 0;
    }

    /** @param most blocks worth counting; up to {@link #WHOLE} they all are whole */
    public static Indoors of(double most) {
        if (most <= WHOLE) return new Indoors((int) most, (int) most);
        int all = Math.max((int) Math.ceil(WHOLE / SURE), (int) most);
        return new Indoors(all, (int) (SURE * all));
    }

    /** What a room of so many blocks is open by for its size alone, m². */
    public double open(int places) {
        return opens * Math.max(0, Math.min(places, most) - sure);
    }

    /**
     * How far a place is a room, 0..1, by its volume, m³, and all it is open by, m²: 0 where what fills it has gone before it is spread over it. The speed it goes at is
     * that it spreads at, so only the shape counts.
     */
    public static double holds(double volume, double open) {
        return Math.clamp(EVEN * volume / (DISCHARGE * open) / Math.cbrt(volume) - LEAVES, 0, 1);
    }
}
