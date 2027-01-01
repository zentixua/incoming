package ua.zentix.incoming.guidance;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.util.Relief;
import java.util.function.IntBinaryOperator;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Terrain lane over the path ({@link Corridor}): no column in the lane is skipped; climb is accounted for before distant columns. */
class CorridorTest {
    private static final double HALF_WIDTH = 1.5;

    /**
     * For random polylines, query every column whose center is within half-width of a segment (across it:
     * the lane has no rounded ends; the projectile does not need columns behind the path start).
     */
    @Tag("manual")
    @Test
    void asksEveryColumnInBand() {
        SplittableRandom r = new SplittableRandom(7);
        for (int run = 0; run < 500; run++) {
            int points = 1 + r.nextInt(5);
            double[] track = new double[2 * points];
            double x = r.nextDouble(-50, 50), z = r.nextDouble(-50, 50);
            for (int i = 0; i < points; i++) {
                track[2 * i] = x;
                track[2 * i + 1] = z;
                x += r.nextDouble(-30, 30);
                z += r.nextDouble(-30, 30);
            }
            Set<Long> asked = new HashSet<>();
            Corridor.highest(track, HALF_WIDTH, Corridor.Climb.NONE, (cx, cz) -> {
                asked.add(key(cx, cz));
                return 0;
            });
            for (int cx = -120; cx <= 120; cx++) {
                for (int cz = -120; cz <= 120; cz++) {
                    if (distance(track, cx + 0.5, cz + 0.5) <= HALF_WIDTH) {
                        assertTrue(asked.contains(key(cx, cz)), "column " + cx + " " + cz + " was not queried, path " + java.util.Arrays.toString(track));
                    }
                }
            }
        }
    }

    /** A narrow column in the lane contributes its own height, not its neighbors' heights. */
    @Test
    void thinColumnCounts() {
        double[] track = {0.3, 0, 0.3, 256};
        for (int at = 0; at < 256; at += 7) {
            int mz = at;
            double h = Corridor.highest(track, HALF_WIDTH, Corridor.Climb.NONE, (x, z) -> x == 1 && z == mz ? 104 : 64);
            assertEquals(104, h, "column at " + at);
        }
    }

    /** A column beyond the reaction distance contributes its height minus the climb before it; a nearby column contributes its full height. */
    @Test
    void farColumnLessClimb() {
        double[] track = {0.5, 0, 0.5, 200};
        Corridor.Climb climb = new Corridor.Climb(10, 0.1);
        double far = Corridor.highest(track, HALF_WIDTH, climb, (x, z) -> x == 0 && z == 100 ? 150 : 0);
        assertEquals(150 - 0.1 * (100.5 - 10), far, 1e-9);
        double near = Corridor.highest(track, HALF_WIDTH, climb, (x, z) -> x == 0 && z == 5 ? 150 : 0);
        assertEquals(150, near, 1e-9);
        // distance follows the polyline: on the second segment, it is measured from the start of the first
        double[] bent = {0.5, 0, 0.5, 50, 50.5, 50};
        double corner = Corridor.highest(bent, HALF_WIDTH, climb, (x, z) -> x == 30 && z == 49 ? 150 : 0);
        assertEquals(150 - 0.1 * (50 + 30 - 10), corner, 1e-9);
    }

    /** A single point gives a square around it. */
    @Test
    void pointIsSquare() {
        double h = Corridor.highest(new double[] {10.5, 10.5}, HALF_WIDTH, Corridor.Climb.NONE, (x, z) -> x == 10 && z == 11 ? 90 : 64);
        assertEquals(90, h);
    }

