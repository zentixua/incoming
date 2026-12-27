package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Trail pieces meet at a node on the bisector of their across vectors ({@code FarFlightView.mitre}): with the previous piece's own
 * across vector at the joint, a 44° bend skews the next piece, as long as the strip is wide, into a triangle across the trail
 * whose overlap with its neighbour draws a bright needle; a turn sharper than the strip is wide folds it and the pieces end as
 * tubes do instead.
 */
class RibbonMitreTest {
    private static FarSprites.End end(double x, double y, double z, double sigma) {
        FarSprites.End e = new FarSprites.End();
        FarSprites.Ribbons.end(e, x, y, z, sigma, 5 * Math.sqrt(2 * Math.PI) * sigma, 1, 1, 1, 1, 0, 0, 0, 1e-4);
        return e;
    }

    /** The quad's four vertices (a −, a +, b +, b −) of a piece as {@link FarSprites#ribbon} lays it. */
    private static double[][] quad(FarSprites.End a, FarSprites.End b, float[] joint) {
        FarSprites.RibbonShape q = new FarSprites.RibbonShape();
        assertTrue(q.set(1e9, 0, 0, -1, a, b, joint), "a strip");
        return new double[][]{{q.x0 - q.px * q.ha, q.y0 - q.py * q.ha, q.z0 - q.pz * q.ha}, {q.x0 + q.px * q.ha, q.y0 + q.py * q.ha, q.z0 + q.pz * q.ha},
                {q.x1 + q.nx * q.hb, q.y1 + q.ny * q.hb, q.z1 + q.nz * q.hb}, {q.x1 - q.nx * q.hb, q.y1 - q.ny * q.hb, q.z1 - q.nz * q.hb}};
    }

    @Test
    void piecesShareTheBisectorAndKeepTheirWidth() {
        // a trail 200 m ahead, σ 2 m (strip half-width 5σ), pieces 12 m long turning 40° in the view plane
        double sigma = 2, len = 12, turn = Math.toRadians(40);
        FarSprites.End e0 = end(-len, 0, -200, sigma), e1 = end(0, 0, -200, sigma), e2 = end(len * Math.cos(turn), len * Math.sin(turn), -200, sigma);
        assertTrue(FarFlightView.mitre(e0, e1, e2), "a 40° turn of pieces longer than the strip is wide is mitred");
        float[] none = {Float.NaN, 0, 0};
        double[][] q1 = quad(e0, e1, none), q2 = quad(e1, e2, none.clone());
        for (int k = 0; k < 3; k++) {
            assertEquals(q1[2][k], q2[1][k], 1e-4, "one edge at the node (+)");
            assertEquals(q1[3][k], q2[0][k], 1e-4, "one edge at the node (−)");
        }
        // across each piece the strip is as wide at the node as elsewhere: the mitre edge's distance from the axis line, each side
        double half = e1.half();
        assertEquals(half, Math.abs(q1[2][1]), 1e-3, "first piece (along x): its + side's offset across");
        double ux = Math.cos(turn), uy = Math.sin(turn);
        assertEquals(half, Math.abs(-q2[1][0] * uy + q2[1][1] * ux), 1e-3, "second piece: its + side's offset across");
        // neither quad folds: each side runs forward along its piece
        for (double[][] q : new double[][][]{q1, q2}) {
            double dx = q[2][0] - q[1][0], dy = q[2][1] - q[1][1], ex = q[3][0] - q[0][0], ey = q[3][1] - q[0][1];
            double ax = q[2][0] + q[3][0] - q[0][0] - q[1][0], ay = q[2][1] + q[3][1] - q[0][1] - q[1][1];
            assertTrue(dx * ax + dy * ay > 0 && ex * ax + ey * ay > 0, "both sides run on");
        }
    }

