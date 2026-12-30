package ua.zentix.incoming.client.far;

import ua.zentix.base.api.SiteAir;
import ua.zentix.base.api.Sightline;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.blast.client.Room;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.layer.HeatPass;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.WaterBlast;
import ua.zentix.incoming.client.fx.layer.WaterDecal;
import ua.zentix.incoming.nuclear.model.ChemicalFront;
import ua.zentix.incoming.nuclear.model.ShockOptics;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.scene.light.Sight;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Distant explosions: model-based clouds (including an underground bomb), billows behind a ridge. */
class FarBlastsTest {
    /** Cooling fireballs hidden by day do not occupy particle-light slots; physical world light remains. */
    @Test
    void hiddenCoolingBallsDoNotEnterParticleLights() throws ReflectiveOperationException {
        Class<?> eventType = Class.forName(FarBlasts.class.getName() + "$Event");
        var constructor = eventType.getDeclaredConstructor(net.minecraft.client.multiplayer.ClientLevel.class,
                BlastSource.class, CloudModel.class, double.class, double.class, double.class,
                ua.zentix.incoming.warhead.GroundMaterial.class, long.class, boolean.class, BlastSource.class, FarBlasts.Resent.class);
        constructor.setAccessible(true);
        var collect = FarBlasts.class.getDeclaredMethod("light", eventType, FarView.class, FarSprites.class,
                ua.zentix.incoming.client.fx.layer.FxLights.class, double.class, double.class, double.class,
                double.class, double.class, double.class, double.class);
        collect.setAccessible(true);
        var balls = ua.zentix.incoming.client.fx.layer.FxLights.class.getDeclaredField("balls");
        balls.setAccessible(true);
        FarView day = new FarView(Vec3.ZERO, null, null, null, 0, 1000, 0.001, 1, 1, 1, null,
                Sight.CLEAR, 200, 130, 0, Sight.Air.at(0, Sight.CLEAR));
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE}) {
            CloudModel m = model(w);
            double t = m.burnSeconds;
            while (t < m.fireSeconds && CloudModel.glowShare(m.ballKelvin(t), 1) > 0) t += 0.005;
            double[] physical = new double[4];
            m.emittedLight(t, physical);
            assertTrue(t < m.fireSeconds && physical[3] > 0, "a hidden body has nonzero flux: " + w);
            Object event = constructor.newInstance(null, m.source, m, 0, 0, 0,
                    ua.zentix.incoming.warhead.GroundMaterial.DIRT, 1L, false, m.source, null);
            var lights = new ua.zentix.incoming.client.fx.layer.FxLights();
            // The actual FarBlasts.light path, one hundred hidden strikes: neither occupy a slot nor draw the body before returning.
            for (int i = 0; i < 100; i++) collect.invoke(null, event, day, null, lights, t * 20, 0, 0, 200, 200, 0, 0);
            assertEquals(new org.joml.Matrix4f().zero(), balls.get(lights), "hidden fireballs do not enable FxLights: " + w);
        }
    }

    /** The light kept for a frame is the law's to the last bit, whatever was asked before it: colour, brightness and flux, back in time too (a replay). */
    @Test
    void theKeptLightIsTheLaws() throws ReflectiveOperationException {
        Class<?> eventType = Class.forName(FarBlasts.class.getName() + "$Event");
        var constructor = eventType.getDeclaredConstructors()[0];
        var ball = eventType.getDeclaredMethod("ballLight", double.class);
        var flux = eventType.getDeclaredMethod("emitted", double.class);
        var colour = eventType.getDeclaredMethod("colour", double.class);
        for (var o : List.of(constructor, ball, flux, colour)) o.setAccessible(true);
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE, WeaponType.ROCKET}) {
            CloudModel m = model(w);
            Object e = constructor.newInstance(null, m.source, m, 0, 0, 0, ua.zentix.incoming.warhead.GroundMaterial.DIRT, 1L, false, m.source, null);
            double[] law = new double[4];
            for (double age : new double[]{0, 0.3, 1, 1, 7.25, 20 * m.burnSeconds, 20 * m.fireSeconds - .01, 0.3, 20 * m.fireSeconds + 1}) {
                m.ballLight(age / 20, law);
                double most = Math.max(Math.max(law[0], Math.max(law[1], law[2])), 1e-12);
                org.junit.jupiter.api.Assertions.assertArrayEquals(law, (double[]) ball.invoke(e, age), w + " ball at " + age);
                org.junit.jupiter.api.Assertions.assertArrayEquals(new float[]{(float) (law[0] / most), (float) (law[1] / most), (float) (law[2] / most)}, (float[]) colour.invoke(e, age), w + " colour at " + age);
                m.emittedLight(age / 20, law);
                org.junit.jupiter.api.Assertions.assertArrayEquals(law, (double[]) flux.invoke(e, age), w + " flux at " + age);
            }
        }
    }

    /** Two in one mine: the tops of the columns between them, 50 m over both, hide nothing; seen from far off, a covered burst stays hidden. */
    @Test
    void aBallInAMineIsSeenAcrossIt() {
        ua.zentix.base.api.Sightline.Heights land = (x, z) -> 70;
        assertTrue(FarBlasts.covered(land, 0, 20, 0));
        assertFalse(FarBlasts.covered(land, 0, 70, 0));
        double line = ua.zentix.base.api.Sightline.trace(land, 0, 20, 0, 40, 21, 0).hidden();
        assertTrue(line > 40, "the tops alone would hide it");
        assertEquals(1, FarBlasts.visible(2, 3, FarBlasts.body(line, true, 40, 200)), 1e-12);
        assertEquals(line, FarBlasts.body(line, true, 400, 200), "far off");
        assertEquals(line, FarBlasts.body(line, false, 40, 200), "a hill before an open burst");
    }

    /** The visible front follows the law from the first frame rather than jumping to the column radius; no dark rim at the edge. */
    @Test
    void waterWaveStartsAtItsOwnFrontWithASoftEdge() {
        WaterBlast w = new WaterBlast(50, 0, 4);
        float[] dark = new float[WaterDecal.SAMPLES], foam = new float[WaterDecal.SAMPLES];
        for (double t : new double[]{0.1, 1, 4, 10}) {
            double front = FarBlasts.waterProfile(w, t, dark, foam);
            assertEquals(w.waveRadius(t), front, 1e-9);
            if (t == 0.1) assertTrue(front < w.radius, "the first frame is not stretched to the column radius");
            assertEquals(0, dark[0], 0, "the front edge is transparent");
            for (float d : dark) assertTrue(d >= 0 && d <= 0.35, "no dense dark disc");
        }
    }

    /** Surface-explosion clouds follow the model in a standard atmosphere. */
    private static final List<CloudModel> MODELS = List.of(model(WeaponType.ROCKET), model(WeaponType.LOITER), model(WeaponType.DRONE),
            model(WeaponType.MISSILE));

    private static CloudModel model(WeaponType w) {
        return new CloudModel(BlastSource.of(w, false), SiteAir.STANDARD);
    }

    /** Stabilized cloud top from Church (1969): 92.6·W^¼ m, W in kg TNT. */
    private static double church(double kg) {
        return 92.6 * Math.pow(kg, 0.25);
    }


    /**
     * The explosive-only cloud (Grad, Lancet) rises as in Church: its top is within 15 % of 92.6·W^¼; fuel
     * (Shahed, missile) lifts it higher, with tens of times more heat than the charge.
     */
    /**
     * The bomb uses the same cloud model: venting at 3 m gives a cloud from the escaped charge share (higher than Grad,
     * lower than the full charge at the surface); deeper, gases from the bore (bore cross-section share) form a small cloud.
     */
    @Test
    void bunkerCloudsComeFromTheModel() {
        ua.zentix.incoming.warhead.BuriedBlast shallow = new ua.zentix.incoming.warhead.BuriedBlast(2423, 3);
        BlastSource breach = new BlastSource(WeaponType.BUNKER, shallow.airCharge(BlastSource.hole()), 0, true, false);
        CloudModel m = CloudModel.buried(breach, SiteAir.STANDARD, false);
        CloudModel whole = new CloudModel(new BlastSource(WeaponType.BUNKER, 2423, 0, true, false), SiteAir.STANDARD);
        assertTrue(m.thermal.topZ() < whole.thermal.topZ() && m.thermal.topZ() > model(WeaponType.ROCKET).thermal.topZ(), "venting: top " + m.thermal.topZ() + ", full charge " + whole.thermal.topZ());
        ua.zentix.incoming.warhead.BuriedBlast deep = new ua.zentix.incoming.warhead.BuriedBlast(2423, 20);
        CloudModel vent = new CloudModel(new BlastSource(WeaponType.BUNKER, deep.airCharge(BlastSource.hole()), 0, true, true), SiteAir.STANDARD);
        assertTrue(vent.thermal.topZ() < m.thermal.topZ(), "bore gases rise less than venting");
    }

    @Test
    void cloudsRiseByTheirHeat() {
        for (CloudModel m : MODELS) {
            double top = m.thermal.topZ() + m.thermal.topR(), church = church(m.source.chargeKg());
            if (m.source.fuelKg() > 0) assertTrue(top > 1.5 * church, m.source + ": top " + top + " versus Church " + church);
            else assertEquals(1, top / church, 0.15, m.source + ": top " + top + " versus Church " + church);
        }
    }

    @Test
    void puffsSinkBehindTheRidgeSmoothly() {
        assertEquals(1, FarBlasts.visible(5, 6, 0), "open site: everything is visible, including the ground-level part");
        assertEquals(0, FarBlasts.visible(20, 6, 40), 1e-12, "the whole billow is below the ridge");
        assertEquals(1, FarBlasts.visible(60, 6, 40), 1e-12, "the whole billow is above the ridge");
        assertEquals(0.5, FarBlasts.visible(40, 6, 40), 1e-12, "the ridge bisects the billow");
        // billow above ground, ridge at ground level: all visible; as the ridge grows, the billow disappears without a jump
        assertEquals(1, FarBlasts.visible(10, 6, 1e-9), 1e-12);
        double prev = 1;
        for (double line = 0; line < 30; line += 0.5) {
            double v = FarBlasts.visible(15, 6, line);
            assertTrue(v <= prev + 1e-12 && prev - v < 0.2, "smooth at " + line + ": " + prev + " → " + v);
            prev = v;
        }
    }

    @Test
    void cloudsGlowAtNightNotByDay() {
        // frame eye adaptation without fire at the eye (Sight.exposure), with noon and midnight sky light (getSkyDarken 0,2);
        // clouds 130 blocks above the site; the fireball is
        // the model detonation-products flash
        double day = Sight.adapted(1, 1), night = Sight.adapted(1, 0.17), h = 130;
        double[] light = new double[4];
        for (CloudModel m : MODELS) {
            double nightPeak = 0;
            // by day, cloud glow lasts only while detonation products emit (~3000 K); the fuel fireball (~1500 K) does not light them
            for (double t = 0; t < m.fireSeconds; t += 0.05) {
                m.emittedLight(t, light);
                nightPeak = Math.max(nightPeak, FarBlasts.cloudGlow(light[3], m.ballRadius(t), h, night));
                boolean lit = FarBlasts.SKY_PEAK * FarBlasts.cloudGlow(light[3], m.ballRadius(t), h, day) >= Sight.THRESHOLD;
                assertTrue(!lit || t < m.heBallSeconds, m.source + ": daytime glow at " + t + " s, flash until " + m.heBallSeconds);
            }
            assertTrue(FarBlasts.SKY_PEAK * nightPeak > Sight.THRESHOLD,
                    m.source + ": at night, cloud undersides above the explosion visibly brighten; the budget does not demand a half-white sky for every charge");
            assertTrue(nightPeak <= 1, "no brighter than white");
        }
    }

    @Test
    void hiddenBallGlowsNoBrighterThanItsVeil() {
        // frame eye adaptation without fire at the eye (Sight.exposure): noon and midnight
        double day = Sight.adapted(1, 1), night = Sight.adapted(1, 0.17);
        double[] light = new double[4];
        for (CloudModel m : MODELS) {
            double peak = 0;
            for (double t = 0; t < m.heBallSeconds; t += 0.01) {
                m.ballLight(t, light);
                peak = Math.max(peak, light[3]);
            }
            assertTrue(FarBlasts.behind(peak, day, 1) < 0.5, m.source + ": by day, glow beyond the edge is barely visible");
            assertEquals(Sight.VEIL_PEAK, FarBlasts.behind(peak, night, 1), 1e-9, m.source + ": at night, as strong as the veil, no brighter");
        }
        assertTrue(Sight.VEIL_PEAK < Sight.HALO, "a hidden fireball shines less than an open fireball glare");
        assertTrue(FarBlasts.behind(8, night, 0.01) < FarBlasts.behind(8, night, 1), "haze attenuates the glow");
    }

    @Test
    void raysCoverTheBallDiscFacingTheEye() {
        // eye above and to the side, as from a high-rise: ring points are a radius from the center, across the ray; one is horizontally to the side
        Vec3 eye = new Vec3(-30, 126, 60);
        double[] p = new double[3];
        for (int i = 0; i <= FarBlasts.RING_RAYS; i++) {
            FarBlasts.disc(eye, 0, 0, 0, 7, i, p);
            double off = Math.sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]);
            assertEquals(i == 0 ? 0 : 7, off, 1e-9, "point " + i);
            assertEquals(0, p[0] * -eye.x + p[1] * -eye.y + p[2] * -eye.z, 1e-6, "point " + i + " across the ray");
        }
        FarBlasts.disc(eye, 0, 0, 0, 7, 1, p);
        assertEquals(0, p[1], 1e-9, "the first is to the side, at center height");
        FarBlasts.disc(new Vec3(0, 100, 0), 0, 0, 0, 7, 2, p);
        assertTrue(Double.isFinite(p[0] + p[1] + p[2]), "eye directly above the fireball");
    }


    /**
     * Contact follows what lies beneath the point, not its kind: a roof hit (column top at the point) or wall hit
     * (point on the face, column beyond is a wall higher than the point) gives 0; over a craft 100 m above grass, 100; unknown terrain, 0.
     */
    @Test
    void contactByWhatIsUnderThePoint() {
        // house x 0..9 up to height 80, street at 64
        Sightline.Heights town = (x, z) -> x >= 0 && x < 10 ? 80 : 64;
        assertEquals(0, FarBlasts.overSurface(town, new Vec3(5.5, 79.8, 5.5)), 1e-9, "roof: point in the top block");
        assertEquals(0, FarBlasts.overSurface(town, new Vec3(-0.001, 70, 5.5)), 1e-9, "wall: point on the outer face");
        assertEquals(100, FarBlasts.overSurface(town, new Vec3(-50.5, 164, 5.5)), 1e-9, "craft above the street");
        assertEquals(0, FarBlasts.overSurface((x, z) -> Double.NaN, new Vec3(0, 300, 0)), 1e-9, "unknown: surface burst");
    }

    /**
     * Visible conventional-explosion front (23.10 complaint: "no ring at all"): absent while inside the fireball;
     * outside, a sphere at the law radius ({@code ChemicalFront}), with refractive-index jump from its Kinney–Graham
     * pressure. Visible while the pressure jump exceeds the visibility threshold: edge displacement grows with
     * pressure at fixed geometry; a Shahed gives a viewer at 50–300 m at least a pixel of displacement, while a front
     * 2 km from the explosion (0.03 psi), viewed from 1 km away, falls below the pass threshold.
     */
    @Test
    void shockFrontIsSeenWhileItsJumpIs() {
        ChemicalFront f = ChemicalFront.of(50, true, 2500);
        double[] out = new double[3], dn = new double[4];
        double pixel = Math.toRadians(70) / 1080, ball = 6;
        assertFalse(FarBlasts.front(f, f.arrivalSeconds(5), ball, 0, out, dn), "inside the fireball");
        assertTrue(FarBlasts.front(f, f.arrivalSeconds(10), ball, 0, out, dn));
        assertEquals(10, out[0], 1e-6);
        assertEquals(0, out[2], 1e-12, "surface burst: hemisphere above ground");
        double jump = ShockOptics.indexJump(f.kpa(10), HeatPass.N0);
        for (double v : dn) assertEquals(jump, v, 1e-15);
        assertTrue(FarBlasts.front(f, f.arrivalSeconds(30), ball, 20, out, dn));
        assertEquals(-20.0 / 30, out[2], 1e-9, "airburst 20 m above ground");
        // displacement grows with pressure at fixed geometry
        double last = Double.MAX_VALUE;
        for (double r = 10; r < 2000; r *= 1.2) {
            double w = ShockOptics.most(r, ShockOptics.indexJump(f.kpa(r),
                    HeatPass.N0), 100, pixel) / pixel;
            assertTrue(w <= last, r + " m");
            last = w;
        }
        for (double view : new double[]{50, 100, 300}) {
            double r = 0.5 * view;
            assertTrue(FarBlasts.front(f, f.arrivalSeconds(r), ball, 0, out, dn));
            double w = ShockOptics.most(out[0], dn[0], view - r, pixel) / pixel;
            assertTrue(w > 0.3, "viewer at " + view + " m: " + w + " px");
        }
        assertTrue(FarBlasts.front(f, f.arrivalSeconds(2000), ball, 0, out, dn));
        assertTrue(ShockOptics.most(out[0], dn[0], 1000, pixel) / pixel < HeatPass.SHIFT_MIN, "2 km viewed from 1 km");
    }

    /** Its size alone was held: the ball of a strike in a closed room rose out through the roof. */
    @Test
    void aBallShutInARoomDoesNotRiseOutOfIt() {
        for (double way : new double[]{0, 1, 5, 20}) for (double law : new double[]{1, 3, 8}) {
            double room = 3, r = Math.min(law, room), k = Room.held(r, law, way, room);
            assertTrue(way * k + r <= room + 1e-9, "ball of " + r + " m gone " + way * k + " m in a room of " + room);
            assertEquals(1, Room.held(law, law, way, Double.POSITIVE_INFINITY), "in the open the law's way");
            // walls broken, the room grows until it holds the ball and its way: letting go there moves nothing
            assertEquals(1, Room.held(law, law, way, law + way), 1e-9, "no jump where the room ends");
        }
    }

    /** The walls gone, a ball let go before its room held its way too jumped by up to 11 m in one tick. */
    @Test
    void aBallLetOutOfItsRoomComesOutWithoutAJump() {
        for (CloudModel m : MODELS) for (int broken : new int[]{2, 10, 20, 30}) {
            double room = 3, before = Double.NaN;
            for (int tick = 0; tick < 80; tick++) {
                double t = tick / 20.0, x = m.ballX(t), y = m.ballHeight(t) - FarBlasts.LIFT, z = m.ballZ(t), way = Math.sqrt(x * x + y * y + z * z);
                double most = Math.max(0.5 * m.fuelBall, m.heBall), law = m.ballRadius(t);
                if (tick >= broken && room < Double.POSITIVE_INFINITY) room = Room.letOut(room, most + way);
                double gone = way * Room.held(Math.min(law, room), law, way, room);
                assertTrue(!(Math.abs(gone - before) > 3), "walls broken at tick " + broken + ": from " + before + " to " + gone + " m at tick " + tick);
                before = gone;
            }
            assertEquals(Double.POSITIVE_INFINITY, room, "the walls hold it no longer");
        }
    }
}
