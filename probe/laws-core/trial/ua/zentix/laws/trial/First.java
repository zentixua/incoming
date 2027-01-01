package ua.zentix.laws.trial;
import ua.zentix.laws.core.*;
import ua.zentix.laws.here.*;
import java.util.*;
/** A look at the plain runs, and one mixed run of each. Args: first and last town; -1 is the street. */
final class First {
    public static void main(String[] a) {
        for (int k = Integer.parseInt(a[0]); k <= Integer.parseInt(a[1]); k++) {
            Scene s = k < 0 ? Scene.street(0, 0) : Scene.town(k, 0, 0);
            long z = System.nanoTime();
            Game p = Runs.settle(s);
            Runs.End e = Runs.end(p);
            System.out.println(s.name + ": " + p.lived()); if (k < 0) p.history.forEach((q, v) -> { if (q.endsWith("CLEAR")) System.out.println("   " + q + " " + v); });
            System.out.printf("%s: %d blocks, %d writes, off %d of %d looks, chests %d lost %d twice; %d steps, %d in vain, %d ticks, %.2f s%n  %s%n", s.name, s.blocks.size(), p.history.size(), e.off(), p.audits, e.lost(), e.twice(), p.engine.steps, p.engine.vain, p.engine.world(), (System.nanoTime() - z) / 1e9, e.books());
            z = System.nanoTime();
            Engine en = new Engine(new Here());
            en.chance = new Random(k);
            Game g = new Game(s, new Game.Ways(k, 20, 20, .01, .02, 200, false), new Here(), en, new Drive());
            Runs.mixed(g, new Random(k), 40);
            Runs.End f = Runs.end(g);
            System.out.printf("  mixed: %s; off %d; %d steps, %d in vain, %d looks, %d ticks, %.2f s (%.2f under the lock, %.2f the world)%n", f.against(e) == null ? "the same" : f.against(e), f.off(), g.engine.steps, g.engine.vain, g.engine.looks, g.engine.world(), (System.nanoTime() - z) / 1e9, g.engine.held / 1e9, g.engine.heldWorld / 1e9);
        }
    }
}
