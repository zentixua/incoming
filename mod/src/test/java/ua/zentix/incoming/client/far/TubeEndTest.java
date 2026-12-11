package ua.zentix.incoming.client.far;

import ua.zentix.incoming.client.fx.layer.RibbonNoise;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A trail's ribbon where it ends, from the Grad-and-SAM film's fixed camera 8 s after the SAM's launch (eye-relative ends as the
 * game laid them): the launcher's broad first puff (σ 7 m) runs into the trail (σ 3.4 m) 25 m on, seen 31° off its axis. As a
 * strip the piece is a trapezoid 35 m wide at the puff and 14 m long on screen; the tube's end beyond the puff is cut along the
 * trapezoid's wide side, a straight edge across the smoke.
 */
class TubeEndTest {
    private static final double FAR = 745;

    private static FarSprites.End end(double x, double y, double z, double sigma, double tau) {
        FarSprites.End e = new FarSprites.End();
        e.x = x;
        e.y = y;
        e.z = z;
        e.sigma = sigma;
        e.tau = tau;
        e.share = 0.98f;
        return e;
    }

    @Test
    void aConeAtATubesEndSeenNearlyAlongIsItsDisc() {
        FarSprites.End puff = end(87, 21, -46, 7.0, 2.94), next = end(110, 10, -58, 3.4, 2.58);
        double run = FarSprites.RibbonShape.stripShare(FAR, puff, next);
        puff.tip = true;
        double tip = FarSprites.RibbonShape.stripShare(FAR, puff, next);
        System.out.printf(java.util.Locale.ROOT, "launch puff into its trail, 31° off its axis: strip share %.2f in a run, %.2f at the tube's end%n", run,
                tip);
        // inside a run the neighbour's strip covers the wide disc's rim; at the end nothing does
        assertEquals(1, run, 1e-9, "a piece between pieces stays a strip");
        assertEquals(0, tip, 1e-9, "the cone at the tube's end is its end-on disc");
        // seen from the side (the eye moved 90° around the piece's middle) a tube widening as a trail does along a piece is a strip
        double mx = 98.5, my = 15.5, mz = -52;
        FarSprites.End a = end(puff.x - mx, puff.y - my, puff.z - mz, 7.0, 2.94), b = end(next.x - mx, next.y - my, next.z - mz, 6.0, 2.58);
        // the eye 110 m off the middle across the piece: rotate the offsets so the piece runs across the view
        double tx = b.x - a.x, tz = b.z - a.z, l = Math.hypot(tx, tz), ox = -tz / l * 110, oz = tx / l * 110;
        for (FarSprites.End e : new FarSprites.End[]{a, b}) {
            e.x += ox;
            e.z += oz;
        }
        a.tip = true;
        assertEquals(1, FarSprites.RibbonShape.stripShare(FAR, a, b), 1e-9, "a trail's end seen from the side is a strip");
    }

    @Test
    void aTubesEndTakesThePieceItClosesShareAndNoDiscOfItsOwn() {
        FarSprites.End a = end(84, 34, -45, 7.0, 0.57), b = end(86, 28, -45, 7.0, 1.95);
        a.strip = b.strip = 0.4f;
        FarSprites.RibbonShape q = new FarSprites.RibbonShape();
        float[] joint = {Float.NaN, 0, 0};
        assertTrue(q.set(FAR, 1, 0, 0, a, b, joint), "the end's piece lies as a strip");
        assertEquals(0.4 * 0.98, q.keepA, 1e-6);
        assertEquals(0.4 * 0.98, q.keepB, 1e-6);
        assertEquals(0, q.capAlpha, 1e-9, "the closing piece's disc stands for the end");
        a.strip = b.strip = 0;
        assertTrue(!q.set(FAR, 1, 0, 0, a, b, joint) && !q.cap, "an end at share 0 draws nothing");
    }

