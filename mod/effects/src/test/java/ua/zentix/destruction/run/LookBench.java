package ua.zentix.destruction.run;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.SplittableRandom;
import java.util.concurrent.ForkJoinPool;
import ua.zentix.destruction.law.Buildings;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Split;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Stuffs;
import ua.zentix.destruction.law.Town;

/**
 * How long a building takes to decide whether it falls: small events in blocks of a city that hang together, and a tower that stands alone. {@code <jolt> [<place> [-scene[:times]…]…]}; each prints the seconds of the
 * laws, the longest call, ticks behind the clock, and a digest of all that left and lies, by which a change made for speed alone is told from one that changes a fall. {@code -Dhelp=<threads>}: that help the fall with its laws, else it works alone; {@code -Dwarm=true}: after what a server does at its
 * start ({@link Warm}); {@code -Dseed=<n>}: another fall of the same kind; {@code -Dticks=<n>}: no longer than that, for the thick of a fall is its beginning.
 */
final class LookBench {
    /** A town in arrays: a map of a hundred thousand cells would be most of what is measured. */
    private record Dense(Stuff[] all, int x0, int y0, int z0, int w, int h, int d, Town of) implements Cells {
        static Dense of(Town t, int x0, int y0, int z0, int x1, int y1, int z1) {
            int w = x1 - x0 + 1, h = y1 - y0 + 1, d = z1 - z0 + 1;
            Stuff[] all = new Stuff[w * h * d];
            for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) for (int y = 0; y < h; y++) all[y + h * (z + d * x)] = t.at(x + x0, y + y0, z + z0);
            return new Dense(all, x0, y0, z0, w, h, d, t);
        }

