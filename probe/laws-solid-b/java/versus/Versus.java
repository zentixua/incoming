package ua.zentix.destruction.law;

import java.util.Locale;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Supplier;
import solidb.Doors;

/** The same losses given to this law and to today's Frame, as Fall.after runs it: blocks that fall, and the time with the code warm. */
public final class Versus {
    public static void main(String[] a) {
        System.out.println("building                                  blocks | fell here  found ms  fall ms | Frame fell     ms | in both");
        for (Doors.Row r : Doors.rows()) {
            if (a.length > 0 && !java.util.regex.Pattern.compile(a[0]).matcher(r.name()).find()) continue;
            Doors.Done d = null;
            double found = 1e9, fall = 1e9, old = 1e9;
            TreeSet<String> theirs = null;
            for (int k = 0; k < r.times(); k++) {
                d = r.run().get();
                found = Math.min(found, d.found());
                fall = Math.min(fall, d.fall());
                Town t = new Town();
                t.ground = Stuffs.FIRM;
                d.blocks().forEach((p, m) -> t.set(p[0], p[1], p[2], Stuff.of(m, 1)));
                Removals q = new Removals();
                for (int[] p : d.taken()) q.add(p[0], p[1], p[2], 0, 0, 0, false, false);
                long at = System.nanoTime();
                Fall f = Fall.after(t, q, 48);
                old = Math.min(old, (System.nanoTime() - at) / 1e6);
                theirs = new TreeSet<>();
                for (int[] p : f.fell) theirs.add(p[0] + " " + p[1] + " " + p[2]);
            }
            TreeSet<String> both = new TreeSet<>(theirs);
            both.retainAll(d.fell());
            System.out.println(String.format(Locale.ROOT, "%-42s %5d | %9d %9.0f %8.0f | %10d %6.0f | %7d", r.name(), d.blocks().size(), d.fell().size(), found, fall, theirs.size(), old, both.size()));
        }
    }
}
