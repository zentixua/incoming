package ua.zentix.destruction.law;

import swift.Sweep;

import java.nio.file.*;
import java.util.*;

/** The front among rigid houses beside street/street.cpp: how much of the open wave's peak and push is left at each gauge. {@code Street <tnt|long> <with houses> <without>}: two outputs of it. */
final class Street {
    public static void main(String[] a) throws Exception {
        boolean far = a[0].equals("long");
        City c = new City(128);
        for (int x = -100; x < 127; x++) for (int z = -100; z < 127; z++) {
            int p = far ? x - 27 : Math.abs(x), q = far ? Math.floorMod(z + 9, 18) : Math.abs(z) % 18;
            boolean in = far ? p >= 0 && p < 48 && p % 18 < 12 && q >= 3 && q < 15 : p % 18 >= 3 && p % 18 < 15 && q >= 3 && q < 15;
            if (in) for (int y = 0; y < 12; y++) c.set(x, y, z, Stuffs.FIRM);
        }
        int away = far ? (int) Math.round(Nuke.range(5, 0, 15)) : 0;
        Sweep.Wave w = far ? new Nuke(15, 0) : Sweep.Wave.tnt(1800);
        City.Front f = new City.Front(c, -away, far ? 1 : 0, 0, w, away + 150);
        f.sweep.field(f::note);
        List<String> with = Files.readAllLines(Path.of(a[1])), none = Files.readAllLines(Path.of(a[2]));
        System.out.println("   x   y   z | peak left: gas equations, front, ratio | push left: gas equations, front, ratio");
        int in = 0, n = 0, inI = 0;
        double sumP = 0, sumI = 0;
        for (int k = 0; k < with.size(); k++) {
            double[] v = Arrays.stream(with.get(k).split(" ")).mapToDouble(Double::parseDouble).toArray(), o = Arrays.stream(none.get(k).split(" ")).mapToDouble(Double::parseDouble).toArray();
            int x = (int) Math.round(v[0] - (far ? .5 : 0)), y = (int) v[1], z = (int) Math.round(v[2] - .5);
            Sweep.Box b = f.sweep.box(x - 2, z - 2, x + 2, z + 2, (i, j, l, d) -> {});
            double p = b == null ? f.sweep.share(x, y, z, false) : b.share(x, y, z, false), i = b == null ? f.sweep.share(x, y, z, true) : b.share(x, y, z, true), pe = v[3] / o[3], ie = v[4] / o[4];
            n++;
            if (p / pe < 1.5 && pe / p < 1.5) in++;
            if (i / ie < 1.5 && ie / i < 1.5) inI++;
            sumP += Math.log(p / pe); sumI += Math.log(i / ie);
            System.out.printf(Locale.ROOT, "%5.1f %4.1f %4.1f | %.2f %.2f %.2f | %.2f %.2f %.2f%n", v[0], v[1], v[2], pe, p, p / pe, ie, i, i / ie);
        }
        System.out.printf(Locale.ROOT, "within 1.5 times: peak %d, push %d of %d; in the mean the front has %.2f of the peak, %.2f of the push%n", in, inI, n, Math.exp(sumP / n), Math.exp(sumI / n));
    }
}
