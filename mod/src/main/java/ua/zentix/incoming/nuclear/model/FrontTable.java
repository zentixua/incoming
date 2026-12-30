package ua.zentix.incoming.nuclear.model;

/** When a front reaches each range, as a table: linear between the nodes, at a steady speed beyond the last. */
abstract class FrontTable {
    /** Ranges and the times of arrival at them, both increasing from 0. */
    private final double[] range, time;
    /** Speed beyond the last node. */
    private final double tail;

    FrontTable(double[] range, double[] time, double tail) {
        this.range = range;
        this.time = time;
        this.tail = tail;
    }

    /** Time of arrival at range {@code r}. */
    final double arrival(double r) {
        int last = range.length - 1;
        if (r <= 0) return 0;
        if (r >= range[last]) return time[last] + (r - range[last]) / tail;
        return interpolate(range, time, r);
    }

    /** How far the front is at time {@code t}: the inverse of its arrival. */
    public final double radiusAt(double t) {
        int last = range.length - 1;
        if (t <= 0) return 0;
        if (t >= time[last]) return range[last] + (t - time[last]) * tail;
        return interpolate(time, range, t);
    }

    private static double interpolate(double[] xs, double[] ys, double x) {
        int lo = 0, hi = xs.length - 1;
        while (hi - lo > 1) {
            int m = (lo + hi) >>> 1;
            if (xs[m] <= x) lo = m;
            else hi = m;
        }
        double f = (x - xs[lo]) / (xs[hi] - xs[lo]);
        return ys[lo] + f * (ys[hi] - ys[lo]);
    }
}
