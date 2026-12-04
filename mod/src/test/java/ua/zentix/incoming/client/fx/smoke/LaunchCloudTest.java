package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.incoming.util.Stability;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.ClientWeaponSpec;
import ua.zentix.incoming.client.fx.plume.Motor;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Start cloud: when the products are a cloud (Morton length), how many there are, and the rise is a thermal MTT. */
class LaunchCloudTest {
    private static Motor motor(WeaponType w) {
        return ClientWeaponSpec.of(w).airframe(false).far().stage(FlightPhase.BOOST).motor();
    }

    /**
     * Morton length M^¾/F^½ from engine spec: for “Grad” (10,5 kg/s, 2 000 m/s, ~50 MW in air) - ~40 m, at the
     *  Shahed accelerator - ~24 m, at the rocket accelerator - ~41 m, at the first stage of the ICBM - ~100 m.
     */
    @Test
    void mortonLengthFromThePassport() {
        Motor grad = motor(WeaponType.ROCKET);
        double m = grad.exhaust() * grad.velocity() / 1.225, f = 9.80665 * grad.heatFlow() / (1.225 * 1005 * 288.15);
        assertEquals(Math.pow(m, 0.75) / Math.sqrt(f), LaunchCloud.mortonLength(grad), 1e-9);
        assertEquals(40, LaunchCloud.mortonLength(grad), 3);
        assertEquals(24, LaunchCloud.mortonLength(motor(WeaponType.DRONE)), 3);
        assertEquals(41, LaunchCloud.mortonLength(motor(WeaponType.MISSILE)), 4);
        assertEquals(104, LaunchCloud.mortonLength(motor(WeaponType.NUKE)), 10);
    }

    /**
     * The jet touches the ground half-width: vertically downward - at the height of the nozzle, sideways - at the height / 0,094, upwards - never; at the nozzle
     *  at 2,5 m above the ground under 30° “Grad” gives its products to the cloud until it flies ~35 m.
     */
    @Test
    void jetHitsTheGroundWithinItsMortonLength() {
        assertEquals(10, LaunchCloud.reach(10, -1), 1e-9);
        assertEquals(10 / LaunchCloud.SPREAD, LaunchCloud.reach(10, 0), 1e-6);
        assertEquals(Double.POSITIVE_INFINITY, LaunchCloud.reach(10, 0.5));
        Motor grad = motor(WeaponType.ROCKET);
        double sin = Math.sin(Math.toRadians(30)), cos = Math.cos(Math.toRadians(30));
        double fed = -1;
        for (double s = 0; s < 200; s += 0.5) {
            if (!LaunchCloud.impinges(grad, 2.5 + s * sin, -sin)) {
                fed = s;
                break;
            }
        }
        double l0 = 2.5 / (sin + LaunchCloud.SPREAD * cos), k = sin + LaunchCloud.SPREAD * cos;
        // ℓ = (2,5 + s·sin)/k ≤ L_M
        assertEquals((LaunchCloud.mortonLength(grad) * k - 2.5) / sin, fed, 0.6);
        assertTrue(fed > 20 && fed < 50, "presentation path " + fed + " (ℓ at the pipe " + l0 + ")");
        // shahed from the rail at 2 m under 15° - half the accelerator path
        assertTrue(LaunchCloud.impinges(motor(WeaponType.DRONE), 2, -Math.sin(Math.toRadians(15))));
        assertFalse(LaunchCloud.impinges(motor(WeaponType.DRONE), 20, -Math.sin(Math.toRadians(15))));
    }

