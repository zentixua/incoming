import java.util.*;

/** Two charges of 5 kg so far apart: what a place feels beside one of 10 kg and beside one of 5, by the gas equations at .25 m on open ground. Peak kPa and push Pa s. */
public final class Two {
    public static void main(String[] a) {
        double[] off = {8, 14};
        for (double apart : new double[]{0, 2, 4, 8, -1}) {
            Euler e = new Euler(World.OPEN, .5, -10, -1, -10, 18, 12, 10);
            double kg = apart == -1 ? 5 : 10, heat = Parts.DETONATION;
            if (apart <= 0) e.give(0, .5, 0, 1.1, kg * heat, kg, kg);
            else { e.give(0, .5, 0, 1.1, 5 * heat, 5, 5); e.give(-apart, .5, 0, 1.1, 5 * heat, 5, 5); }
            double[] top = new double[2], push = new double[2];
            while (e.time < .06) { double dt = e.longest(.45); e.step(dt); for (int i = 0; i < 2; i++) { double p = e.p(e.at((int) ((off[i] + 10) / .5), 4, 20)) - Flow.P0; top[i] = Math.max(top[i], p); if (p > 0) push[i] += p * dt; } }
            System.out.printf(Locale.ROOT, "%-34s at 8 m %5.1f kPa %4.0f Pa s   at 14 m %5.1f kPa %4.0f Pa s%n", apart == -1 ? "one of 5" : apart == 0 ? "one of 10" : "two of 5, the other " + (int) apart + " m behind", top[0] / 1000, push[0], top[1] / 1000, push[1]);
        }
        System.out.printf(Locale.ROOT, "by the curve: 10 kg at 8 m %.0f Pa s, 5 kg at 8 m %.0f and at 16 m %.0f, lasts %.1f ms; sound goes 8 m in 23 ms%n", Parts.impulse(8, 18), Parts.impulse(8, 9), Parts.impulse(16, 9), 2000 * Parts.impulse(8, 9) / Parts.peak(8, 9));
    }
}
