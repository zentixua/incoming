package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.probe.Guide;
import ua.zentix.incoming.client.fx.probe.ProbeMath;
import ua.zentix.incoming.client.fx.probe.PuffLedger;
import ua.zentix.incoming.strike.WeaponType;

import static org.junit.jupiter.api.Assertions.*;

/** The probe's guided phase: the young cloud's clumps enter the ledger at 2 s, resolvable well inside the gate window. */
class ProbeSeedsTest {
    static final PuffLedger.Air AIR = (game, y, out) -> {
        out[0] = 3 + 0.01 * Math.max(0, y - 63);
        out[1] = 1;
    };
    /** The world wind the model's standard air has: calm (the free puffs and the model then share their air). */
    static final PuffLedger.Air CALM = (game, y, out) -> {
        out[0] = 0;
        out[1] = 0;
    };
    static final float A = SmokeGrid.dustAlbedo(0.6f);
    static final ProbeSeeds.Look LOOK = new ProbeSeeds.Look(A, A, A, A, A, A);
    static final double X = 100, Y = 64, Z = -40;

    static CloudModel model(WeaponType w) {
        return new CloudModel(BlastSource.of(w, false), CloudModel.Air.STANDARD);
    }

    /** A guide filled with every sample (what the client thread does over the strike's first ticks). */
    static Guide filled(CloudModel m) {
        Guide g = ProbeSeeds.guide(m, X, Y, Z);
        while (!g.complete()) g.add(g.nextAge(), ProbeSeeds.sample(m, g.nextAge(), LOOK, -m.hob));
        return g;
    }

    /** A guide filled with every sample and its thermal: the cloud's matter moves by the thermal's flow. */
    static Guide flowing(CloudModel m) {
        Guide g = ProbeSeeds.guide(m, X, Y, Z);
        while (!g.complete()) {
            double a = g.nextAge();
            g.add(a, ProbeSeeds.sample(m, a, LOOK, -m.hob), ProbeSeeds.thermal(m, a));
        }
        return g;
    }

    static PuffLedger.Seed seed(long id, Guide g) {
        return new PuffLedger.Seed(id, 0, 6000, Y, new double[0], g);
    }

    /** Ledger tick of cloud age {@code age}: the seed is born with the blast, at tick 0. */
    static long tick(double age) {
        return Math.round(age * 20);
    }

    static double tau(double[] rows, double ox, double oy, double oz, double dx, double dy, double dz) {
        double t = 0;
        for (int o = 0; o < rows.length; o += PuffLedger.STRIDE) {
            double e = rows[o + PuffLedger.SOOT] + rows[o + PuffLedger.FINE] + rows[o + PuffLedger.COARSE];
            t += ProbeMath.rayTau(e, ox, oy, oz, dx, dy, dz, rows[o], rows[o + 1], rows[o + 2], rows[o + PuffLedger.SH], rows[o + PuffLedger.SV], 0, 4000);
        }
        return t;
    }

    static double extinction(double[] rows) {
        double e = 0;
        for (int o = 0; o < rows.length; o += PuffLedger.STRIDE) e += rows[o + PuffLedger.SOOT] + rows[o + PuffLedger.FINE] + rows[o + PuffLedger.COARSE];
        return e;
    }