    /**
     * The ground's share of the products falls smoothly over the jet-to-plume transition (a factor 5 of reach over the Morton length,
     * Papanicolaou and List 1988), half at L_M: a switch there leaves a hole in the missile's trail where the jet leaves the
     * ground (the last cloud point carries 0.031 of the trail's matter, the next the whole of it). The cloud holds about what the
     * switch gives it.
     */
    @Test
    void theGroundsShareFallsSmoothlyThroughTheTransition() {
        for (WeaponType w : new WeaponType[]{WeaponType.ROCKET, WeaponType.MISSILE, WeaponType.DRONE}) {
            Motor m = motor(w);
            double lm = LaunchCloud.mortonLength(m), sin = Math.sin(Math.toRadians(35)), cos = Math.cos(Math.toRadians(35));
            double k = sin + LaunchCloud.SPREAD * cos, h0 = 2;
            assertEquals(1, LaunchCloud.groundShare(m, lm / Math.sqrt(5) * k * 0.99, -sin), 1e-9, w + ": jet-like, all to the ground");
            assertEquals(0.5, LaunchCloud.groundShare(m, lm * k, -sin), 1e-9, w + ": half at the Morton length");
            assertEquals(0, LaunchCloud.groundShare(m, lm * Math.sqrt(5) * k * 1.01, -sin), 1e-9, w + ": plume-like, none");
            double last = LaunchCloud.groundShare(m, h0, -sin), fed = 0, step = 0.25, switched = 0;
            for (double s = step; s < 400; s += step) {
                double g = LaunchCloud.groundShare(m, h0 + s * sin, -sin);
                assertTrue(g <= last + 1e-12, w + ": never rises on the climb");
                assertTrue(last - g < 0.03, w + ": no switch at path " + s + " m: " + last + " → " + g);
                // a point laid here carries what the ground does not take: never a hole against its neighbour
                assertTrue(Math.abs(LaunchCloud.pointMatter(g, 0) - LaunchCloud.pointMatter(last, 0)) < 0.03);
                fed += g * step;
                if (LaunchCloud.impinges(m, h0 + s * sin, -sin)) switched += step;
                last = g;
            }
            assertEquals(switched, fed, 0.3 * switched, w + ": the cloud holds about what the switch at L_M gave it (path fed, m)");
        }
        assertEquals(1, LaunchCloud.pointMatter(0, 0.03), 1e-12, "past the transition: the whole trail");
        assertEquals(0.03, LaunchCloud.pointMatter(1, 0.03), 1e-12, "jet-like: the jet column only");
    }

    /**
     * While the jet hits the ground, its products are a cloud near the ground, but between the nozzle and the ground they are carried by the jet itself: under the rocket a
     *  column is visible to the cloud (launch frame from behind, F4: in 3.5.x on 1,5 s under the rocket it was empty - all points of the trail before ~38 m heights
     *  were given over entirely to the cloud). Column - substance per meter ṁ/u(x), u(x) = u₀·B·d′/x: does not depend on how quickly
     * the rocket was moving when it was at this point, and behind the flame, up to Morton’s length, it can be seen.
     */
    @Test
    void jetColumnStandsBetweenNozzleAndGround() {
        var stage = ClientWeaponSpec.of(WeaponType.MISSILE).airframe(false).far().stage(FlightPhase.BOOST);
        Motor m = stage.motor();
        var trail = stage.trail();
        double flame = stage.flame(ua.zentix.incoming.util.Air.SEA, ua.zentix.incoming.util.Air.SEA).flame(), morton = LaunchCloud.mortonLength(m);
        double[] look = new double[ua.zentix.incoming.client.fx.plume.TrailModel.LOOK];
        for (double v : new double[]{3, 10, 30}) {
            double inv = ua.zentix.incoming.client.fx.plume.TrailModel.inverseSpeed(v, 0);
            for (double x = 1.5 * flame; x <= morton; x += 1) {
                double share = LaunchCloud.column(m, x, inv);
                assertTrue(share > 0 && share <= 1, "share " + share);
                // substance per meter of column - from the jet, and not from the speed of the rocket, as long as the column is less than the required trace
                if (share < 1) assertEquals(m.velocity() * LaunchCloud.JET_DECAY * LaunchCloud.diameter(m) / x, 1 / (share * inv), 1e-6 * x + 1e-6);
                ua.zentix.incoming.client.fx.plume.TrailModel.look(trail, 0.5, inv, 0, 0, 0, 0, 0.01, Stability.D, share, look);
                assertTrue(look[1] > 0.3, "pillar in " + x + " m behind the nozzle (rocket " + v + " m/s) visible: opacity " + look[1]);
            }
        }
        // at the nozzle the jet is faster than any projectile: the column there is less frequent than the trace
        assertTrue(LaunchCloud.column(m, 1, ua.zentix.incoming.client.fx.plume.TrailModel.inverseSpeed(30, 0)) < 0.05);
    }

