package ua.zentix.destruction.client;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.destruction.run.Shown;
import ua.zentix.scene.Scene;

/** What a piece is drawn and met by smoke with, made on the game's other threads while the wall it is still stands on the screen. Asked from the render thread. */
final class Making {
    /** Threads that help at most. */
    private static final int HELP = 3;

    /** All blocks of a fall by number, as they are at this moment. */
    record Looks(int[] state, int[] x, int[] y, int[] z, Before[] before) {
        PieceMesh mesh(int[] block, int[] lx, int[] ly, int[] lz, float cx, float cy, float cz) {
            BlockState[] states = new BlockState[block.length];
            ModelData[] data = new ModelData[block.length];
            BlockPos[] stood = new BlockPos[block.length];
            for (int i = 0; i < block.length; i++) {
                int b = block[i];
                states[i] = Block.stateById(state[b]);
                data[i] = b < before.length && before[b] != null ? before[b].told(b) : ModelData.EMPTY;
                stood[i] = new BlockPos(x[b], y[b], z[b]);
            }
            try {
                return new PieceMesh(states, data, stood, lx, ly, lz, cx, cy, cz);
            } catch (RuntimeException e) {
                DestructionMod.LOG.warn("Destruction: a piece is not drawn", e);
                java.util.Arrays.fill(states, Blocks.AIR.defaultBlockState());
                return new PieceMesh(states, data, stood, lx, ly, lz, cx, cy, cz);
            }
        }

        PieceMesh mesh(Shown.Part p) {
            return mesh(p.block, p.lx, p.ly, p.lz, p.cx, p.cy, p.cz);
        }
    }

    static final class Job {
        final Shown.Part part;
        private final Looks of;
        /** Whether it is in sight: else only smoke will meet it. */
        private final boolean seen, near;
        @Nullable
        private volatile PieceMesh mesh;
        @Nullable
        private volatile List<Scene.Box> fine, coarse;
        private volatile boolean done, off;

        private Job(Shown.Part part, Looks of, boolean seen, boolean near) {
            this.part = part;
            this.of = of;
            this.seen = seen;
            this.near = near;
        }

        boolean done() {
            return done;
        }

        /** Null: not made yet, or it was out of sight. */
        @Nullable
        PieceMesh mesh() {
            return mesh;
        }

        List<Scene.Box> boxes(int most) {
            List<Scene.Box> ready = most == InTheWay.ROOMS ? fine : coarse;
            return ready != null ? ready : InTheWay.boxes(part, most);
        }

        /** The piece is no more, or was made at once. */
        void off() {
            off = true;
        }

        private void make() {
            if (off) return;
            try {
                if (seen) mesh = of.mesh(part);
                if (part.block.length >= InTheWay.LEAST) {
                    if (near) fine = InTheWay.boxes(part, InTheWay.ROOMS);
                    coarse = InTheWay.boxes(part, InTheWay.MOST);
                }
            } finally {
                done = true;
            }
        }
    }

    private final ConcurrentLinkedQueue<Job> queue = new ConcurrentLinkedQueue<>();
    private final AtomicInteger helping = new AtomicInteger();

    Job add(Shown.Part part, Looks of, boolean seen, boolean near) {
        Job j = new Job(part, of, seen, near);
        queue.add(j);
        return j;
    }

    /** What was added is begun. */
    void go() {
        int most = Math.max(1, Math.min(HELP, Runtime.getRuntime().availableProcessors() - 1));
        while (!queue.isEmpty() && helping.get() < most) {
            helping.incrementAndGet();
            Util.backgroundExecutor().execute(() -> {
                try {
                    for (Job j; (j = queue.poll()) != null; ) j.make();
                } finally {
                    helping.decrementAndGet();
                }
            });
        }
    }

    /** As {@code lights} are made on other threads. */
    CompletableFuture<Void> lights(List<Runnable> lights) {
        int parts = Math.min(HELP, lights.size());
        CompletableFuture<?>[] all = new CompletableFuture<?>[parts];
        for (int k = 0; k < parts; k++) {
            List<Runnable> own = lights.subList(lights.size() * k / parts, lights.size() * (k + 1) / parts);
            all[k] = CompletableFuture.runAsync(() -> own.forEach(Runnable::run), Util.backgroundExecutor());
        }
        return CompletableFuture.allOf(all);
    }

    /** All at once, by as many threads as are free and this one, so it never waits for one that is busy with something else. */
    static void now(int n, int blocks, java.util.function.IntConsumer make) {
        AtomicInteger next = new AtomicInteger();
        CountDownLatch left = new CountDownLatch(n);
        AtomicReference<Throwable> failed = new AtomicReference<>();
        Runnable work = () -> {
            for (int i; (i = next.getAndIncrement()) < n; ) {
                try {
                    make.accept(i);
                } catch (Throwable e) {
                    failed.compareAndSet(null, e);
                } finally {
                    left.countDown();
                }
            }
        };
        for (int i = Math.min(HELP, Math.min(n - 1, blocks / 200)); i > 0; i--) Util.backgroundExecutor().execute(work);
        work.run();
        try {
            left.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        // whoever asked has to know that not all is there, whichever thread met it
        switch (failed.get()) {
            case null -> {}
            case RuntimeException e -> throw e;
            case Error e -> throw e;
            case Throwable e -> throw new IllegalStateException(e);
        }
    }
}
