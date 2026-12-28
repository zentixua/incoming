package ua.zentix.destruction.client.sweep;

import java.util.Arrays;
import java.util.Locale;
import ua.zentix.destruction.api.Distances;

/**
 * Who gets how much of the card. Everything seen to fall is to fall as pieces, so when a city is too large for the room there is, it is cut coarser, the farther the more: up to a distance all of
 * it is as the screen would have it, from there on one step coarser, from twice as far two. That distance is the farthest with which all that is known to come still fits. Any thread.
 */
public final class Share {
    /** Kept for what the eye sees one-coloured, at most, while blocks with their own pictures are cut. */
    private static final double KEPT = .3;
    /** Of all; the rest is for what nobody foresaw, cut the coarsest. */
    private static final double PLANNED = .92, MOST = .97;
    /** No chunk but one cut the coarsest takes more of what is left than this. */
    private static final double ONE = 1 / 16.;
    /** A class of distances is reckoned in so many. */
    private static final int PARTS = 4;
    private static final int COARSEST = 4;
    /** From sharp to the coarsest. */
    public static final int STEPS = COARSEST + 1;

    /** What a block of height of a chunk of a dense city costs, by {@link Grade#kind}: faces, pieces, slabs. Only how they stand to each other matters, the city itself tells the rest ({@link #learned}). */
    private static final double[][] COST = {{547, 36, 12.6}, {137, 20, 1.8}, {36, 9, 2}, {1.9, 1.2, .35}, {.6, .3, .13}, {.14, .06, .05}};
    /** Blocks of height after which a city's own cost weighs as much as the table's. */
    private static final double FIRST = 300;
    /** What was cut long ago tells less of what comes now. */
    private static final double FADES = .995;

    /**
     * How a chunk is cut, in powers of two of blocks: {@code grain} the smallest thing that falls by itself, {@code look} the cells that tell how it looks.
     *
     * @param flat a side has one colour, and alike ones are one face
     */
    public record Grade(int grain, int look, boolean flat) {
        /** Its line in {@link #COST}. */
        int kind() {
            return flat ? 1 + look : 0;
        }

        public boolean last() {
            return flat && look == COARSEST && grain == COARSEST;
        }

        /** Coarser by so many steps: first it loses the pictures of its blocks and falls in pieces twice as large, then what is smaller than two, four, … blocks. */
        public Grade down(int steps) {
            if (steps <= 0) return this;
            int l = Math.min(COARSEST, look + (flat ? steps : steps - 1));
            return new Grade(Math.min(COARSEST, Math.max(grain + 1, l)), l, true);
        }
    }

    /** What the screen would have at a distance, whatever it costs. */
    public interface Screen {
        Grade at(double away);
    }

    private final int[] room;
    private final long[] taken = new long[4];
    /** What was cut lately, by the table and in truth. */
    private final double[] foreseen = new double[3], true_ = new double[3];
    private int[] cut;
    private double[] nearest;
    private int refused, bare;
    private double refusedNearest;

    /** Faces, pieces, slabs, boxes there is room for. */
    Share(int... room) {
        this.room = room;
        forget();
    }

    /** The count for the log begins anew. */
    public synchronized void forget() {
        cut = new int[STEPS + 1];
        nearest = new double[STEPS + 1];
        Arrays.fill(nearest, Double.MAX_VALUE);
        refusedNearest = Double.MAX_VALUE;
        refused = bare = 0;
    }

    /** How full it is, what is on its way there counted in. */
    public synchronized double full() {
        double full = 0;
        for (int i = 0; i < 4; i++) full = Math.max(full, taken[i] / (double) room[i]);
        return full;
    }

    private double learned(int i) {
        return (true_[i] + FIRST * COST[2][i]) / (foreseen[i] + FIRST * COST[2][i]);
    }