    @Test
    void aStripBetweenEndOnNeighboursKeepsItsMatterAsItsDisc() {
        // a piece 20 m long seen from the side 100 m ahead, mitred at both nodes into pieces seen end-on (node share 0, End#strip)
        FarSprites.End a = end(-10, 0, 100, 3, 2), b = end(10, 0, 100, 3, 2);
        for (FarSprites.End e : new FarSprites.End[]{a, b}) {
            e.miterX = 0;
            e.miterY = 1;
            e.miterZ = 0;
            e.strip = 0;
        }
        assertEquals(1, FarSprites.RibbonShape.stripShare(FAR, a, b), 1e-9, "on its own the piece is a strip");
        FarSprites.RibbonShape q = new FarSprites.RibbonShape();
        float[] joint = {Float.NaN, 0, 0};
        assertTrue(!q.set(FAR, 0, 0, 1, a, b, joint) && q.cap, "no strip at share 0, the piece is its disc");
        double whole = q.capAlpha;
        // seen from the side the disc is the strip: the piece's matter over its span, as deep at its centre
        double tau = RibbonNoise.tau(RibbonNoise.code(2));
        assertEquals(a.share * (1 - Math.exp(-FarSprites.blobPeak(tau * 20, 3, 10))), whole, 1e-6);
        assertEquals(a.alpha(), whole, 0.01, "from the side the disc is as deep as the piece's strip");
        // its nodes hold the piece's matter, and pieces in a row sum to the strip's even depth
        double[] xs = new double[16], taus = new double[16];
        int n = FarSprites.blobNodes(tau * 20, 3, 10, xs, taus);
        double matter = 0;
        for (int k = 1; k < n; k++) matter += 0.5 * (taus[k] + taus[k - 1]) * (xs[k] - xs[k - 1]);
        assertEquals(tau * 20, matter, 0.02 * tau * 20, "the disc holds the piece's matter");
        for (double x = -10; x <= 10; x += 0.5) {
            double sum = 0;
            for (int piece = -2; piece <= 2; piece++) sum += depth(xs, taus, n, x - 20 * piece);
            assertEquals(tau, sum, 0.03 * tau, "a row of discs is as deep as its strip at " + x);
        }
        // seen along, it gathers the piece's length into a round disc
        assertTrue(FarSprites.blobPeak(tau * 20, 3, 0) > 2 * tau, "a piece's length gathered end-on is deeper than across it");
        // a strip at share 1 at one node and 0 at the other keeps half the piece; its disc the other half
        b.strip = 1;
        assertTrue(q.set(FAR, 0, 0, 1, a, b, joint), "the piece lies as a strip");
        assertEquals(0.5 * whole, q.capAlpha, 1e-6, "the disc takes what the strip leaves");
        assertEquals(0, q.keepA, 1e-9);
        assertEquals(0.98, q.keepB, 1e-6);
        assertEquals(1, q.shareB, 1e-9, "the share the piece arrives with at b (End#arrive)");
    }

    /** Depth at x of nodes xs, taus (n), linear between them, 0 outside. */
    private static double depth(double[] xs, double[] taus, int n, double x) {
        if (x <= xs[0] || x >= xs[n - 1]) return 0;
        for (int k = 1; k < n; k++)
            if (x <= xs[k]) return xs[k] - xs[k - 1] < 1e-12 ? taus[k] : taus[k - 1] + (taus[k] - taus[k - 1]) * (x - xs[k - 1]) / (xs[k] - xs[k - 1]);
        return 0;
    }

    @Test
    void aConcaveQuadIsSplitAtItsReflexCorner() {
        // a strip 20 m wide 100 m ahead, its corner b+ pulled in past the diagonal a−…b+ (a mitre's shortened inner side)
        float[] convex = {-10, -10, 100, -10, 10, 100, 10, 10, 100, 10, -10, 100};
        assertEquals(0, FarSprites.reflex(convex));
        float[] concave = convex.clone();
        concave[6] = -6;
        concave[7] = -6;
        assertEquals(2, FarSprites.reflex(concave));
        concave = convex.clone();
        concave[3] = 6;
        concave[4] = -6;
        assertEquals(1, FarSprites.reflex(concave));
    }

