package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;

import java.util.Locale;

/** How the ruins of one detonation came into the world, for its lines in the log ({@link ScarQueue}). Lags in ticks behind the wave, times in ns of the server thread. */
final class RuinTally {
    private static final int LAG_TICKS = 400;

    private final int detonation;
    /** Chunks in memory at the detonation; of them those whose neighbours were too ({@link RuinPlanner#REACH}). */
    final LongOpenHashSet loaded = new LongOpenHashSet(), withNeighbours = new LongOpenHashSet();
    /** Chunks sent to players before their ruins; chunks ruined, of a prepared detonation. */
    final LongOpenHashSet sentEarly = new LongOpenHashSet(), ruined = new LongOpenHashSet();
    /** Of {@link #loaded}, those still without ruins: told as soon as there is none, the queue may go on for long. Null: not known yet, or told. */
    @Nullable
    LongOpenHashSet awaited;
    /** Plans that no longer fitted their chunk; chunks in view planned anew ahead of the wave. */
    int stale, replanned;
    /** Chunks in memory at the detonation, in view, without their neighbours. */
    int seenAlone;
    /** Neighbours of plans read from disk, and not whole there. */
    long windowReads, windowAbsent;
    /** The longest a player waited for a chunk's ruins from their first asking after the wave. */
    long asked;

    /** Swaps of chunks: how many, all their time and the longest. */
    private int prepared, spot;
    private long preparedNanos, preparedLongest, spotNanos, spotLongest;
    /** From a prepared plan: of {@link #loaded}, of {@link #withNeighbours}. */
    private int preparedLoaded, preparedNear;
    /** Chunks loaded after the detonation, with a prepared plan and without. */
    private int latePrepared, lateSpot;
    private long latePreparedLag, latePreparedWorst, lateSpotLag, lateSpotWorst;
    private long seenWorst, unseenWorst, seenPreparedWorst, seenSpotWorst;
    /** Chunks in view by lag, the last place for all longer ones. */
    private final int[] seenLags = new int[LAG_TICKS + 1];

    RuinTally(int detonation) {
        this.detonation = detonation;
    }

    /** A chunk's turn has come, whether its plan fits or not. */
    void due(long lag, boolean seen) {
        if (seen) seenWorst = Math.max(seenWorst, lag);
        else unseenWorst = Math.max(unseenWorst, lag);
    }

    /** Ruined by a plan made in flight. */
    void prepared(long chunk, long lag, boolean seen, long nanos) {
        prepared++;
        preparedNanos += nanos;
        preparedLongest = Math.max(preparedLongest, nanos);
        if (seen) {
            seenPreparedWorst = Math.max(seenPreparedWorst, lag);
            seenLags[(int) Math.min(lag, LAG_TICKS)]++;
        }
        if (loaded.contains(chunk)) {
            preparedLoaded++;
            if (withNeighbours.contains(chunk)) preparedNear++;
        } else {
            latePrepared++;
            latePreparedLag += lag;
            latePreparedWorst = Math.max(latePreparedWorst, lag);
        }
    }

    /** Ruined by a plan made after the burst. */
    void onTheSpot(long chunk, long lag, boolean seen, long nanos) {
        spot++;
        spotNanos += nanos;
        spotLongest = Math.max(spotLongest, nanos);
        if (seen) {
            seenSpotWorst = Math.max(seenSpotWorst, lag);
            seenLags[(int) Math.min(lag, LAG_TICKS)]++;
        }
        if (!loaded.contains(chunk)) {
            lateSpot++;
            lateSpotLag += lag;
            lateSpotWorst = Math.max(lateSpotWorst, lag);
        }
    }

    /** The chunk has its ruins or has left memory; after the last one that was there at the burst, the lines. */
    void placed(long chunk) {
        if (awaited == null) return;
        awaited.remove(chunk);
        if (!awaited.isEmpty()) return;
        awaited = null;
        criteria("ruins placed for all chunks loaded at detonation");
    }

    /** The end of a prepared detonation. */
    void close(int unplaced) {
        Incoming.LOG.info("Ruins for detonation #{}: from prepared plan {}, stale plan {}, on the spot {}, unplaced {}; lag behind the wave up to {} ticks "
                        + "(near players up to {}, elsewhere up to {}); chunk swap avg {} µs, longest {} ms",
                detonation, prepared, stale, spot, unplaced, Math.max(seenWorst, unseenWorst), seenWorst, unseenWorst,
                prepared == 0 ? 0 : preparedNanos / prepared / 1000, ms(preparedLongest));
        if (spot > 0) Incoming.LOG.info("Ruins for detonation #{}: plan and swap on the spot — avg {} ms, longest {} ms", detonation, ms(spotNanos / spot), ms(spotLongest));
        criteria("final");
        RuinCost.log(detonation);
        if (awaited != null && !awaited.isEmpty()) {
            Incoming.LOG.info("Ruins for detonation #{}: {} chunks loaded at detonation still have no ruins (waiting for neighbours at the edge of the loaded world)", detonation, awaited.size());
        }
    }

    /** What the acceptance asks of: ruins from a plan made ahead, the lag near players, chunks sent before their ruins. */
    private void criteria(String when) {
        Incoming.LOG.info("Ruins for detonation #{} ({}): lag behind the wave near players up to {} ticks, 99 % of them up to {} (prepared plan {}, planned on the spot {}), "
                        + "elsewhere up to {}; stale plan {}, re-planned ahead of the wave near players {}; "
                        + "a player waited for chunk ruins up to {} ticks (from the first chunk request after the wave)",
                detonation, when, seenWorst, lag99(), seenPreparedWorst, seenSpotWorst, unseenWorst, stale, replanned, asked);
        Incoming.LOG.info("Ruins for detonation #{}: {} chunks loaded at detonation, {} of them with loaded neighbours; from prepared plan {} ({} % of all, "
                        + "{} % of chunks with neighbours); on a player's screen without neighbours {}",
                detonation, loaded.size(), withNeighbours.size(), preparedLoaded, percent(preparedLoaded, loaded.size()), percent(preparedNear, withNeighbours.size()), seenAlone);
        Incoming.LOG.info("Ruins for detonation #{}: sent to players before ruins: {} (distinct chunks)", detonation, sentEarly.size());
        Incoming.LOG.info("Ruins for detonation #{}: disk windows — neighbours read {}, not whole on disk {} (solid in the window, like the world edge)",
                detonation, windowReads, windowAbsent);
        Incoming.LOG.info("Ruins for detonation #{}: {} chunks loaded after detonation, planned on the spot — ruins avg {} ticks after the wave, max {}; "
                        + "{} from prepared plan — avg {}, max {}",
                detonation, lateSpot, lateSpot == 0 ? 0 : lateSpotLag / lateSpot, lateSpotWorst, latePrepared, latePrepared == 0 ? 0 : latePreparedLag / latePrepared, latePreparedWorst);
    }

    /** Lag that 99 % of the chunks in view did not exceed. */
    private int lag99() {
        long all = 0;
        for (int n : seenLags) all += n;
        long above = all / 100;
        int lag = LAG_TICKS;
        while (lag > 0 && (above -= seenLags[lag]) >= 0) lag--;
        return lag;
    }

    private static String percent(long part, long whole) {
        return whole == 0 ? "—" : String.format(Locale.ROOT, "%.1f", 100.0 * part / whole);
    }

    static String ms(long nanos) {
        return String.format(Locale.ROOT, "%.1f", nanos / 1e6);
    }
}
