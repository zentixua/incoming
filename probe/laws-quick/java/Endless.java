package ua.zentix.destruction.law;
import java.util.*;
import java.util.concurrent.*;
/** Drawn buildings that are never done being found ({@link Stand}'s proof does not end), each made as small as it gets. Args: how many to draw. */
final class Endless {
    static final ExecutorService E = Executors.newCachedThreadPool(r -> { Thread t = new Thread(r); t.setDaemon(true); return t; });
    static boolean ends(Map<Long, int[]> of, Town from) {
        Town t = new Town();
        for (int[] p : of.values()) t.set(p[0], p[1], p[2], from.at(p[0], p[1], p[2]));
        Future<?> f = E.submit(() -> Blown.stand(t, Trial.blocks(t)));
        try { f.get(700, TimeUnit.MILLISECONDS); return true; } catch (TimeoutException x) { f.cancel(true); return false; } catch (Exception x) { throw new IllegalStateException(x); }
    }
    public static void main(String[] a) {
        List<Stuff> all = AsBefore.stuffs();
        for (int k = 0, found = 0; k < Integer.parseInt(a[0]) && found < 2; k++) {
            Town t = AsBefore.drawn(new Random(k), all);
            Map<Long, int[]> of = new LinkedHashMap<>();
            for (int[] p : Trial.blocks(t)) of.put(Town.key(p[0], p[1], p[2]), p);
            if (ends(of, t)) continue;
            found++;
            long z = System.nanoTime();
            for (int cut = of.size() / 2; cut > 0 && System.nanoTime() - z < 20e9; cut = cut == 1 ? 0 : cut / 2) { List<Long> l = new ArrayList<>(of.keySet()); for (int i = 0; i < l.size(); i += cut) { Map<Long, int[]> less = new LinkedHashMap<>(of); for (int j = i; j < Math.min(l.size(), i + cut); j++) less.remove(l.get(j)); if (!less.isEmpty() && !ends(less, t)) of = less; } }
            System.out.println("case " + k + ", " + of.size() + " blocks:");
            of.values().stream().limit(12).forEach(p -> System.out.println("   " + Arrays.toString(p) + " " + t.at(p[0], p[1], p[2])));
        }
        System.exit(0);
    }
}
