package ua.zentix.incoming.client.fx;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * Pool with a slot limit ({@link Fragments}): when full, a new piece closer to the eye evicts the farthest in the
 * pool, including pieces added in the same tick; otherwise it is rejected. Same rule as scanning all pieces for each new one, but
 * a heap holds the farthest (O(log n) per new piece): an eight-blast salvo spawned thousands of grass tufts in one tick, and scanning
 * 1200 slots each time cost tens of ms. The first admission to run out of slots builds the heap (eye fixed within the tick, pieces
 * move only on ticks); new pieces in that tick join it themselves. Distance is squared distance to the eye.
 *
 * @param <T> piece
 */
final class FarthestPool<T> {
    private final List<T> live = new ArrayList<>();
    /** The heap, the farthest first: pieces and their distances as they were asked this tick. One room for good: at a wave it is made anew every tick, of all pieces. */
    private Object[] far = new Object[64];
    private double[] away = new double[64];
    private int ranked;
    private final Predicate<T> alive;
    private final Consumer<T> remove;
    /** Tick the heap was built; pieces evicted that tick (already out of the heap, retained in the list until {@link #purge}). */
    private long farTick = Long.MIN_VALUE;
    private int evicted;

    /** {@code alive} — piece still alive, {@code remove} — remove it (evicted). */
    FarthestPool(Predicate<T> alive, Consumer<T> remove) {
        this.alive = alive;
        this.remove = remove;
    }

    /** Occupied slot count. */
    int size() {
        return live.size() - evicted;
    }

    /**
     * Admission for a new piece at squared distance {@code d} in tick {@code tick}, limit {@code cap}: true if admitted (if full,
     * the farthest piece beyond {@code d} is evicted); false otherwise. {@code distance} is a piece's squared distance.
     */
    boolean admit(double d, int cap, long tick, ToDoubleFunction<T> distance) {
        if (!takes(d, cap, tick, distance)) return false;
        if (size() < cap) return true;
        @SuppressWarnings("unchecked") T top = (T) far[0];
        leave();
        if (alive.test(top)) remove.accept(top);
        evicted++;
        return true;
    }

    /** What {@link #admit} would answer, and nothing gives way yet. */
    boolean takes(double d, int cap, long tick, ToDoubleFunction<T> distance) {
        if (size() < cap) return true;
        if (farTick != tick) {
            empty();
            for (T t : live) rank(t, distance.applyAsDouble(t));
            farTick = tick;
        }
        // heap contains every listed piece not yet evicted (only purge cleans the list and resets the heap); as with
        // scanning, a self-expired piece not yet purged may be the farthest: its slot is freed without remove
        return ranked > 0 && away[0] > d;
    }

    private void rank(T item, double d) {
        if (ranked == far.length) {
            far = java.util.Arrays.copyOf(far, 2 * ranked);
            away = java.util.Arrays.copyOf(away, 2 * ranked);
        }
        int i = ranked++;
        for (int up; i > 0 && away[up = (i - 1) >> 1] < d; i = up) {
            far[i] = far[up];
            away[i] = away[up];
        }
        far[i] = item;
        away[i] = d;
    }

    /** The farthest leaves the heap. */
    private void leave() {
        Object item = far[--ranked];
        double d = away[ranked];
        far[ranked] = null;
        if (ranked == 0) return;
        int i = 0;
        for (int down; (down = 2 * i + 1) < ranked; i = down) {
            if (down + 1 < ranked && away[down + 1] > away[down]) down++;
            if (away[down] <= d) break;
            far[i] = far[down];
            away[i] = away[down];
        }
        far[i] = item;
        away[i] = d;
    }

    private void empty() {
        java.util.Arrays.fill(far, 0, ranked, null);
        ranked = 0;
    }

    /** New piece at squared distance {@code d} (after {@link #admit}). */
    void add(T item, double d, long tick) {
        live.add(item);
        if (farTick == tick) rank(item, d);
    }

    /** Tick: the list retains pieces accepted by {@code keep} (evicted ones are already dead). */
    void purge(Predicate<T> keep) {
        live.removeIf(keep.negate());
        evicted = 0;
        empty();
        farTick = Long.MIN_VALUE;
    }

    void clear() {
        live.clear();
        empty();
        farTick = Long.MIN_VALUE;
        evicted = 0;
    }
}
