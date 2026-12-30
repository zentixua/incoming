package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.HobBlast;
import ua.zentix.incoming.nuclear.model.MushroomModel;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlastWallTest {
    /** 15 kt near the ground at a height of 64, without wind, on a scale 1 block = 4 m. */
    private static final Detonation GROUND = new Detonation(1, new Vec3(0, 64, 0), 64, 15, true, 0, 0, 0, 20_000, 7, 0.25f, false, Detonation.OLD_WAVE);

    /**
     * The head is the dust immediately behind the front in the game (the front itself is not visible), the wedge is to the place where the positive phase in place
     *  has already ended (the arrival of the front in the game and the phase there is the moment t); head with transition to pall - not in a fireball on the ground
     *  (while the front is in the ball - there is no head, the ball has a shorter wedge, and the dust at its end is younger than the phase); thick up to ~1 psi, while the wind
     *  waves raises dust, and the fade disappears where there is nothing to raise (at 15 the kt is between 0,6 and 0,3 psi), - breaks away from the front.
     */
    @Test
    void headRidesTheFront() {
        BlastWall w = new BlastWall(GROUND);
        double scale = 20 * GROUND.scale(), firstEnd = GROUND.arrivalTicks(0) / scale + column(0).positive();
        int ends = 0, inBall = 0;
        for (double t = 0.05; t <= 20; t += 0.05) {
            double tail = w.tail(t), ball = w.underBall(t);
            double r = FireballModel.radius(t, GROUND.yieldKt(), true), y = FireballModel.centreHeight(t, 0, GROUND.yieldKt(), true);
            assertEquals(Math.sqrt(Math.max(0, r * r - y * y)), ball, 1e-9, t + " s: edge of the ball on the ground");
            double len = w.shock(t) - tail;
            if (ball > 0) len = Math.min(len, (w.shock(t) - ball) / BlastWall.HANDOFF_TO);
            assertEquals(Math.max(1e-3, len), w.length(t), 1e-9, t + " s: wedge - from the front to the end of the phase, transition to pall - to the edge of the ball");
            if (w.wall(t) != BlastWall.Wall.NONE) {
                // top - the layer where the wedge ends (at the edge of the ball - meters, and not the layer at the epicenter at 18 km)
                assertTrue(GROUND.metres(w.wall(t).height()) < 120, t + " s: top of wedge " + GROUND.metres(w.wall(t).height()) + " m");
                assertTrue(w.shock(t) - BlastWall.HANDOFF_TO * w.length(t) >= ball - 1e-6, t + " s: transition of the head to pall - in the ball");
                if (ball > 0 && w.backAge(t) < 1) inBall++;
            }
            if (t < firstEnd) {
                assertEquals(0, tail, 1e-12, t + " s: the phase has not ended anywhere yet");
                continue;
            }
            double end = GROUND.arrivalTicks(GROUND.slantOf(GROUND.blocks(tail))) / scale + column(tail).positive();
            assertEquals(t, end, 0.01, t + " s: at the end of the wedge (" + tail + " m) the phase ended at " + end + " s");
            ends++;
        }
        assertTrue(ends > 300, "wedge end checks " + ends);
        assertTrue(inBall > 3, "the wedge is shorter than the phase at the edge of the ball - " + inBall + " checks");
        // while the front is in a fireball, there is no head; came out - dust right behind him
        assertEquals(BlastWall.Wall.NONE, w.wall(0.05), "head inside the ball");
        assertTrue(w.shock(0.05) < w.underBall(0.05));
        assertEquals(0, w.reach(0.05));
        assertTrue(w.wall(0.3).density() > 0, "there is no dust near the front itself");
        assertEquals(0, w.underBall(6), "the ball floated up but did not touch the ground");
        // dense (at least as opaque as the densest pall dust) up to ~1 psi: margin at 1.5 psi, thinner at 0.6;
        // fades out between 0.6 and 0.3 psi
        double t = 0.3;
        t = until(w, t, BlastModel.kpa(1.5));
        double dense = GROUND.scale() * w.head(t).dense() / PallField.SIGMA_DENSE;
        assertTrue(dense > 1.5, "1,5 psi has only a head " + dense + " density pall");
        assertEquals(1, w.wall(t).density(), 1e-9);
        double thin = t;
        while (w.wall(thin).density() >= 1) thin += 0.01;
        double atThin = BlastModel.psi(GROUND.groundOverpressureKpa(GROUND.blocks(w.shock(thin))));
        assertTrue(atThin < 1.5 && atThin > 0.6, "thick to " + atThin + " psi");
        t = until(w, thin, BlastModel.kpa(0.6));
        assertTrue(w.wall(t).density() > 0 && w.wall(t).density() < 1, "0,6 psi head " + w.wall(t).density());
        t = until(w, t, BlastModel.kpa(0.32));
        assertEquals(BlastWall.Wall.NONE, w.wall(t), "0,3 psi still has a head");
        assertEquals(0, w.reach(t));
    }

    /** The first moment with {@code from} (step 0,01 s), when the head reached the pressure of {@code kpa} on the ground. */
    private static double until(BlastWall w, double from, double kpa) {
        double range = GROUND.metres(GROUND.groundRange(kpa)), t = from;
        while (w.shock(t) < range) t += 0.01;
        return t;
    }

    /**
     * The head top is the dusty boundary layer behind the fresh front (Kuhl et al. 1992, eq. 17; Mirels):
     * at the wedge end h = c·R^(1/6)·x^(5/6), where x is the model front path along its normal behind this point
     * at the local dust age, no older than its phase (Kuhl and Mirels have constant front speed, x = U_s·τ).
     * Under an airburst with regular reflection, this is the slant-range increment, not the front ground-trace
     * path (infinitely fast at the epicentre); in the Mach region it is the stem path. Behind a fresh front,
     * the layer starts at zero thickness and grows with path: metres at the epicentre, not kilometres.
     * Logarithmic time grid from 0,1 ms to 30 s, 1 kt, 15 kt and 1 Mt, ground, low and high airbursts: top follows
     * the law at in-game dust age and never exceeds the law with model arrival; no spikes, and while the
     * fireball is off the ground, the top does not sag (the wedge extends to the epicentre, and dust at its end
     * only ages; with a ground fireball it sags as the ball overtakes the head and touches the ground).
     */
    @Test
    void headTopIsTheBoundaryLayer() {
        // power, kt; detonation height, m; scale
        double[][] bursts = {{1, 0, 1}, {1, 28, 1}, {1, 240, 1}, {15, 0, 1}, {15, 0, 0.25}, {15, 83, 1}, {15, 592, 1}, {15, 592, 0.25},
                {1000, 0, 1}, {1000, 80, 1}, {1000, 333, 1}};
        for (double[] b : bursts) {
            double yield = b[0], hob = b[1];
            Detonation d = new Detonation(1, new Vec3(0, 64 + hob * b[2], 0), 64, yield, hob == 0, 0, 0, 0, 20_000, 7, (float) b[2], false, 1);
            BlastWall w = new BlastWall(d);
            String burst = yield + " kt on " + hob + " m, scale " + b[2] + ", ";
            double[] tops = new double[111];
            boolean[] ball = new boolean[tops.length];
            int heads = 0, ends = 0;
            for (int k = 0; k < tops.length; k++) {
                double t = 1e-4 * Math.pow(10, 0.05 * k);
                BlastWall.Wall wall = w.wall(t);
                tops[k] = Double.NaN;
                ball[k] = w.underBall(t) > 0;
                if (wall == BlastWall.Wall.NONE) continue;
                double top = d.metres(wall.height()), back = Math.max(0, w.shock(t) - w.length(t));
                double positive = HobBlast.positivePhaseSeconds(back, hob, yield);
                // age of dust at the end of the wedge: from the arrival of the model front and from the arrival of the front in the game (by slant distance)
                double model = Math.min(t - HobBlast.arrivalSeconds(back, hob, yield), positive);
                double game = Math.min(t - d.arrivalTicks(d.slantOf(d.blocks(back))) / (20 * d.scale()), positive);
                double law = law(back, hob, yield, model), inGame = law(back, hob, yield, game);
                assertTrue(top <= 1.02 * law + 0.01, burst + t + " s: top " + top + " m above the boundary layer (" + law + " m)");
                assertEquals(inGame, top, 0.02 * inGame + 0.01, burst + t + " s: top is not the boundary layer at the dust age");
                if (w.backAge(t) >= 1) ends++;
                tops[k] = top;
                heads++;
            }
            assertTrue(heads > 20 && ends > 10, burst + "head on " + heads + " grid nodes, the wedge until the end of the phase is on " + ends);
            for (int k = 1; k < tops.length; k++) {
                double t = 1e-4 * Math.pow(10, 0.05 * k);
                // splash - the top is higher than both neighbors on the grid (×1,12 in time) by more than a quarter
                if (k + 1 < tops.length && !Double.isNaN(tops[k - 1] + tops[k] + tops[k + 1]))
                    assertTrue(tops[k] <= 1.25 * Math.max(tops[k - 1], tops[k + 1]) + 0.05,
                            burst + t + " s: splash top " + tops[k] + " m among " + tops[k - 1] + " and " + tops[k + 1]);
                // subsidence - the top is lower than at the previous node, more than 2% and 5 cm
                if (!Double.isNaN(tops[k - 1] + tops[k]) && !ball[k - 1] && !ball[k])
                    assertTrue(tops[k] >= 0.98 * tops[k - 1] - 0.05, burst + t + " s: the top sank from " + tops[k - 1] + " up to " + tops[k] + " m");
            }
        }
    }

    /** Dusty boundary layer at {@code groundM} m from the epicenter along the ground at dust age {@code seconds} s, m. */
    private static double law(double groundM, double hob, double yield, double seconds) {
        return DustModel.TOP_C * Math.pow(Math.max(1, Math.hypot(groundM, hob)), 1 / 6.0) * Math.pow(run(groundM, hob, yield, seconds), 5 / 6.0);
    }

    /**
     * The path of the front of the model along its normal for {@code seconds} s after it passed {@code groundM} m along the ground: how far
     *  during this time did its trace on the ground reach - dividing in half, the path along the normal - ∫√{@link HobBlast#alongGround} along the path
     *  of the trace with midpoints (as far as the front moves along its normal per meter of trace).
     */
    private static double run(double groundM, double hob, double yield, double seconds) {
        if (seconds <= 0) return 0;
        double target = HobBlast.arrivalSeconds(groundM, hob, yield) + seconds, lo = 0, hi = 1;
        while (HobBlast.arrivalSeconds(groundM + hi, hob, yield) < target) hi *= 2;
        for (int i = 0; i < 60; i++) {
            double m = 0.5 * (lo + hi);
            if (HobBlast.arrivalSeconds(groundM + m, hob, yield) < target) lo = m;
            else hi = m;
        }
        int n = 400;
        double step = 0.5 * (lo + hi) / n, path = 0;
        for (int i = 0; i < n; i++) path += Math.sqrt(HobBlast.alongGround(groundM + (i + 0.5) * step, hob, yield)) * step;
        return path;
    }

    /**
     * In the fireball there is no dust on the ground: the head with a transition to the pall and a stripe of splashes above the water is behind the edge of the ball
     * ({@link BlastWall#underBall}); the middle head in the ball is zero both above land and above water.
     */
    @Test
    void noHeadInTheFireball() {
        BlastWall w = new BlastWall(GROUND);
        int checked = 0;
        for (double t = 0.1; t <= 6; t += 0.02) {
            double ball = GROUND.blocks(w.underBall(t));
            BlastWall.Head s = w.head(t);
            if (ball <= 0 || s == null) continue;
            assertTrue(s.edge() - BlastWall.HANDOFF_TO * s.length() - s.lag() >= ball - 0.01, t + " s: head or splash in the ball");
            // to the very edge - without it: there is the end of the transition to pall, and the last digits give 1e-10
            for (double r = 0; r < 0.999 * ball; r += 0.05 * ball) {
                for (double wet : new double[]{0, 0.5, 1}) {
                    for (double up : new double[]{-0.3, 0.05, 0.5})
                        assertEquals(0, s.sigma(r, 0, up * s.top(), wet, 0), t + " s: head inside the sphere at " + r + " blocks from the epicenter");
                }
            }
            checked++;
        }
        assertTrue(checked > 20, "ball checks " + checked);
    }

    /**
     * Wedge - laws of the dust layer behind the front: top u^(5/6) (Kuhl), raised - velocity impulse
     * ({@link DustModel#lifted}); the column above the ground - density near the ground × top - grows back as if raised, and the density at the ground
     *  is greatest at the edge (at u ≈ 0,1 - 2,6 times thicker than at the end of the wedge). Behind the wedge, the place for half a length goes to the pall.
     */
    @Test
    void wedgeLaws() {
        assertEquals(0, BlastWall.top(0));
        assertEquals(1, BlastWall.top(1), 1e-12);
        assertEquals(1, BlastWall.top(3), 1e-12);
        assertEquals(0, BlastWall.shape(0));
        assertEquals(1, BlastWall.shape(1), 1e-12);
        assertEquals(1, BlastWall.shape(2), 1e-12);
        double peak = 0, at = 0;
        for (double u = 0.001; u <= 1; u += 0.001) {
            assertEquals(DustModel.lifted(u), BlastWall.shape(u) * BlastWall.top(u), 1e-9, "pole not raised, u = " + u);
            if (BlastWall.shape(u) > peak) {
                peak = BlastWall.shape(u);
                at = u;
            }
        }
        assertEquals(2.6, peak, 0.15, "thickest at the edge");
        assertTrue(at > 0.05 && at < 0.2, "the thickest on " + at);
        assertEquals(1, BlastWall.handoff(1), 1e-12);
        assertEquals(0, BlastWall.handoff(BlastWall.HANDOFF_TO), 1e-12);
        assertEquals(0.5, BlastWall.handoff(0.5 * (BlastWall.HANDOFF_FROM + BlastWall.HANDOFF_TO)), 1e-12);
    }

    /** Layer {@link DustModel} of detonation {@link #GROUND} at {@code groundM} m from the epicenter. */
    private static DustModel.Column column(double groundM) {
        return DustModel.column(groundM, GROUND.hobMetres(), GROUND.yieldKt(), GROUND.surface(), GROUND.visibility(), DustModel.Surface.REFERENCE);
    }

    /** The head the camera meets is the wave's now: edge, wedge and top of {@link BlastWall#wall}, shares of the densest of its three extinctions. */
    @Test
    void headIsTheWaveNow() {
        BlastWall wedge = new BlastWall(GROUND);
        BlastWall.Head s = wedge.head(3);
        BlastWall.Wall wall = wedge.wall(3);
        assertEquals(wall.head(), s.edge(), 0);
        assertEquals(wall.height(), s.top(), 0);
        assertEquals(GROUND.blocks(wedge.length(3)), s.length(), 0);
        assertEquals(wall.density(), Math.min(1, Math.max(s.atEdge(), s.atEnd()) * s.dense() * GROUND.scale() / PallField.SIGMA_DENSE), 1e-9);
        assertEquals(1, Math.max(Math.max(s.atEdge(), s.atEnd()), s.spray() / s.dense()), 1e-9, "scale - largest");
        // the top of the wedge is tens of meters, like the dust layer at the end of the wave phase (Kuhl, GRABLE)
        assertTrue(GROUND.metres(s.top()) > 25 && GROUND.metres(s.top()) < 80, "top of the wedge " + GROUND.metres(s.top()) + " m");
    }

    /** Whoever asks, in whatever order, gets the moment asked for, though the last one is kept. */
    @Test
    void anotherMomentIsNotTheLastOne() {
        BlastWall kept = new BlastWall(GROUND);
        for (double t : new double[]{3, 3, 1, 6, 0.05, 3, 0, 2}) {
            BlastWall fresh = new BlastWall(GROUND);
            assertEquals(fresh.head(t), kept.head(t), t + " s");
            assertEquals(fresh.wall(t), kept.wall(t));
            assertEquals(fresh.reach(t), kept.reach(t), 0);
            assertEquals(fresh.length(t), kept.length(t), 0);
        }
    }

    /**
     * Middle head ({@link BlastWall.Head#sigma}): ahead of the edge of the dust and above the
     *  wedge - nothing; at the edge - a thin layer near the ground, thicker than at the end of the wedge; the pillar above the ground grows backwards; beyond one and a half
     *  wedge lengths - nothing (pall there); the ring is round.
     */
    @Test
    void meanHeadIsAWedge() {
        BlastWall w = new BlastWall(GROUND);
        BlastWall.Head s = w.head(4);
        double head = s.edge(), len = s.length(), top = s.top(), k = s.dense();
        assertEquals(0, s.sigma(head + 2, 0, 0.1, 0, 0));
        assertEquals(0, s.sigma(head - len, 0, 1.01 * top, 0, 0));
        assertEquals(0, s.sigma(head - 0.1 * len, 0, 0.3 * top, 0, 0), "at the edge above the wedge");
        // densest at the ground in the front part of the wedge (lifted in a thin layer), not at the very edge: dust there is still rising
        // (saltation develops behind the front, BlastWall.develop)
        double peak = 0, at = 0, end = s.sigma(head - len, 0, 0.02 * top, 0, 0);
        for (double u = 0.002; u <= 1; u += 0.002) {
            double v = s.sigma(head - u * len, 0, 0.02 * top, 0, 0);
            if (v > peak) {
                peak = v;
                at = u;
            }
        }
        // 15 kt at 4 s: 1.4 times the end at a third of the wedge (without development — 2.6 times at a tenth)
        assertTrue(peak > 1.25 * end && at < 0.5, "it’s not thicker near the edge: " + peak / end + " at " + at);
        assertTrue(at > 0.01 && s.sigma(head - 0.002 * len, 0, 0.02 * top, 0, 0) < 0.8 * peak,
                "full density right at the edge (a perfect ring at the foot): peak at " + at);
        assertEquals(0, s.sigma(head - 1.6 * len, 0, 0.1 * top, 0, 0));
        double prev = 0;
        for (double back = 0.05; back <= 1; back += 0.05) {
            double tau = s.tau(head - back * len, 0, 0, Double.POSITIVE_INFINITY, 0, 0);
            assertTrue(tau > prev, back + " length: the pillar does not grow back");
            prev = tau;
        }
        for (double up = -0.6; up <= 1.2; up += 0.05) {
            for (double back = -0.5; back <= 2; back += 0.02) {
                double v = s.sigma(head - back * len, 0, up * top, 0, 0);
                assertTrue(v >= 0 && v <= 2.7 * k, up + ", " + back + ": " + v);
                assertEquals(v, s.sigma(0, head - back * len, up * top, 0, 0), 1e-9 * k, "the head is not round");
            }
        }
    }

    /**
     * Review of #669: debris dust over hard ground relative to soil runs from the leading edge's ratio to the wedge end's ({@link BlastWall.Head#paved}),
     * the camera-dust colour uses it at the point,
     * not the edge's everywhere. 15 kt airburst at 500 m, 0.9 s: at the wedge end of mixed ground (hard 0.5, sand 0.5) sand is 0.5 of the
     * mass (paved ratio 1 there), not 0.93 with the edge's ratio.
     */
    @Test
    void pavedRatioFollowsTheWedge() {
        Detonation air = new Detonation(1, new Vec3(0, 564, 0), 64, 15, false, 0, 0, 0, 20_000, 7, 1f, false, 1f);
        BlastWall w = new BlastWall(air);
        BlastWall.Head s = w.head(0.9);
        assertTrue(Math.abs(s.pavedEdge() - s.pavedEnd()) > 0.1, "edge and wedge-end paved ratios differ: " + s.pavedEdge() + " " + s.pavedEnd());
        assertEquals(s.pavedEdge(), s.paved(0), 1e-6);
        assertEquals(s.pavedEnd(), s.paved(s.length()), 1e-6);
        assertEquals(0.5 * (s.pavedEdge() + s.pavedEnd()), s.paved(0.5 * s.length()), 1e-6);
    }

    /** The vertical thickness of the head ({@link BlastWall.Head#tau}) is the integral of its weakening along the height. */
    @Test
    void verticalDepthIsTheIntegral() {
        BlastWall w = new BlastWall(GROUND);
        BlastWall.Head s = w.head(6);
        double head = s.edge(), len = s.length(), top = s.top();
        for (double back : new double[]{0.08, 0.3, 0.7, 1.2}) {
            double r = head - back * len, here = top * BlastWall.top(back);
            for (double eye : new double[]{-0.3 * top, 0, 0.4 * here}) {
                double up = 0, down = 0, ds = top / 20000;
                for (double z = eye + ds / 2; z < top; z += ds) up += s.sigma(r, 0, z, 0, 0) * ds;
                for (double z = ds / 2 + Math.min(eye, 0); z < eye; z += ds) down += s.sigma(r, 0, z, 0, 0) * ds;
                assertEquals(up, s.tau(r, 0, eye, Double.POSITIVE_INFINITY, 0, 0), 0.02 * up + 1e-9, back + ", " + eye);
                if (eye > 0) assertEquals(down, s.tau(r, 0, 0, eye, 0, 0), 0.02 * down + 1e-9, back + ", " + eye);
            }
        }
    }

    /**
     * Over hard ground the head holds only debris dust ({@link BlastWall#pavedShare}): near ground zero a small fraction of soil dust,
     * farther — debris dust from collapsing buildings is a large share; the head over half-hard ground is between soil and hard.
     */
    @Test
    void headThinsOverHardGround() {
        BlastWall w = new BlastWall(GROUND);
        assertTrue(w.pavedShare(600) < 0.15, "600 m: " + w.pavedShare(600));
        assertTrue(w.pavedShare(2500) > 0.3 && w.pavedShare(2500) <= 1, "2.5 km: " + w.pavedShare(2500));
        BlastWall.Head s = w.head(2);
        double r = s.edge() - 0.4 * s.length(), up = 0.05 * s.top();
        double soil = s.sigma(r, 0, up, 0, 0), half = s.sigma(r, 0, up, 0, 0.5), hard = s.sigma(r, 0, up, 0, 1);
        assertTrue(soil > 0 && hard < 0.6 * soil && half < soil && half > hard, soil + " " + half + " " + hard);
    }
}
