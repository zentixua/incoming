package ua.zentix.fire.law;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.IntPredicate;

/** Blocks for a fire to burn, in a map; the ground is stone. */
final class Yard {
    static final double STEP = .7;

    final Map<Long, Stuff> blocks = new HashMap<>();
    Fire fire;
    int gone;
    IntPredicate spread = by -> true;
    /** The climate of the place, for what grows; NaN: it has none of its own. */
    double damp = Double.NaN;

    Yard put(int x, int y, int z, Stuff s) {
        if (s == Stuff.AIR) blocks.remove(Place.key(x, y, z));
        else blocks.put(Place.key(x, y, z), s);
        if (fire != null) fire.changed(x, y, z);
        return this;
    }

    Stuff get(int x, int y, int z) {
        return y < 0 ? Stuff.STONE : blocks.getOrDefault(Place.key(x, y, z), Stuff.AIR);
    }

    Fire start(long seed) {
        fire = new Fire(new Place() {
            @Override
            public Stuff at(int x, int y, int z) {
                return get(x, y, z);
            }

            @Override
            public boolean ready(int x, int z) {
                return true;
            }

            @Override
            public double damp(int x, int y, int z, double common) {
                return Double.isNaN(damp) ? common : damp;
            }
        }, new Fire.Told() {
            @Override
            public void gone(Cell c) {
                gone++;
                // what the law burnt through itself it knows, as in the game: nobody tells it
                blocks.remove(Place.key(c.x, c.y, c.z));
            }

            @Override
            public boolean spreads(int by) {
                return spread.test(by);
            }
        }, seed);
        return fire;
    }

    /** A wooden house of two floors, 15 by 9, posts and beams of log, a roof of stairs, a carpet by the hearth. */
    Yard house(int x0, int z0) {
        for (int x = 0; x < 15; x++) {
            for (int z = 0; z < 9; z++) {
                boolean ex = x == 0 || x == 14, ez = z == 0 || z == 8;
                put(x0 + x, 0, z0 + z, ex || ez ? Stuff.STONE : x >= 9 && x <= 12 && z >= 3 && z <= 6 ? Stuff.CLOTH : Stuff.BOARDS);
                for (int floor = 0; floor < 2; floor++) for (int k = 1; k <= 4; k++) put(x0 + x, floor * 4 + k, z0 + z, wall(x, k, z, floor, ex, ez));
            }
        }
        for (int i = 0; i < 5; i++) {
            for (int x = -1; x <= 15; x++) put(x0 + x, 8 + i, z0 + i - 1, Stuff.THIN).put(x0 + x, 8 + i, z0 + 9 - i, Stuff.THIN);
            for (int z = i; i > 0 && z < 9 - i; z++) put(x0, 8 + i, z0 + z, Stuff.BOARDS).put(x0 + 14, 8 + i, z0 + z, Stuff.BOARDS);
        }
        for (int x = -1; x <= 15; x++) put(x0 + x, 13, z0 + 4, Stuff.THIN);
        return this;
    }

    private static Stuff wall(int x, int k, int z, int floor, boolean ex, boolean ez) {
        if (k == 4) return ex || ez || x == 7 ? Stuff.LOG : Stuff.BOARDS;
        if (ez && x % 7 == 0 || (ex || x == 7) && z == 4) return Stuff.LOG;
        if (!ex && !ez) return x == 7 && z != 2 && z != 6 ? Stuff.BOARDS : Stuff.AIR;
        if (floor == 0 && z == 0 && x == 10 && k < 3) return Stuff.AIR;
        boolean window = k == 2 && (ez ? x % 7 == 2 || x % 7 == 3 || x % 7 == 5 : z == 2 || z == 6);
        return window ? Stuff.GLASS : Stuff.BOARDS;
    }

    void spark() {
        fire.light(11, 0, 5, 0);
        fire.light(11, 0, 6, 0);
    }

    /** Trees five blocks apart, grass between. */
    Yard wood(int side) {
        Random r = new Random(3);
        for (int x = 0; x < side; x += 5) {
            for (int z = 0; z < side; z += 5) {
                int tx = x + r.nextInt(3), tz = z + r.nextInt(3), h = 5 + r.nextInt(3);
                for (int y = h - 3; y <= h + 1; y++) {
                    int w = y > h - 1 ? 1 : 2;
                    for (int a = -w; a <= w; a++) for (int b = -w; b <= w; b++) if (Math.abs(a) + Math.abs(b) < 2 * w) put(tx + a, y, tz + b, Stuff.LEAVES);
                }
                for (int y = 0; y < h; y++) put(tx, y, tz, Stuff.LOG);
            }
        }
        for (int x = 0; x < side; x++) for (int z = 0; z < side; z++) if (r.nextInt(5) < 2 && get(x, 0, z) == Stuff.AIR) put(x, 0, z, Stuff.GRASS);
        return this;
    }

    int fuel() {
        int n = 0;
        for (Stuff s : blocks.values()) if (s.fuel()) n++;
        return n;
    }

    int burning() {
        int n = 0;
        for (Cell c : fire.cells()) if (c.stage() == Cell.Stage.BURNS) n++;
        return n;
    }

    /** Burns until nothing does; the second the last flame went out. */
    double burn(double step, double most) {
        double t = 0, out = 0;
        while (t < most && burning() > 0) {
            fire.step(step);
            t += step;
            if (burning() > 0) out = t;
        }
        return out;
    }
}
