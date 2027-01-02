import java.util.*;

/** S37: a body that goes faster than sound is a gift given again each tick a little farther on; what an ear gets is the sum of what arrives. No cone is written anywhere. */
final class Boom {
    public static void main(String[] a) {
        double c = 343, high = 200;
        for (double v : new double[]{200, 340, 450, 680}) {
            // pushes given every millisecond along x, 200 m up; the ear is at 0
            double bin = .02, first = 1e9, from = -3000 / v;
            double[] got = new double[4000];
            for (double t = -6000 / v; t < 6000 / v; t += .001) {
                double x = v * t, r = Math.hypot(x, high), at = t + r / c;
                first = Math.min(first, at);
                int b = (int) ((at + 40) / bin);
                if (b >= 0 && b < got.length) got[b] += .001 / r * high;
            }
            double most = 0, mean = 0; int when = 0, n = 0;
            for (int b = 0; b < got.length; b++) { if (got[b] > most) { most = got[b]; when = b; } if (got[b] > 0) { mean += got[b]; n++; } }
            double cone = v > c ? high * Math.sqrt(1 - c * c / v / v) / c : Double.NaN;
            System.out.printf(Locale.ROOT, "%.0f m/s, 200 m up: the loudest %.0f ms are %.1f times the level straight below a source at rest, at %.2f s after it was overhead (the cone by hand: %.2f s); before that %s%n", v, bin * 1000, most / bin, when * bin - 40, cone, v > c ? "nothing at all, first heard at " + String.format(Locale.ROOT, "%.2f s", first) : "it is heard coming");
        }
    }
}
