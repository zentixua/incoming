package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.base.api.SiteAir;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Smoke a moving thing leaves behind it ({@link Puffs}: burning debris, a spent booster, a clod's dust, a strike's burning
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

    private static List<LaidLines.Line> frame(Puffs p, double seconds) {
        return LaidLines.of(p, seconds);
    }

    @Test
    void linesHoldThePuffsMatterAndRunOn() {
        Puffs p = new Puffs(SiteAir.STANDARD, 0.2f, 0.19f, 0.18f, 5);
        double soot = 1e-4, total = 0;
        // a piece flying at ~10 m/s, a puff every 0.1 s
        for (int i = 0; i < 12; i++) {
            p.add(i, 20 - 0.2 * i, 0, 0.1 * i, 2e4, 600, 0.5, soot, 0, 0, Double.NaN);
            total += soot;
        }
        List<LaidLines.Line> lines = frame(p, 1.25);
        assertTrue(lines.size() >= 1 && lines.size() <= 11, "one trail through twelve puffs: " + lines.size());
        assertEquals(CloudModel.SOOT_K * total, LaidLines.matter(lines), 0.02 * CloudModel.SOOT_K * total, "it holds the puffs' soot");
        for (int k = 1; k < lines.size(); k++) {
            ThinSmoke.End a = lines.get(k - 1).b(), b = lines.get(k).a();
            assertEquals(0, Math.abs(a.x - b.x) + Math.abs(a.y - b.y) + Math.abs(a.sigma - b.sigma) + Math.abs(a.extinction - b.extinction), 1e-9, "each line begins as the last ends");
        }
    }

    @Test
    void aStillSourceStillLaysAColumnAndALonePuffIsABall() {
        Puffs p = new Puffs(SiteAir.STANDARD, 0.6f, 0.58f, 0.55f, 6);
        p.add(0, 0, 0, 0, 0, CloudModel.T_AIR_K, 0.3, 0, 2, 1, Double.NaN);
        List<LaidLines.Line> one = frame(p, 0.2);
        assertEquals(1, one.size(), "a lone puff: a ball");
        assertEquals(2, LaidLines.matter(one), 0.01, "it holds its extinction");
        p.add(0, 0, 0, 0.1, 0, CloudModel.T_AIR_K, 0.3, 0, 2, 1, Double.NaN);
        List<LaidLines.Line> two = frame(p, 0.3);
        assertEquals(1, two.size(), "two puffs at one spot are one line");
        assertEquals(Puffs.CHAIN_FLOW * 0.1, two.getFirst().b().bornY - two.getFirst().a().bornY, 1e-9, "the gas leaving it moves the place in the noise along");
    }

    /** A shed trail grows out of its thing: no ball before its second puff, and its newest end holds next to nothing. */
    @Test
    void aRisingTrailStartsWithoutABallAndThinsTowardItsThing() {
        Puffs p = new Puffs(SiteAir.STANDARD, 0.6f, 0.58f, 0.55f, 8).rising(0.25);
        for (int i = 0; i < 5; i++) {
            p.add(2.5 * i, 0, 0, 0.1 * i, 0, CloudModel.T_AIR_K, 0.3, 0, 1.2, 1, Double.NaN);
            if (i == 0) assertTrue(frame(p, 0.05).isEmpty(), "the first puff alone draws no ball");
        }
        List<LaidLines.Line> pieces = frame(p, 0.4);
        double newest = pieces.stream().filter(c -> c.b().x > 9.9).mapToDouble(c -> LaidLines.depth(c.b())).max().orElseThrow();
        double body = pieces.stream().mapToDouble(c -> LaidLines.depth(c.a())).max().orElseThrow();
        assertTrue(newest < 0.05 * body, "the newest end is thin: " + newest + " of " + body);
        assertEquals(5 * 1.2, LaidLines.matter(frame(p, 0.7)), 0.15, "risen, it holds all it was given");
    }

    /** Between two puffs a trail's end goes with the thing that sheds it, holding nothing there: it neither lags nor jumps. */
    @Test
    void aTrailReachesTheThingThatShedsIt() {
        double[] now = {0};
        Puffs p = new Puffs(SiteAir.STANDARD, 0.6f, 0.58f, 0.55f, 9).rising(0.25).from(() -> new double[]{25 * now[0], 0, 0});
        double fed = 0;
        for (; now[0] < 0.8; now[0] += 0.0125) {
            if (now[0] >= fed) {
                p.add(25 * fed, 0, 0, fed, 0, CloudModel.T_AIR_K, 0.3, 0, 1.2, 1, Double.NaN);
                fed += 0.1;
            }
            int held = p.size();
            List<LaidLines.Line> pieces = frame(p, now[0]);
            assertEquals(held, p.size(), "the thing's own node does not stay");
            if (now[0] < 0.2) continue;
            LaidLines.Line last = pieces.stream().max(java.util.Comparator.comparingDouble(c -> c.b().x)).orElseThrow();
            assertEquals(25 * now[0], pieces.stream().mapToDouble(c -> c.b().x).filter(x -> x <= 25 * now[0] + 1e-6).max().orElseThrow(), 1e-6, "the trail reaches the thing at " + now[0]);
            assertEquals(0, LaidLines.depth(last.b()), 1e-6, "with nothing in it yet");
        }
    }

    /** The depth across at the old end's node the frame before each puff leaves. */
    private static double[] endsAtExpiry(Puffs p, double fedUntil, double step, DoubleConsumer feed) {
        for (double t = 0; t < fedUntil; t += step) feed.accept(t);
        double worst = 0, sum = 0;
        int drops = 0, was = p.size();
        double before = Double.NaN;
        for (double t = fedUntil + 0.05; t < fedUntil + 600 && p.size() > 0; t += 0.05) {
            List<LaidLines.Line> pieces = frame(p, t);
            if (p.size() < was && !Double.isNaN(before)) {
                drops++;
                sum += before;
                worst = Math.max(worst, before);
            }
            was = p.size();
            before = pieces.isEmpty() ? Double.NaN : LaidLines.depth(pieces.getFirst().a());
        }
        return new double[]{drops, sum / Math.max(drops, 1), worst};
    }

    /**
     * A dense strip's old end is never cut while still visible when its puff leaves (a cut there takes off depth across 2.99 at
     * the top of a burning piece lying still, 0.22 behind a falling spent booster): the leaving puff's matter has faded out.
     */
    @Test
    void puffsLeaveWithTheirMatterFadedOut() {
        Puffs still = new Puffs(SiteAir.STANDARD, 0.2f, 0.19f, 0.18f, 1);
        double watts = FirePlume.BLOCK_WATTS * 0.1;
        double[] a = endsAtExpiry(still, 10, 0.1, t -> still.add(0, 1, 0, t, FirePlume.CONVECTIVE * watts, CloudModel.T_AIR_K + 300, 0.5,
                FirePlume.SOOT_PER_JOULE * watts, 0, 0, Double.NaN));
        Puffs spent = new Puffs(SiteAir.STANDARD, 0.60f, 0.58f, 0.55f, 2);
        double[] b = endsAtExpiry(spent, 3.5, 0.1, t -> spent.add(0, 400 - 20 * t, 0, t, 0, CloudModel.T_AIR_K, 0.3, 0, 25 * 0.1, 1, Double.NaN));
        System.out.printf(java.util.Locale.ROOT, "TRAILEND still piece: %d expiries, old-end depth mean %.4f worst %.4f; spent booster: %d, mean %.4f worst %.4f%n",
                (int) a[0], a[1], a[2], (int) b[0], b[1], b[2]);
        assertTrue(a[0] > 50 && b[0] > 20, "the puffs leave");
        assertTrue(a[2] <= CloudModel.SEEN, "a burning piece's column: the leaving end at most the visibility threshold, " + a[2]);
        assertTrue(b[2] <= CloudModel.SEEN, "a spent booster's trail: the leaving end at most the visibility threshold, " + b[2]);
    }

    /**
     * No piece of a run is shorter than its own drawn width, but where the run ends (pieces between puffs metres apart lie
     * over each other many deep).
     */
    @Test
    void piecesAreNoShorterThanTheTrailIsWide() {
        Puffs still = new Puffs(SiteAir.STANDARD, 0.2f, 0.19f, 0.18f, 11);
        double watts = FirePlume.BLOCK_WATTS * 0.1;
        for (double t = 0; t < 10; t += 0.1)
            still.add(0, 1, 0, t, FirePlume.CONVECTIVE * watts, CloudModel.T_AIR_K + 300, 0.5, FirePlume.SOOT_PER_JOULE * watts, 0, 0, Double.NaN);
        Puffs spent = new Puffs(SiteAir.STANDARD, 0.60f, 0.58f, 0.55f, 12);
        for (double t = 0; t < 3.5; t += 0.1) spent.add(0, 400 - 20 * t, 0, t, 0, CloudModel.T_AIR_K, 0.3, 0, 25 * 0.1, 1, Double.NaN);
        for (Puffs p : List.of(still, spent)) {
            List<LaidLines.Line> pieces = frame(p, 10);
            int inner = 0, short_ = 0;
            for (LaidLines.Line c : pieces) {
                inner++;
                if (c.length() < 0.5 * Puffs.PIECE_WIDTHS * Math.min(c.a().sigma, c.b().sigma)) short_++;
            }
            assertTrue(inner > 0, "inner pieces drawn");
            // a run's last piece may be short (its end node is kept); every other is at least a grid step
            assertTrue(short_ <= 1, short_ + " of " + inner + " pieces shorter than the trail is wide");
        }
    }

    @Test
    void aSourcesTrailsNeverJoin() {
        Puffs p = new Puffs(SiteAir.STANDARD, 0.2f, 0.19f, 0.18f, 7);
        // two drops a metre apart, their puffs interleaved in birth order
        for (int i = 0; i < 5; i++) {
            p.add(0, i, 10, 0, 0.1 * i, 1e4, 600, 0.3, 1e-4, 0, 0, Double.NaN);
            p.add(1, i, 10, 1, 0.1 * i, 1e4, 600, 0.3, 1e-4, 0, 0, Double.NaN);
        }
        for (LaidLines.Line c : frame(p, 0.6)) assertTrue(Math.abs(c.b().z - c.a().z) < 0.5, "a piece stays within its own trail: " + c);
    }

    @Test
    void allTrailsTogetherHoldAtMostTheirShare() {
        Puffs.forgetTrails();
        try {
            List<Puffs> raid = new ArrayList<>();
            for (int s = 0; s < 40; s++) {
                Puffs p = new Puffs(SiteAir.STANDARD, 0.2f, 0.19f, 0.18f, s);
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
