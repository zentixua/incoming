package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** Villages by their number: what is lost and when, to the last bit; to be laid beside the same of another build. Args: how many. At once, over a second, and one that stands on soil with a cellar of air under it. */
final class AsWas {
    public static void main(String[] a) {
        int n = Integer.parseInt(a[0]);
        String[] said = new String[n];
        IntStream.range(0, n).parallel().forEach(q -> {
            Random r = new Random(q);
            Hundred.Place p = Hundred.village(4 + q % 3 * 3, 9 + q % 5 * 3, 18 + 2 * (q % 3), 31 + q);
            List<Many.Charge> c = q % 2 == 0 ? p.charges() : p.charges().stream().map(k -> new Many.Charge(k.x(), k.y(), k.z(), k.kg(), r.nextInt(8) * .15)).toList();
            List<Blown.Gone> g = new ArrayList<>(Village.burst(p.town(), p.blocks(), c, Village.LINK, 1));
            g.sort(Comparator.comparingInt(Blown.Gone::x).thenComparingInt(Blown.Gone::y).thenComparingInt(Blown.Gone::z));
            long h = 7;
            for (Blown.Gone o : g) h = h * 1000003 + Objects.hash(o.x(), o.y(), o.z(), Double.doubleToLongBits(o.when()), o.fell());
            said[q] = q + " " + g.size() + " " + Long.toHexString(h);
        });
        for (String s : said) System.out.println(s);
    }
}
