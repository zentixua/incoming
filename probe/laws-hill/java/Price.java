package ua.zentix.destruction.law;
import java.util.*;
/** What the front costs by itself, of one thread, warm: brick house of the twenty, charge inside, 3 m off, 15 off and on its roof, 19 and 450 kg. With -Dshells=true the shells. */
final class Price {
    public static void main(String[] a) {
        // far: one house by metres to the charge, 450 kg
        if (a.length > 0) { Ruin.Scene s = Ruin.scenes(List.of("brick"), 2, 3).get(0); for (int far : new int[]{15, 30, 50, 70, 90, 120}) { long z = 0; for (int q = 0; q < 4; q++) { if (q == 2) z = System.nanoTime(); new Blown(s.t(), Blown.stand(s.t(), s.at()), new int[]{12 + far, 20, 4}, 450, 0, false); } System.out.printf(Locale.ROOT, "%d m: %.0f ms%n", far, (System.nanoTime() - z) / 2e6); } return; }
        for (int warm = 0; warm < 2; warm++) for (Ruin.Scene s : Ruin.scenes(List.of("brick"), 2, 3)) if (s.land().equals("plain") || s.land().equals("cliff edge")) for (int k = 0; k < 2; k++) {
            int[] c = k == 0 ? s.c() : new int[]{s.c()[0] + 20, s.c()[1] + 6, s.c()[2]};
            for (double kg : new double[]{19, 450}) {
                long z = 0;
                for (int q = 0; q < 6; q++) { if (q == 1) z = System.nanoTime(); new Blown(s.t(), Blown.stand(s.t(), s.at()), c, kg, 0, false); }
                if (warm == 1) System.out.printf(Locale.ROOT, "%s %s %3.0f kg: %.1f ms%n", s.name(), k == 0 ? "            " : "20 off, 6 up", kg, (System.nanoTime() - z) / 5e6);
            }
        }
    }
}
