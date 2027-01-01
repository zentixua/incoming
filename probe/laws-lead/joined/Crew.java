package ua.zentix.destruction.law;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;
/** The mark's line for workers: every scene at two charges by 1, 2, 4 and 8 workers, in another order each time. Args: seed. */
final class Crew {
    public static void main(String[] a) throws Exception {
        Mark.law = Joined::lost;
        List<Mark.Scene> sc = Mark.scenes(Long.decode("0x" + a[0]));
        List<Set<Long>> first = null;
        for (int w : new int[]{1, 2, 4, 8}) {
            List<Integer> order = new ArrayList<>(IntStream.range(0, 2 * sc.size()).boxed().toList());
            Collections.shuffle(order, new Random(w));
            List<Set<Long>> got = new ArrayList<>(Collections.nCopies(order.size(), null));
            try (ExecutorService e = Executors.newFixedThreadPool(w)) { for (int i : order) e.submit(() -> got.set(i, Mark.run(sc.get(i / 2), null, sc.get(i / 2).charge(), i % 2 == 0 ? 2.3 : 9.7, 0, 1))); }
            if (first == null) first = got;
            int off = 0; for (int i = 0; i < got.size(); i++) if (!got.get(i).equals(first.get(i))) off++;
            System.out.println(w + " workers: " + off + " of " + got.size() + " other than with one");
        }
    }
}
