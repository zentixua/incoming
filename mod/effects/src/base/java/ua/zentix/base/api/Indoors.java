package ua.zentix.base.api;

/**
 * How far the air under a roof is counted, and how a place too large for that passes into the open. The nearest places count whole. Each one after them
 * is open by a part of a face, the same for all, so a room lets go of what fills it the sooner the larger it is; where the count ends, all of it has left before it
 * could spread over the room, which is what the open air does. A roof high up counts the same way: the higher it is, the more the places under it are open, and
 * one out of sight is none. So there is no size at which a room stops being one. One law for all that fills a room, gas of a
 * blast or smoke of a fire.
 */
public final class Indoors {
    /** Rooms up to this many blocks of air are never open by their size alone. */
    public static final int WHOLE = 6000;
    /** Part of an opening that what flows through it fills. */
    public static final double DISCHARGE = .6;
    /** Part of the count that is whole (not physical: how long the passage is). */
    private static final double SURE = .625;
    /** How far up a roof is looked for, blocks, and up to where the places under it count whole: a blast sees no further up from its charge. */
    public static final int HIGH = 64, LOW = 40;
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
        opens = most > sure ? empty(most) / (most - sure) : 0;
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

    /** What a room of this volume, m³, is open by when it holds nothing any more, m². */
    public static double empty(double volume) {
        return EVEN / LEAVES / DISCHARGE * Math.pow(volume, 2 / 3.0);
    }

    /**
     * What a place with its roof {@code over} blocks up adds to the opening of its room, in parts of {@link #empty} over the room's places: a hall as high as is seen
     * comes to all of it, and one shaft in a wide room to next to nothing.
     */
    public static double tall(int over) {
        return over <= LOW ? 0 : 2.0 * HIGH * (over - LOW) / ((HIGH - LOW) * (HIGH - LOW));
    }

    /**
     * How far a place is a room, 0..1, by its volume, m³, and all it is open by, m²: 0 where what fills it has gone before it is spread over it. The speed it goes at is
     * that it spreads at, so only the shape counts.
     */
    public static double holds(double volume, double open) {
        return Math.clamp(EVEN * volume / (DISCHARGE * open) / Math.cbrt(volume) - LEAVES, 0, 1);
    }
}
