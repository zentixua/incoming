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
}
