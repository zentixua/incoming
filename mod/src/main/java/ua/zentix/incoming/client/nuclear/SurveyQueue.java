package ua.zentix.incoming.client.nuclear;

/**
 * Cells a ground survey ({@link PallGround}, {@link FireStorm}) reads again, first come first served, each at most once:
 * a ring over cell indices {@code 0..size-1}.
 */
final class SurveyQueue {
    private final int[] ring;
    private final boolean[] in;
    private int head, queued;

    SurveyQueue(int size) {
        ring = new int[size];
        in = new boolean[size];
    }

    /** Cell i to the end, unless it waits already. */
    void add(int i) {
        if (in[i]) return;
        in[i] = true;
        ring[(head + queued) % ring.length] = i;
        queued++;
    }

    boolean isEmpty() {
        return queued == 0;
    }

    /** The first waiting cell; the queue must not be empty. */
    int poll() {
        int i = ring[head];
        head = (head + 1) % ring.length;
        queued--;
        in[i] = false;
        return i;
    }

    /** Nothing waits (a remap: the first pass reads every cell anew). */
    void clear() {
        while (queued > 0) poll();
    }

    /**
     * Cells for the {@code i}-th of {@code n} surveys this tick (youngest first) out of the {@code left} still unspent:
     * an even share of what is left, at most {@code cap}, so what a younger survey leaves goes to the older ones.
     */
    static int share(int left, int i, int n, int cap) {
        return Math.min(cap, (left + n - i - 1) / (n - i));
    }
}
