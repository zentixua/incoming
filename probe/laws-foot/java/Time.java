package ua.zentix.destruction.law;

import java.util.*;

/** ms of one thread for a house blown: its rest state found, the blow with what falls after it. ./run.sh Time; the least of nine after warming up, for what else runs only adds. */
final class Time {
    public static void main(String[] a) {
        double all = 0;
        for (Mark.Scene q : Mark.scenes(0xd103dbdL)) for (double kg : new double[]{2, 19}) {
            double found = 1e9, blown = 1e9;
            Stand one = Blown.stand(q.town(), q.at());
            Blown b = new Blown(q.town(), one, q.charge(), kg, 1);
            for (int k = 0; k < 40; k++) {
                long t0 = System.nanoTime();
                Stand s = Blown.stand(q.town(), q.at());
                long t1 = System.nanoTime();
                s.blow(b.broken, b.px, b.pz);
                found = Math.min(found, (t1 - t0) / 1e6); blown = Math.min(blown, (System.nanoTime() - t1) / 1e6);
            }
            all += found + blown;
            System.out.printf(Locale.ROOT, "%-46s %4.0f kg: found %.2f ms, blown %.2f%n", q.name(), kg, found, blown);
        }
        System.out.printf(Locale.ROOT, "all %.1f ms%n", all);
    }
}