    /**
     * The direct light's parts across the tube ride the vertices ({@code FarSprites.sunWord}): both pieces at a node give it the same,
     * and the light levels survive. Taken per fragment from screen derivatives, the axes differ between a quad's two triangles:
     * the shading steps along every quad's diagonal.
     */
    @Test
    void theShadingGeometryIsOneAtANode() {
        double sigma = 2, len = 12, turn = Math.toRadians(30);
        FarSprites.End e0 = end(-len, 0, -200, sigma), e1 = end(0, 0, -200, sigma), e2 = end(len * Math.cos(turn), len * Math.sin(turn), -200, sigma);
        assertTrue(FarFlightView.mitre(e0, e1, e2));
        float[] none = {Float.NaN, 0, 0};
        FarSprites.RibbonShape q1 = new FarSprites.RibbonShape(), q2 = new FarSprites.RibbonShape();
        assertTrue(q1.set(1e9, 0, 0, -1, e0, e1, none) && q2.set(1e9, 0, 0, -1, e1, e2, none.clone()));
        float lx = 0.3f, ly = 0.8f, lz = (float) Math.sqrt(1 - 0.09 - 0.64);
        int light = net.minecraft.client.renderer.LightTexture.pack(3, 14);
        // as FarSprites.ribbon lays them: the node's across vector and the trail's direction there
        int w1 = FarSprites.sunWord(light, q1.nx, q1.ny, q1.nz, e1.tanX, e1.tanY, e1.tanZ, q1.x1, q1.y1, q1.z1, lx, ly, lz);
        int w2 = FarSprites.sunWord(light, q2.px, q2.py, q2.pz, e1.tanX, e1.tanY, e1.tanZ, q2.x0, q2.y0, q2.z0, lx, ly, lz);
        assertEquals(w1, w2, "one word at the node");
        assertEquals(3, w1 & 15, "block light");
        assertEquals(14, w1 >> 4 & 15, "sky light");
        // the part along the across vector: the light's projection on it (signed short)
        double side = (byte) (w1 >>> 16) / 127.0;
        assertEquals(lx * q1.nx + ly * q1.ny + lz * q1.nz, side, 0.5 / 127);
        double along = (byte) (w1 >>> 24) / 127.0;
        assertEquals(lx * e1.tanX + ly * e1.tanY + lz * e1.tanZ, along, 0.5 / 127, "the light along the trail");
    }

    /**
     * A turn sharper than the strip is wide is mitred too, its inner side shortened so neither piece folds (two tube ends
     * crossing at a climb's turn, shaded apart, draw straight lines across the trail); a hairpin is not.
     */
    @Test
    void aSharpTurnCrowdsItsInnerSideAndAHairpinEnds() {
        double sigma = 2, len = 8, turn = Math.toRadians(80);
        FarSprites.End e0 = end(-len, 0, -200, sigma), e1 = end(0, 0, -200, sigma), e2 = end(len * Math.cos(turn), len * Math.sin(turn), -200, sigma);
        assertTrue(FarFlightView.mitre(e0, e1, e2), "an 80° turn is mitred");
        assertTrue(Math.abs(e1.miterIn) > 0 && Math.abs(e1.miterIn) < 1, "its inner side shortened: " + e1.miterIn);
        float[] none = {Float.NaN, 0, 0};
        double[][] q1 = quad(e0, e1, none), q2 = quad(e1, e2, none.clone());
        for (int k = 0; k < 3; k++) {
            assertEquals(q1[2][k], q2[1][k], 1e-4, "one edge (+)");
            assertEquals(q1[3][k], q2[0][k], 1e-4, "one edge (−)");
        }
        for (double[][] q : new double[][][]{q1, q2}) {
            double ax = q[2][0] + q[3][0] - q[0][0] - q[1][0], ay = q[2][1] + q[3][1] - q[0][1] - q[1][1];
            for (int[] side : new int[][]{{1, 2}, {0, 3}}) {
                double dx = q[side[1]][0] - q[side[0]][0], dy = q[side[1]][1] - q[side[0]][1];
                assertTrue(dx * ax + dy * ay > 0, "no side folds back");
            }
        }
        // the shading's direction at the node is one for both pieces: the trail's mean direction
        assertEquals(1, e1.tanX * Math.cos(turn / 2) + e1.tanY * Math.sin(turn / 2), 1e-4);
        FarSprites.End h0 = end(-len, 0, -200, sigma), h1 = end(0, 0, -200, sigma), h2 = end(-len * Math.cos(0.1), len * Math.sin(0.1), -200, sigma);
        assertFalse(FarFlightView.mitre(h0, h1, h2), "a hairpin ends both pieces");
    }