    /**
     * A blob's nodes hold its matter at any span and screen size: end-on (span 0), half and whole σ, near and kilometres off. Its
     * ramps on one piece each where they overlap left the nodes off the centre, where an end-on piece's depth is: a far trail seen
     * along itself drew 0.3 % of its matter.
     */
    @Test
    void blobNodesHoldTheMatterAtEverySize() {
        double sigma = 3, matter = 60, pixel = 2 * Math.tan(Math.toRadians(35)) / 1080;
        double[] xs = new double[16], taus = new double[16];
        for (double h : new double[]{0, 0.5 * sigma, sigma, 3 * sigma, 10 * sigma})
            for (double d : new double[]{30, 300, 3000, 30000}) {
                double[] axis = {0, 0, d, 1, 0, 0, h};
                int n = FarSprites.blobNodes(matter, sigma, h, FarSprites.blobPieces(sigma, axis, pixel), xs, taus);
                double held = 0;
                for (int k = 1; k < n; k++) held += 0.5 * (taus[k] + taus[k - 1]) * (xs[k] - xs[k - 1]);
                assertEquals(matter, held, 0.07 * matter, "span " + h + " m at " + d + " m");
                double peak = 0;
                for (int k = 0; k < n; k++) peak = Math.max(peak, taus[k]);
                // the ramps' nodes straddle the centre between end-on and apart: 5 % under the peak at half a σ
                assertEquals(FarSprites.blobPeak(matter, sigma, h), peak, 0.06 * peak, "its centre depth, span " + h + " m at " + d + " m");
            }
    }

    /**
     * A blob's nodes never lie on top of each other: where the span 2h is near a multiple of a ramp step the two ramps' nodes fell
     * together (end-on, h = 0, all of them), and the piece between them, millimetres long and metres wide, drew its full depth
     * along a pixel row it straddled (a straight line across a launch column, a Grad salvo's capsules) and folded into a bow-tie.
     * One node in their middle draws the same profile: against the unmerged nodes' profile within 1 % of the peak, the matter
     * within 0.01 % (a merge at a tip leaves the depth there to the piece it no longer draws: 0.006 %).
     */
    @Test
    void blobNodesNeverFallTogether() {
        double sigma = 1.43, matter = 5, r = FarSprites.BLOB_RAMP * sigma;
        double[] xs = new double[16], taus = new double[16];
        double worstProfile = 0, worstMatter = 0, nearest = Double.MAX_VALUE;
        for (int pieces : new int[]{1, FarSprites.BLOB_RAMP_PIECES}) {
            for (int i = 0; i <= 40000; i++) {
                double h = 4 * r * i / 40000.0;
                // one piece a ramp only where the ramps lie apart (FarSprites.blobPieces)
                if (pieces == 1 && h < r) continue;
                int n = FarSprites.blobNodes(matter, sigma, h, pieces, xs, taus);
                for (int k = 1; k < n; k++) nearest = Math.min(nearest, xs[k] - xs[k - 1]);
                double[] ox = new double[16], ot = new double[16];
                int on = unmerged(matter, sigma, h, pieces, ox, ot);
                double peak = 0;
                for (int k = 0; k < on; k++) peak = Math.max(peak, ot[k]);
                for (int s = 0; s <= 400; s++) {
                    double x = ox[0] + (ox[on - 1] - ox[0]) * s / 400.0;
                    worstProfile = Math.max(worstProfile, Math.abs(polyline(xs, taus, n, x) - polyline(ox, ot, on, x)) / peak);
                }
                worstMatter = Math.max(worstMatter, Math.abs(held(xs, taus, n) / held(ox, ot, on) - 1));
            }
        }
        System.out.printf(java.util.Locale.ROOT, "blob nodes: nearest %.4f r, profile off by %.4f of the peak, matter by %.5f%n", nearest / r,
                worstProfile, worstMatter);
        assertTrue(nearest >= FarSprites.BLOB_MERGE * r * (1 - 1e-9), "two nodes closer than the merge distance: " + nearest / r + " r");
        assertTrue(worstProfile < 0.01, "profile off by " + worstProfile);
        assertTrue(worstMatter < 1e-4, "matter off by " + worstMatter);
    }

