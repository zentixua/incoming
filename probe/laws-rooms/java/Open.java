package ua.zentix.destruction.law;
import java.util.*;
/** What bare ground costs the first time, by weight; and the whole first charge on a roof against the next one. Args: kg... */
final class Open {
    public static void main(String[] a) {
        for (int turn = 0; turn < 3; turn++) for (String k : a) {
            double kg = Double.parseDouble(k);
            Blown.Bare.forget();
            long z = System.nanoTime();
            Blown.Bare b = Blown.Bare.of(kg, 8, 1).whole();
            double s = (System.nanoTime() - z) / 1e9;
            if (turn == 2) System.out.printf(Locale.ROOT, "%5.0f kg, 8 up: %.2f s, %s%n", kg, s, b.says());
        }
    }
}
