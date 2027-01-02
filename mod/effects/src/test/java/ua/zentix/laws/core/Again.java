package ua.zentix.laws.core;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.run.Collapse;
import ua.zentix.destruction.run.Physics;
import ua.zentix.laws.plain.PlainFacts;

/** The flight alone, of what a run of {@link Fell} with -Dkeep=folder let loose: seconds for a fall. What it strikes breaks nothing here. Args: folder, scene, seed, how often to tell, ticks. */
final class Again {
    public static void main(String[] a) throws IOException {
        // the first is cold, as no server is that has run for a while
        for (int k = Integer.getInteger("times", 1); k > 0; k--) once(a);
    }

    private static void once(String[] a) throws IOException {
        if (!Physics.load(Path.of(System.getProperty("jolt")))) throw new IllegalStateException(Physics.why());
        Scene s = Fell.scene(a[1], Long.parseLong(a[2]));
        Map<Integer, Map<Boolean, List<int[]>>> at = new HashMap<>();
        PlainFacts facts = new PlainFacts();
        Cells stood = (x, y, z) -> y < 0 ? facts.stuff(PlainFacts.SOIL) : facts.stuff((int) (s.blocks.getOrDefault(At.of(x, y, z), 0L) & 0xFFFF));
        Collapse run = new Collapse(stood, 24, 0, 24, 48, 3000, Long.parseLong(a[2]));
        run.falls = false;
        run.guests = true;
        List<String[]> all = Files.readAllLines(Path.of(a[0], a[1] + "-" + a[2])).stream().map(l -> l.split(" ")).toList();
        int next = 0, every = Integer.parseInt(a[3]);
        long most = 0, sum = 0;
        for (int t = 1; t < Integer.parseInt(a[4]) && (next < all.size() || !run.pieces.isEmpty()); t++) {
            run.taken();
            IntArrayList falls = new IntArrayList();
            for (; next < all.size() && Integer.parseInt(all.get(next)[0]) <= t; next++) {
                String[] l = all.get(next);
                int n = run.guest(Integer.parseInt(l[1]), Integer.parseInt(l[2]), Integer.parseInt(l[3]), facts.stuff(Integer.parseInt(l[4])));
                float x = Float.parseFloat(l[5]), y = Float.parseFloat(l[6]), z = Float.parseFloat(l[7]);
                if (x != 0 || y != 0 || z != 0) run.fly(n, x, y, z); else falls.add(n);
            }
            if (!falls.isEmpty()) run.falls(falls.toIntArray());
            long ns = System.nanoTime();
            for (int i = 0; i < 3; i++) run.step();
            ns = System.nanoTime() - ns;
            sum += ns;
            most = Math.max(most, ns);
            if (every > 0 && t % every == 0) System.out.printf(Locale.ROOT, "%4d pieces %d %s%s, bits %d, %.0f ms%n", t, run.pieces.size(), Flown.sizes(run), Flown.great(run), run.crumbs.size(), ns / 1e6);
            if (run.pieces.isEmpty() && next == all.size()) System.out.printf(Locale.ROOT, "over at %d, longest tick %.0f ms, all %.2f s%n", t, most / 1e6, sum / 1e9);
        }
        run.free();
    }
}
