package ua.zentix.incoming.nuclear.world;

import net.minecraft.world.level.ChunkPos;
import ua.zentix.incoming.util.GcPauses;

import java.util.Locale;

/**
 * For the log: the longest single piece of a flash layer's work on the server thread ({@link FlashScorch}), where it was and what in it took the time. A tick of 90 ms once held one piece of 70, and
 * nothing told which. Server thread.
 */
final class FlashTally {
    /** Parts of a piece, in the order they come; a piece that writes no chunk is all of one part. */
    enum Part {
        CLAIMS("claims asked"), CHECK("chunk checked"), BIOMES("biomes"), PLANTS("plants left to the fire"), BLOCKS("blocks"), MARKS("marks and packets"), FIRES("fires lit"),
        LIST("chunks listed"), ORDER("chunks put in order"), SNAPSHOT("snapshots"), PLAN("window and plan"), SEND("chunks sent"), TELL("players told");

        private final String name;

        Part(String name) {
            this.name = name;
        }
    }

    private static final long[] NOW = new long[Part.values().length];
    private static final java.lang.management.ThreadMXBean THREADS = java.lang.management.ManagementFactory.getThreadMXBean();
    private static long begun, lap, paused, worked;

    /** The longest of a kind of piece; its kind is the part it ended with. */
    private static final class Piece {
        long took, worked, collected, tick, chunk;
        final long[] parts = new long[NOW.length];
    }

    private final Piece[] longest = new Piece[NOW.length];

    static void begin() {
        java.util.Arrays.fill(NOW, 0);
        paused = GcPauses.millis();
        worked = THREADS.getCurrentThreadCpuTime();
        begun = lap = System.nanoTime();
    }

    /** What went on since the last word was {@code part}. */
    static void lap(Part part) {
        long now = System.nanoTime();
        NOW[part.ordinal()] += now - lap;
        lap = now;
    }

    /** @param chunk {@link Long#MIN_VALUE}: a piece of no one chunk */
    void end(long chunk, long tick, Part rest) {
        lap(rest);
        long gc = (GcPauses.millis() - paused) * 1_000_000, took = lap - begun - gc;
        int kind = rest.ordinal();
        Piece p = longest[kind];
        if (p == null) p = longest[kind] = new Piece();
        if (took <= p.took) return;
        p.took = took;
        p.worked = THREADS.getCurrentThreadCpuTime() - worked;
        p.collected = gc;
        p.chunk = chunk;
        p.tick = tick;
        System.arraycopy(NOW, 0, p.parts, 0, NOW.length);
    }

    /** The longest piece without the collector's pauses, ns. */
    long longest() {
        long most = 0;
        for (Piece p : longest) if (p != null) most = Math.max(most, p.took);
        return most;
    }

    /** The longest of each kind over a millisecond, the longest first. */
    @Override
    public String toString() {
        StringBuilder s = new StringBuilder();
        Piece[] all = java.util.Arrays.stream(longest).filter(java.util.Objects::nonNull).sorted((a, b) -> Long.compare(b.took, a.took)).toArray(Piece[]::new);
        for (int i = 0; i < all.length && (i == 0 || all[i].took >= 1_000_000); i++) s.append(i == 0 ? "" : ", then ").append(describe(all[i]));
        return s.toString();
    }

    private static String describe(Piece piece) {
        StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "%.1f ms (%.1f on the processor) on tick %d", piece.took / 1e6, piece.worked / 1e6, piece.tick));
        if (piece.chunk != Long.MIN_VALUE) s.append(" at ").append(new ChunkPos(piece.chunk));
        String sep = " (";
        for (Part p : Part.values()) {
            if (piece.parts[p.ordinal()] < 50_000) continue;
            s.append(sep).append(p.name).append(String.format(Locale.ROOT, " %.1f", piece.parts[p.ordinal()] / 1e6));
            sep = ", ";
        }
        if (sep.equals(", ")) s.append(')');
        if (piece.collected > 0) s.append(", and ").append(piece.collected / 1_000_000).append(" ms of memory collection in it");
        return s.toString();
    }
}
