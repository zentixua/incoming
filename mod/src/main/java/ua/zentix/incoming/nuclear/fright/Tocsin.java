package ua.zentix.incoming.nuclear.fright;

import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.nuclear.Detonation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Who rings a village's bell between a nuclear flash and its wave: of all villagers who saw the ball and have the bell in reach, the one who
 * would be there first. Each says when that would be; whose turn to run it is, asks whether nobody else is earlier. One who finds
 * no way or no time leaves it to the next who still stands there, if any; nobody waits for a turn. Part of {@link Shelters}, unsaved.
 */
final class Tocsin {
    /** Ticks from stroke to stroke, and what lot adds: a hand, not a clock. */
    static final int STROKE = 31, STROKE_SPREAD = 6;
    /** The bell is not begun for fewer strokes than this; before a wave that is long in coming the ringer goes home after so many. */
    static final int LEAST = 3, MOST = 12;
    /** The cries are over by then, ticks after the flash. */
    static final int QUIET = 130;

    /**
     * Whether the bell is worth running to.
     *
     * @param wave  ticks until the wave comes there
     * @param steps blocks of the way
     * @param speed blocks a tick
     */
    static boolean enough(double wave, int steps, double speed) {
        // a way has corners and doors: a tenth more
        return steps * 1.1 / speed + STROKE * (LEAST - 0.5) <= wave;
    }

    /** Ticks from the flash to the first stroke, for a wave that comes after {@code wave}: when the cries are over, sooner before a near wave. */
    static long first(double wave) {
        return (long) Math.min(QUIET, wave - STROKE * (LEAST + 0.5));
    }

    private record Bid(FrightGoal who, double at) {}

    private final Map<BlockPos, List<Bid>> bids = new HashMap<>();
    private final Map<BlockPos, FrightGoal> ringers = new HashMap<>();
    private int detonation = -1;

    /** {@code who} could be at the bell {@code at} seconds after the flash. */
    void bid(Detonation d, BlockPos bell, FrightGoal who, double at) {
        if (d.id() != detonation) {
            detonation = d.id();
            bids.clear();
        }
        List<Bid> all = bids.computeIfAbsent(bell, b -> new ArrayList<>());
        all.add(new Bid(who, at));
        all.sort(Comparator.comparingDouble(Bid::at));
    }

    /** Whether the bell of {@code d} is {@code who}'s to ring. */
    boolean first(Detonation d, @Nullable BlockPos bell, FrightGoal who) {
        if (bell == null || d.id() != detonation || !bids.containsKey(bell)) return false;
        FrightGoal at = ringers.get(bell);
        if (at != null && at.tolling()) return false;
        List<Bid> all = bids.get(bell);
        all.removeIf(b -> !b.who.covering());
        return !all.isEmpty() && all.getFirst().who == who;
    }

    /** It is on its way to the bell: the others are not asked any more. */
    void taken(BlockPos bell, FrightGoal who) {
        bids.remove(bell);
        ringers.put(bell, who);
    }

    /** Lets go of the dead and the unloaded ({@link Shelters#forget}). */
    void forget() {
        bids.values().forEach(all -> all.removeIf(b -> b.who.gone()));
        bids.values().removeIf(List::isEmpty);
        ringers.values().removeIf(FrightGoal::gone);
    }

    int held() {
        return bids.values().stream().mapToInt(List::size).sum() + ringers.size();
    }

    /** Not this one. */
    void pass(FrightGoal who) {
        bids.values().forEach(all -> all.removeIf(b -> b.who == who));
        ringers.values().removeIf(w -> w == who);
    }
}
