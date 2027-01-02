package ua.zentix.laws.plain;

import ua.zentix.laws.seam.Motion;

import java.util.ArrayList;
import java.util.List;

/** A body flies by weight alone and never turns; where its first block meets something it hits it and lies down whole. Bodies do not meet each other. */
public final class PlainMotion implements Motion {
    @Override public List<Went> on(List<Body> bodies, Land land, double[] weight, double seconds) { return bodies.stream().map(b -> one(b, land, weight, seconds)).toList(); }

    private static Went one(Body b, Land land, double[] weight, double seconds) {
        int[] c = {floor(b.at()[0]), floor(b.at()[1]), floor(b.at()[2])};
        double[] p = b.at().clone(), v = b.v();
        double left = seconds;
        while (true) {
            int way = -1;
            double first = left;
            for (int k = 0; k < 3; k++) if (v[k] != 0) { double t = ((v[k] > 0 ? c[k] + 1 : c[k]) - p[k]) / v[k]; if (t < first) { first = Math.max(0, t); way = k; } }
            if (way < 0) break;
            int step = v[way] > 0 ? 1 : -1;
            List<Hit> hits = new ArrayList<>();
            for (int i = 0; i < b.x().length; i++) {
                int x = c[0] + b.x()[i] + (way == 0 ? step : 0), y = c[1] + b.y()[i] + (way == 1 ? step : 0), z = c[2] + b.z()[i] + (way == 2 ? step : 0);
                if (land.stuff(land.code(x, y, z)).solid()) hits.add(new Hit(seconds - left + first, x, y, z, 2 * way + (step > 0 ? 1 : 0), 1e9, b.mg()[i] / 1e6 * Math.abs(v[way])));
            }
            if (!hits.isEmpty()) {
                // a wall stops it and it falls on from there; only the ground under it ends its way
                if (way != 1 || step > 0) { double[] w = v.clone(); w[way] = 0; return new Went(b.id(), new Body(b.id(), b.x(), b.y(), b.z(), b.code(), b.mg(), new double[]{in(p[0] + v[0] * first, c[0]), in(p[1] + v[1] * first, c[1]), in(p[2] + v[2] * first, c[2])}, w, b.turn(), b.spin()), hits, List.of()); }
                List<Lays> lays = new ArrayList<>();
                for (int i = 0; i < b.x().length; i++) lays.add(new Lays(i, c[0] + b.x()[i], c[1] + b.y()[i], c[2] + b.z()[i]));
                return new Went(b.id(), null, hits, lays);
            }
            for (int k = 0; k < 3; k++) p[k] = k == way ? step > 0 ? c[k] + 1 : c[k] : p[k] + v[k] * first;
            c[way] += step;
            left -= first;
        }
        double[] to = new double[3], w = new double[3];
        for (int k = 0; k < 3; k++) { to[k] = in(p[k] + v[k] * left, c[k]); w[k] = v[k] + weight[k] * seconds; }
        return new Went(b.id(), new Body(b.id(), b.x(), b.y(), b.z(), b.code(), b.mg(), to, w, b.turn(), b.spin()), List.of(), List.of());
    }
    private static int floor(double v) { return (int) Math.floor(v); }
    /** Rounding never carries it over the side of its block. */
    private static double in(double v, int cell) { return Math.max(cell, Math.min(Math.nextDown(cell + 1.), v)); }
}
