package ua.zentix.destruction.law;

import java.nio.file.*;
import java.util.*;

/** street/street.cpp in the open beside Kinney and Graham's curve for 1000 kg on the ground. */
final class Open {
    public static void main(String[] a) throws Exception {
        var w = swift.Sweep.Wave.tnt(1800);
        for (String l : Files.readAllLines(Path.of(a[0]))) {
            double[] v = Arrays.stream(l.split(" ")).mapToDouble(Double::parseDouble).toArray();
            double r = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
            System.out.printf(Locale.ROOT, "%5.1f m: peak %.0f of %.0f kPa (%.2f), push %.0f of %.0f Pa s (%.2f)%n", r, v[3], w.peak(r) / 1000, v[3] * 1000 / w.peak(r), v[4], w.impulse(r), v[4] / w.impulse(r));
        }
    }
}