    /** What all this takes if it is cut as fine as the screen would have it as far as {@code full} and coarser from there on, of all there is room for. {@code sharp}: 1 only what has pictures of its own there, 0 only the rest, −1 all. */
    private double takes(double[] todo, Grade[] screen, double fine, int sharp) {
        double[] sum = new double[3];
        for (int c = 0; c < Distances.CLASSES; c++) {
            if (todo[c] <= 0) continue;
            for (int part = 0; part < PARTS; part++) {
                Grade g = screen[c * PARTS + part];
                if (sharp >= 0 && sharp == 1 == g.flat) continue;
                double[] cost = COST[g.down(steps(away(c * PARTS + part), fine)).kind()];
                for (int i = 0; i < 3; i++) sum[i] += todo[c] / PARTS * cost[i] * learned(i);
            }
        }
        double most = 0;
        for (int i = 0; i < 3; i++) most = Math.max(most, sum[i] / room[i]);
        return most;
    }

    private static int steps(double away, double fine) {
        return away <= fine ? 0 : Math.min(STEPS, 1 + (int) Math.floor(Math.log(away / fine) / Math.log(2)));
    }

    /** Middle of a part of a class. */
    private static double away(int part) {
        return Distances.NEAREST * Math.pow(2, (part + .5) / PARTS / 2);
    }

    private double fine(double[] todo, Grade[] screen, double left, int sharp) {
        for (int j = Distances.CLASSES * PARTS; ; j--) {
            double fine = j == Distances.CLASSES * PARTS ? Double.MAX_VALUE : Distances.NEAREST * Math.pow(2, j / 2. / PARTS);
            if (j < -12 * PARTS || takes(todo, screen, fine, sharp) <= left) return fine;
        }
    }

    /**
     * How many steps coarser than the screen would have it a chunk is cut.
     *
     * @param todo blocks of height still to be cut, by distance, this chunk among them
     */
    public synchronized int down(double away, Grade as, double[] todo, Screen by) {
        Grade[] screen = new Grade[Distances.CLASSES * PARTS];
        for (int i = 0; i < screen.length; i++) screen[i] = by.at(away(i));
        double left = PLANNED - full(), fine = fine(todo, screen, left, -1);
        // what is sharp to the eye goes first, and leaves the rest its part
        if (!as.flat) fine = Math.max(fine, fine(todo, screen, left - Math.min(KEPT, takes(todo, screen, Double.MAX_VALUE, 0)), 1));
        return steps(away, fine);
    }

    /** Room for a chunk {@code steps} coarser than the screen would have it; false: only for a coarser one. Every one that got it gives it back ({@link #back}), in the end the {@link Sweep} it was given to. */
    public synchronized boolean take(int[] more, Grade as, int steps, double away, double high) {
        double left = PLANNED - full();
        for (int i = 0; i < 4; i++) {
            if (taken[i] + more[i] > (as.last() ? MOST : PLANNED) * room[i] || !as.last() && i < 3 && more[i] > ONE * left * room[i]) {
                if (as.last()) {
                    refused++;
                    refusedNearest = Math.min(refusedNearest, away);
                }
                return false;
            }
        }
        for (int i = 0; i < 4; i++) taken[i] += more[i];
        learn(as, more, high);
        cut[steps]++;
        nearest[steps] = Math.min(nearest[steps], away);
        return true;
    }

    private void learn(Grade as, int[] more, double high) {
        for (int i = 0; i < 3; i++) {
            foreseen[i] = foreseen[i] * FADES + COST[as.kind()][i] * high;
            true_[i] = true_[i] * FADES + more[i];
        }
    }

    /** Nothing of it is seen to fall. */
    public synchronized void bare(Grade as, double high) {
        bare++;
        learn(as, new int[4], high);
    }

    synchronized void back(int[] of) {
        for (int i = 0; i < 4; i++) taken[i] -= of[i];
    }

    public synchronized long taken(int i) {
        return taken[i];
    }

    public synchronized int refused() {
        return refused;
    }

    /** For the log: how many chunks were cut how coarse, and from where on. */
    @Override
    public synchronized String toString() {
        StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "card %.0f %% full; cut as the screen has it %d", full() * 100, cut[0]));
        for (int i = 1; i < cut.length; i++) if (cut[i] > 0) s.append(String.format(Locale.ROOT, ", %d coarser %d from %.0f blocks", i, cut[i], nearest[i]));
        s.append(", nothing falls ").append(bare).append(", no room ").append(refused);
        if (refused > 0) s.append(String.format(Locale.ROOT, " from %.0f blocks", refusedNearest));
        return s.toString();
    }
}
