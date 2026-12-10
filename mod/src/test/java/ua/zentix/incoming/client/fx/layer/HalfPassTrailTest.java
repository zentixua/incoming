package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * One trail draws in one pass on each tile ({@code HalfPass.Plan.oneTrailOnePass}): a far column's root, whose pieces measure
 * 23–30 px against the 24 px threshold, flipped between full and half resolution from piece to piece, and every flip drew a thin
 * light line across the root where a half-resolution edge met a full-resolution one inside a tile.
 */
class HalfPassTrailTest {
    private static final int TX = 12, TY = 8;

    /** Does quad k draw in the frame on tile (x, y) (false — into the half-resolution target)? */
    private static boolean inFrame(HalfPass.Plan plan, int k, int x, int y) {
        if (k >= plan.late) return true;
        return k <= plan.cut[y * TX + x];
    }

    private static boolean covers(int[] t, int k, int x, int y) {
        return x >= t[4 * k] && x <= t[4 * k + 2] && y >= t[4 * k + 1] && y <= t[4 * k + 3];
    }

    @Test
    void theRootOfAFarColumnFlipsNowhereInsideATile() {
        // the measured root: piece widths 23.2, 25.9, 25.0, 23.0, 30.3 px, in sort order near the camera's side, each over two
        // tiles of one column of tiles; a launch cloud's soft quad behind them
        double[] widths = {23.2, 25.9, 25.0, 23.0, 30.3};
        int n = widths.length + 1;
        boolean[] soft = new boolean[n];
        int[] t = new int[4 * n], trail = new int[n];
        t[0] = 2; t[1] = 2; t[2] = 6; t[3] = 6;
        soft[0] = true;
        for (int i = 0; i < widths.length; i++) {
            int k = i + 1;
            soft[k] = widths[i] >= HalfPass.WIDE;
            trail[k] = 7;
            t[4 * k] = 4;
            t[4 * k + 1] = 2 + i / 2;
            t[4 * k + 2] = 4;
            t[4 * k + 3] = 3 + i / 2;
        }
        HalfPass.Plan plan = new HalfPass.Plan();
        plan.begin(TX, TY);
        plan.classify(soft, t, trail, n);
        assertOnePassPerTrail(plan, t, trail, n);
        // the cloud behind the root draws behind it on every tile it shares with it
        for (int y = 2; y <= 6; y++) assertTrue(inFrame(plan, 0, 4, y) || !rootInFrame(plan, t, trail, n, 4, y),
                "the launch cloud behind the root keeps the layer's order");

        HalfPass.Plan old = new HalfPass.Plan();
        old.begin(TX, TY);
        old.classify(soft, t, n);
        boolean flipped = false;
        for (int y = 0; y < TY; y++) flipped |= mixed(old, t, trail, n, 4, y);
        assertTrue(flipped, "without the rule the same root changes pass inside a tile");
    }

    private static boolean rootInFrame(HalfPass.Plan plan, int[] t, int[] trail, int n, int x, int y) {
        for (int k = 0; k < n; k++) if (trail[k] != 0 && covers(t, k, x, y) && inFrame(plan, k, x, y)) return true;
        return false;
    }

    private static boolean mixed(HalfPass.Plan plan, int[] t, int[] trail, int n, int x, int y) {
        for (int a = 0; a < n; a++) {
            if (trail[a] == 0 || !covers(t, a, x, y)) continue;
            for (int b = 0; b < n; b++) {
                if (trail[b] != trail[a] || !covers(t, b, x, y)) continue;
                if (inFrame(plan, a, x, y) != inFrame(plan, b, x, y)) return true;
            }
        }
        return false;
    }

    private static void assertOnePassPerTrail(HalfPass.Plan plan, int[] t, int[] trail, int n) {
        for (int y = 0; y < TY; y++) {
            for (int x = 0; x < TX; x++) assertFalse(mixed(plan, t, trail, n, x, y), "a trail in both passes on tile " + x + "," + y);
        }
    }

    /** Random scenes of trails, fire and smoke: one pass a trail on every tile, and the layer's order kept on every tile. */
    @Test
    void randomScenesKeepOnePassPerTrailAndTheLayersOrder() {
        Random rnd = new Random(11);
        for (int scene = 0; scene < 400; scene++) {
            int n = 1 + rnd.nextInt(90);
            boolean[] soft = new boolean[n];
            int[] t = new int[4 * n], trail = new int[n];
            for (int k = 0; k < n; k++) {
                double kind = rnd.nextDouble();
                if (kind < 0.6) {
                    trail[k] = 1 + rnd.nextInt(4);
                    soft[k] = rnd.nextDouble() < 0.6;
                } else soft[k] = kind < 0.85;
                int x0 = rnd.nextInt(TX), y0 = rnd.nextInt(TY);
                t[4 * k] = x0;
                t[4 * k + 1] = y0;
                t[4 * k + 2] = Math.min(TX - 1, x0 + rnd.nextInt(soft[k] ? 5 : 2));
                t[4 * k + 3] = Math.min(TY - 1, y0 + rnd.nextInt(soft[k] ? 4 : 2));
                if (rnd.nextDouble() < 0.03) t[4 * k] = TX;
            }
            HalfPass.Plan plan = new HalfPass.Plan();
            plan.begin(TX, TY);
            plan.classify(soft, t, trail, n);
            assertOnePassPerTrail(plan, t, trail, n);
            for (int y = 0; y < TY; y++) {
                for (int x = 0; x < TX; x++) {
                    boolean laid = false;
                    for (int k = 0; k < n; k++) {
                        if (!covers(t, k, x, y) || t[4 * k] > t[4 * k + 2]) continue;
                        if (k >= plan.late) {
                            assertEquals(HalfPass.Plan.LATE, plan.where[k]);
                            continue;
                        }
                        boolean frame = inFrame(plan, k, x, y);
                        if (!soft[k]) assertTrue(frame, "a full-resolution quad draws in the frame");
                        int where = plan.where[k];
                        if (frame) {
                            assertFalse(laid, "nothing at full resolution after half-resolution smoke on a tile");
                            assertTrue((where & (HalfPass.Plan.FRAME | HalfPass.Plan.FRAME_BEHIND)) != 0, "quad " + k + " drawn in the frame");
                        } else {
                            laid = true;
                            assertTrue((where & (HalfPass.Plan.TARGET | HalfPass.Plan.TARGET_FRONT)) != 0, "quad " + k + " drawn into the target");
                            assertTrue(plan.laid(y * TX + x));
                        }
                    }
                }
            }
        }
    }
}
