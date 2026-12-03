package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Trail pieces meet at a node on the bisector of their across vectors ({@code FarFlightView.mitre}): with the previous piece's own
 * across vector at the joint, a 44° bend skewed the next piece, as long as the strip is wide, into a triangle across the trail whose
 * overlap with its neighbour drew a bright needle (frames round 6, missile 6 s); a turn sharper than the strip is wide folds it and
 * the pieces end as tubes do instead.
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
     * and the light levels survive. Taken per fragment from screen derivatives, the axes differed between a quad's two triangles: the
     * shading stepped along every quad's diagonal (frames round 3, missile 3 s).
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
     * A turn sharper than the strip is wide is mitred too, its inner side shortened so neither piece folds (frames round 8, SAM
     * 5–30 s: two tube ends crossing at the climb's turn, shaded apart, drew straight lines across the trail); a hairpin is not.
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
}