    @Test
    void guidedPuffsAreTheYoungCloudsClumpsBetweenSamples() {
        CloudModel m = model(WeaponType.ROCKET);
        Guide g = filled(m);
        PuffLedger l = new PuffLedger(CALM);
        l.add(seed(1, g));
        for (double age : new double[] {3.25, 9, 15.5, 19, 20, 25}) {
            l.advanceTo(tick(age));
            double[] probe = l.rows(1);
            // the model's own clumps at that age, unpaired
            Guide exact = new Guide(X, Y, Z, age, age);
            exact.add(age, ProbeSeeds.sample(m, age, LOOK, -m.hob));
            double[][] out = {new double[0]};
            int n = exact.at(age, out);
            double[] want = java.util.Arrays.copyOf(out[0], n * PuffLedger.STRIDE);
            double[] c = ProbeSeeds.capCentre(ProbeSeeds.sample(m, age, LOOK, -m.hob));
            assertNotNull(c);
            // a horizontal line of sight through the cap's centre from 500 m: column optical depth within the handoff's 5 %
            double tp = tau(probe, X + c[0] - 500, Y + c[1], Z + c[2], 1, 0, 0), tw = tau(want, X + c[0] - 500, Y + c[1], Z + c[2], 1, 0, 0);
            assertTrue(tw > 0.05, "a visible cap at " + age + " s: " + tw);
            assertEquals(tw, tp, 0.05 * tw, "column tau at " + age + " s");
            // while guided the matter is the model's (free puffs settle and deposit by the ledger's own law)
            if (age <= g.end) assertEquals(extinction(want), extinction(probe), 0.05 * extinction(want), "extinction at " + age + " s");
        }
    }

    @Test
    void guidedReintegrationIsBitIdenticalAndRewinds() {
        CloudModel m = model(WeaponType.MISSILE);
        Guide g = filled(m);
        PuffLedger live = new PuffLedger(AIR), late = new PuffLedger(AIR);
        live.add(seed(7, g));
        long t = 0;
        while (t < tick(120)) live.advanceTo(t += 13);
        late.add(seed(7, g));
        late.advanceTo(t);
        assertArrayEquals(live.rows(7), late.rows(7));
        // back into the guided phase and forward again
        live.advanceTo(tick(10));
        late.advanceTo(tick(10));
        assertArrayEquals(late.rows(7), live.rows(7));
        live.advanceTo(t);
        late.advanceTo(t);
        assertArrayEquals(late.rows(7), live.rows(7));
    }

    /** The flow phase is a pure function of the motion age too: late join, seek back into it and forward are exact. */
    @Test
    void flowingReintegrationIsBitIdenticalAndRewinds() {
        CloudModel m = model(WeaponType.MISSILE);
        Guide g = flowing(m);
        assertTrue(g.flows());
        PuffLedger live = new PuffLedger(AIR), late = new PuffLedger(AIR);
        live.add(seed(7, g));
        long t = 0;
        while (t < tick(40)) live.advanceTo(t += 7);
        late.add(seed(7, g));
        late.advanceTo(t);
        assertArrayEquals(live.rows(7), late.rows(7));
        for (double v : live.rows(7)) assertTrue(Double.isFinite(v));
        live.advanceTo(tick(3));
        late.advanceTo(tick(3));
        assertArrayEquals(late.rows(7), live.rows(7));
        live.advanceTo(t);
        late.advanceTo(t);
        assertArrayEquals(late.rows(7), live.rows(7));
    }

    @Test
    void aGuidedStrikeWaitsForItsSamples() {
        CloudModel m = model(WeaponType.DRONE);
        Guide g = ProbeSeeds.guide(m, X, Y, Z);
        PuffLedger l = new PuffLedger(AIR);
        l.add(seed(3, g));
        l.advanceTo(tick(30));
        float[] out = new float[4096];
        long[] ids = new long[1];
        assertEquals(0, l.snapshot(out, ids, tick(30)));
        assertEquals(PuffLedger.BEHIND, ids[0]);
        while (!g.has(4)) g.add(g.nextAge(), ProbeSeeds.sample(m, g.nextAge(), LOOK, -m.hob));
        double last = g.age(g.samples() - 1);
        l.advanceTo(tick(30));
        assertEquals(Math.round(last * 20) / PuffLedger.STEP_TICKS, l.step(3), "the samples carry it to the last one, " + last + " s");
        assertTrue(l.snapshot(out, ids, tick(30)) > 0);
        assertEquals(PuffLedger.BEHIND, ids[0], "still behind the clock: the young cloud keeps its matter");
        assertTrue(l.snapshot(out, ids, tick(4)) > 0);
        assertEquals(3, ids[0]);
    }