    /**
     * presentation: heat - engine heat in the air × time, soot and drops - the same thickness as food, dust - looseness;
     *  the jet does not blow past the ground.
     */
    @Test
    void feedTakesTheProductsOfTheBurn() {
        Motor grad = motor(WeaponType.ROCKET);
        LaunchCloud c = new LaunchCloud(CloudModel.Air.STANDARD, 64, 1, 0.4f, 0.3f, 0.2f, 0);
        double sin = Math.sin(Math.toRadians(30)), cos = Math.cos(Math.toRadians(30));
        assertTrue(c.feed(grad, 0.05, 0, 66.5, 0, -cos, -sin, 0));
        assertTrue(c.feed(grad, 0.05, 1, 67, 0, -cos, -sin, 0));
        assertFalse(c.feed(grad, 0.05, 0, 66.5, 0, 0, 1, 0), "jet up");
        assertEquals(grad.heatFlow() * 0.1, c.heat(), 1e-6 * c.heat());
        double ext = grad.smoke().extinction * grad.smokeFlow() * 0.1;
        assertEquals(ext, CloudModel.SOOT_K * c.soot() + CloudModel.DROP_K * c.water(), 1e-9 * ext);
        assertEquals(LaunchCloud.DUST_PER_KG * grad.exhaust() * 0.1, c.dust(), 1e-9);
        LaunchCloud stone = new LaunchCloud(CloudModel.Air.STANDARD, 64, 0, 0.5f, 0.5f, 0.5f, 0);
        stone.feed(grad, 0.05, 0, 66.5, 0, -cos, -sin, 0);
        assertEquals(0, stone.dust(), 0, "the stone does not generate dust");
        assertTrue(c.life() > 10, "the cloud of the salvo is visible " + c.life() + " s");
    }

    /**
     * Cloud thermal - MTT: at a point source the top of the center (8F/(α³N²))^¼ with F = 3B/(4π, for ~π/N; from the small initial
     *  radius (the ball where the heat is held 600 K: 6 m versus 150 m rise) - within 15 % (the initial thermal without impulse
     *  does not reach self-similar rise immediately); at night (N is larger) - lower as N^−½.
     */
    @Test
    void cloudRisesAsAnMttThermal() {
        double heat = 2e8, b = Thermal.buoyancy(heat), f = 3 * b / (4 * Math.PI), a = CloudModel.ALPHA;
        for (double n : new double[]{CloudModel.N_STANDARD, Stability.brunt(Stability.F)}) {
            CloudModel.Air air = new CloudModel.Air(n, 0, 0, 0.14, 3, 0.5);
            Thermal t = new Thermal(b, CloudModel.G * (1 - CloudModel.T_AIR / 600), 0.5, air);
            double top = Math.pow(8 * f / (a * a * a * n * n), 0.25);
            assertEquals(top, t.topZ, 0.15 * top, "N = " + n);
            assertEquals(a * top, t.topR, 0.25 * a * top);
            assertEquals(Math.PI / n, t.topSeconds, 0.35 * Math.PI / n);
        }
    }
    /**
     * The rebuild after the feed ends integrates the whole rise (~1 ms of one thread) and cannot yield: never in
     * {@link LaunchCloud#emit}, which runs within the shared 2 ms preparation budget (review of #509: eight clouds whose
     * feed had just ended took 2.6–2.8 ms there), and in the client tick one cloud at a time, the earliest ended first
     * ({@link LaunchCloud#settle}; all at once, 8 clouds stalled a tick ~7 ms, 100 ~90 ms). Feeds end below the 1.25 rebuild
     * step, so the last fed heat waits for that rebuild; a waiting cloud keeps its complete thermal.
     */
    @Test
    void finalRebuildIsOnePerTickAndNeverInEmit() {
        Motor grad = motor(WeaponType.ROCKET);
        double s0 = SmokeGrid.seconds(0);
        java.util.List<LaunchCloud> clouds = new java.util.ArrayList<>();
        java.util.List<Thermal> fed = new java.util.ArrayList<>();
        for (int i = 0; i < 5; i++) {
            LaunchCloud c = new LaunchCloud(CloudModel.Air.STANDARD, 64, 1, 0.4f, 0.3f, 0.2f, s0);
            assertTrue(c.feed(grad, 0.10, s0, 0, 66.5, 0, 0, -1, 0));
            assertTrue(c.feed(grad, 0.01, s0 + 0.05, 0, 66.5, 0, 0, -1, 0));
            clouds.add(c);
            fed.add(c.thermal());
        }
        assertNull(LaunchCloud.settle(clouds, s0 + 0.05), "the feed has not ended yet");
        for (LaunchCloud c : clouds) assertTrue(c.emit(s0 + 0.3, (x, y, z, ax, ay, az, sh, sv, soot, d, w, r, g, b, k, rise) -> {}));
        for (int i = 0; i < 5; i++) assertSame(fed.get(i), clouds.get(i).thermal(), "emit rebuilt a thermal inside the preparation budget");
        for (int tick = 1; tick <= 5; tick++) {
            assertNotNull(LaunchCloud.settle(clouds, s0 + 0.3));
            long rebuilt = java.util.stream.IntStream.range(0, 5).filter(i -> clouds.get(i).thermal() != fed.get(i)).count();
            assertEquals(tick, rebuilt, "one rebuild per tick");
        }
        assertNull(LaunchCloud.settle(clouds, s0 + 0.4), "one rebuild for the heat fed");
    }

