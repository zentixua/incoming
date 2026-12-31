package ua.zentix.base.inside;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.PriorityBlockingQueue;

/**
 * Work of several kinds on the same few threads, by turns: what one kind asks for (blasts, falls, fires) waits for its own, and of others for one piece of each. In the order it came a pile of ten thousand TNT
 * had hundreds of blasts before every step of the house that was falling beside it. The way is start-time fair queueing (Goyal and others 1996), a piece of work for a packet: each gets
 * the number after its kind's last, or after the one begun last if its kind had nothing waiting.
 */
public final class Turns {
    private final Map<String, Long> last = new HashMap<>();
    private long now, came;

    /** The line for a pool whose every task is of {@link #of}. */
    static PriorityBlockingQueue<Runnable> line() {
        return new PriorityBlockingQueue<>();
    }

    synchronized Runnable of(String kind, Runnable work) {
        long turn = Math.max(now, last.getOrDefault(kind, 0L)) + 1;
        last.put(kind, turn);
        return new Turn(this, work, turn, came++);
    }

    private synchronized void begins(long turn) {
        now = Math.max(now, turn);
    }

    private record Turn(Turns of, Runnable work, long turn, long came) implements Runnable, Comparable<Turn> {
        @Override
        public void run() {
            of.begins(turn);
            work.run();
        }

        @Override
        public int compareTo(Turn t) {
            return turn != t.turn ? Long.compare(turn, t.turn) : Long.compare(came, t.came);
        }
    }
}
