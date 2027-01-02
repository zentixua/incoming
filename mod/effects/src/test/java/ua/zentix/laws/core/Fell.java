package ua.zentix.laws.core;

import static ua.zentix.laws.plain.PlainFacts.*;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Random;
import ua.zentix.destruction.run.Physics;

/** Falls of the engine's watched tick by tick, without the game. Args: flats|raid, seed from, to, the steps of the laws a tick (0: all there are). */
final class Fell {
    static void flats(Scene s, int ox, int oz, int w, int d, int storeys) {
        for (int k = 0; k < storeys; k++) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            int y = k * 4;
            boolean side = x == 0 || z == 0 || x == w - 1 || z == d - 1, wall = side || x % 8 == 0 && z != d / 2 || z == d / 2 - 2 && x % 8 != 3;
            for (int h = 0; h < 3; h++) if (wall) s.set(ox + x, y + h, oz + z, side && h == 1 && (x + z) % 4 > 1 && x % 8 != 0 ? GLASS : BRICK);
            s.set(ox + x, y + 3, oz + z, CONCRETE);
        }
    }

    static Scene scene(String name, long seed) {
        Scene s = new Scene(name + " " + seed);
        s.land(-64, -64, 111, 111);
        s.back = 1;
        Random r = new Random(seed);
        if (name.equals("flats")) {
            flats(s, 8, 8, 17, 13, 7);
            s.burst(5, 0, 8 + 2 + r.nextInt(13), 1 + 4 * r.nextInt(4), 8 + 1 + r.nextInt(6), 100 + r.nextInt(350));
        } else {
            for (int[] h : new int[][]{{0, 0}, {24, 0}, {0, 20}, {24, 20}}) flats(s, h[0], h[1], 17, 13, 2 + r.nextInt(2));
            for (int k = 0; k < 10; k++) {
                int x = r.nextInt(46) - 2, z = r.nextInt(38) - 2, y = Scene.HIGH - 1;
                while (y > 0 && s.blocks.getOrDefault(At.of(x, y - 1, z), 0L) == 0) y--;
                s.burst(5 + k * 14, 0, x, y, z, 50);
            }
        }
        return s;
    }

    public static void main(String[] a) throws java.io.IOException {
        if (!Physics.load(Path.of(System.getProperty("jolt")))) throw new IllegalStateException(Physics.why());
        for (long seed = Long.parseLong(a[1]); seed < Long.parseLong(a[2]); seed++) {
            int most = Integer.parseInt(a[3]);
            Flown f = new Flown(scene(a[0], seed), seed, most == 0 ? 0 : 2);
            Random r = new Random(seed);
            String keep = System.getProperty("keep");
            if (keep != null) f.told = new java.util.ArrayList<>();
            boolean told = Boolean.getBoolean("told");
            long began = System.nanoTime();
            while (!f.over() && f.g.engine.world() < 1500) {
                f.tick();
                if (most == 0) do { while (f.g.engine.work()) { } } while (f.g.serve());
                else for (int k = r.nextInt(most + 1); k > 0 && f.g.engine.work(); k--) { }
                f.looks();
                if (Boolean.getBoolean("plans")) f.plans();
                if (told && f.g.engine.world() % 5 == 0) System.out.printf(Locale.ROOT, "  %4d pieces %d %s%s hangs %s%n", f.g.engine.world(), f.run.pieces.size(), f.sizes(), f.great(), f.hanging().values());
            }
            System.out.printf(Locale.ROOT, "%s: over at %d, hung longest %d ticks, hangs in the end %s, flight %.1f s, its longest tick %.0f ms, all %.0f s, faults %d%n", f.g.scene.name, f.g.engine.world(), f.hung, f.hanging(), f.nsFlight / 1e9, f.worst / 1e6, (System.nanoTime() - began) / 1e9, f.g.engine.faults);
            f.free();
            if (keep != null) java.nio.file.Files.write(Path.of(keep, a[0] + "-" + seed), f.told);
        }
    }
}
