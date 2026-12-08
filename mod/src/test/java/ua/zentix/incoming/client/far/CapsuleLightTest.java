package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * An end-on capsule ({@link FarSprites#blob}) is shaded in its own frame: the light's part away from the eye is its part along the
 * view ray, one value over the whole capsule. With the piece's direction as its tangent, the axis "away from the eye" lies on
 * screen and flips sign mid-capsule: under a noon sun a close ICBM column seen along a turn draws flat white ovals (the disc
 * lit from the eye's side) beside dark halves.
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
                out.add(new int[]{
                        FarSprites.sunWord(0, q.px, q.py, q.pz, p.tanX, p.tanY, p.tanZ, q.x0, q.y0, q.z0, lx, ly, lz),
                        FarSprites.sunWord(0, q.nx, q.ny, q.nz, n.tanX, n.tanY, n.tanZ, q.x1, q.y1, q.z1, lx, ly, lz)});
                joint[0] = q.nx;
                joint[1] = q.ny;
                joint[2] = q.nz;
                return true;
            }
        };
        FarSprites.blob(sink, a, b, 40, 1, 1, 1, a.sigma, 0, 2 * Math.tan(Math.toRadians(35)) / 692);
        return out;
    }

    @Test
    void anEndOnCapsuleIsShadedInItsOwnFrame() {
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
                    // the light along the view ray at the capsule's middle, away from the eye
                    double mid = Math.sqrt(0.25 * len * len * (dx * dx + dy * dy) + Math.pow(-140 + 0.5 * len * dz, 2));
                    double away = (l[0] * 0.5 * len * dx + l[1] * 0.5 * len * dy + l[2] * (-140 + 0.5 * len * dz)) / mid;
                    String at = "tilt " + tilt + "°, roll " + roll + "°, sun " + l[0] + " " + l[1] + " " + l[2];
                    for (int[] pair : w)
                        for (int word : pair)
                            assertEquals(away, (byte) (word >>> 8) / 127.0, 0.12, "the light's part away from the eye, " + at);
                }
    }
}
