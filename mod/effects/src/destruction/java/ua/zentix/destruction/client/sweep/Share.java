package ua.zentix.destruction.client.sweep;

import java.util.Arrays;
import java.util.Locale;
import ua.zentix.destruction.api.Distances;

/**
 * Who gets how much of the card. Everything seen to fall is to fall as pieces, and all of it together may cost no more than {@link #PLAIN}, nor than there is room for. So it is cut coarser, the
 * farther the more: up to a distance all of it is as the screen would have it, from there on it falls in larger pieces, or looks one step coarser, from twice as far two. Those distances are the
 * farthest with which all that is known to come still fits. Any thread.
 */
public final class Share {
    /** Kept for what the eye sees one-coloured, at most, while blocks with their own pictures are cut. */
    private static final double KEPT = .3;
    /** Of faces, pieces, slabs and boxes; the rest is for what nobody foresaw, cut the coarsest. A piece is moved each frame whether it is seen or not: of them no more than the most a city ever had. */
    private static final double[] PLANNED = {.92, .42, .92, .92};
    private static final double MOST = .97;
    /** No chunk but one cut the coarsest takes more of what is left than this. */
    private static final double ONE = 1 / 16.;
    /** A class of distances is reckoned in so many. */
    private static final int PARTS = 4;
    private static final int COARSEST = 4;
    /** So much of the room far houses may always have, to look as they did before: in a small city all of them do. */
    private static final double LOOKS = .2;
    /** What comes from one distance fills the card in so many steps. */
    private static final int FILLS = 2;
    /** From sharp to the coarsest. */
    public static final int STEPS = COARSEST + 1;

    /**
     * What a block of height of a chunk of a dense city costs: faces, pieces, slabs. First where blocks have their own pictures, then by grain and look, {@code 1 + grain * 5 + look}. Only how
     * they stand to each other matters, the city itself tells the rest ({@link #learned}). Numbers of {@code falls city}.
     */
    private static final double[][] COST = {{550, 37, 12.7},
            {133, 23, 1.7}, {}, {}, {}, {},
            {133, 23, 1.7}, {34, 12, 1.7}, {}, {}, {},
            {110, 8.7, .9}, {31, 5.8, .8}, {1.9, 1.35, .38}, {}, {},
            {87, 2.2, .32}, {28, 1.75, .3}, {1.3, .66, .18}, {.5, .29, .13}, {},
            {72, .57, .13}, {25, .5, .12}, {.9, .27, .09}, {.4, .16, .07}, {.14, .06, .05}};
    /** The same by grain, if what falls as one also told the look, and stretched the block's picture: the measure of what a scene may cost. Windows are gone in it from cells of four blocks on. */
    private static final double[][] PLAIN = {{617, 36.5, 12.6}, {66, 16.2, 4.2}, {2.1, 3, .65}, {.54, .44, .18}, {.14, .07, .05}};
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
        private double[] cost() {
            return COST[flat ? 1 + grain * 5 + look : 0];
        }

        /** How many steps coarser than another it looks. */
        int below(Grade finer) {
            return Math.max(0, look - finer.look + (flat && !finer.flat ? 1 : 0));
        }

        public boolean last() {
            return flat && look == COARSEST && grain == COARSEST;
        }

        /** It looks coarser by so many steps: first it loses the pictures of its blocks, then what is smaller than two, four, … blocks. */
        public Grade down(int steps) {
            if (steps <= 0) return this;
            int l = Math.min(COARSEST, look + (flat ? steps : steps - 1));
            // near by, where there is no room for its pictures, there is none for pieces of two blocks either
            return new Grade(Math.max(Math.max(grain, l), flat ? 1 : 2), l, true);
        }

