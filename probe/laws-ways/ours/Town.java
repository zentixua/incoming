package front;

import java.nio.file.*;
import java.util.*;

import ua.zentix.base.api.Material;
import ua.zentix.base.api.Shock;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Stuff;

/**
 * The front in a town of rigid houses 12 x 12 x 12 with streets of 6 beside the gas equations of probe/build-city (street/street.cpp), by that trial's own measure: how much of the
 * open wave's peak and push is left at each place. Before a wall the front is thrown back by the angle it comes at along its way. Town <its street-tnt.txt>.
 */
public final class Town {
    static boolean house(int x, int z) { int p = Math.abs(x) % 18, q = Math.abs(z) % 18; return p >= 3 && p < 15 && q >= 3 && q < 15; }

    public static void main(String[] a) throws Throwable {
        Locale.setDefault(Locale.ROOT);
        Stuff firm = Stuff.of(Material.FIRM, 1);
        OneFront.Wave w = OneFront.Wave.tnt(1800);
        OneFront f = new OneFront(new OneFront.Land() {
            public Stuff at(int x, int y, int z) { return y < 0 || y < 12 && house(x, z) ? firm : Stuff.AIR; }
            public int top(int x, int z) { return house(x, z) ? 11 : -1; }
            public int low() { return -1; }
            public int high() { return 11; }
        }, 0, 0, 0, w, 90);
        long began = System.nanoTime();
        f.field((x, y, z, r) -> {});
        System.err.printf("the front: %.0f ms, cold%n", (System.nanoTime() - began) / 1e6);
        var open0 = Break.class.getDeclaredMethod("onFace", double.class, double.class);
        open0.setAccessible(true);
        var face = java.lang.invoke.MethodHandles.lookup().unreflect(open0);
        System.out.println("   x    y    z  | peak left: gas equations, front, ratio | push left: gas equations, front, ratio");
        int n = 0, in = 0, inI = 0;
        double sumP = 0, sumI = 0;
        for (String l : Files.readAllLines(Path.of(a[0]))) {
            if (!l.matches("\\s*[0-9.]+\\s+[0-9.]+\\s+[0-9.]+ \\|.*")) continue;
            String[] s = l.trim().split("[| ]+");
            double gx = Double.parseDouble(s[0]), gz = Double.parseDouble(s[2]), pe = Double.parseDouble(s[3]), ie = Double.parseDouble(s[6]);
            int x = (int) Math.round(gx), y = (int) Double.parseDouble(s[1]), z = (int) Math.round(gz - .5);
            double r = Math.hypot(x, z), p = f.share(x, y, z, false), i = f.share(x, y, z, true);
            // before a wall the wave is thrown back, as that trial counts it
            boolean before = false;
            for (int q = 1; q < 4; q++) before |= house(x + q, z);
            if (before) {
                double open = w.peak(r), all = w.impulse(r), pk = p * open, im = i * all, on = (double) face.invokeExact(pk, f.seconds(x, y, z) < 0 ? x / r : f.onto(x, y, z, 1, 0, 0));
                p = on / open;
                i = (im + (on - pk) * Math.min(2 * im / pk, 18 / Shock.front(pk)) / 2) / all;
            }
            n++;
            if (p / pe < 1.5 && pe / p < 1.5) in++;
            if (i / ie < 1.5 && ie / i < 1.5) inI++;
            sumP += Math.log(p / pe); sumI += Math.log(i / ie);
            System.out.printf("%5.1f %4d %5.1f | %.2f %.2f %.2f | %.2f %.2f %.2f%s%n", gx, y, gz, pe, p, p / pe, ie, i, i / ie, before ? "  before a wall" : "");
        }
        System.out.printf("within 1.5 times: peak %d, push %d of %d; in the mean %.2f of the peak, %.2f of the push%n", in, inI, n, Math.exp(sumP / n), Math.exp(sumI / n));
    }
}