    /** A piece's four corners on screen (a −, a +, b +, b −; the view along −z), as laid: a mitre's inner side shortened. */
    private static double[][] screenQuad(FarSprites.End a, FarSprites.End b, float[] joint) {
        FarSprites.RibbonShape q = new FarSprites.RibbonShape();
        assertTrue(q.set(1e9, 0, 0, -1, a, b, joint), "a strip");
        double am = q.ha * q.uaM, ap = q.ha * q.uaP, bp = q.hb * q.ubP, bm = q.hb * q.ubM;
        double[][] c = {{q.x0 - q.px * am, q.y0 - q.py * am, q.z0 - q.pz * am}, {q.x0 + q.px * ap, q.y0 + q.py * ap, q.z0 + q.pz * ap},
                {q.x1 + q.nx * bp, q.y1 + q.ny * bp, q.z1 + q.nz * bp}, {q.x1 - q.nx * bm, q.y1 - q.ny * bm, q.z1 - q.nz * bm}};
        double[][] s = new double[4][];
        for (int k = 0; k < 4; k++) {
            if (!(c[k][2] < 0)) return null;
            s[k] = new double[]{c[k][0] / -c[k][2], c[k][1] / -c[k][2]};
        }
        return s;
    }

    /** Whether the screen segments p0–p1 and p2–p3 cross. */
    private static boolean cross(double[] p0, double[] p1, double[] p2, double[] p3) {
        double d1 = side(p2, p3, p0), d2 = side(p2, p3, p1), d3 = side(p0, p1, p2), d4 = side(p0, p1, p3);
        return d1 * d2 < 0 && d3 * d4 < 0;
    }

    private static double side(double[] a, double[] b, double[] p) {
        return (b[0] - a[0]) * (p[1] - a[1]) - (b[1] - a[1]) * (p[0] - a[0]);
    }

    /**
     * A column turning while seen nearly along itself (pieces 5 m long, 2-3 m of it across the view ray, a 20 m half-width):
     * on screen each piece is a sliver whose ends' edges turn by the bend. Its inner side kept by the world length, the
     * edges crossed inside the strip, a bow-tie quad drawn twice over: bright needles across a launch column turning toward
     * the eye. Kept by the length the eye sees, no piece's ends cross.
     */
    @Test
    void aPieceSeenAlongItselfDoesNotTwistAtATurn() {
        double sigma = 4, turn = Math.toRadians(50);
        for (double across : new double[]{2, 2.5, 3}) {
            double along = Math.sqrt(25 - across * across);
            FarSprites.End e0 = end(-across, 0, -200 + along, sigma), e1 = end(0, 0, -200, sigma),
                    e2 = end(across * Math.cos(turn), across * Math.sin(turn), -200 - along, sigma);
            assertTrue(FarFlightView.mitre(e0, e1, e2), "the turn is mitred");
            float[] none = {Float.NaN, 0, 0};
            for (double[][] q : new double[][][]{screenQuad(e0, e1, none), screenQuad(e1, e2, none.clone())})
                assertFalse(cross(q[0], q[1], q[3], q[2]), "the piece's end edges do not cross (" + across + " m across the ray)");
        }
    }