    /** The nodes as laid without merging (both ramps' nodes, sorted). */
    private static int unmerged(double matter, double sigma, double h, int n, double[] xs, double[] taus) {
        double r = FarSprites.BLOB_RAMP * sigma, hh = Math.max(h, 1e-3 * r);
        int k = 0;
        for (int j = 0; j <= n; j++) xs[k++] = -hh + r * (-1 + 2.0 * j / n);
        for (int j = 0; j <= n; j++) xs[k++] = hh + r * (-1 + 2.0 * j / n);
        java.util.Arrays.sort(xs, 0, k);
        for (int j = 0; j < k; j++) taus[j] = matter * (smooth((xs[j] + hh) / r) - smooth((xs[j] - hh) / r)) / (2 * hh);
        return k;
    }

    private static double smooth(double u) {
        double t = Math.clamp((u + 1) / 2, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static double polyline(double[] xs, double[] taus, int n, double x) {
        if (x <= xs[0]) return taus[0];
        for (int k = 1; k < n; k++) {
            if (x <= xs[k]) {
                double w = xs[k] - xs[k - 1];
                return w > 0 ? taus[k - 1] + (taus[k] - taus[k - 1]) * (x - xs[k - 1]) / w : taus[k];
            }
        }
        return taus[n - 1];
    }

    private static double held(double[] xs, double[] taus, int n) {
        double held = 0;
        for (int k = 1; k < n; k++) held += 0.5 * (taus[k] + taus[k - 1]) * (xs[k] - xs[k - 1]);
        return held;
    }

    /**
     * The drawn end's opacity along it (depth linear between its nodes) against the law's Gaussian tube end, at every centre depth a
     * trail or column draws: nodes spaced evenly along it put an ICBM column's (τ₀ 200) fade into one piece, opacity off by 0.35.
     */
    @Test
    void endFadesAsTheGaussianAtEveryDepth() {
        double worst = 0, most = 0;
        for (double lt = Math.log(0.02); lt <= Math.log(RibbonNoise.TAU_MAX); lt += 0.05) {
            double tau = Math.exp(lt), e = RibbonNoise.edge(tau);
            for (int k = 0; k < RibbonNoise.END_PIECES; k++)
                assertTrue(RibbonNoise.endAt(k + 1, tau) > RibbonNoise.endAt(k, tau), "nodes in order at τ₀ " + tau);
            for (int i = 0; i <= 400; i++) {
                double x = e * i / 400, drawn = 0;
                for (int k = 0; k < RibbonNoise.END_PIECES; k++) {
                    double a = RibbonNoise.endAt(k, tau), b = RibbonNoise.endAt(k + 1, tau);
                    if (x < a || x > b) continue;
                    double f = (x - a) / (b - a);
                    drawn = tau * ((1 - f) * RibbonNoise.endShare(k, tau) + f * RibbonNoise.endShare(k + 1, tau));
                    break;
                }
                worst = Math.max(worst, Math.abs(Math.exp(-drawn) - Math.exp(-tau * Math.exp(-0.5 * x * x))));
            }
            most = Math.max(most, RibbonNoise.endMatter(tau) / Math.sqrt(Math.PI / 2));
        }
        assertTrue(worst < 0.07, "opacity off the Gaussian's by " + worst);
        assertTrue(most < 1.4, "an end's matter over the Gaussian's: " + most);
    }
}
