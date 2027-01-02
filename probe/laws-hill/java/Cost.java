package ua.zentix.destruction.law;
import java.util.*;
/** What a burst costs by itself, s of one thread, second run of each: on the plain and on land. */
final class Cost {
    public static void main(String[] a) {
        for (Ruin.Scene s : Ruin.scenes(List.of("wood"), 2, 3)) if (s.where().equals("inside") || s.where().equals("uphill")) {
            StringBuilder b = new StringBuilder(s.name());
            for (double kg : Ruin.KG) { double t = 0; for (int k = 0; k < 2; k++) { long z = System.nanoTime(); Ruin.lost(s.t(), s.at(), s.c(), kg); t = (System.nanoTime() - z) / 1e9; } b.append(String.format(Locale.ROOT, "  %2.0f kg %.2f s", kg, t)); }
            System.out.println(b);
        }
    }
}
