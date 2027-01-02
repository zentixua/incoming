package ua.zentix.blast.run;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import ua.zentix.base.api.Cores;
import ua.zentix.base.api.WorkBudget;

/**
 * Works the events of all questions a little at a time on the threads the laws have: who waits for an answer that a player sees before who waits for another, and that before what is asked ahead; among equals the one whose own
 * clock is furthest behind. This is an order of work only: no answer hangs on it.
 */
final class Crew {
    /** So far an event's clock goes on at a time, s. */
    static final double LITTLE = .02;
    /** Near a player, blocks. */
    static final double NEAR = 64;
    /** Then other work on these threads has its turn, ns. */
    private static final long TURN = 50_000_000;

    /** Work in hand, not the world's state: a question that nobody waits for any more is let go. */
    private static final List<Question.Job> JOBS = new ArrayList<>();
    private static int hands;

    private Crew() {}

    static void add(Collection<Question.Job> jobs) {
        int more;
        synchronized (JOBS) {
            JOBS.addAll(jobs);
            more = more(0);
        }
        for (int i = 0; i < more; i++) hand();
    }

    /** With the lock: how many hands are wanted beside those there are, of whom so many have nothing in hand now. */
    private static int more(int free) {
        int ready = 0;
        for (Question.Job j : JOBS) if (!j.waits()) ready++;
        int more = Math.max(0, Math.min(Cores.laws() - hands, ready - free));
        hands += more;
        return more;
    }

    private static void hand() {
        WorkBudget.background("blast", () -> {
            works();
            return null;
        });
    }

    private static void works() {
        for (long until = System.nanoTime() + TURN; ; ) {
            Question.Job j;
            synchronized (JOBS) {
                JOBS.removeIf(Question.Job::dropped);
                j = first();
                if (j == null) {
                    hands--;
                    return;
                }
            }
            boolean more = false;
            try {
                more = j.works(LITTLE);
            } catch (Throwable e) {
                ua.zentix.blast.BlastMod.LOG.error("An event of the law of bursts is lost", e);
            }
            int others;
            synchronized (JOBS) {
                if (more) JOBS.add(j);
                // those that waited for this one may go on
                others = more(1);
            }
            for (int i = 0; i < others; i++) hand();
            if (System.nanoTime() < until) continue;
            hand();
            return;
        }
    }

    private static Question.Job first() {
        Question.Job best = null;
        int rank = 0;
        long behind = 0;
        for (Question.Job j : JOBS) {
            if (j.waits()) continue;
            int r = j.rank();
            long b = j.behind();
            if (best != null && (r > rank || r == rank && b - behind >= 0)) continue;
            best = j;
            rank = r;
            behind = b;
        }
        if (best != null) JOBS.remove(best);
        return best;
    }
}
