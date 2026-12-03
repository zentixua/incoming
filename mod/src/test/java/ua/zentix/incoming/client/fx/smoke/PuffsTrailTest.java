package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Smoke a moving thing leaves behind it ({@link Puffs#trail}: burning debris, a spent booster, a clod's dust, a strike's burning
 * drops) is a strip through its puffs: the strips hold the puffs' matter whole, their places along the matter run on with the
 * path, a run's ends taper to nothing, a puff leaves with its matter faded out, a source's trails never join, and all trails
 * together hold at most {@link Puffs#TRAIL_PUFFS} puffs.
 */
class PuffsTrailTest {
    /** Trail puffs count across sources: each check starts from none. */
    @BeforeEach
    void noTrails() {
        Puffs.forgetTrails();
    }

    /** One strip piece: its ends, matter (linear between ends), places along it, ends' depth across. */
    record Piece(double ax, double ay, double az, double bx, double by, double bz, double soot, double dust, double alongA, double alongB, double tauA,
                 double tauB) {}

    static List<Piece> frame(Puffs p, double seconds) {
        List<Piece> out = new ArrayList<>();
        p.emit(seconds, new SmokeGrid.Sink() {
            @Override
            public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                double water, float dustR, float dustG, float dustB, double kelvin, double rise) {
                throw new AssertionError("a trail lays strips, not clumps");
            }

            @Override
            public void strip(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                              double shb, double svb, double sootB, double dustB, float r, float g, float b, double kelvin, double rise,
                              double alongA, double alongB, double ageA, double ageB) {
                double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az)), k = SmokeGrid.dustK(r, g, b);
                double ta = (CloudModel.SOOT_K * sootA + k * dustA) / (Math.sqrt(2 * Math.PI * sha * sva));
                double tb = (CloudModel.SOOT_K * sootB + k * dustB) / (Math.sqrt(2 * Math.PI * shb * svb));
                out.add(new Piece(ax, ay, az, bx, by, bz, 0.5 * (sootA + sootB) * len, 0.5 * (dustA + dustB) * len, alongA, alongB, ta, tb));
            }
        });
        return out;
    }

    @Test
    void stripsHoldThePuffsMatterAndTaperAtTheEnds() {
        Puffs p = new Puffs(CloudModel.Air.STANDARD, 0.2f, 0.19f, 0.18f, 5).trail();
        double soot = 1e-4, total = 0;
        // a piece flying at ~10 m/s, a puff every 0.1 s
        for (int i = 0; i < 12; i++) {
            p.add(i, 20 - 0.2 * i, 0, 0.1 * i, 2e4, 600, 0.5, soot, 0, 0, Double.NaN);
            total += soot;
        }
        List<Piece> pieces = frame(p, 1.25);
        assertEquals(13, pieces.size(), "one strip through twelve puffs and a cap at each end");
        double sum = 0, along = -Double.MAX_VALUE;
        for (Piece c : pieces) {
            sum += c.soot();
            assertTrue(c.alongB() > c.alongA() && c.alongA() >= along, "places run on along the trail");
            along = c.alongA();
        }
        assertEquals(total, sum, 0.02 * total, "the strip holds the puffs' soot");
        assertEquals(0, pieces.getFirst().tauA(), 0, "the old end tapers to nothing");
        assertEquals(0, pieces.getLast().tauB(), 0, "the new end tapers to nothing");
    }

    @Test
    void aStillSourceStillLaysAColumnAndALonePuffIsAShortStrip() {
        Puffs p = new Puffs(CloudModel.Air.STANDARD, 0.6f, 0.58f, 0.55f, 6).trail();
        p.add(0, 0, 0, 0, 0, CloudModel.T_AIR_K, 0.3, 0, 2, 1, Double.NaN);
        List<Piece> one = frame(p, 0.2);
        assertEquals(2, one.size(), "a lone puff: two upright caps");
        double k = SmokeGrid.dustK(SmokeGrid.dustAlbedo(0.6f), SmokeGrid.dustAlbedo(0.58f), SmokeGrid.dustAlbedo(0.55f));
        assertEquals(2, (one.get(0).dust() + one.get(1).dust()) * k, 0.02, "its strip holds its extinction");
        p.add(0, 0, 0, 0.1, 0, CloudModel.T_AIR_K, 0.3, 0, 2, 1, Double.NaN);
        List<Piece> two = frame(p, 0.3);
        assertEquals(3, two.size(), "two puffs at one spot are one piece between two caps");
        Piece middle = two.get(1);
        assertEquals(Puffs.CHAIN_FLOW * 0.1, middle.alongB() - middle.alongA(), 1e-9, "the gas leaving it moves the place along");
    }

    /** The depth across at the old end's node (the first piece's inner end) the frame before each puff leaves. */
    private static double[] endsAtExpiry(Puffs p, double fedUntil, double step, DoubleConsumer feed) {
        for (double t = 0; t < fedUntil; t += step) feed.accept(t);
        double worst = 0, sum = 0;
        int drops = 0, was = p.size();
        double before = Double.NaN;
        for (double t = fedUntil + 0.05; t < fedUntil + 600 && p.size() > 0; t += 0.05) {
            List<Piece> pieces = frame(p, t);
            if (p.size() < was && !Double.isNaN(before)) {
                drops++;
                sum += before;
                worst = Math.max(worst, before);
            }
            was = p.size();
            before = pieces.isEmpty() ? Double.NaN : pieces.getFirst().tauB();
        }
        return new double[]{drops, sum / Math.max(drops, 1), worst};
    }

    /**
     * Review probe of round 1: a dense strip's old end was cut while still visible each time its puff left (depth across 2.99 at
     * the top of a burning piece lying still, 0.22 behind a falling spent booster): now the leaving puff's matter has faded out.
     */
    @Test
    void puffsLeaveWithTheirMatterFadedOut() {
        Puffs still = new Puffs(CloudModel.Air.STANDARD, 0.2f, 0.19f, 0.18f, 1).trail();
        double watts = FirePlume.BLOCK_WATTS * 0.1;
        double[] a = endsAtExpiry(still, 10, 0.1, t -> still.add(0, 1, 0, t, FirePlume.CONVECTIVE * watts, CloudModel.T_AIR_K + 300, 0.5,
                FirePlume.SOOT_PER_JOULE * watts, 0, 0, Double.NaN));
        Puffs spent = new Puffs(CloudModel.Air.STANDARD, 0.60f, 0.58f, 0.55f, 2).trail();
        double[] b = endsAtExpiry(spent, 3.5, 0.1, t -> spent.add(0, 400 - 20 * t, 0, t, 0, CloudModel.T_AIR_K, 0.3, 0, 25 * 0.1, 1, Double.NaN));
        System.out.printf(java.util.Locale.ROOT, "TRAILEND still piece: %d expiries, old-end depth mean %.4f worst %.4f; spent booster: %d, mean %.4f worst %.4f%n",
                (int) a[0], a[1], a[2], (int) b[0], b[1], b[2]);
        assertTrue(a[0] > 50 && b[0] > 20, "the puffs leave");
        assertTrue(a[2] <= CloudModel.SEEN, "a burning piece's column: the leaving end at most the visibility threshold, " + a[2]);
        assertTrue(b[2] <= CloudModel.SEEN, "a spent booster's trail: the leaving end at most the visibility threshold, " + b[2]);
    }

    @Test
    void aSourcesTrailsNeverJoin() {
        Puffs p = new Puffs(CloudModel.Air.STANDARD, 0.2f, 0.19f, 0.18f, 7).trail();
        // two drops a metre apart, their puffs interleaved in birth order
        for (int i = 0; i < 5; i++) {
            p.add(0, i, 10, 0, 0.1 * i, 1e4, 600, 0.3, 1e-4, 0, 0, Double.NaN);
            p.add(1, i, 10, 1, 0.1 * i, 1e4, 600, 0.3, 1e-4, 0, 0, Double.NaN);
        }
        for (Piece c : frame(p, 0.6)) assertTrue(Math.abs(c.bz() - c.az()) < 0.5, "a piece stays within its own trail: " + c);
    }

    @Test
    void allTrailsTogetherHoldAtMostTheirShare() {
        Puffs.forgetTrails();
        try {
            List<Puffs> raid = new ArrayList<>();
            for (int s = 0; s < 40; s++) {
                Puffs p = new Puffs(CloudModel.Air.STANDARD, 0.2f, 0.19f, 0.18f, s).trail();
                raid.add(p);
                for (int i = 0; i < 100; i++) p.add(i % 20, s * 50 + i, 5, 0, 0.01 * i, 1e4, 600, 0.3, 1e-4, 0, 0, Double.NaN);
            }
            int live = raid.stream().mapToInt(Puffs::size).sum();
            assertEquals(Puffs.TRAIL_PUFFS, live, "a full count refuses new puffs");
            assertEquals(live, Puffs.trailPuffs());
            raid.getFirst().end();
            assertEquals(live - 100, Puffs.trailPuffs(), "a source that ends gives its puffs back");
        } finally {
            Puffs.forgetTrails();
        }
    }
}
