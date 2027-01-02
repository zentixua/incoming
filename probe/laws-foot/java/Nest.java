package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** Whether more push takes less, and by whom: what a smaller charge took and a greater leaves, of the walls the push itself broke and of all that is lost. ./run.sh Nest seed scene kg-from kg-to how many [map]: the stages beside each other; map: what stands at each height, by charge. */
final class Nest {
    public static void main(String[] a) {
        Mark.Scene q = Mark.scenes(Long.decode("0x" + a[0])).get(Integer.parseInt(a[1]));
        double lo = Double.parseDouble(a[2]), hi = Double.parseDouble(a[3]);
        int n = Integer.parseInt(a[4]);
        record One(double kg, BitSet broken, BitSet lost, Stand s, long fx, long fz) {}
        List<One> l = IntStream.range(0, n).parallel().mapToObj(k -> {
            double kg = lo * Math.pow(hi / lo, k / Math.max(1, n - 1.));
            Stand s = Blown.stand(q.town(), q.at());
            Blown b = new Blown(q.town(), s, q.charge(), kg, 1);
            BitSet out = new BitSet(), lost = new BitSet();
            for (int i = 0; i < s.n; i++) if (b.broken[i]) out.set(i);
            s.blow(b.broken, b.px, b.pz);
            for (int i = 0; i < s.n; i++) if (!s.here[i]) lost.set(i);
            return new One(kg, out, lost, s, Arrays.stream(b.px.blow).map(Math::abs).sum(), Arrays.stream(b.pz.blow).map(Math::abs).sum());
        }).toList();
        One was = null;
        for (One o : l) {
            BitSet b = new BitSet(), c = new BitSet();
            if (was != null) { b.or(was.broken); b.andNot(o.broken); c.or(was.lost); c.andNot(o.lost); }
            System.out.printf(Locale.ROOT, "%.2f kg: broken %d (%d of the smaller's not), lost %d (%d not); N s handed on, sides added up: x %d z %d%n", o.kg, o.broken.cardinality(), b.cardinality(), o.lost.cardinality(), c.cardinality(), o.fx, o.fz);
            was = o;
        }
        if (a.length > 5) for (One o : l) {
            Stand s = o.s;
            System.out.printf(Locale.ROOT, "%n%.2f kg, by height: # stands, x broken by the push, . fell%n", o.kg);
            for (int z = 0; z < s.d - 2; z++) {
                StringBuilder r = new StringBuilder();
                for (int y = 0; y < Math.min(s.h - 2, 8); y++) { for (int x = 0; x < s.w - 2; x++) { int i = s.grid[x + 1 + s.w * (z + 1) + s.dy * (y + 1)]; r.append(i < 0 ? ' ' : s.here[i] ? '#' : o.broken.get(i) ? 'x' : '.'); } r.append(" | "); }
                System.out.println(r);
            }
        }
    }
}