    /**
     * After the guide the free puffs keep the young cloud's thinning and rise (its matter fades toward its visible end, its
     * thermal keeps rising): at 120 s their cloud extinction, centre height and spread match the model's. Without the
     * thinning the puffs held twice the young cloud's matter at 120 s (a small dark blob from 1 km, where the young cloud
     * is wide and pale); with a 20 s rise decay they hung 60 m below it.
     */
    @Test
    void freedPuffsFollowTheYoungCloudsThinningAndRise() {
        CloudModel m = model(WeaponType.MISSILE);
        Guide g = filled(m);
        PuffLedger l = new PuffLedger(CALM);
        l.add(seed(5, g));
        for (double age : new double[] {90, 120}) {
            l.advanceTo(tick(age));
            double[] p = cloud(l.rows(5), Y);
            Guide one = new Guide(0, 0, 0, age, age);
            one.add(age, ProbeSeeds.sample(m, age, LOOK, -m.hob));
            double[][] out = {new double[0]};
            int n = one.at(age, out);
            double[] q = cloud(java.util.Arrays.copyOf(out[0], n * PuffLedger.STRIDE), 0);
            assertEquals(q[0], p[0], 0.05 * q[0], age + " s: cloud extinction");
            assertEquals(q[1], p[1], 0.1 * q[1], age + " s: centre height above the blast point");
            assertEquals(q[2], p[2], 0.1 * q[2], age + " s: spread");
        }
    }

    /** Extinction, mean height above {@code y0} and horizontal spread (second moment) of the light puffs in rows. */
    static double[] cloud(double[] rows, double y0) {
        double e = 0, x = 0, z = 0, y = 0, h2 = 0;
        for (int o = 0; o < rows.length; o += PuffLedger.STRIDE) {
            if (rows[o + PuffLedger.HEAVY] > 0.5) continue;
            double w = rows[o + PuffLedger.SOOT] + rows[o + PuffLedger.FINE];
            e += w;
            x += w * rows[o];
            y += w * rows[o + 1];
            z += w * rows[o + 2];
        }
        x /= e;
        y /= e;
        z /= e;
        for (int o = 0; o < rows.length; o += PuffLedger.STRIDE) {
            if (rows[o + PuffLedger.HEAVY] > 0.5) continue;
            double w = rows[o + PuffLedger.SOOT] + rows[o + PuffLedger.FINE], s = rows[o + PuffLedger.SH];
            h2 += w * (s * s + 0.5 * ((rows[o] - x) * (rows[o] - x) + (rows[o + 2] - z) * (rows[o + 2] - z)));
        }
        return new double[] {e, y - y0, Math.sqrt(h2 / e)};
    }

    /** A guided puff keeps its billow phase between steps (its billows ride with it, never jump to another pattern). */
    @Test
    void guidedPuffsKeepTheirBillowPhase() {
        CloudModel m = model(WeaponType.MISSILE);
        Guide g = filled(m);
        double[][] a = {new double[0]}, b = {new double[0]};
        double age = g.start + 3.0;
        int na = g.at(age, a), nb = g.at(age + PuffLedger.STEP, b);
        assertEquals(na, nb, "the same clumps in one interval");
        java.util.Set<Double> phases = new java.util.HashSet<>();
        for (int i = 0; i < na; i++) {
            double p = a[0][i * PuffLedger.STRIDE + PuffLedger.NOISE];
            assertEquals(p, b[0][i * PuffLedger.STRIDE + PuffLedger.NOISE], 0, "puff " + i);
            assertTrue(p >= 0 && p < 1);
            phases.add(p);
        }
        assertTrue(phases.size() > na * 0.9, "puffs have their own patterns: " + phases.size() + " of " + na);
    }

