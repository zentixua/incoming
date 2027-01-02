package ua.zentix.destruction.law;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;
/** The mark's line for workers, by the new form: every scene at two charges by 1, 2, 4 and 8 workers, in another order each time; and worked a little at a time among the others. Args: seed. */
final class Workers {
    public static void main(String[] a) throws Exception {
        List<Mark.Scene> sc = Mark.scenes(Long.decode("0x" + a[0]));
        List<Set<Long>> first = null;
        for (int w : new int[]{1, 2, 4, 8, -3}) {
            List<Integer> order = new ArrayList<>(IntStream.range(0, 2 * sc.size()).boxed().toList());
            Collections.shuffle(order, new Random(w));
            List<Set<Long>> got = new ArrayList<>(Collections.nCopies(order.size(), null));
            Rooms.Bare.forget();
            if (w > 0) try (ExecutorService e = Executors.newFixedThreadPool(w)) { for (int i : order) e.submit(() -> { Mark.Scene s = sc.get(i / 2); got.set(i, Mark.keys(RoomsDoor.lost(s.town(), s.at(), null, s.charge(), i % 2 == 0 ? 2.3 : 9.7, 0, 1))); }); }
            else {
                // three workers, each carrying on whatever lies next by a hundredth of a second of play
                BlockingQueue<Object[]> q = new LinkedBlockingQueue<>();
                for (int i : order) { Mark.Scene s = sc.get(i / 2); q.add(new Object[]{i, Rooms.begin(s.town(), s.at(), s.charge()[0], s.charge()[1], s.charge()[2], i % 2 == 0 ? 2.3 : 9.7)}); }
                CountDownLatch left = new CountDownLatch(order.size());
                for (int k = 0; k < -w; k++) { Thread t = new Thread(() -> { try { while (true) { Object[] o = q.take(); Rooms r = (Rooms) o[1]; if (r.on(r.now() + .01)) { got.set((int) o[0], r.answer().stream().map(g -> Town.key(g.x(), g.y(), g.z())).collect(Collectors.toSet())); left.countDown(); } else q.add(o); } } catch (InterruptedException e) { } }); t.setDaemon(true); t.start(); }
                left.await();
            }
            if (first == null) first = got;
            int off = 0;
            for (int i = 0; i < got.size(); i++) if (!got.get(i).equals(first.get(i))) off++;
            System.out.println((w > 0 ? w + " workers" : -w + " workers, a little of each in turn") + ": " + off + " of " + got.size() + " other than with one");
        }
    }
}
