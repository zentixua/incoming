package ua.zentix.destruction.law;

import front.OneFront;

import java.util.*;

/**
 * Could the shells by true distance be worked only between charge and house? A house 9 x 6 x 9 on a plain behind a wall, a brow or nothing, D m from the charge; the shells in all the ball, and only where a cell lies no farther than L aside of the way from
 * charge to house: what the share at the house's faces is then, against the whole. Cone <kg> <m> ...
 */
final class Cone {
    public static void main(String[] a) {
        Locale.setDefault(Locale.ROOT);
        double kg = Double.parseDouble(a[0]);
        for (int q = 1; q < a.length; q++) for (String kind : new String[]{"wall", "cliff"}) {
            int far = Integer.parseInt(a[q]), reach = far + 12, drop = kind.equals("cliff") ? 12 : 0;
            OneFront.Wave w = OneFront.Wave.tnt(kg);
            // a wall 24 long and 5 high, 6 before the house; or the charge on top of a cliff that ends there
            Shells.Solid s = (x, y, z) -> y < (drop > 0 && x <= far - 6 ? 0 : -drop) || drop == 0 && x == far - 6 && Math.abs(z) <= 12 && y < 5 || x >= far && x < far + 9 && Math.abs(z) <= 4 && y < 6 - drop;
            double p = w.peak(far), i = w.impulse(far), len = 2 * i / p * 340;
            System.out.printf("%.0f kg, %d m, %s: the wave is %.0f m long, a shade of its push spreads %.0f m, of its peak %.0f%n", kg, far, kind, len, Math.sqrt(2 * 3 * len * far / 3), Math.sqrt(2 * len * far / 3));
            double[][] whole = null;
            for (int aside : new int[]{9999, 96, 64, 48, 32, 24, 16, 10}) {
                if (aside < 9999 && aside > far) continue;
                Shells.ASIDE = aside; Shells.TO = far;
                long z0 = 0; Shells h = null;
                for (int k = 0; k < 2; k++) { z0 = System.nanoTime(); h = new Shells(s, w, reach, -drop - 1, 12); }
                double ms = (System.nanoTime() - z0) / 1e6;
                List<double[]> v = new ArrayList<>();
                for (int z = -4; z <= 4; z += 2) for (int y = 0; y < 6; y += 2) v.add(new double[]{h.share(far - 1, y - drop, z, false), h.share(far - 1, y - drop, z, true)});
                double[][] now = v.toArray(double[][]::new);
                if (whole == null) whole = now;
                double peak = 0, push = 0;
                for (int k = 0; k < now.length; k++) { peak = Math.max(peak, Math.abs(Math.log(now[k][0] / whole[k][0]))); push = Math.max(push, Math.abs(Math.log(now[k][1] / whole[k][1]))); }
                System.out.printf("   %s aside: %6.0f ms, %9d cells traded, out at the house by up to %.2f times in peak, %.2f in push%n", aside == 9999 ? "all" : String.format("%3d", aside), ms, h.cells, Math.exp(peak), Math.exp(push));
            }
            OneFront f = null; long z0 = 0;
            for (int k = 0; k < 3; k++) { z0 = System.nanoTime(); Stuff rock = Stuff.of(ua.zentix.base.api.Material.FIRM, 1);
                f = new OneFront(new OneFront.Land() { public Stuff at(int x, int y, int z) { return s.at(x, y, z) ? rock : Stuff.AIR; } public int top(int x, int z) { int y = 12; while (!s.at(x, y, z)) y--; return y; } public int low() { return -drop - 1; } public int high() { return 6; } }, 0, 0, 0, w, reach);
                f.field((x, y, z, r) -> {}); }
            double pk = 0, ph = 0; int n = 0;
            for (int z = -4; z <= 4; z += 2) for (int y = 0; y < 6; y += 2, n++) { pk = Math.max(pk, Math.abs(Math.log(f.share(far - 1, y - drop, z, false) / whole[n][0]))); ph = Math.max(ph, Math.abs(Math.log(f.share(far - 1, y - drop, z, true) / whole[n][1]))); }
            System.out.printf("   today's front: %.0f ms, differs from the shells by up to %.2f and %.2f times%n", (System.nanoTime() - z0) / 1e6, Math.exp(pk), Math.exp(ph));
        }
    }
}
