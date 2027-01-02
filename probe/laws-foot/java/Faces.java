package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** The push each side of a house gets, worked as gas and as the wave alone: nothing of it breaks (its walls are of what never does; its panes too), so only the air is compared. Faces <kg> <m off> ...: mean over the outer faces of a side, peak Pa and push Pa s (pressed only, and with what sucks). */
final class Faces {
    public static void main(String[] a) {
        double kg = Double.parseDouble(a[0]);
        for (int q = 1; q < a.length; q++) {
            int off = Integer.parseInt(a[q]);
            for (int how = 0; how < 2; how++) {
                int W = Integer.getInteger("wide", 12), H = Integer.getInteger("high", 7);
                Town t = new Town().box(6 - W / 2, 0, 0, 6 + W / 2, H, 8, Stuffs.FIRM);
                if (Boolean.getBoolean("hollow")) t.box(1, 0, 1, 11, 6, 7, Stuff.AIR).box(5, 0, 0, 6, 1, 0, Stuff.AIR);
                List<int[]> at = Trial.blocks(t);
                Stand s = Blown.stand(t, at);
                double[] push = new double[6 * s.n], all = new double[6 * s.n], peak = new double[6 * s.n], till = new double[6 * s.n];
                Blown.TAP.set((now, h, o, p, gas) -> { if (p > 0) push[o] += p * h; all[o] += p * h; peak[o] = Math.max(peak[o], p); if (p > 300) till[o] = now; });
                int[] c = {6, 0, -off};
                Blown b = how == 0 ? new Blown(t, s, c, kg, 1, false) : Blown.wave(t, s, c, kg, 1);
                b.on(Double.MAX_VALUE);
                Blown.TAP.remove();
                StringBuilder l = new StringBuilder(String.format(Locale.ROOT, "%s %.0f kg, %d m:", how == 0 ? "gas " : "wave", kg, off));
                String[] side = {"near", "flank", "far", "roof"};
                for (int k = 0; k < 4; k++) {
                    int w = k;
                    int[] of = IntStream.range(0, 6 * s.n).filter(o -> { int i = o / 6, f = o % 6; return w == 0 ? f == 5 && s.z[i] == 0 && (W == 12 || Math.abs(s.x[i] - 6) < 4 && s.y[i] < 5) : w == 1 ? f == 0 && s.x[i] == 6 + W / 2 : w == 2 ? f == 4 && s.z[i] == 8 : f == 2 && s.y[i] == H; }).toArray();
                    l.append(String.format(Locale.ROOT, "  %s %6.0f Pa %5.0f %5.0f Pa s till %.3f", side[k], Arrays.stream(of).mapToDouble(o -> peak[o]).average().orElse(0), Arrays.stream(of).mapToDouble(o -> push[o]).average().orElse(0), Arrays.stream(of).mapToDouble(o -> all[o]).average().orElse(0), Arrays.stream(of).mapToDouble(o -> till[o]).average().orElse(0)));
                }
                System.out.println(l);
            }
            var w = front.OneFront.Wave.tnt(kg);
            System.out.printf(Locale.ROOT, "open %.0f kg, %d m: %.0f Pa, %.0f Pa s%n", kg, off, w.peak(off), w.impulse(off));
        }
    }
}