    @Test
    void freedPuffsKeepTheirExtinction() {
        CloudModel m = model(WeaponType.ROCKET);
        Guide g = filled(m);
        PuffLedger l = new PuffLedger(AIR);
        l.add(seed(5, g));
        long free = seed(5, g).freeStep();
        l.advanceTo((free - 1) * PuffLedger.STEP_TICKS);
        double[] before = l.rows(5);
        double[][] at = {new double[0]};
        int n = g.at(g.end, at);
        // freed within the budget (merged down where the young cloud has more clumps), extinction and moments kept
        assertTrue(n > 0, "the young cloud has clumps");
        l.advanceTo(free * PuffLedger.STEP_TICKS);
        double[] freed = l.rows(5);
        assertTrue(freed.length / PuffLedger.STRIDE <= PuffLedger.BUDGET);
        double[] young = java.util.Arrays.copyOf(at[0], n * PuffLedger.STRIDE);
        assertEquals(extinction(young), extinction(freed), 1e-9 * extinction(freed));
        // per bin family (light, heavy): centre and second moments kept by the merges
        for (int heavy = 0; heavy < 2; heavy++) {
            double[] a = moments(young, heavy), b = moments(freed, heavy);
            for (int k = 0; k < a.length; k++) assertEquals(a[k], b[k], 1e-6 * Math.max(1, Math.abs(a[k])), "family " + heavy + " moment " + k);
        }
        assertTrue(extinction(before) > 0);
    }

    /** Extinction, centre (x, y, z) and second moments (horizontal per axis, vertical) of one bin family. */
    static double[] moments(double[] rows, int heavy) {
        double e = 0, x = 0, y = 0, z = 0;
        for (int o = 0; o < rows.length; o += PuffLedger.STRIDE) {
            if (rows[o + PuffLedger.HEAVY] != heavy) continue;
            double w = rows[o + PuffLedger.SOOT] + rows[o + PuffLedger.FINE] + rows[o + PuffLedger.COARSE];
            e += w;
            x += w * rows[o];
            y += w * rows[o + 1];
            z += w * rows[o + 2];
        }
        x /= e;
        y /= e;
        z /= e;
        double h = 0, v = 0;
        for (int o = 0; o < rows.length; o += PuffLedger.STRIDE) {
            if (rows[o + PuffLedger.HEAVY] != heavy) continue;
            double w = rows[o + PuffLedger.SOOT] + rows[o + PuffLedger.FINE] + rows[o + PuffLedger.COARSE], sh = rows[o + PuffLedger.SH];
            h += w * (sh * sh + 0.5 * ((rows[o] - x) * (rows[o] - x) + (rows[o + 2] - z) * (rows[o + 2] - z)));
            v += w * (rows[o + PuffLedger.SV] * rows[o + PuffLedger.SV] + (rows[o + 1] - y) * (rows[o + 1] - y));
        }
        return new double[] {e, x, y, z, h / e, v / e};
    }

    /** Sampling ahead with the sampler's own paths leaves the young cloud's ground-dust paths where its frames put them. */
    @Test
    void samplingAheadKeepsTheFramesGroundDustPaths() {
        CloudModel m = model(WeaponType.DRONE);
        CloudModel.Blobs none = (x, y, z, sh, sv, soot, dust, water, kelvin, rise) -> {};
        m.blobs(6, none);
        Object[][] frames = peek(m.ground()).paths();
        Object[] row = frames[0].clone();
        Object[] own = new Object[2];
        float[] a = ProbeSeeds.sample(m, 8, LOOK, -m.hob, own);
        assertSame(frames, peek(m.ground()).paths(), "the frames' paths stay the model's");
        assertArrayEquals(row, frames[0], "no path of the frames' was rebuilt");
        assertNotNull(own[0], "the sampler keeps its own paths");
        m.blobs(6.05, none);
        assertArrayEquals(a, ProbeSeeds.sample(m, 8, LOOK, -m.hob, own), "a sample is the same whatever the frames did");
        assertArrayEquals(a, ProbeSeeds.sample(m, 8, LOOK, -m.hob), "and the same with fresh paths");
    }

