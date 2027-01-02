import java.util.*;

/** The judge (../laws-one/air/Euler: the full equations of a gas, shocks caught) in narrow ways: what the rule of OneFront is held against where nobody has published a number. java Judge <scene> <cells a block>. */
public final class Judge {
    interface Scene { boolean solid(int x, int y, int z); }
    public static void main(String[] a) {
        Locale.setDefault(Locale.ROOT);
        int fine = Integer.parseInt(a[1]);
        Scenes.Case c = Scenes.of(a[0]);
        int[] b = c.box();
        Euler e = new Euler((x, y, z) -> c.solid().at(x, y, z), 1. / fine, b[0], b[1], b[2], b[3], b[4], b[5]);
        e.give(c.at()[0], c.at()[1], c.at()[2], Math.max(.4, .13 * Math.cbrt(c.kg())), c.kg() * 4.6e6, c.kg(), 0);
        int n = c.gauges().length;
        double[] top = new double[n], when = new double[n], push = new double[n];
        boolean[] over = new boolean[n];
        while (e.time < c.most()) {
            double h = e.longest(.45);
            e.step(h);
            for (int i = 0; i < n; i++) {
                double[] g = c.gauges()[i];
                double p = e.p(e.at((int) ((g[0] - b[0]) * fine), (int) ((g[1] - b[1]) * fine), (int) ((g[2] - b[2]) * fine))) - Flow.P0;
                if (when[i] == 0 && p > 3000) when[i] = e.time;
                if (when[i] > 0 && p < .01 * top[i]) over[i] = true;
                top[i] = Math.max(top[i], p);
                if (!over[i]) push[i] += Math.max(0, p) * h;
            }
        }
        for (int i = 0; i < n; i++) System.out.printf("%s %d %d %.1f %.1f %.3f%n", a[0], fine, i, top[i] / 1e3, push[i], when[i] * 1e3);
    }
}
