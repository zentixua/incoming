package ua.zentix.destruction.law;
import java.util.*;
/** What each question takes, charge by charge, at one place: building, x y z. */
final class Why {
    public static void main(String[] a) {
        Town t = Charges.OF.get(a[0]);
        int[][] at = Run.blocks(t);
        int x = Integer.parseInt(a[1]), y = Integer.parseInt(a[2]), z = Integer.parseInt(a[3]);
        boolean[] was = null;
        for (int k = 0; k < 32; k++) {
            double kg = Math.pow(1.1, k);
            Stand s = new Stand(t, at[0], at[1], at[2]);
            Blast b = new Blast(s, t, kg, x, y, z);
            int broke = 0;
            for (boolean q : b.broken) if (q) broke++;
            boolean[] before = was;
            was = b.broken;
            s.blow(b.broken, b.px, b.pz);
            System.out.printf(Locale.ROOT, "%.2f kg: broke %d, lost %d, by the foot %d%s%n", kg, broke, s.lost(), s.byFoot, back(before, b.broken));
        }
    }

    private static String back(boolean[] was, boolean[] is) {
        int c = 0;
        for (int i = 0; was != null && i < is.length; i++) if (was[i] && !is[i]) c++;
        return c == 0 ? "" : "; plates less than before: " + c;
    }
}
