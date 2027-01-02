package ua.zentix.laws.core;

import static ua.zentix.laws.plain.PlainFacts.*;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Random;
import ua.zentix.destruction.run.Physics;

/** Falls of the engine's watched tick by tick, without the game. Args: flats, raid, huts, six, sixin (Tomahawk), street (thirty Shahed-136), seed from, to, the steps of the laws a tick (0: all there are). */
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
        } else if (name.startsWith("six")) {
            // the flats of tools/six_scenes.sh: TNT in a room, or what a cruise missile carries at the front
            for (int k = 0; k < 6; k++) for (int x = 0; x < 25; x++) for (int z = 0; z < 13; z++) {
                boolean side = x == 0 || z == 0 || x == 24 || z == 12;
                for (int h = 0; h < 3; h++) if (side || x % 8 == 0 && z != 6) s.set(x, 4 * k + h, z, side && h == 1 && (x + z) % 4 > 1 && x % 8 != 0 ? GLASS : BRICK);
                s.set(x, 4 * k + 3, z, CONCRETE);
            }
            if (name.equals("six")) s.burst(5, 0, 11, 9, 3, 19); else s.burst(5, 0, 10, 9, name.equals("sixfront") ? -1 : 2, 450);
        } else if (name.equals("street")) {
            // eight houses of the raid of tools/six_scenes.sh, its thirty charges come by drops()
            for (int x = -12; x <= 33; x += 15) for (int z : new int[]{-2, 15}) for (int k = 0; k < 2; k++) for (int i = 0; i < 9; i++) for (int j = 0; j < 9; j++) {
                boolean side = i == 0 || j == 0 || i == 8 || j == 8;
                for (int h = 0; h < 3; h++) if (side) s.set(x + i, 4 * k + h, z + j, h == 1 && (i + j) % 4 > 1 && i != 0 && i != 8 ? GLASS : BRICK);
                s.set(x + i, 4 * k + 3, z + j, CONCRETE);
            }
        } else if (name.equals("huts")) {
            // two small houses side by side and six charges in three seconds, in them and between them
            for (int x : new int[]{0, 13}) flats(s, x, 0, 9, 9, 2);
            for (int k = 0; k < 6; k++) {
                boolean between = r.nextInt(3) == 0;
                s.burst(5 + 9 * k + r.nextInt(6), 0, between ? 9 + r.nextInt(4) : 13 * r.nextInt(2) + 1 + r.nextInt(7), 1 + 4 * r.nextInt(2), 1 + r.nextInt(7), 4 + r.nextInt(15));
            }
        } else {
            // three houses of a street, a dozen charges within three seconds: at a front, on a roof, in a room
            int[][] houses = {{0, 0}, {20, 0}, {0, 18}};
            int[] high = new int[3];
            for (int k = 0; k < 3; k++) flats(s, houses[k][0], houses[k][1], 17, 13, high[k] = 2 + r.nextInt(2));
            for (int k = 0; k < 12; k++) {
                int q = r.nextInt(3), how = r.nextInt(3), x = houses[q][0] + 1 + r.nextInt(15), z = houses[q][1] + 1 + r.nextInt(11), y = 1 + 4 * r.nextInt(high[q]);
                if (how == 0) z = houses[q][1] - 1;
                if (how == 1) y = 4 * high[q];
                s.burst(5 + k * 5 + r.nextInt(4), 0, x, y, z, 50 + r.nextInt(40));
            }
        }
        return s;
    }

    public static void main(String[] a) throws java.io.IOException {
        if (!Physics.load(Path.of(System.getProperty("jolt")))) throw new IllegalStateException(Physics.why());
        for (long seed = Long.parseLong(a[1]); seed < Long.parseLong(a[2]); seed++) {
            int most = Integer.parseInt(a[3]);
            Flown f = new Flown(scene(a[0], seed), seed, 0);
            if (a[0].equals("street")) for (int n = 0; n < 30; n++) f.drops.add(new Flown.Drop(5 + 5 * n, (int) Math.floor(-10 + 42 * (n * .618 % 1)), (int) Math.floor(-4 + 28 * (n * .414 % 1)), 50));
            Random r = new Random(seed);
            String keep = System.getProperty("keep");
            if (keep != null) f.told = new java.util.ArrayList<>();
            boolean told = Boolean.getBoolean("told");
            long began = System.nanoTime();
            while (!f.over() && f.g.engine.world() < 500) {
                f.tick();
                if (most == 0) do { while (f.g.engine.work()) { } } while (f.g.serve());
                else for (int k = r.nextInt(most + 1); k > 0 && (f.g.engine.work() || f.g.serve()); k--) { }
                f.looks();
                if (Boolean.getBoolean("plans")) f.plans();
                if (told && f.g.engine.world() % 5 == 0) System.out.printf(Locale.ROOT, "  %4d pieces %d %s%s hangs %s%n", f.g.engine.world(), f.run.pieces.size(), f.sizes(), f.great(), f.hanging().values());
            }
            System.out.printf(Locale.ROOT, "%s: over at %d, hung longest %d ticks, hangs in the end %s, flight %.1f s, its longest tick %.0f ms, all %.0f s, faults %d%n", f.g.scene.name, f.g.engine.world(), f.hung, f.hanging(), f.nsFlight / 1e9, f.worst / 1e6, (System.nanoTime() - began) / 1e9, f.g.engine.faults);
            if (!f.over()) System.out.println("NOT OVER: " + f.run.waits() + " | " + f.g.engine.doing() + " | " + f.waits());
            if (Boolean.getBoolean("storeys")) for (int y = 0; y < Scene.HIGH; y++) {
                StringBuilder row = new StringBuilder();
                for (int x = 0; x < 25; x++) { int n = 0; for (int z = 0; z < 20; z++) { int c = f.g.code(x, y, z); if (c != 0 && !f.g.engine.loose(At.of(x, y, z), c, f.g.engine.world() + 1)) n++; } row.append(String.format("%3d", n)); }
                System.out.println("  standing at " + y + " by x: " + row);
            }
            f.free();
            if (keep != null) java.nio.file.Files.write(Path.of(keep, a[0] + "-" + seed), f.told);
        }
    }
}
