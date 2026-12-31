package ua.zentix.incoming.nuclear.world;

import net.minecraft.nbt.CompoundTag;

import java.util.ArrayDeque;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Disk reads of far chunks ({@link FarLods}), one behind another: the game's chunk I/O is one thread that serves in turn, so a player's own chunk waits for no more of ours than
 * {@link #AT_ONCE}. Handed over all at once, a tick's eight stood before it.
 */
final class FarReads {
    /** With the game at a time: one being read, one ready to follow, so the disk does not wait for us either. */
    static final int AT_ONCE = 2;

    private record Waiting(Supplier<CompletableFuture<Optional<CompoundTag>>> read, CompletableFuture<Optional<CompoundTag>> answer) {}

    private final ArrayDeque<Waiting> waiting = new ArrayDeque<>();
    private int running;

    /** Any thread; the read begins at once or behind the others, on the thread that ended the one before. */
    CompletableFuture<Optional<CompoundTag>> read(Supplier<CompletableFuture<Optional<CompoundTag>>> read) {
        Waiting w = new Waiting(read, new CompletableFuture<>());
        synchronized (this) {
            waiting.add(w);
        }
        next();
        return w.answer;
    }

    /** Reads not yet handed to the game. */
    synchronized int waiting() {
        return waiting.size();
    }

    /** What has not begun does not begin, and is answered as absent. */
    void drop() {
        ArrayDeque<Waiting> gone;
        synchronized (this) {
            gone = new ArrayDeque<>(waiting);
            waiting.clear();
        }
        for (Waiting w : gone) w.answer.complete(Optional.empty());
    }

    private void next() {
        while (true) {
            Waiting w;
            synchronized (this) {
                if (running >= AT_ONCE || (w = waiting.poll()) == null) return;
                running++;
            }
            CompletableFuture<Optional<CompoundTag>> read;
            try {
                read = w.read.get();
            } catch (RuntimeException e) {
                read = CompletableFuture.failedFuture(e);
            }
            read.whenComplete((tag, error) -> {
                synchronized (this) {
                    running--;
                }
                // the disk first: what is done with the answer goes to other threads
                next();
                if (error != null) w.answer.completeExceptionally(error);
                else w.answer.complete(tag);
            });
        }
    }
}