    /** Preserve every geometric visit: a bend or revisited segment gives the same column a different climb gain. */
    @Test
    void surveySeesEveryVisitAndResolvesEachChunkOnce() {
        double[][] tracks = {
                {0.3, 0, 0.3, 256},                         // thin pillar
                {-32.5, -32.5, 64.5, 64.5},                 // diagonal and negative chunks
                {0.5, 0, 0.5, 50, 50.5, 50},              // turn
                {0.5, 0, 0.5, 50, 50.5, 50, 0.5, 0},      // multiple segments and a revisited column
                {0.5, 0, 0.5, 50, 0.5, 0},                // return along the same band
                {-16, -16}, {0, 0, 0, 0, 16, 16}          // point and zero-length segment
        };
        IntBinaryOperator heights = (x, z) -> x == 1 && z == 100 ? 300 : 64 + Math.floorMod(x * 31 + z * 7, 90);
        for (double[] track : tracks) {
            for (Corridor.Climb climb : new Corridor.Climb[]{Corridor.Climb.NONE, new Corridor.Climb(10, 0.3)}) {
                Set<Long> chunks = new HashSet<>();
                int[] visits = {0}, views = {0};
                double old = Corridor.highest(track, HALF_WIDTH, climb, (x, z) -> {
                    visits[0]++;
                    chunks.add(key(x >> 4, z >> 4));
                    return heights.applyAsInt(x, z);
                });
                Relief.Survey survey = new Relief.Survey((cx, cz) -> {
                    views[0]++;
                    return (x, z) -> {
                        assertEquals(cx, x >> 4);
                        assertEquals(cz, z >> 4);
                        return heights.applyAsInt(x, z);
                    };
                });
                int[] sampledVisits = {0};
                double batched = Corridor.highest(track, HALF_WIDTH, climb, (x, z) -> {
                    sampledVisits[0]++;
                    return survey.at(x, z);
                });
                assertEquals(old, batched, 0, java.util.Arrays.toString(track));
                assertEquals(visits[0], sampledVisits[0], "geometric visits");
                assertEquals(chunks.size(), views[0], "one view per unique chunk");
            }
        }
    }

    /** A chunk that knows its highest column spares looks, never changes the answer: on any ground and path, with and without the climb. */
    @Test
    void chunksThatCannotMatterAreNotLookedAt() {
        SplittableRandom r = new SplittableRandom(11);
        for (int run = 0; run < 400; run++) {
            double steep = r.nextDouble(60), wave = r.nextDouble(20, 200);
            int spikes = r.nextInt(3) == 0 ? 97 : Integer.MAX_VALUE;
            IntBinaryOperator ground = (x, z) -> 64 + (int) (steep * (Math.sin(x / wave) + Math.cos(z / wave))) + (Math.floorMod(x * 31 + z * 57, spikes) == 1 ? 40 : 0);
            double[] track = new double[2 * (2 + r.nextInt(run % 2 == 0 ? 6 : 20))];
            // every second one of short segments, as a turn is
            double reach = run % 2 == 0 ? 120 : 10;
            for (int i = 0; i < track.length; i++) track[i] = (i < 2 ? 0 : track[i - 2]) + r.nextDouble(-reach, reach);
            Corridor.Climb climb = run % 4 == 0 ? Corridor.Climb.NONE : new Corridor.Climb(r.nextDouble(40), r.nextDouble(0.5));
            int[] all = {0}, some = {0};
            Relief plain = counted(ground, all), topped = topped(ground, some);
            double[] want = Corridor.both(track, HALF_WIDTH, climb, plain);
            assertEquals(new Corridor.Need(want[1], want[4]), Corridor.need(track, HALF_WIDTH, climb, topped), java.util.Arrays.toString(track));
            assertTrue(some[0] <= all[0]);
            // columns of the same lanes cell by cell; on block centres too, where lines meet corners exactly
            if (run % 3 == 0) for (int i = 0; i < track.length; i++) {
                track[i] = Math.floor(track[i]) + 0.5;
                if (i > 2 && i % 2 == 1 && track[i] == track[i - 2] && track[i - 1] == track[i - 3]) track[i]++;
            }
            double slow = everyColumn(track, climb, ground);
            assertEquals(slow, Corridor.highest(track, HALF_WIDTH, climb, topped(ground, some)), 1e-9, java.util.Arrays.toString(track));
            List<Long> looked = new ArrayList<>(), asked = new ArrayList<>();
            Corridor.need(track, HALF_WIDTH, climb, new Relief.Survey((cx, cz) -> {
                looked.add(key(cx, cz));
                return ground::applyAsInt;
            }));
            Corridor.need(track, HALF_WIDTH, climb, topped(ground, some, asked));
            assertEquals(looked, asked, "the survey is asked for the same chunks, in the same order");
            // of two columns that ask the same, either may be named where lines meet corners exactly
            if (run % 3 != 0) org.junit.jupiter.api.Assertions.assertArrayEquals(want, Corridor.both(track, HALF_WIDTH, climb, topped), java.util.Arrays.toString(track));
        }
    }

