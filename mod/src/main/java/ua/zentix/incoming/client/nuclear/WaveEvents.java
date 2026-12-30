package ua.zentix.incoming.client.nuclear;

import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.net.S2C;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.BiConsumer;
import java.util.function.ObjDoubleConsumer;
import java.util.function.ToDoubleFunction;

/**
 * One detonation in one viewing epoch. Ordered anchors delimit the server's batches of chunk removals. A batch keeps its pieces in the order the front reaches them, so a
 * piece is two numbers in its batch and no object of its own: a town sends tens of thousands in the first second.
 */
final class WaveEvents {
    record Receipt(long tick, int ordinal, S2C.NukeDebris packet, long receivedAt) {
        // identity of a batch: tick and ordinal say it, the payload need not be hashed
        @Override
        public int hashCode() { return 31 * Long.hashCode(tick) + ordinal; }
    }

    /** What of one packet has not crossed yet: from {@link #next} on, by the time the front is there. */
    private static final class Batch {
        final Receipt receipt;
        final int[] piece;
        final double[] due;
        final int size;
        int next;

        Batch(Receipt receipt, int[] piece, double[] due, int size) {
            this.receipt = receipt;
            this.piece = piece;
            this.due = due;
            this.size = size;
        }

        double due() { return due[next]; }
    }

    /** By the next piece of each. */
    private final PriorityQueue<Batch> crossings = new PriorityQueue<>(Comparator.comparingDouble(Batch::due));
    // A duplicate decoded under the same anchor can be a distinct packet object. The usual first batch
    // enters an empty list without hashing its pieces. Only other arrivals under this anchor need comparison.
    private final List<S2C.NukeDebris> seen = new ArrayList<>();
    private long latest = Long.MIN_VALUE;

    Receipt receive(S2C.NukeDebris packet, long confirmed, long receivedAt, ToDoubleFunction<S2C.NukeDebris.Piece> arrival) {
        if (confirmed < 0) return null;
        if (confirmed != latest) {
            latest = confirmed;
            seen.clear();
        }
        if (seen.contains(packet)) return null;
        var receipt = new Receipt(confirmed, seen.size(), packet, receivedAt);
        seen.add(packet);
        List<S2C.NukeDebris.Piece> pieces = packet.pieces();
        int[] order = new int[pieces.size()];
        double[] times = new double[order.length];
        int n = 0;
        for (int i = 0; i < order.length; i++) {
            double due = arrival.applyAsDouble(pieces.get(i));
            if (confirmed - due > NukeDust.DEBRIS_LATE) continue;
            // a packet holds at most some dozens
            int k = n++;
            for (; k > 0 && times[k - 1] > due; k--) {
                times[k] = times[k - 1];
                order[k] = order[k - 1];
            }
            times[k] = due;
            order[k] = i;
        }
        if (n > 0) crossings.add(new Batch(receipt, order, times, n));
        return receipt;
    }

    int ordinal(S2C.NukeDebris packet) {
        return seen.indexOf(packet);
    }

    void clear() {
        crossings.clear();
        seen.clear();
        latest = Long.MIN_VALUE;
    }

    boolean pending() {
        return !crossings.isEmpty();
    }

    /** Pieces taken between looks at the clock ({@link #drain}): so many cross in any case. */
    private static final int CLOCK_PIECES = 64;

    /** Hands over what the front has reached by {@code shown}, a batch's pieces together; when {@code time} is out the rest crosses next tick, the batch reached first before the others. */
    void drain(double shown, java.util.function.BooleanSupplier time, BiConsumer<Receipt, List<S2C.NukeDebris.Piece>> apply,
               @Nullable ObjDoubleConsumer<Receipt> expired) {
        do {
            int n = 0;
            while (n < CLOCK_PIECES && !crossings.isEmpty() && crossings.peek().due() <= shown) {
                Batch b = crossings.remove();
                List<S2C.NukeDebris.Piece> all = b.receipt.packet.pieces();
                var ready = new ArrayList<S2C.NukeDebris.Piece>(Math.min(CLOCK_PIECES - n, b.size - b.next));
                for (; b.next < b.size && b.due() <= shown && n < CLOCK_PIECES; b.next++) {
                    if (shown - b.due() <= NukeDust.DEBRIS_LATE) {
                        ready.add(all.get(b.piece[b.next]));
                        n++;
                    } else if (expired != null) {
                        expired.accept(b.receipt, b.due());
                    }
                }
                if (b.next < b.size) crossings.add(b);
                if (!ready.isEmpty()) apply.accept(b.receipt, ready);
            }
            if (n == 0) return;
        } while (time.getAsBoolean());
    }
}
