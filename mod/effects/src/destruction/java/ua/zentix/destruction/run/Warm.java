package ua.zentix.destruction.run;

import java.util.function.Consumer;
import ua.zentix.base.api.Material;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Split;
import ua.zentix.destruction.law.Stuff;

/**
 * Lets a made-up tower come down for some seconds, away from the server thread at its start, as {@code Blast.warm} does with a blast: the first look at a large building would otherwise wait for the
 * compiler, twice as long as any later one, while the tower hangs in the air. Worlds of several kinds: what the compiler has not met here it would compile again at the first fall.
 */
public final class Warm {
    private static final int WIDE = 24, HIGH = 72;
    private static final long LASTS = 4_000_000_000L;

    /** The compiler keeps what it knows for as long as the game runs, over any number of worlds. */
    private static boolean done;

    private Warm() {}

    /** On a thread of its own, for a real blast must not wait for this one; not at all where no core is idle. */
    public static synchronized void up(Consumer<Throwable> fails) {
        if (done || !Physics.ready() || Split.help() == 0) return;
        done = true;
        Thread t = new Thread(() -> {
            try {
                run();
            } catch (RuntimeException | LinkageError e) {
                fails.accept(e);
            }
        }, "Zentix effects warm-up");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    static void run() {
        Stuff soil = Stuff.of(Material.SOIL, 1), glass = Stuff.of(Material.GLASS, 1), concrete = Stuff.of(Material.CONCRETE, 1), brick = Stuff.of(Material.BRICK, 1);
        Cells tower = (x, y, z) -> {
            if (y < 0) return soil;
            if (y >= HIGH || x < 0 || z < 0 || x > WIDE || z > WIDE) return Stuff.AIR;
            if (y % 4 == 3) return concrete;
            boolean front = x == 0 || z == 0 || x == WIDE || z == WIDE;
            if (x % 6 == 0 && z % 6 == 0) return concrete;
            return front ? y % 4 > 0 && (x + z) % 6 > 1 ? glass : brick : x % 6 == 0 && z % 6 != 3 ? brick : Stuff.AIR;
        };
        Cells turned = (x, y, z) -> tower.at(z, y, x), again = new Cells() {
            @Override
            public Stuff at(int x, int y, int z) {
                return turned.at(x, y, z);
            }
        };
        long until = System.nanoTime() + LASTS;
        for (int k = 0; System.nanoTime() < until; k++) {
            Collapse c = new Collapse(k % 3 == 0 ? tower : k % 3 == 1 ? turned : again, 0, 0, 0, 48, 1000, k);
            try {
                c.open();
                for (int x = 0; x <= WIDE; x++) for (int y = 0; y < 3; y++) for (int z = 0; z <= WIDE / 2; z++) c.remove(x, y, z, 0, 0, 0, false);
                c.close();
                for (int s = 0; s < 600 && c.active() && System.nanoTime() < until; s++) {
                    c.step();
                    if (s % 3 == 2) c.taken();
                }
            } finally {
                c.free();
            }
        }
    }
}
