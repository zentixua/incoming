package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.base.api.SiteAir;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.RibbonNoise;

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

    /** One strip piece: its ends, matter (linear between ends), places along it, ends' depth across. */
    record Piece(double ax, double ay, double az, double bx, double by, double bz, double soot, double dust, double alongA, double alongB, double tauA,
                 double tauB, double sigma) {
        double length() {
            return Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
        }
    }

    static List<Piece> frame(Puffs p, double seconds) {
        List<Piece> out = new ArrayList<>();
        p.draw(seconds, (ax, ay, az, sa, sootA, dustA, bx, by, bz, sb, sootB, dustB, r, g, b, alongA, alongB, ageA, ageB) -> {
            double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az)), k = SmokeOptics.dustK(r, g, b);
            double ta = (CloudModel.SOOT_K * sootA + k * dustA) / (Math.sqrt(2 * Math.PI) * sa), tb = (CloudModel.SOOT_K * sootB + k * dustB) / (Math.sqrt(2 * Math.PI) * sb);
            out.add(new Piece(ax, ay, az, bx, by, bz, 0.5 * (sootA + sootB) * len, 0.5 * (dustA + dustB) * len, alongA, alongB, ta, tb, Math.min(sa, sb)));
        });
        return out;
    }

    @Test
    void stripsHoldThePuffsMatterAndTaperAtTheEnds() {
        Puffs p = new Puffs(SiteAir.STANDARD, 0.2f, 0.19f, 0.18f, 5);
        double soot = 1e-4, total = 0;
        // a piece flying at ~10 m/s, a puff every 0.1 s
        for (int i = 0; i < 12; i++) {
            p.add(i, 20 - 0.2 * i, 0, 0.1 * i, 2e4, 600, 0.5, soot, 0, 0, Double.NaN);
            total += soot;
        }
        List<Piece> pieces = frame(p, 1.25);
        int end = RibbonNoise.END_PIECES;
        assertTrue(pieces.size() >= 2 * end + 1 && pieces.size() <= 2 * end + 11, "one strip through twelve puffs and an end at each end: " + pieces.size());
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
        Puffs p = new Puffs(SiteAir.STANDARD, 0.6f, 0.58f, 0.55f, 6);
        p.add(0, 0, 0, 0, 0, CloudModel.T_AIR_K, 0.3, 0, 2, 1, Double.NaN);
        List<Piece> one = frame(p, 0.2);
        int end = RibbonNoise.END_PIECES;
        assertEquals(2 * end, one.size(), "a lone puff: two upright ends");
        double k = SmokeOptics.dustK(SmokeOptics.dustAlbedo(0.6f), SmokeOptics.dustAlbedo(0.58f), SmokeOptics.dustAlbedo(0.55f));
        assertEquals(2, one.stream().mapToDouble(Piece::dust).sum() * k, 0.02, "its strip holds its extinction");
        for (Piece c : one) assertEquals(0, c.ax() * c.ax() + c.az() * c.az() + c.bx() * c.bx() + c.bz() * c.bz(), 1e-12, "upright");
        p.add(0, 0, 0, 0.1, 0, CloudModel.T_AIR_K, 0.3, 0, 2, 1, Double.NaN);
        List<Piece> two = frame(p, 0.3);
        assertEquals(2 * end + 1, two.size(), "two puffs at one spot are one piece between two ends");
        Piece middle = two.get(end);
        assertEquals(Puffs.CHAIN_FLOW * 0.1, middle.alongB() - middle.alongA(), 1e-9, "the gas leaving it moves the place along");
    }

    /** A shed trail grows out of its thing: no ball before its second puff, and its newest end holds next to nothing. */
    @Test
    void aRisingTrailStartsWithoutABallAndThinsTowardItsThing() {
        Puffs p = new Puffs(SiteAir.STANDARD, 0.6f, 0.58f, 0.55f, 8).rising(0.25);
        for (int i = 0; i < 5; i++) {
            p.add(2.5 * i, 0, 0, 0.1 * i, 0, CloudModel.T_AIR_K, 0.3, 0, 1.2, 1, Double.NaN);
            if (i == 0) assertTrue(frame(p, 0.05).isEmpty(), "the first puff alone draws no ball");
        }
        List<Piece> pieces = frame(p, 0.4);
        double newest = pieces.stream().filter(c -> c.bx() > 9.9).mapToDouble(Piece::tauB).max().orElseThrow();
        double body = pieces.stream().mapToDouble(Piece::tauA).max().orElseThrow();
        assertTrue(newest < 0.05 * body, "the newest end is thin: " + newest + " of " + body);
        double k = SmokeOptics.dustK(SmokeOptics.dustAlbedo(0.6f), SmokeOptics.dustAlbedo(0.58f), SmokeOptics.dustAlbedo(0.55f));
        assertEquals(5 * 1.2, frame(p, 0.7).stream().mapToDouble(Piece::dust).sum() * k, 0.15, "risen, it holds all it was given");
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
            List<Piece> pieces = frame(p, now[0]);
            assertEquals(held, p.size(), "the thing's own node does not stay");
            if (now[0] < 0.2) continue;
            Piece last = pieces.stream().max(java.util.Comparator.comparingDouble(Piece::alongB)).orElseThrow();
            assertEquals(25 * now[0], pieces.stream().mapToDouble(Piece::bx).filter(x -> x <= 25 * now[0] + 1e-6).max().orElseThrow(), 1e-6, "the trail reaches the thing at " + now[0]);
            assertEquals(0, last.tauB(), 1e-6, "with nothing in it yet");
        }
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
     * No piece of a run is shorter than its own drawn width, but where the run ends (pieces between puffs metres apart are
     * slivers across a 3–5σ wide strip, fanning out from one point in a burning piece's column or a slow fall).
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
            List<Piece> pieces = frame(p, 10);
            int inner = 0, short_ = 0, end = RibbonNoise.END_PIECES;
            // a run's ends are its first and last END_PIECES pieces (a tube's end, RibbonNoise.endAt)
            for (int i = end; i < pieces.size() - end; i++) {
                Piece c = pieces.get(i);
                inner++;
                if (c.length() < 0.5 * Puffs.PIECE_WIDTHS * c.sigma()) short_++;
            }
            assertTrue(inner > 0, "inner pieces drawn");
            // a run's last piece may be short (its end node is kept); every other is at least a grid step
            assertTrue(short_ <= 1, short_ + " of " + inner + " pieces shorter than the trail is wide");
        }
    }

    /**
     * A run's end is a tube's end: its depth falls along it as across it, the Gaussian out to the strip's edge, never a straight
     * cut (a depth linear to nothing over 2σ reaches opacity 0.63 a fifth of the way in on a dense trail).
     */
    @Test
    void aRunEndsAsATubeEnds() {
        Puffs p = new Puffs(SiteAir.STANDARD, 0.2f, 0.19f, 0.18f, 5);
        for (int i = 0; i < 12; i++) p.add(i, 20 - 0.2 * i, 0, 0.1 * i, 2e4, 600, 0.5, 1e-3, 0, 0, Double.NaN);
        List<Piece> pieces = frame(p, 1.25);
        int end = RibbonNoise.END_PIECES;
        Piece first = pieces.get(end), last = pieces.get(pieces.size() - end - 1);
        for (int k = 0; k < end; k++) {
            Piece c = pieces.get(k), d = pieces.get(pieces.size() - 1 - k);
            double tau = first.tauA(), x = RibbonNoise.endAt(end - k, tau), share = RibbonNoise.endShare(end - k, tau);
            assertEquals(tau * share, c.tauA(), 1e-3 * tau + 1e-12, "old end's depth at " + x + " σ");
            assertEquals(last.tauB() * RibbonNoise.endShare(end - k, last.tauB()), d.tauB(), 1e-3 * last.tauB() + 1e-12, "new end's depth");
        }
        assertTrue(first.tauA() > 1, "a dense trail: " + first.tauA());
        // opacity steps no more than 0.75 between neighbouring end nodes, and the end no longer than the strip's edge (where its
        // opacity follows the Gaussian: TubeEndTest.endFadesAsTheGaussianAtEveryDepth)
        double drawn = 0;
        for (int k = 0; k < end; k++) {
            Piece c = pieces.get(k);
            assertTrue(Math.abs(Math.exp(-c.tauB()) - Math.exp(-c.tauA())) < 0.75, "end piece " + k + ": " + c);
            drawn += c.length();
        }
        double tau0 = pieces.get(end).tauA();
        assertEquals(RibbonNoise.edge(tau0) * pieces.get(0).sigma(), drawn, 1e-3 * drawn, "the end reaches the strip's edge");
        assertEquals(0, pieces.getFirst().tauA(), 0);
        assertEquals(0, pieces.getLast().tauB(), 0);
    }

    @Test
    void aSourcesTrailsNeverJoin() {
        Puffs p = new Puffs(SiteAir.STANDARD, 0.2f, 0.19f, 0.18f, 7);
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