    static GroundDust.PathState peek(GroundDust g) {
        Object held = g.swapPaths(null);
        g.swapPaths(held);
        return (GroundDust.PathState) held;
    }

    /**
     * One method from the blast: the guide's first sample is the young cloud's matter at age 0, its first seconds sampled
     * densely (0.1 s steps widening to {@link Guide#SAMPLE}) so the small fast cloud is followed, every sample finite.
     */
    @Test
    void guideStartsAtTheBlastAndFollowsTheFirstSeconds() {
        for (BlastSource source : new BlastSource[] {BlastSource.of(WeaponType.MISSILE, false), BlastSource.of(WeaponType.ROCKET, false),
                BlastSource.of(WeaponType.DRONE, false), BlastSource.buried(Y - 5, (float) Y)}) {
            CloudModel m = new CloudModel(source, CloudModel.Air.STANDARD);
            Guide g = ProbeSeeds.guide(m, X, Y, Z);
            assertEquals(0, g.nextAge(), "seeded at the blast");
            int early = 0;
            double last = -1;
            while (!g.complete()) {
                double a = g.nextAge();
                if (last >= 0) assertTrue(a - last <= Guide.step(last) + 1e-9, "step at " + last);
                float[] rows = ProbeSeeds.sample(m, a, LOOK, -m.hob);
                for (float v : rows) assertTrue(Float.isFinite(v), "finite rows at " + a);
                g.add(a, rows);
                if (a < 2) early++;
                last = a;
            }
            assertTrue(early >= 8, "samples in the first 2 s: " + early);
            assertTrue(g.samples() < 80, "samples " + g.samples());
        }
    }

    /**
     * The probe draws a strike's cap with the young cloud's cap kernel: the same plateau radius, edge band, billow amplitude,
     * ring under a dome and torus share.
     */
    @Test
    void probeCapKernelIsTheYoungClouds() {
        assertEquals(HeroShape.BALL_SIGMAS, ua.zentix.incoming.client.fx.probe.ProbeMath.CAP_R);
        assertEquals(HeroShape.EDGE, ua.zentix.incoming.client.fx.probe.ProbeMath.CAP_EDGE);
        assertEquals(HeroShape.LOBES, ua.zentix.incoming.client.fx.probe.ProbeMath.CAP_LOBES);
        assertEquals(HeroShape.RING, ua.zentix.incoming.client.fx.probe.ProbeMath.CAP_RING);
        assertEquals(HeroShape.DOME_Y, ua.zentix.incoming.client.fx.probe.ProbeMath.CAP_DOME_Y);
        assertEquals(HeroShape.DOME_R, ua.zentix.incoming.client.fx.probe.ProbeMath.CAP_DOME_R);
        assertEquals(HeroShape.DOME_H, ua.zentix.incoming.client.fx.probe.ProbeMath.CAP_DOME_H);
        assertEquals(HeroShape.TORUS_MAX, ua.zentix.incoming.client.fx.probe.SmokeProbe.TORUS_ROLLED);
        for (double torus : new double[] {0, 0.4, 0.8})
            for (double rho = 0; rho < 1.3; rho += 0.07)
                for (double y = -1.2; y < 1.2; y += 0.09)
                    assertEquals(HeroShape.capDistance(rho, y, torus),
                            ua.zentix.incoming.client.fx.probe.ProbeMath.capDistance(rho, y, torus), 1e-12);
        for (double torus : new double[] {0, 0.8})
            assertEquals(HeroShape.capVolume(torus), ua.zentix.incoming.client.fx.probe.ProbeMath.capVolume(torus),
                    0.02 * HeroShape.capVolume(torus));
    }
}