        /** It looks the same and falls in pieces twice as large; by more they are houses that fly. */
        Grade larger() {
            return flat ? new Grade(Math.min(COARSEST, grain + 1), look, true) : this;
        }
    }

    /** What the screen would have at a distance, whatever it costs. */
    public interface Screen {
        Grade at(double away);
    }

    private final int[] room;
    private final long[] taken = new long[4];
    /** Of that, what has no pictures of its own. */
    private final long[] flat = new long[4];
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

    /** All waves are over: the count for the log and what was learned begin anew. */
    public synchronized void forget() {
        cut = new int[STEPS + 1];
        nearest = new double[STEPS + 1];
        Arrays.fill(nearest, Double.MAX_VALUE);
        refusedNearest = Double.MAX_VALUE;
        refused = bare = 0;
        // another city
        Arrays.fill(foreseen, 0);
        Arrays.fill(true_, 0);
    }

    /** How full it is, what is on its way there counted in. */
    public synchronized double full() {
        double full = 0;
        for (int i = 0; i < 4; i++) full = Math.max(full, taken[i] / (double) room[i]);
        return full;
    }

    private double learned(int i) {
        return (true_[i] + FIRST * COST[7][i]) / (foreseen[i] + FIRST * COST[7][i]);
    }

    /** All that is to come if it looks as the screen would have it as far as {@code fine} and falls in such pieces as far as {@code small}. {@code sharp}: 1 only what has pictures of its own there, 0 only the rest, −1 all. */
    private double[] takes(double[] todo, Grade[] screen, double fine, double small, int sharp) {
        double[] sum = new double[3];
        for (int p = 0; p < screen.length; p++) {
            if (todo[p / PARTS] <= 0 || sharp >= 0 && sharp == 1 == screen[p].flat) continue;
            add(sum, todo[p / PARTS] / PARTS, share(screen[p], away(p), fine, small).cost());
        }
        return sum;
    }

    private static Grade share(Grade screen, double away, double fine, double small) {
        return (away > small ? screen.larger() : screen).down(steps(away, fine));
    }

    private void add(double[] sum, double high, double[] cost) {
        for (int i = 0; i < 3; i++) sum[i] += high * cost[i] * learned(i);
    }

    private static int steps(double away, double fine) {
        return away <= fine ? 0 : Math.min(STEPS, 1 + (int) Math.floor(Math.log(away / fine) / Math.log(2)));
    }

    /** Middle of a part of a class. */
    private static double away(int part) {
        return Distances.NEAREST * Math.pow(2, (part + .5) / PARTS / 2);
    }

    private interface Cost {
        double[] to(double distance);
    }

    /** The farthest distance with which the cost keeps within {@code most}, from {@code from} on; if none does, no distance at all. */
    private static double farthest(double[] most, int from, Cost cost) {
        for (int j = Distances.CLASSES * PARTS; j >= -12 * PARTS; j--) {
            double to = j == Distances.CLASSES * PARTS ? Double.MAX_VALUE : Distances.NEAREST * Math.pow(2, j / 2. / PARTS);
            double[] sum = cost.to(to);
            boolean fits = true;
            for (int i = from; i < 3; i++) fits &= sum[i] <= most[i];
            if (fits) return to;
        }
        return 1;
    }

    /** What all that is to come would cost in the plain way: with pictures of its own, and without. */
    private double[][] plain(double[] todo, Grade[] screen) {
        double[] sum = new double[3];
        double[][] of = new double[2][3];
        // the near ones came first, and the fuller the card, the larger were its cells, by twice at most
        for (int p = 0; p < screen.length; p++) for (int k = 0; todo[p / PARTS] > 0 && k < FILLS; k++) {
            double full = Math.min(1, full() + Math.max(sum[0] / room[0], Math.max(sum[1] / room[1], sum[2] / room[2]))), next = -Math.log(Math.max(.5, 1 - full * full)) / Math.log(2);
            for (int up = 0; up < 2; up++) {
                double high = todo[p / PARTS] / PARTS / FILLS * (up == 0 ? 1 - next : next);
                double[] cost = PLAIN[Math.min(COARSEST, screen[p].grain + up)];
                add(sum, high, cost);
                add(of[screen[p].flat ? 1 : 0], high, cost);
            }
        }
        return of;
    }

    /**
     * How a chunk is cut.
     *
     * @param as   as the screen would have it
     * @param todo blocks of height still to be cut, by distance, this chunk among them
     */
    public synchronized Grade grade(double away, Grade as, double[] todo, Screen by) {
        Grade[] screen = new Grade[Distances.CLASSES * PARTS];
        for (int p = 0; p < screen.length; p++) screen[p] = by.at(away(p));
        double[] left = new double[3], most = new double[3];
        for (int i = 0; i < 3; i++) left[i] = PLANNED[i] * room[i] - taken[i];
        double[][] plain = plain(todo, screen);
        double[] rest = plain[1];
        rest[0] = Math.max(rest[0], LOOKS * room[0] - flat[0]);
        // what is sharp to the eye goes first, and leaves the rest its part
        for (int i = 0; i < 3; i++) most[i] = Math.min(plain[0][i], left[i] - Math.min(KEPT * PLANNED[i] * room[i], rest[i]));
        double sharp = farthest(most, 0, d -> takes(todo, screen, d, Double.MAX_VALUE, 1));
        double[] first = takes(todo, screen, sharp, Double.MAX_VALUE, 1);
        for (int i = 0; i < 3; i++) most[i] = Math.min(left[i] - first[i], rest[i]);
        double small = farthest(most, 1, d -> takes(todo, screen, Double.MAX_VALUE, d, 0)), fine = farthest(most, 0, d -> takes(todo, screen, d, small, 0));
        if (!as.flat) fine = sharp;
        return share(as, away, fine, small);
    }

    /** Room for a chunk cut like this, which the screen would have as {@code screen}; false: only for a coarser one. Every one that got it gives it back ({@link #back}), in the end the {@link Sweep} it was given to. */
    public synchronized boolean take(int[] more, Grade as, Grade screen, double away, double high) {
        for (int i = 0; i < 4; i++) {
            if (taken[i] + more[i] > (as.last() ? MOST : PLANNED[i]) * room[i] || !as.last() && i < 3 && more[i] > ONE * (PLANNED[i] * room[i] - taken[i])) {
                if (as.last()) {
                    refused++;
                    refusedNearest = Math.min(refusedNearest, away);
                }
                return false;
            }
        }
        for (int i = 0; i < 4; i++) {
            taken[i] += more[i];
            if (as.flat) flat[i] += more[i];
        }
        learn(as, more, high);
        int steps = as.below(screen);
        cut[steps]++;
        nearest[steps] = Math.min(nearest[steps], away);
        return true;
    }

    private void learn(Grade as, int[] more, double high) {
        for (int i = 0; i < 3; i++) {
            foreseen[i] = foreseen[i] * FADES + as.cost()[i] * high;
            true_[i] = true_[i] * FADES + more[i];
        }
    }

    /** Nothing of it is seen to fall. */
    public synchronized void bare(Grade as, double high) {
        bare++;
        learn(as, new int[4], high);
    }

    /** {@code plain}: it was cut without pictures. */
    synchronized void back(int[] of, boolean plain) {
        for (int i = 0; i < 4; i++) {
            taken[i] -= of[i];
            if (plain) flat[i] -= of[i];
        }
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