    /** What a swarm over known land pays for each measurement: over level ground one chunk of the corridor's sixteen is looked at, over hills a fraction. */
    @Test
    void corridorOverKnownLandReadsFewColumns() {
        double[] track = {3.2, 8.7, 3.2 + 256 * Math.sin(1), 8.7 + 256 * Math.cos(1)};
        Corridor.Climb climb = new Corridor.Climb(40, 0.13);
        int[] all = {0}, flat = {0}, hills = {0};
        Corridor.need(track, HALF_WIDTH, climb, counted((x, z) -> 64, all));
        Corridor.need(track, HALF_WIDTH, climb, topped((x, z) -> 64, flat));
        Corridor.need(track, HALF_WIDTH, climb, topped((x, z) -> 90 + (int) (20 * (Math.sin(x / 50.0) + Math.cos(z / 50.0))), hills));
        assertTrue(all[0] > 1500, "the corridor has " + all[0]);
        assertTrue(flat[0] <= 20, "level ground: " + flat[0]);
        assertTrue(hills[0] < all[0] / 3, "hills: " + hills[0] + " of " + all[0]);
    }

    private static double everyColumn(double[] t, Corridor.Climb climb, IntBinaryOperator ground) {
        double[] need = {Double.NEGATIVE_INFINITY, 0};
        for (int i = 0; i + 3 < t.length; i += 2) {
            double x = t[i], z = t[i + 1], len = Math.hypot(t[i + 2] - x, t[i + 3] - z), ux = (t[i + 2] - x) / len, uz = (t[i + 3] - z) / len, flown = need[1];
            for (int k = 0; k <= 4; k++) {
                double off = -HALF_WIDTH + HALF_WIDTH * k / 2;
                ua.zentix.incoming.util.GridWalk.walk(x - uz * off, z + ux * off, t[i + 2] - uz * off, t[i + 3] + ux * off, 1, (cx, cz) -> {
                    need[0] = Math.max(need[0], ground.applyAsInt(cx, cz) - climb.gain(Math.max(0, flown + (cx + 0.5 - x) * ux + (cz + 0.5 - z) * uz)));
                    return true;
                });
            }
            need[1] += len;
        }
        return need[0];
    }

    private static Relief counted(IntBinaryOperator ground, int[] looks) {
        return (x, z) -> {
            looks[0]++;
            return ground.applyAsInt(x, z);
        };
    }

    /** As the terrain survey gives it: each chunk with its highest column. */
    private static Relief topped(IntBinaryOperator ground, int[] looks) {
        return topped(ground, looks, new ArrayList<>());
    }

    private static Relief topped(IntBinaryOperator ground, int[] looks, List<Long> asked) {
        return new Relief.Survey((cx, cz) -> new Relief.Chunk() {
            {
                asked.add(key(cx, cz));
            }

            @Override
            public int applyAsInt(int x, int z) {
                looks[0]++;
                return ground.applyAsInt(x, z);
            }

            @Override
            public int top() {
                int top = Integer.MIN_VALUE;
                for (int i = 0; i < 256; i++) top = Math.max(top, ground.applyAsInt((cx << 4) + (i & 15), (cz << 4) + (i >> 4)));
                return top;
            }
        });
    }

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    /** Cross-track distance from a point to the nearest polyline segment onto which it projects; a single point uses a square. */
    private static double distance(double[] track, double px, double pz) {
        if (track.length == 2) return Math.max(Math.abs(px - track[0]), Math.abs(pz - track[1]));
        double best = Double.POSITIVE_INFINITY;
        for (int i = 0; i + 3 < track.length; i += 2) {
            double ax = track[i], az = track[i + 1], dx = track[i + 2] - ax, dz = track[i + 3] - az;
            double t = ((px - ax) * dx + (pz - az) * dz) / Math.max(1e-12, dx * dx + dz * dz);
            if (t >= 0 && t <= 1) best = Math.min(best, Math.hypot(px - ax - t * dx, pz - az - t * dz));
        }
        return best;
    }
}
