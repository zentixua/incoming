package ua.zentix.destruction.law;

import java.util.*;

/** What the worked air has of a charge on bare ground against the measured wave, by sizes of the charge: peak and push. Opens <kg> ... */
final class Opens {
    public static void main(String[] a) {
        Blown.REACH = 6;
        for (String k : a) {
            double kg = Double.parseDouble(k), w = Math.cbrt(kg);
            var b = Blown.Bare.of(kg, 0, 1);
            var m = front.OneFront.Wave.tnt(kg);
            StringBuilder l = new StringBuilder(k + " kg:");
            for (double z : new double[]{1, 1.5, 2, 2.5, 3, 3.5, 4, 5}) {
                int r = (int) Math.round(z * w), at = b.at(r, 0, 0);
                double peak = 0, push = 0, sucks = 0, h = 2e-4, when = 0;
                for (double t = h / 2; t < Math.min(1.5, .1 * w + 3 * r / 340.); t += h) { double p = b.then(t, at); if (p > peak) { peak = p; when = t; } if (p > 0) push += p * h; else sucks += p * h; }
                l.append(String.format(Locale.ROOT, "  %.1f: %.2f %.2f (%.1f ms late)", z, peak / m.peak(r), push / m.impulse(r), 1000 * (when - new Blown.Road(m).to(r))));
            }
            System.out.println(l);
        }
    }
}
