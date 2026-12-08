package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An end-on capsule ({@link FarSprites#blob}) takes one light for its whole body: the strip's law averaged around its axis
 * ({@link FarSprites#capsuleSun}), a function of the angle between the light and the piece alone. Lit in any frame of axes across it,
 * the capsule has a lit and a dark side that the wobble of the piece's direction turns from one capsule to the next: a close ICBM
 * column seen along a turn drew flat white ovals beside dark halves, and a column seen along itself a stack of crescents
 * ({@link EndOnTrailLightTest}).
 */
class CapsuleLightTest {
    private static FarSprites.End end(double x, double y, double z, double sigma) {
        FarSprites.End e = new FarSprites.End();
        FarSprites.Ribbons.end(e, x, y, z, sigma, 5 * Math.sqrt(2 * Math.PI) * sigma, 1, 1, 1, 1, 0, 0, 0, 1e-4);
        e.share = 1;
        return e;
    }

    /** The light words of every vertex the capsule of the piece a–b lays, as {@link FarSprites#ribbon} computes them. */
    private static List<int[]> words(FarSprites.End a, FarSprites.End b, float lx, float ly, float lz) {
        List<int[]> out = new ArrayList<>();
        SmokeRibbons.Out sink = new SmokeRibbons.Out() {
            @Override
            public void veil(SmokeRibbons.Veil veil, int light) {
            }

            @Override
            public boolean ribbon(FarSprites.End p, FarSprites.End n, int seed, float[] joint) {
                FarSprites.RibbonShape q = new FarSprites.RibbonShape();
                if (!q.set(1e9, 0, 0, -1, p, n, joint)) return false;
                assertFalse(Float.isNaN(p.sunMean) || Float.isNaN(n.sunMean), "a capsule's nodes carry its light");
                out.add(new int[]{FarSprites.meanWord(0, p.sunMean), FarSprites.meanWord(0, n.sunMean)});
                joint[0] = q.nx;
                joint[1] = q.ny;
                joint[2] = q.nz;
                return true;
            }
        };
        FarSprites.blob(sink, a, b, 40, 1, 1, 1, a.sigma, 0, 2 * Math.tan(Math.toRadians(35)) / 692, lx, ly, lz);
        return out;
    }

    @Test
    void anEndOnCapsuleTakesOneLightAroundItsAxis() {
        // pieces 140 m ahead, 20 m long, 0–30° off the view ray, turned about it; the sun overhead (noon), low in the east, behind
        float[][] suns = {{0, 1, 0}, {0.9f, 0.436f, 0}, {0, 0.6f, -0.8f}};
        for (int tilt = 0; tilt <= 30; tilt += 3)
            for (int roll = 0; roll < 360; roll += 45)
                for (float[] l : suns) {
                    double t = Math.toRadians(tilt), r = Math.toRadians(roll), len = 20;
                    double dx = Math.sin(t) * Math.cos(r), dy = Math.sin(t) * Math.sin(r), dz = -Math.cos(t);
                    FarSprites.End a = end(0, 0, -140, 4), b = end(len * dx, len * dy, -140 + len * dz, 4);
                    List<int[]> w = words(a, b, l[0], l[1], l[2]);
                    assertFalse(w.isEmpty());
                    String at = "tilt " + tilt + "°, roll " + roll + "°, sun " + l[0] + " " + l[1] + " " + l[2];
                    int first = w.get(0)[0];
                    for (int[] pair : w)
                        for (int word : pair) {
                            assertEquals(first, word, "one light over the capsule, " + at);
                            assertEquals(0x80, word >>> 24, "the end-on marker in the byte along, " + at);
                        }
                    // the same piece moved elsewhere in the frame keeps its light: it follows the light's angle to the axis alone
                    FarSprites.End a2 = end(30, -12, -170, 4), b2 = end(30 + len * dx, -12 + len * dy, -170 + len * dz, 4);
                    assertEquals(first, words(a2, b2, l[0], l[1], l[2]).get(0)[0], "the light moves with the piece, " + at);
                    double share = (byte) (first >>> 8) / 127.0;
                    assertTrue(share >= 0 && share <= 1, "a share of the light, " + at + ": " + share);
                }
    }

    @Test
    void aCapsuleIsLitAtItsTubesDepthAcross() {
        // the light crosses the tube from the side: a long thin piece and a short wide one of the same depth across take one light,
        // though seen along the view ray the first gathers several times the second's depth
        float[] sun = {0, 0.6f, -0.8f};
        double t = Math.toRadians(6);
        double dx = Math.sin(t), dz = -Math.cos(t);
        FarSprites.End a = end(0, 0, -140, 2), b = end(50 * dx, 0, -140 + 50 * dz, 2);
        FarSprites.End c = end(0, 0, -140, 4), d = end(20 * dx, 0, -140 + 20 * dz, 4);
        a.tau = b.tau = c.tau = d.tau = 2;
        int thin = words(a, b, sun[0], sun[1], sun[2]).get(0)[0], wide = words(c, d, sun[0], sun[1], sun[2]).get(0)[0];
        assertEquals((byte) (thin >>> 8) / 127.0, (byte) (wide >>> 8) / 127.0, 1.5 / 127, "one depth across, one light");
    }

    /**
     * The end-on body is not darker than the strip it crossfades with (a launch column seen along itself beside its side-on
     * strip): at the same depth across, the capsule's light is no more than 0.04 under the strip's mean seen side-on with the light across
     * it in its plane, as at noon over a column running toward the eye, and within the side-on strip's range of lights (across,
     * from behind the eye, from behind the tube) (white smoke and soot, τ₀ 0.5–50; strip and capsule take the same colour per opacity).
     */
    @Test
    void anEndOnBodyIsLitAsItsStripSeenFromTheSide() {
        for (double albedo : new double[]{0.98, 0.25})
            for (double tau : new double[]{0.5, 1, 2, 4, 8, 16, 32, 50}) {
                double s = FarSprites.shadeCode((float) albedo), capsule = FarSprites.capsuleSun(0, 0, -1, 0, 1, 0, tau, s);
                double across = strip(tau, s, 1, 0), front = strip(tau, s, 0, -1), back = strip(tau, s, 0, 1);
                String at = "albedo " + albedo + ", tau " + tau + ": capsule " + capsule + ", strip " + across;
                assertTrue(capsule > across - 0.04, at);
                assertTrue(capsule >= Math.min(across, Math.min(front, back)) - 1e-3 && capsule <= Math.max(across, Math.max(front, back)) + 1e-3,
                        at + ", lit from the front " + front + ", from behind " + back);
            }
    }

    /** A side-on strip's share of the light, its matter's mean over its width, the light across it (sp in its plane, sv away). */
    private static double strip(double tau, double s, double sp, double sv) {
        double lit = 0, weight = 0;
        for (double y = -3; y <= 3; y += 0.05) {
            double w = 1 - Math.exp(-tau * Math.exp(-0.5 * y * y));
            lit += w * ua.zentix.incoming.client.fx.layer.RibbonNoise.sunShare(y, tau, sp, sv, 1, s, 1, 0);
            weight += w;
        }
        return lit / weight;
    }
}
