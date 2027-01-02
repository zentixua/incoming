package ua.zentix.laws.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** How long the world's thread stands at the engine's door while one great charge has the land of thousands of chunks looked through. Args: kg, half the land's width in blocks (9500 640: what 500 TNT blocks reach). The first of three rounds is cold. */
final class Great {
    public static void main(String[] a) throws Exception {
        for (int round = 0; round < 3; round++) {
            int r = Integer.parseInt(a[1]);
            Scene s = new Scene("great");
            s.land(-r, -r, r, r);
            s.burst(3, 0, 0, 0, 0, Double.parseDouble(a[0]));
            Engine e = new Engine(Scene.outside());
            Game g = new Game(s, new Game.Ways(1, -1, -1, 0, 0, 1 << 30, false), Scene.outside(), e, new Drive());
            boolean[] over = {false};
            List<Thread> t = new ArrayList<>();
            for (int k = 0; k < 3; k++) t.add(Thread.ofPlatform().start(() -> { try { while (!over[0]) if (!e.work()) e.rest(1); } catch (InterruptedException x) { Thread.currentThread().interrupt(); } }));
            long most = 0, began = System.nanoTime();
            while (e.world() < 20 || !e.written()) { long h = e.heldWorld; g.tick(); most = Math.max(most, e.heldWorld - h); Thread.sleep(5); }
            over[0] = true;
            for (Thread x : t) x.join();
            System.out.printf(Locale.ROOT, "%s kg, %d chunks: the world's thread gave the engine %.1f ms in the longest tick; over after %.1f s%n", a[0], s.chunks.size(), most / 1e6, (System.nanoTime() - began) / 1e9);
        }
    }
}
