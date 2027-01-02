package ua.zentix.laws.core;
import java.util.*;
/** A look at the plain runs, and one mixed run of each. Args: first and last town; -1 to -8 the cases, -9 the street. */
final class First {
    public static void main(String[] a) {
        for (int k = Integer.parseInt(a[0]); k <= Integer.parseInt(a[1]); k++) {
            Scene s = Scene.of(k, 0, 0);
            long z = System.nanoTime();
            Game p = Runs.settle(s);
            Runs.End e = Runs.end(p);
            System.out.println(s.name + ": " + p.lived()); if (k < 0) p.history.forEach((q, v) -> { if (q.endsWith("CLEAR")) System.out.println("   " + q + " " + v); });
            System.out.printf("%s: %d blocks, %d writes, off %d of %d looks, chests %d lost %d twice; %d steps, %d in vain, %d ticks, %.2f s%n  %s%n", s.name, s.blocks.size(), p.history.size(), e.off(), p.audits, e.lost(), e.twice(), p.engine.steps, p.engine.vain, p.engine.world(), (System.nanoTime() - z) / 1e9, e.books());
            System.out.printf("  the building's law: asked %d, worked %d, %.2f s%n", Remembered.asked.get(), Remembered.worked.get(), Remembered.nanos.get() / 1e9);
            z = System.nanoTime();
            Engine en = new Engine(Scene.laws());
            en.chance = new Random(k);
            Game g = new Game(s, new Game.Ways(k, 20, 20, .01, .02, 200, false), Scene.laws(), en, new Drive());
            Runs.mixed(g, new Random(k), 40);
            Runs.End f = Runs.end(g);
            System.out.printf("  mixed: %s; off %d; %d steps, %d in vain, %d looks, %d ticks, %.2f s (%.2f under the lock, %.2f the world)%n", f.against(e) == null ? "the same" : f.against(e), f.off(), g.engine.steps, g.engine.vain, g.engine.looks, g.engine.world(), (System.nanoTime() - z) / 1e9, g.engine.held / 1e9, g.engine.heldWorld / 1e9);
        }
    }
}