        @Override
        public Stuff at(int x, int y, int z) {
            int i = x - x0, j = y - y0, k = z - z0;
            return i < 0 || j < 0 || k < 0 || i >= w || j >= h || k >= d ? of.at(x, y, z) : all[j + h * (k + d * i)];
        }
    }

    /** Nine houses in rows on one slab over one cellar with a tower among them, 143,000 blocks; twelve glazed towers wall to wall, 430,000; one tower of forty storeys alone, 101,000; one of thirty among 24 houses of a dense town;
     * the first with floors of boards, which burn; a mountain full of caves; rock that is caves all through; streets of stone over a cellar; hills with a wood. */
    private enum Place {
        QUARTER(30, 24), TOWERS(41, 46), TOWER(18, 18), DENSE(79, 79), BOARDED(30, 24), MOUNTAIN(80, 80), CAVES(80, 80), PAVED(80, 80), HILLS(0, 0);

        /** The foot asked about: the low corner of the quarter's tower, one of a tower's four posts. */
        final int x, z;

        Place(int x, int z) {
            this.x = x;
            this.z = z;
        }

        Dense town() {
            if (this == DENSE) return Dense.of(Buildings.dense(30), -8, -9, -8, 164, 126, 164);
            if (this == TOWER) return Dense.of(Buildings.core(37, 37, 40, 13, 6, 3, true), -8, -4, -8, 44, 164, 44);
            if (this == MOUNTAIN) return Dense.of(Buildings.mountain(), 0, -8, 0, 159, 80, 159);
            if (this == CAVES) return Dense.of(Buildings.caves(), 0, -8, 0, 159, 80, 159);
            if (this == PAVED) return Dense.of(Buildings.paved(), 0, -8, 0, 159, 80, 159);
            if (this == HILLS) return Dense.of(Buildings.hills(), -44, -8, -44, 44, 80, 44);
            if (this != TOWERS) {
                Dense t = Dense.of(Buildings.quarter(9, 5, 30), -8, -10, -8, 122, 124, 122);
                if (this == BOARDED) for (int i = 0; i < t.all.length; i++) if (i % t.h + t.y0 > 0 && t.all[i] == Stuffs.CONCRETE) t.all[i] = Stuffs.BOARDS;
                return t;
            }
            Dense one = Dense.of(Buildings.lobby(30, Stuffs.CONCRETE), 0, 0, 0, 26, 120, 36);
            Town none = new Town();
            Stuff[] all = new Stuff[108 * 121 * 111];
            for (int x = 0; x < 108; x++) for (int z = 0; z < 111; z++) for (int y = 0; y < 121; y++) all[y + 121 * (z + 111 * x)] = one.at(x % 27, y, z % 37);
            return new Dense(all, 0, 0, 0, 108, 121, 111, none);
        }
    }

    public static void main(String[] a) {
        int help = Integer.getInteger("help", 0);
        Split.with(ForkJoinPool.commonPool(), help, 64);
        Physics.load(Path.of(a[0]));
        if (Boolean.getBoolean("warm")) Warm.run();
        for (int i = 1; i < a.length; i++) {
            Place place = Place.valueOf(a[i]);
            Dense town = place.town();
            int blocks = 0;
            for (int k = 0; k < town.all.length; k++) if (town.all[k].solid() && k % town.h + town.y0 >= -7) blocks++;
            System.out.println(place + ", " + blocks + " blocks");
            for (; i + 1 < a.length && a[i + 1].startsWith("-"); i++) {
                String[] s = a[i + 1].substring(1).split(":");
                if (s[0].equals("holes") || s[0].equals("ones")) {
                    holes(town, place, s.length > 1 ? Integer.parseInt(s[1]) : 60, s[0].equals("ones"));
                    continue;
                }
                for (int k = 0; k < (s.length > 1 ? Integer.parseInt(s[1]) : 1); k++) go(town, place, s[0]);
            }
        }
        System.exit(0);
    }

    /** What the event takes in this tick; false: there is no more of it. */
    private static boolean event(Collapse c, Dense t, Place p, String scene, int tick) {
        int x = p.x, z = p.z;
        boolean q = p != Place.TOWERS;
        if (scene.startsWith("fire")) return fire(c, scene.equals("fire") ? 1 : 12, tick);
        if (scene.equals("embers")) return embers(c, t, tick);
        if (scene.equals("pile")) return pile(c, t, tick);
        if (scene.equals("creep")) return creep(c, t, tick);
        if (scene.equals("burning") && tick >= 100) return embers(c, t, tick - 100);
        if (!scene.equals("salvo") && tick > 0) return scene.equals("burning");
        switch (scene) {
            // a block or two of a wall or a floor that bear nothing much
            case "nothing" -> box(c, t, q ? 30 : 30, q ? 9 : 11, q ? 24 : 45, q ? 31 : 31, q ? 9 : 11, q ? 24 : 45);
            // "burning": and then a fire, which finds that the building was looked at already
            case "tnt", "burning" -> ball(c, t, q ? 24 : x, 1, q ? 30 : z, 2.6);
            case "corner" -> ball(c, t, q ? 24 : 27, 1, q ? 24 : 37, 3.4);
            case "half" -> box(c, t, q ? 24 : 27, 0, q ? 24 : 37, q ? 30 : 40, 2, q ? 37 : 73);
            case "foot" -> box(c, t, q ? 24 : 27, 0, q ? 24 : 37, q ? 37 : 53, 2, q ? 37 : 73);
            // a heap of dynamite in the middle of the ground floor
            case "heap" -> ball(c, t, p.x, 2, p.z, 9.5);
            // half of a tower's ground floor, along its middle
            case "side" -> box(c, t, p.x - 15, 0, p.z - 15, p.x + 2, 2, p.z + 15);
            // twelve small charges, one every six ticks, on floors here and there
            case "salvo" -> {
                if (tick % 6 != 0 || tick >= 72) return tick < 72;
                int k = tick / 6;
                ball(c, t, 26 + k * 5 % 30, 7 + 8 * (k % 5), 26 + k * 7 % 30, 2.2);
            }
            default -> throw new IllegalArgumentException(scene);
        }
        return true;
    }

    /** Boards of floors burn through one after another, a tenth of their strength at a time, each on a floor of its own; nothing else is broken. */
    private static boolean fire(Collapse c, int blocks, int tick) {
        for (int i = 0; i < blocks; i++) {
            int t = tick - i * 60;
            if (t >= 0 && t <= 300 && t % 30 == 0) c.weakened(27 + i % 4, 3 + 4 * (i % 9), 28 + i % 5, t == 300 ? 0 : 1 - t / 300f);
        }
        return tick < 300 + blocks * 60;
    }

    /** Blocks here and there in four houses that char and stay: every one loses half its strength in half a minute, and nothing comes of it. */
    private static boolean embers(Collapse c, Dense t, int tick) {
        for (int i = 0; i < 40; i++) {
            int at = tick - i * 25, x = 1 + (i * 37 + 5) % 60, z = 1 + (i * 53 + 11) % 60, y = 3 + 4 * (i * 7 % 8);
            if (at >= 0 && at <= 300 && at % 60 == 0 && t.at(x, y, z).solid()) c.weakened(x, y, z, 1 - at / 600f);
        }
        return tick < 1300;
    }

    /** Fires in four houses far apart, each going on to a block beside it every two seconds. */
    private static boolean creep(Collapse c, Dense t, int tick) {
        for (int i = 0; i < 4; i++) for (int k = 0; k < 25; k++) {
            int at = tick - 20 - k * 40 - i * 7, x = i % 2 * 96 + 1 + k % 5, y = 11 + 4 * i, z = i / 2 * 96 + 1 + k / 5;
            if (at >= 0 && at <= 240 && at % 60 == 0 && t.at(x, y, z).solid()) c.weakened(x, y, z, 1 - at / 500f);
        }
        return tick < 1300;
    }

    /** A great pile of charges that throws itself about: a crater every other tick, farther and farther out. */
    private static boolean pile(Collapse c, Dense t, int tick) {
        int k = tick / 2;
        if (tick % 2 == 0) {
            double far = 3 * Math.sqrt(k), way = 2.4 * k;
            int x = (int) (80 + far * Math.cos(way)), z = (int) (80 + far * Math.sin(way)), y = 79;
            while (y > 0 && !c.at(x, y, z).solid()) y--;
            ball(c, t, x, y, z, 3.4);
        }
        return k < 60;
    }

    private static void ball(Collapse c, Cells t, int x, int y, int z, double r) {
        int q = (int) r;
        c.open();
        for (int i = -q; i <= q; i++) for (int j = -q; j <= q; j++) for (int k = -q; k <= q; k++)
            if (i * i + j * j + k * k <= r * r && c.at(x + i, y + j, z + k).solid() && y + j >= 0) c.remove(x + i, y + j, z + k, i, 1, k, false);
        c.close();
    }

    private static void box(Collapse c, Cells t, int x0, int y0, int z0, int x1, int y1, int z1) {
        c.open();
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) if (c.at(x, y, z).solid()) c.remove(x, y, z, 0, 0, 0, false);
        c.close();
    }

    /**
     * So many holes, each for itself, from one block to a crater of ten and half of them with a second one beside it a moment later, at open places all over: for each a digest of what left its place, whatever the
     * order, and at the end what they cost; {@code ones}: of one block each, and nothing comes of most. {@code -Dwhy=<n>}: only that one, and why what fell. By it a look made shorter is compared with one that goes on.
     */
    private static void holes(Dense town, Place place, int many, boolean ones) {
        int why = Integer.getInteger("why", -1);
        double[] wide = {0, 1.2, 2.3, 3.4, 5.2, 4.3, 6.3, 8.2, 3.4, 10.2};
        double all = 0, longest = 0;
        int nothing = 0, far = Math.min(50, town.w / 2 - 14);
        for (int k = 0; k < many; k++) {
            if (why >= 0 && why != k) continue;
            double r0 = ones ? 0 : wide[k % 10];
            SplittableRandom r = new SplittableRandom(k * 7919L + 5);
            int x, y, z;
            do {
                x = place.x + r.nextInt(-far, far);
                y = r.nextInt(1, 75);
                z = place.z + r.nextInt(-far, far);
            } while (!town.at(x, y, z).solid() || town.at(x, y - 1, z).solid() && town.at(x + 1, y, z).solid() && town.at(x, y + 1, z).solid());
            Collapse c = new Collapse(town, x, y, z, 48, 3000, Integer.getInteger("seed", 7));
            if (why == k) c.why = System.out::println;
            ball(c, town, x, y, z, r0);
            double worst = 0, sum = 0;
            int took = c.count;
            for (int tick = 0; tick < 400 && (tick <= 7 || c.active()); tick++) {
                if (tick == 7 && !ones && k % 10 > 4) {
                    int was = c.count;
                    ball(c, town, x + r.nextInt(-9, 10), y + r.nextInt(-4, 5), z + r.nextInt(-9, 10), 3.4);
                    took += c.count - was;
                }
                long t = System.nanoTime();
                for (int s = 0; s < 3; s++) c.step();
                double ms = (System.nanoTime() - t) / 1e6;
                sum += ms;
                worst = Math.max(worst, ms);
                c.taken();
            }
            long digest = 0;
            for (int b = 0; b < c.count; b++) digest += Town.key(c.fromX[b], c.fromY[b], c.fromZ[b]) * 0x9E3779B97F4A7C15L >>> 7;
            System.out.printf("hole %3d of %4.1f at %d %d %d: took %4d, %4d more went, digest %x; %.1f ms, longest %.1f%n", k, r0, x, y, z, took, c.count - took, digest, sum, worst);
            c.free();
            // the first ones are the compiler's
            if (k < 15) continue;
            all += sum;
            longest = Math.max(longest, worst);
            if (c.count == took) nothing++;
        }
        System.out.printf("%s: %.1f ms a hole, longest tick %.1f, nothing more went of %d%n", place, all / Math.max(1, many - 15), longest, nothing);
    }

    /** What left, lies and went to bits since the last {@link Collapse#taken}, added to what was before. */
    static long digest(long digest, Collapse c) {
        for (int b : c.left) digest = digest * 31 + b * 7919L + (c.cellX(b) * 31 + c.cellY(b)) * 31 + c.cellZ(b);
        for (Collapse.Rest r : c.rests) digest = digest * 31 + ((r.block() * 31L + r.x()) * 31 + r.y()) * 31 + r.z();
        for (Collapse.Crumb b : c.crumbs) digest = digest * 31 + b.block();
        return digest;
    }

    private static void go(Dense town, Place place, String scene) {
        Collapse c = new Collapse(town, place.x, 0, place.z, 48, 3000, Integer.getInteger("seed", 7));
        int took = 0, ticks = 0, late = 0;
        long digest = 1, all = 0, longest = 0;
        boolean more = true;
        for (; ticks < Integer.getInteger("ticks", 2400) && (more || c.active()); ticks++) {
            int was = c.count;
            if (more) more = event(c, town, place, scene, ticks);
            took += c.count - was;
            long t = System.nanoTime();
            for (int s = 0; s < 3; s++) c.step();
            t = System.nanoTime() - t;
            all += t;
            longest = Math.max(longest, t);
            // as Wreck counts: a tick that finds the laws still at work is late
            late += (int) (t / 50_000_000);
            digest = digest(digest, c);
            c.taken();
        }
        System.out.printf("%-8s took %4d, %5d more went; laws %.2f s (frame %.2f in %d looks, physics %.2f, pieces %.2f), longest %.2f s, %d ticks long and %d behind; digest %x%n", scene, took, c.count - took, all / 1e9,
                c.nsFrame / 1e9, c.looks, c.nsPhysics / 1e9, c.nsPieces / 1e9, longest / 1e9, ticks, late, digest);
        c.free();
    }
}