    /**
     * A Grad salvo's launches feed the ground cloud they strike: the next rocket off the same rack 0.5 s later feeds the
     * cloud its predecessors raised while it sits on the launcher ({@link LaunchCloud#joins}); separate clouds 0.5 s apart on
     * one path, each eroded by its own billows, draw one smooth mass. A launch after the pause, from a second launcher beside
     * it, over other ground, or after the cloud rose off the launcher starts its own.
     */
    @Test
    void aSalvoFeedsTheCloudItStrikes() {
        Motor grad = motor(WeaponType.ROCKET);
        double sin = Math.sin(Math.toRadians(30)), cos = Math.cos(Math.toRadians(30));
        LaunchCloud c = new LaunchCloud(CloudModel.Air.STANDARD, 64, 1, 0.4f, 0.3f, 0.2f, 0);
        for (int tick = 0; tick < 4; tick++) assertTrue(c.feed(grad, 0.05, tick * 0.05, 0, 66.5, 0, -cos, -sin, 0));
        double last = 3 * 0.05;
        // the next tube, half a metre over on the rack
        assertTrue(c.joins(64, 0, 66.5, 0.5, -cos, -sin, 0, last + 0.5), "the next rocket of the salvo");
        // the cloud rises off the launcher (centre above its radius ~1.4 s after the first launch): the launches after that
        // start the next cloud there, so products never jump into a cloud already aloft
        double t = last;
        while (c.joins(64, 0, 66.5, 0.5, -cos, -sin, 0, t + 0.5) && t < 60) {
            t += 0.5;
            c.feed(grad, 0.05, t, 0, 66.5, 0.5, -cos, -sin, 0);
        }
        assertTrue(t >= last + 0.5 && t < last + 4, "the cloud left the ground " + (t - last) + " s after the first launches");
        assertTrue(c.thermal().height(t + 0.5) > c.thermal().radius(t + 0.5), "it left because it rose off the ground");
        c = new LaunchCloud(CloudModel.Air.STANDARD, 64, 1, 0.4f, 0.3f, 0.2f, 0);
        for (int tick = 0; tick < 4; tick++) assertTrue(c.feed(grad, 0.05, tick * 0.05, 0, 66.5, 0, -cos, -sin, 0));
        assertFalse(c.joins(64, 0, 66.5, 0.5, -cos, -sin, 0, last + LaunchCloud.JOIN_GAP + 0.1), "after the pause");
        assertFalse(c.joins(64, 40, 66.5, 0, -cos, -sin, 0, last + 0.5), "another launcher 40 m off");
        assertFalse(c.joins(64, 0, 66.5, 12, -cos, -sin, 0, last + 0.5), "a second launcher 12 m beside it");
        assertFalse(c.joins(64, 0, 66.5, 0, -cos, -sin, 0, -LaunchCloud.JOIN_GAP - 0.1), "a launch long before the cloud's");
        assertFalse(c.joins(70, 0, 72.5, 0.5, -cos, -sin, 0, last + 0.5), "another ground");
        assertFalse(c.joins(65, 0, 67.5, 0.5, -cos, -sin, 0, last + 0.5), "a block higher");
        assertFalse(c.joins(64, 0, 66.5, 0.5, 0, 1, 0, last + 0.5), "a jet up never strikes it");
        LaunchCloud fresh = new LaunchCloud(CloudModel.Air.STANDARD, 64, 1, 0.4f, 0.3f, 0.2f, 0);
        assertFalse(fresh.joins(64, 0, 66.5, 0, -cos, -sin, 0, 0.1), "a cloud fed nothing");
        // joined, the rockets' products add up in one cloud
        double heat = c.heat();
        assertTrue(c.feed(grad, 0.05, last + 0.5, 0, 66.5, 0.5, -cos, -sin, 0));
        assertEquals(heat + grad.heatFlow() * 0.05, c.heat(), 1e-9 * c.heat());
    }
}
