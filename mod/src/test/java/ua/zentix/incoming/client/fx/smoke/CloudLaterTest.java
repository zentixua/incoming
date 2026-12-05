package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.LocalWind;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A cloud whose ground dust is built off the client thread ({@link CloudModel#later}) is the cloud built at once: the same lives
 * and the same clumps at every age, bit for bit, while terrain is read only on the thread that asked for the cloud.
 */
class CloudLaterTest {
    private static final double[] AGES = {.02, .1, .4, 1, 3, 10, 30, 120, 600, 1800};
    private static final CloudModel.Air AIR = new CloudModel.Air(.01, 4, -3, .2, 3, .5, new LocalWind(0, 0, 20, 10, 1, 2, .1, 80));

    /** A town: streets 7 m wide every 24 m between houses 9 m high, the blast 1 m below its street. */
    private static double town(double x, double z) {
        return Math.floorMod((int) Math.floor(x + 3), 24) < 7 || Math.floorMod((int) Math.floor(z - 5), 24) < 7 ? -1 : 8;
    }

    /** Mixed surroundings by sector: loose, turf and hard ground at street and roof heights, the relief {@code relief}. */
    private static GroundDust.Ground around(GroundDust.Relief relief) {
        int bands = GroundDust.BANDS.length;
        double[][] loose = new double[GroundDust.SECTORS][bands], covered = new double[GroundDust.SECTORS][bands],
                hard = new double[GroundDust.SECTORS][bands], height = new double[GroundDust.SECTORS][bands];
        for (int k = 0; k < GroundDust.SECTORS; k++)
            for (int b = 0; b < bands; b++) {
                switch ((k + b) % 3) {
                    case 0 -> loose[k][b] = 1;
                    case 1 -> covered[k][b] = 1;
                    default -> hard[k][b] = 1;
                }
                height[k][b] = (k * 7 + b) % 4 == 0 ? 8 : (k + b) % 5 == 0 ? Double.NaN : -1;
            }
        return new GroundDust.Ground(loose, covered, hard, height, relief);
    }

    private record Case(String name, Function<GroundDust.Ground, CloudModel> now, Function<GroundDust.Ground, CloudModel> later) {}

    private static List<Case> cases(java.util.concurrent.Executor worker) {
        BlastSource grad = BlastSource.of(WeaponType.ROCKET, false), shahed = BlastSource.of(WeaponType.DRONE, false),
                missile = BlastSource.of(WeaponType.MISSILE, false), sam = BlastSource.air(20), bomb = BlastSource.buried(60, 64);
        BlastTarget soil = BlastTarget.of(GroundMaterial.DIRT, grad.chargeKg(), 0), roof = BlastTarget.of(GroundMaterial.STONE, false, 0.4, 2),
                water = BlastTarget.of(GroundMaterial.WATER, missile.chargeKg(), 0), air = BlastTarget.of(GroundMaterial.STONE, sam.chargeKg(), 30);
        var law = BlastSource.law(60, 64);
        return List.of(
                new Case("grad on soil", g -> new CloudModel(grad, AIR, soil, 0, g), g -> CloudModel.later(grad, AIR, soil, 0, g, worker)),
                new Case("shahed on a roof", g -> new CloudModel(shahed, AIR, roof, 0, g), g -> CloudModel.later(shahed, AIR, roof, 0, g, worker)),
                new Case("missile in water", g -> new CloudModel(missile, AIR, water, 0, g), g -> CloudModel.later(missile, AIR, water, 0, g, worker)),
                new Case("sam airburst", g -> new CloudModel(sam, AIR, air, 30, g), g -> CloudModel.later(sam, AIR, air, 30, g, worker)),
                new Case("bomb breach", g -> CloudModel.buried(bomb, AIR, law, false, g), g -> CloudModel.buried(bomb, AIR, law, false, g, worker)));
    }

    @Test
    void workerBuildsTheSameCloudAndReadsNoTerrain() throws Exception {
        Thread client = Thread.currentThread();
        int[] offThread = {0}, reads = {0};
        GroundDust.Relief relief = (x, z) -> {
            if (Thread.currentThread() != client) offThread[0]++;
            reads[0]++;
            return town(x, z);
        };
        ExecutorService worker = Executors.newSingleThreadExecutor();
        try {
            int here = CloudModel.builtHere;
            for (Case c : cases(worker)) {
                CloudModel now = c.now.apply(around(relief)), later = c.later.apply(around(relief));
                long until = System.nanoTime() + 60_000_000_000L;
                while (!later.settle()) {
                    assertTrue(System.nanoTime() < until, c.name + ": worker never finished");
                    Thread.sleep(1);
                }
                assertSame(c.name, now, later);
            }
            assertEquals(here, CloudModel.builtHere, "every build came from the worker (no relief point missing)");
            assertEquals(0, offThread[0], "terrain is read only on the client thread");
            assertTrue(reads[0] > 0);
        } finally {
            worker.shutdownNow();
        }
    }

    @Test
    void pendingCloudHasItsBallAtOnceAndItsDustWhenAdopted() {
        List<Runnable> held = new ArrayList<>();
        BlastSource grad = BlastSource.of(WeaponType.ROCKET, false);
        BlastTarget soil = BlastTarget.of(GroundMaterial.DIRT, grad.chargeKg(), 0);
        CloudModel later = CloudModel.later(grad, AIR, soil, 0, around(CloudLaterTest::town), held::add);
        CloudModel now = new CloudModel(grad, AIR, soil, 0, around(CloudLaterTest::town));
        assertFalse(later.ready());
        assertFalse(later.settle(), "not built yet");
        assertTrue(Double.isNaN(later.life()));
        // the flash, ball and rise need no ground dust
        assertEquals(now.fireSeconds, later.fireSeconds, 0);
        assertEquals(now.ballRadius(.1), later.ballRadius(.1), 0);
        assertEquals(now.height(2), later.height(2), 0);
        assertEquals(now.waterSoot(.1), later.waterSoot(.1), 0);
        assertEquals(1, held.size());
        held.getFirst().run();
        assertTrue(later.settle());
        assertTrue(later.ready());
        assertSame("adopted", now, later);
    }

    @Test
    void refusedOrCancelledBuildIsBuiltOnTheClientThread() {
        BlastSource shahed = BlastSource.of(WeaponType.DRONE, false);
        BlastTarget roof = BlastTarget.of(GroundMaterial.STONE, false, 0.4, 2);
        CloudModel now = new CloudModel(shahed, AIR, roof, 0, around(CloudLaterTest::town));
        int here = CloudModel.builtHere;
        CloudModel refused = CloudModel.later(shahed, AIR, roof, 0, around(CloudLaterTest::town), task -> {
            throw new RejectedExecutionException("shut down");
        });
        assertTrue(refused.settle());
        assertSame("refused", now, refused);
        List<Runnable> held = new ArrayList<>();
        CloudModel cancelled = CloudModel.later(shahed, AIR, roof, 0, around(CloudLaterTest::town), held::add);
        cancelled.cancel();
        held.getFirst().run();
        assertTrue(cancelled.settle());
        assertSame("cancelled", now, cancelled);
        assertEquals(here + 2, CloudModel.builtHere);
    }

    @Test
    void cancelledBuildIsSettledOnlyWhenItsTaskEnds() {
        BlastSource grad = BlastSource.of(WeaponType.ROCKET, false);
        BlastTarget soil = BlastTarget.of(GroundMaterial.DIRT, grad.chargeKg(), 0);
        CloudModel now = new CloudModel(grad, AIR, soil, 0, around(CloudLaterTest::town));
        List<Runnable> held = new ArrayList<>();
        CloudModel cancelled = CloudModel.later(grad, AIR, soil, 0, around(CloudLaterTest::town), held::add);
        cancelled.cancel();
        // the worker has not run its task: its snapshot stays until it has (released under a running build, it would read
        // live terrain off the client thread)
        assertFalse(cancelled.settle());
        assertFalse(cancelled.ready());
        held.getFirst().run();
        assertTrue(cancelled.settle());
        assertSame("cancelled, then settled", now, cancelled);
    }

    @Test
    void overdueCloudIsBuiltHereAndItsWorkerBuildDiscarded() {
        BlastSource shahed = BlastSource.of(WeaponType.DRONE, false);
        BlastTarget roof = BlastTarget.of(GroundMaterial.STONE, false, 0.4, 2);
        CloudModel now = new CloudModel(shahed, AIR, roof, 0, around(CloudLaterTest::town));
        int here = CloudModel.builtHere;
        long builds = CloudModel.WORKER_BUILDS.sum();
        List<Runnable> held = new ArrayList<>();
        CloudModel overdue = CloudModel.later(shahed, AIR, roof, 0, around(CloudLaterTest::town), held::add);
        overdue.settleHere();
        assertTrue(overdue.ready());
        assertSame("built here past its deadline", now, overdue);
        held.getFirst().run();
        assertTrue(overdue.settle());
        assertEquals(here + 1, CloudModel.builtHere);
        assertEquals(builds, CloudModel.WORKER_BUILDS.sum(), "a skipped build is not counted as a worker build");
    }

    @Test
    void openGroundReadsNoReachPoints() {
        int[] town = {0}, open = {0};
        GroundDust.Snapshot street = GroundDust.sample(20, 0, (x, z) -> {
            town[0]++;
            return town(x, z);
        });
        GroundDust.Snapshot field = GroundDust.sample(20, 0, (x, z) -> {
            open[0]++;
            return -1;
        });
        assertEquals(open[0], field.size());
        assertTrue(3 * field.size() < street.size(), "open " + field.size() + " against street " + street.size());
        // the worker builds an open field's skirt from those points alone
        BlastSource grad = BlastSource.of(WeaponType.ROCKET, false);
        BlastTarget soil = BlastTarget.of(GroundMaterial.DIRT, grad.chargeKg(), 0);
        int here = CloudModel.builtHere;
        CloudModel later = CloudModel.later(grad, AIR, soil, 0, around((x, z) -> -1), Runnable::run);
        assertTrue(later.settle());
        assertEquals(here, CloudModel.builtHere, "no relief point missing on open ground");
        assertSame("open field", new CloudModel(grad, AIR, soil, 0, around((x, z) -> -1)), later);
    }

    @Test
    void snapshotAnswersReadPointsOnlyUntilReleased() {
        int[] reads = {0};
        GroundDust.Snapshot s = GroundDust.sample(20, 0, (x, z) -> {
            reads[0]++;
            return town(x, z);
        });
        assertEquals(reads[0], s.size(), "each point read once");
        assertTrue(s.size() > 1000);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> s.at(1234.5, 0.25));
        s.release();
        assertEquals(town(1234.5, 0.25), s.at(1234.5, 0.25), 0, "the live relief after release");
        assertEquals(0, GroundDust.sample(0, 0, (x, z) -> { throw new AssertionError(); }).size(), "no skirt, no reads");
    }

    /** Same lives and the same clumps (every number, bit for bit) at {@link #AGES}, the low dust included. */
    private static void assertSame(String name, CloudModel a, CloudModel b) {
        assertEquals(a.life(), b.life(), 0, name + ": life");
        assertEquals(a.capLife(), b.capLife(), 0, name + ": cap life");
        assertEquals(a.groundLife(), b.groundLife(), 0, name + ": ground life");
        for (double t : AGES) {
            assertArrayEquals(clumps(a, t), clumps(b, t), name + ": clumps at " + t + " s");
            assertEquals(a.tau(t), b.tau(t), 0, name + ": tau at " + t + " s");
            assertEquals(a.capMatterShare(t), b.capMatterShare(t), 0, name + ": matter share at " + t + " s");
        }
    }

    private static long[] clumps(CloudModel m, double t) {
        List<Long> out = new ArrayList<>();
        m.blobs(t, new CloudModel.Blobs() {
            private void add(double... v) {
                for (double d : v) out.add(Double.doubleToRawLongBits(d));
            }

            @Override
            public void slot(int id) {
                add(-1, id);
            }

            @Override
            public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double kelvin, double rise) {
                add(0, x, y, z, sh, sv, soot, dust, water, kelvin, rise);
            }

            @Override
            public void ground(double x, double y, double z, double sh, double sv, double dust, double kelvin) {
                add(1, x, y, z, sh, sv, dust, kelvin);
            }

            @Override
            public void crushed(double x, double y, double z, double sh, double sv, double dust, double kelvin) {
                add(2, x, y, z, sh, sv, dust, kelvin);
            }

            @Override
            public void tube(double ax, double ay, double az, double sa, double massA, double bx, double by, double bz, double sb, double massB,
                             double kelvin, double rise) {
                add(3, ax, ay, az, sa, massA, bx, by, bz, sb, massB, kelvin, rise);
            }

            @Override
            public void stem(double ax, double ay, double az, double sa, double sootA, double dustA, double bx, double by, double bz, double sb,
                             double sootB, double dustB, double kelvin, double rise) {
                add(4, ax, ay, az, sa, sootA, dustA, bx, by, bz, sb, sootB, dustB, kelvin, rise);
            }
        });
        return out.stream().mapToLong(Long::longValue).toArray();
    }
}