    /**
     * Random trails seen at any slant (a node every 1–5σ, bends to 50° about any axis, 30–430 m away): no mitred piece larger than
     * 20 thousandths of the view on screen has end edges that cross. Both ends of a piece turning the same way crowd one side;
     * each taking half its seen length, the edges met at its far end and perspective crossed them in 24 of 155 000 pieces.
     */
    @Tag("manual")
    @Test
    void noMitredPieceTwistsAtAnySlant() {
        java.util.Random r = new java.util.Random(7);
        int tried = 0, crossed = 0;
        for (int it = 0; it < 200_000; it++) {
            double d = 30 + r.nextDouble() * 400, sigma = 0.5 + r.nextDouble() * 10, len = (1 + r.nextDouble() * 4) * sigma;
            double[] p = {(r.nextDouble() - 0.5) * 0.3 * d, (r.nextDouble() - 0.5) * 0.3 * d, -d};
            double tilt = Math.toRadians(r.nextDouble() * 40), az = r.nextDouble() * 2 * Math.PI;
            double[] t = {Math.sin(tilt) * Math.cos(az), Math.sin(tilt) * Math.sin(az), -Math.cos(tilt) * (r.nextBoolean() ? 1 : -1)};
            FarSprites.End[] e = new FarSprites.End[4];
            for (int i = 0; i < 4; i++) {
                e[i] = end(p[0], p[1], p[2], sigma);
                double bend = Math.toRadians(r.nextDouble() * 50);
                double[] k = {r.nextGaussian(), r.nextGaussian(), r.nextGaussian()};
                double[] c = {t[1] * k[2] - t[2] * k[1], t[2] * k[0] - t[0] * k[2], t[0] * k[1] - t[1] * k[0]};
                double cl = Math.sqrt(c[0] * c[0] + c[1] * c[1] + c[2] * c[2]);
                for (int j = 0; j < 3; j++) t[j] = t[j] * Math.cos(bend) + c[j] / cl * Math.sin(bend);
                double tl = Math.sqrt(t[0] * t[0] + t[1] * t[1] + t[2] * t[2]);
                for (int j = 0; j < 3; j++) {
                    t[j] /= tl;
                    p[j] += t[j] * len;
                }
            }
            if (!FarFlightView.mitre(e[0], e[1], e[2]) || !FarFlightView.mitre(e[1], e[2], e[3])) continue;
            // a piece wholly end-on is its disc, no strip
            if (!new FarSprites.RibbonShape().set(1e9, 0, 0, -1, e[1], e[2], new float[]{Float.NaN, 0, 0})) continue;
            double[][] s = screenQuad(e[1], e[2], new float[]{Float.NaN, 0, 0});
            // a corner behind the eye has no place on screen
            if (s == null) continue;
            double big = 0;
            for (double[] a : s) for (double[] b : s) big = Math.max(big, Math.hypot(a[0] - b[0], a[1] - b[1]));
            if (big < 0.02) continue;
            tried++;
            if (cross(s[0], s[1], s[3], s[2])) crossed++;
        }
        assertTrue(tried > 100_000, "pieces checked: " + tried);
        assertEquals(0, crossed, "pieces whose end edges cross, of " + tried);
    }

    /**
     * A trail turning on screen tighter than its half-width (a launch column turning toward the eye): the curved piece's
     * sub-pieces at its ends keep the node's crowded inner side. With the end nodes' inner sides at full width there, the first
     * and last sub-pieces twisted into bow-ties, needles across the column.
     */
    @Test
    void aCurveTighterThanItsWidthDoesNotTwistAtItsEnds() {
        double sigma = 3, radius = 8, step = Math.toRadians(40);
        FarSprites.End[] e = new FarSprites.End[5];
        for (int i = 0; i < e.length; i++)
            e[i] = end(radius * Math.cos(i * step), radius * Math.sin(i * step), -200, sigma);
        for (int i = 1; i < e.length - 1; i++) assertTrue(FarFlightView.mitre(e[i - 1], e[i], e[i + 1]), "node " + i + " mitred");
        FarView view = LayerScreen.view(net.minecraft.world.phys.Vec3.ZERO, new org.joml.Vector3f(0, 0, -1));
        LayerScreen.Screen screen = new LayerScreen.Screen(view);
        float[] joint = {Float.NaN, 0, 0};
        SmokeRibbons.resetBudget();
        FarFlightView.curve(view, screen, e[1], e[2], 7, joint);
        SmokeRibbons.flush();
        SmokeRibbons.resetBudget();
        assertTrue(screen.polygons.size() > 1, "the piece is curved: " + screen.polygons.size());
        for (double[] p : screen.polygons) {
            double[][] q = new double[4][];
            for (int k = 0; k < 4; k++) q[k] = new double[]{p[3 * k] / -p[3 * k + 2], p[3 * k + 1] / -p[3 * k + 2]};
            assertFalse(cross(q[0], q[1], q[3], q[2]), "a sub-piece's end edges do not cross");
        }
    }
}

