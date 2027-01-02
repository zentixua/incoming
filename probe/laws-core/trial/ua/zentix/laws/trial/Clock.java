package ua.zentix.laws.trial;

import ua.zentix.laws.core.*;
import ua.zentix.laws.here.*;

import java.util.*;

/** By a real clock: ticks of 143 and of 50 ms, three workers, and laws slower than the clock: every charge takes {@code slow} ms more, so that the events are seconds late. Args: scene, slow, ticks the disk and guards may take. */
final class Clock {
    public static void main(String[] a) throws Exception {
        Scene s = Scene.of(Integer.parseInt(a[0]), 0, 0);
        int slow = Integer.parseInt(a[1]);
        int late = Integer.parseInt(a[2]);
        Runs.End want = Runs.end(Runs.settle(s));
        for (int tick : new int[]{50, 143}) {
            long[] most = {0};
            Engine[] e = {null};
            Laws l = new Watched(q -> { for (Laws.Mail m : q.mail) if (Here.what(m).equals("Burst")) try { Thread.sleep(slow); } catch (InterruptedException x) { Thread.currentThread().interrupt(); } synchronized (most) { most[0] = Math.max(most[0], e[0].world() - q.tick); } }, q -> { });
            e[0] = new Engine(l);
            Game g = new Game(s, new Game.Ways(tick, late, late, .02, .02, 400, false), l, e[0], new Drive());
            Runs.threads(g, 3, tick * 1000L);
            Runs.End r = Runs.end(g);
            String d = r.against(want);
            System.out.printf("%s, %d ticks a second, every charge %d ms: %s, whole: %s; the latest step %d ticks late; over at tick %d; %d steps, %d in vain, laws %.1f s%n", s.name, Math.round(1000. / tick), slow, d == null ? "the same" : "NOT THE SAME " + d.lines().findFirst().orElse(""), r.whole(), most[0], g.engine.world(), g.engine.steps, g.engine.vain, ((Watched) l).nanos.get() / 1e9);
        }
    }
}
