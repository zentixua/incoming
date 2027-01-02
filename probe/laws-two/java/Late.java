package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** What still presses late in an event of a village. Args: seed, events. */
final class Late {
    public static void main(String[] a) {
        Hundred.Place p = Hundred.village(60, 100, 24, Integer.parseInt(a[0]));
        Village v = new Village(p.town(), p.blocks(), p.charges(), Village.LINK, 1); v.comes(0);
        v.many.stream().limit(Integer.parseInt(a[1])).toList().parallelStream().forEach(m -> {
            StringBuilder b = new StringBuilder(m.s.n + " blocks, " + Arrays.stream(m.of).map(c -> c.kg() + "@" + c.y()).toList() + "\n");
            double[] next = {.1}; int[] was = {0};
            m.seen = h -> { if (m.now < next[0]) return; next[0] += next[0] < .5 ? .1 : .3;
                int top = 0; double t = 0; int n = 0; for (int o = 0; o < m.press.length; o++) if (!m.out(o / 6) && Math.abs(m.press[o]) > t) { t = Math.abs(m.press[o]); top = o; }
                int g = 0, w = 0; for (int i = 0; i < m.s.n; i++) { if (m.out(i)) g++; else if (m.gives[i]) w++; } for (int o = 0; o < m.press.length; o++) if (!m.out(o / 6) && Math.abs(m.press[o]) > 300) n++;
                b.append(String.format(Locale.ROOT, "  %.1f s: gone %d (+%d), giving %d, most %.0f Pa at %d %d %d face %d (%s), %d faces over 300%n", m.now, g, g - was[0], w, m.press[top], m.s.x[top / 6], m.s.y[top / 6], m.s.z[top / 6], top % 6, m.s.stuff[top / 6].mass(), n)); was[0] = g; };
            m.work(); b.append("  over at " + m.end + "\n"); synchronized (v) { System.out.print(b); }
        });
    }
}
