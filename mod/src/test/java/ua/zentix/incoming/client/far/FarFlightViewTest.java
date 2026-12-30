package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.ClientWeaponSpec;
import ua.zentix.incoming.client.ClientWeaponSpec.FarLook;
import ua.zentix.base.api.Air;
import ua.zentix.incoming.client.fx.plume.Flame;
import ua.zentix.base.api.Stability;
import ua.zentix.incoming.client.fx.plume.TrailModel;
import ua.zentix.incoming.client.fx.plume.TrailModel.Trail;
import ua.zentix.base.api.Wind;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.render.FarModels;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.scene.light.Sight;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Projectile in the distance: shadow of the body and trail at any range, torch day and night, trail points by phases and packets. */
class FarFlightViewTest {

    /**
     * An ICBM's oldest pad points seen from 1.5 km (the pad's chunk unloaded, no LOD tiles): the client's ground is
     * unknown, so their clearance comes from the launch cloud's ground. Unbounded, the wander bent the column's foot,
     * laid 2 m over the pad, 9–14 m down into the ground (a hook at the lowest tip); bounded, no seed and no age puts
     * it under the ground.
     */
    /** The body is the far view's before the edge fog reaches it, the game's own or Photon's; near it is the entity's alone, and between them it changes smoothly. */
    @Test
    void bodyLeavesTheEntityBeforeTheEdgeFog() {
        double world = 192, was = 0;
        for (double d = 0; d <= 2 * world; d++) {
            for (boolean pack : new boolean[] {true, false}) {
                double share = FarView.bodyShare(d, 20, 0, 52, world, pack);
                double fog = pack ? 1 - Math.pow(2, -8 * Math.pow(d / world, 8)) : Math.clamp((d - 0.9 * world) / (0.1 * world), 0, 1);
                assertTrue(fog < 0.3 || share == 1, d + " blocks, pack " + pack + ": fog " + fog + ", share " + share);
                if (d < 0.5 * world) assertEquals(0, share, d + " blocks");
                if (pack) {
                    assertTrue(share >= was && share - was < 0.05, d + " blocks: " + was + " to " + share);
                    was = share;
                }
            }
        }
        assertEquals(0, FarView.bodyShare(50, 0, 0, 52, 32, true), "too near for a tile");
    }

    @Test
    void padPointsWithoutClientGroundStayAboveTheLaunchGround() {
        double pad = 65, y = 66.99;
        assertEquals(Double.POSITIVE_INFINITY, FarFlightView.clearance(y, Double.NaN, Double.NaN));
        assertEquals(1.99, FarFlightView.clearance(y, Double.NaN, pad), 1e-9);
        assertEquals(1.0, FarFlightView.clearance(y, 65.99, pad), 1e-9, "the client's own ground comes first");
        double[] out = new double[3];
        double unbounded = 0, bounded = Double.POSITIVE_INFINITY;
        for (long seed = 0; seed < 64; seed++) {
            for (double age = 0.5; age <= 15; age += 0.5) {
                TrailModel.wander(seed * 0x9E3779B97F4A7C15L, 3, age, Stability.D, 8.2, 11, Double.POSITIVE_INFINITY, out);
                unbounded = Math.min(unbounded, y + out[1] - pad);
                TrailModel.wander(seed * 0x9E3779B97F4A7C15L, 3, age, Stability.D, 8.2, 11, FarFlightView.clearance(y, Double.NaN, pad), out);
                bounded = Math.min(bounded, y + out[1] - pad);
            }
        }
        assertTrue(unbounded < -3, "without a ground the foot goes under the pad: " + unbounded);
        assertTrue(bounded > 0, "the foot stays above the pad: " + bounded);
    }
    private static final double PIXEL = Math.toRadians(70) / 1080;
    private static final UUID ID = UUID.randomUUID();

    private static FarLook far(WeaponType weapon) {
        return ClientWeaponSpec.of(weapon).airframe(false).far();
    }

    @Test
    void bodyIsTrueSizeAndCoversTheSameSky() {
        double[] out = new double[2];
        for (WeaponType w : WeaponType.values()) {
            FarLook look = far(w);
            double r = Math.sqrt(look.area() / Math.PI);
            for (double d : new double[]{50, 300, 1000, 4000, 8000}) {
                FarFlightView.body(look.area(), d, PIXEL, out);
                assertEquals(Math.max(r, 0.5 * Sight.MIN_PIXELS * PIXEL * d), out[0], 1e-9, w + " on " + d + ": true size or spot");
                assertEquals(r * r, out[1] * out[0] * out[0], 1e-9, w + " on " + d + ": the same sky is closed");
            }
        }
    }

    @Test
    void droneFadesWithDistanceLikeACamera() {
        // silhouette of Shahed (span 2,5 m) - circle 1,07 m: beyond 1,5 km - 1,3 px, spot in 1,5 px a little paler; beyond 4 km - pale dot
        double[] out = new double[2];
        FarFlightView.body(far(WeaponType.DRONE).area(), 1500, PIXEL, out);
        assertEquals(0.5 * Sight.MIN_PIXELS * PIXEL * 1500, out[0], 1e-9);
        assertTrue(out[1] > 0.6 && out[1] < 0.8, "for 1,5 km: " + out[1]);
        FarFlightView.body(far(WeaponType.DRONE).area(), 4000, PIXEL, out);
        assertTrue(out[1] > 0.05 && out[1] < 0.15, "for 4 km: " + out[1]);
        // B-2 (range 52 m) for 8 km - more spot: real size and continuous
        FarFlightView.body(far(WeaponType.BUNKER).area(), 8000, PIXEL, out);
        assertEquals(1, out[1], 1e-12);
    }

    /**
     * A trail narrower than {@link Sight#MIN_PIXELS} on screen is drawn that wide ({@link SmokeTubes#look}: its width at half
     * depth one and a half pixels) and paler by the same amount: the same matter across, τ·σ.
     */
    @Test
    void thinTrailKeepsItsCoverage() {
        FarView view = SmokeTubesTest.view(net.minecraft.world.phys.Vec3.ZERO, new net.minecraft.world.phys.Vec3(0, 0, 1));
        SmokeTubes.Node end = new SmokeTubes.Node();
        double sigma = 1.7, e = 0.8;
        end.z = 100;
        SmokeTubes.look(view, end, sigma, e, 1);
        assertEquals(sigma, end.sigma, 1e-12, "close - its width");
        assertEquals(e, end.extinction, 1e-12);
        end.z = 5000;
        SmokeTubes.look(view, end, 0.4, e, 1);
        assertEquals(Sight.MIN_PIXELS * view.pixel() * 5000, 2 * SmokeTubes.HALF_DEPTH * end.sigma, 1e-9, "already a pixel - one and a half pixels");
        assertEquals(e, end.extinction, 1e-12, "the same matter, and so paler by the same amount");
    }

    @Test
    void rocketMotorIsSparkByDayAndGlareAtNight() {
        Flame flame = far(WeaponType.ROCKET).stage(FlightPhase.BOOST).flame(Air.SEA, Air.SEA);
        assertNotNull(flame);
        double d = 2000, t = Sight.transmittance(d, Sight.CLEAR);
        double[] day = new double[5], night = new double[5];
        Sight.light(flame.lightRadius(), Sight.adapted(flame.brightness(), 1) * t, d, PIXEL, day);
        Sight.light(flame.lightRadius(), Sight.adapted(flame.brightness(), 0.17) * t, d, PIXEL, night);
        assertTrue(day[2] < 1 && day[4] == 0, "during the day - a spark without a veil: " + day[2]);
        assertTrue(night[2] > 1 && night[4] / d > 0.01, "at night - glare and veil: " + night[2] + ", " + Math.toDegrees(night[4] / d) + "°");
        // at night visible even for 8 km
        double far = 8000;
        Sight.light(flame.lightRadius(), Sight.adapted(flame.brightness(), 0.17) * Sight.transmittance(far, Sight.CLEAR), far, PIXEL, night);
        assertTrue(night[2] > 1, "for 8 km at night: " + night[2]);
    }

    /**
     * Night launch from behind (scene look gate launch-night-behind): camera at 8,4 m from the middle of the rocket accelerator torch. The eye
     *  also gets used to the fire in itself ({@code HeatPass} collects it in the frame, {@link Sight#exposure} - one habituation per frame):
     *  the torch is brighter than white by a few times, and the glare is a pale halo. With one night ×1200 (complaint 22.10: “the frame fills
     *  with orange”) the glare was in full force across the entire screen. In the distance, the torch does not retrain the eye: the glare and veil are 2 km away - as they were.
     */
    @Test
    void nearFlameAtNightAdaptsTheEye() {
        Flame flame = far(WeaponType.MISSILE).stage(FlightPhase.BOOST).flame(Air.SEA, Air.SEA);
        assertNotNull(flame);
        double night = 0.17, d = 8.4, r = flame.lightRadius();
        double[] out = new double[5];
        // in the old way: only the light of the sky
        double old = flame.brightness() * Sight.adapted(1, night);
        Sight.light(r, old, d, PIXEL, out);
        assertEquals(Sight.HALO, Math.min(Sight.HALO, Sight.SCATTER * old), 1e-12, "night ×1200: glare in full force");
        assertTrue(out[3] / d > Math.toRadians(70), "and wider than the screen: " + Math.toDegrees(out[3] / d) + "°");
        double exposure = exposureNear(flame, d, night);
        double seen = flame.brightness() * exposure;
        Sight.light(r, seen, d, PIXEL, out);
        assertTrue(Math.min(Sight.HALO, Sight.SCATTER * seen) < 0.1, "the glare of the torch near the eye is pale: " + Sight.SCATTER * seen);
        assertTrue(seen > 1, "the torch itself is brighter than white: " + seen);
        // illumination of the white wall near the eye: in the old way - hundreds of times brighter than white (the screen will not show it)
        double wall = HeatPassAtEye.at(flame, d);
        assertTrue(wall * Sight.adapted(1, night) > 500, "in the old way - hundreds of times brighter than white: " + wall * Sight.adapted(1, night));
        // for 2 km the fire in the eye hardly touches the eye
        assertTrue(exposureNear(flame, 2000, night) > 0.95 * Sight.adapted(1, night), "far away - night addiction");
    }

    /**
     * Accustoming the eye of a frame with one torch in d blocks - in the same way as in the game: the torch of the frame ({@link FarFlightView#lit}) -
     *  into the light of the world of this frame ({@link FarFlightView#heat}) and into the light of the eye of the next ({@link FarFlightView#flamesAtEye},
     * {@code HeatPass.Frame.eye}), addiction - {@link Sight#exposure}.
     */
    private static double exposureNear(Flame flame, double d, double ambient) {
        try {
            FarFlightView.lit(d, 0, 0, 0, -1, 0, flame, Vec3.ZERO, 0, Double.POSITIVE_INFINITY);
            FarFlightView.heat(new ua.zentix.incoming.client.fx.layer.HeatPass.Frame(), 0);
            ua.zentix.incoming.client.fx.layer.HeatPass.Frame next = new ua.zentix.incoming.client.fx.layer.HeatPass.Frame();
            next.eye(FarFlightView.flamesAtEye());
            return Sight.exposure(ambient, next.atEye());
        } finally {
            FarFlightView.reset();
        }
    }

    /** Illumination of the white wall near the eye from the torch in d blocks (linear, noon - 1): brightness × (r/d)². */
    private static final class HeatPassAtEye {
        static double at(Flame flame, double d) {
            double r = flame.lightRadius();
            return flame.brightness() * r * r / Math.max(d * d, r * r);
        }
    }

    /**
     * The trail smoke is from the end of the bright flame ({@link ua.zentix.incoming.client.fx.plume.TrailModel#emerged}, {@link Flame#flame}):
     *  the substance at the nozzle is the flame itself, after the end of the burnout the smoke appears, towards one and a half lengths - all of it; without flame - smoke
     *  immediately. The cooling tail to the Draper point ({@link Flame#length}) does not shine on the screen: there is already smoke there, otherwise
     *  there would be a gap of tens of meters between the fire and the smoke (complaint from the review of frames 22.10). The path is the one that the projectile flew
     *  from the birth point: the SAM rocket (launch at 16 m/s, ~180 m/s²) has a point born at the launch, through 0,5 s already at ~30 m.
     */
    @Test
    void trailSmokeStartsWhereTheFlameEnds() {
        Flame f = far(WeaponType.MISSILE).stage(FlightPhase.BOOST).flame(Air.SEA, Air.SEA);
        assertNotNull(f);
        double flame = f.flame();
        assertTrue(f.tailLuminance() < 0.01 * f.flameLuminance(), "the tail behind the flame does not shine: " + f.tailLuminance());
        assertEquals(0, ua.zentix.incoming.client.fx.plume.TrailModel.emerged(0, flame), 1e-12, "the nozzle has a flame");
        assertEquals(0, ua.zentix.incoming.client.fx.plume.TrailModel.emerged(flame, flame), 1e-12);
        assertEquals(1, ua.zentix.incoming.client.fx.plume.TrailModel.emerged(1.5 * flame, flame), 1e-12, "behind the flame is smoke");
        assertTrue(1.5 * flame < 0.5 * f.length(), "smoke - long before the Draper point: " + flame + " against " + f.length());
        assertEquals(1, ua.zentix.incoming.client.fx.plume.TrailModel.emerged(0, 0), 1e-12, "without flame - smoke immediately");
        double prev = 0;
        for (double x = 0; x <= 3 * flame; x += 0.05) {
            double e = ua.zentix.incoming.client.fx.plume.TrailModel.emerged(x, flame);
            assertTrue(e >= prev && e - prev < 0.05, "smoothly: " + x);
            prev = e;
        }
        // path of the accelerating SAM rocket for 0,5 s: v₀·t + a·t²/2
        Flame sam = ua.zentix.incoming.client.fx.plume.FlameModel.at(ClientWeaponSpec.SAM_BOOST, 0);
        double path = 16 * 0.5 + 0.5 * 180 * 0.25;
        assertEquals(1, ua.zentix.incoming.client.fx.plume.TrailModel.emerged(path, sam.flame()), 1e-12, "after 0,5 s after launch - smoke");
    }

    @Test
    void cruiseMissileEngineDoesNotGlow() {
        // turbofan exhaust — ~700 K without particles: neither day nor night
        assertNull(far(WeaponType.MISSILE).stage(FlightPhase.CRUISE).flame(Air.SEA, Air.SEA));
    }

    // ---------------------------------------------------------------- trail points along the way

    private static S2C.FarFlight packet(WeaponType weapon, long tick, FlightPhase phase) {
        return new S2C.FarFlight(ID, weapon.id(), false, false, true, new Vec3(tick * 3.0, 80 + tick, 0), new Vec3(3, 1, 0), 0, 0, 0,
                phase.ordinal(), 0, new Vec3(9000, 80, 0));
    }

    /** Path by packets times per 2 tick: phase - by tick. */
    private static FlightTrack track(WeaponType weapon, long from, long to, java.util.function.LongFunction<FlightPhase> phase) {
        FlightTrack t = new FlightTrack(ID, weapon, false);
        for (long tick = from; tick <= to; tick += 2) t.record(tick, packet(weapon, tick, phase.apply(tick)));
        return t;
    }

    private record Point(long serial, long tick, Trail style, long prev, double x, boolean last) {}

    private static List<Point> points(TrailPoints p) {
        List<Point> out = new ArrayList<>();
        for (long s = p.first(); s < p.end(); s++) {
            int i = TrailPoints.index(s);
            out.add(new Point(s, p.birth[i], p.style[i], p.prev[i], p.x[i], p.last[i]));
        }
        return out;
    }

    /**
     * The "Grad" trail is one tape along the path from the launch rail exit to the actual burnout path ({@link Trail#reach}): the game engine
     *  goes out at tick 50 (the phase of the next packet is with tick 51), and the tape goes further until the path reaches the section, and fades out at that point.
     */
    @Test
    void rocketTrailRunsAlongTheRealBurnPath() {
        FarLook look = far(WeaponType.ROCKET);
        Trail trail = look.stage(FlightPhase.BOOST).trail();
        FlightTrack t = track(WeaponType.ROCKET, 10, 400, tick -> tick <= 50 ? FlightPhase.BOOST : FlightPhase.CRUISE);
        TrailPoints p = new TrailPoints();
        FarFlightView.sample(new FarFlightView.Far(t, 1), 400, p);
        List<Point> pts = points(p);
        // path — √10 block per tick: burnout section passed in tick 10 + ⌈reach / √10⌉
        double step = Math.sqrt(10);
        long end = 10 + (long) Math.ceil(trail.reach() / step);
        Point last = pts.getLast();
        assertEquals(end, last.tick, "the tape ends where the burnout section is passed");
        assertTrue(last.last, "and fades out there");
        assertTrue(pts.stream().anyMatch(pt -> pt.tick > 60), "after the torch there is still smoke");
        for (int i = 0; i < pts.size(); i++) {
            Point pt = pts.get(i);
            assertSame(trail, pt.style);
            assertEquals(pt.tick * 3.0, pt.x, 1e-9, "place - on the way");
            assertEquals(i == 0 ? TrailPoints.NONE : pts.get(i - 1).serial, pt.prev, "one tape");
            assertEquals(i == pts.size() - 1, pt.last, "trail fades out only at the segment end");
        }
    }

    @Test
    void boosterTrailEndsWhereThePistonLeavesNone() {
        // accelerator smoke - tape until it burns out; the piston exhaust is not visible at this speed - there are no dots after it
        FarLook look = far(WeaponType.DRONE);
        FlightTrack t = track(WeaponType.DRONE, 0, 40, tick -> tick <= 20 ? FlightPhase.BOOST : FlightPhase.CRUISE);
        TrailPoints p = new TrailPoints();
        FarFlightView.sample(new FarFlightView.Far(t, 1), 40, p);
        List<Point> pts = points(p);
        Trail booster = look.stage(FlightPhase.BOOST).trail();
        assertFalse(pts.isEmpty());
        for (Point pt : pts) assertSame(booster, pt.style);
        assertTrue(pts.getLast().last, "booster trail fades out");
        assertTrue(pts.getLast().tick <= 22);
    }

    /**
     * Rule 2: a trail is air; a night nobody saw (8 h, {@code CountedJump}) makes every point that much older, so a Shahed's trail
     * laid before it is gone after it, while a point laid after it lives its own life.
     */
    @Test
    void aCountedNightAgesTrails() {
        FlightTrack t = track(WeaponType.DRONE, 0, 40, tick -> tick <= 20 ? FlightPhase.BOOST : FlightPhase.CRUISE);
        TrailPoints p = new TrailPoints();
        FarFlightView.sample(new FarFlightView.Far(t, 1), 40, p);
        p.expire(40);
        assertFalse(p.isEmpty(), "the trail lives two seconds after it was laid");
        long night = 8 * 3600 * 20;
        p.age(night);
        p.expire(40);
        assertTrue(p.isEmpty(), "the trail outlived an 8-hour night");
        Trail trail = far(WeaponType.DRONE).stage(FlightPhase.BOOST).trail();
        p.add(0, 100, 0, 41, trail, 0, 1, TrailPoints.NONE, 0.01f, 1200, 0, 5, 0, 0, 0.01f, 3);
        p.expire(42);
        assertFalse(p.isEmpty(), "a point laid after the night");
    }

    @Test
    void everyTrailNozzleFitsTheFrameCache() {
        for (WeaponType w : WeaponType.values()) {
            for (boolean payload : new boolean[]{false, true}) {
                ClientWeaponSpec.ClientAirframe a = ClientWeaponSpec.of(w).airframe(payload);
                for (boolean booster : new boolean[]{false, true}) {
                    assertTrue(a.trailNozzles(booster).size() <= FarFlightView.MAX_NOZZLES, w + " " + payload + " " + booster);
                }
            }
        }
    }

    @Test
    void rocketTrailStartsAtTheMuzzleNotInTheTube() {
        // ignition - in a pipe: fire without a trace (a trail wider than the pipe would stick out from it), a trace - from the first tick of acceleration
        FlightTrack t = track(WeaponType.ROCKET, 0, 20, tick -> tick < 6 ? FlightPhase.IGNITION : FlightPhase.BOOST);
        TrailPoints p = new TrailPoints();
        FarFlightView.sample(new FarFlightView.Far(t, 1), 20, p);
        List<Point> pts = points(p);
        long boost = 0;
        while (t.phase(boost) != FlightPhase.BOOST.ordinal()) boost++;
        assertEquals(boost, pts.getFirst().tick);
        assertEquals(TrailPoints.NONE, pts.getFirst().prev);
    }

    /** Path B-2 at the height of y of the world. */
    private static FlightTrack bomber(double y) {
        FlightTrack t = new FlightTrack(ID, WeaponType.BUNKER, true);
        for (long tick = 0; tick <= 40; tick += 2) {
            t.record(tick, new S2C.FarFlight(ID, WeaponType.BUNKER.id(), true, false, true, new Vec3(0, y, tick * 12.0), new Vec3(0, 0, 12), 0, 0, 0,
                    FlightPhase.CRUISE.ordinal(), 0, new Vec3(0, 60, 9000)));
        }
        return t;
    }

    @Test
    void bomberLeavesNoContrailWhereAirIsWarm() {
        // today's 300 blocks are +14 °C: according to Schmidt-Appleman there is no inversion
        TrailPoints p = new TrailPoints();
        FarFlightView.sample(new FarFlightView.Far(bomber(300), 1), 40, p);
        assertTrue(p.isEmpty());
    }

    @Test
    void bomberLeavesAContrailFromEachEngine() {
        // at 11 km in humid air, inversion occurs for each of the four engines
        Air before = FarFlightView.air;
        FarFlightView.air = new Air(new Wind(0, 10), Stability.D, 1);
        TrailPoints p = new TrailPoints();
        try {
            FarFlightView.sample(new FarFlightView.Far(bomber(Air.SEA + 11_000), 1), 40, p);
        } finally {
            FarFlightView.air = before;
        }
        List<ClientWeaponSpec.At> engines = ClientWeaponSpec.of(WeaponType.BUNKER).airframe(false).engines();
        List<Point> pts = points(p);
        assertEquals(engines.size() * 11, pts.size(), "each nozzle has a dot once per 4 tick");
        for (int i = 0; i < pts.size(); i++) {
            Point pt = pts.get(i);
            // nose along +Z (yaw 0): left - along +X
            assertEquals(engines.get(i % engines.size()).x(), pt.x, 1e-4, "tape from your nozzle");
            assertEquals(i < engines.size() ? TrailPoints.NONE : pts.get(i - engines.size()).serial, pt.prev, "and yours");
        }
    }

    @Test
    void samplingInStepsGivesTheSameTrail() {
        FlightTrack t = track(WeaponType.NUKE, 0, 200, tick -> tick < 40 ? FlightPhase.IGNITION : FlightPhase.BOOST);
        TrailPoints once = new TrailPoints(), steps = new TrailPoints();
        FarFlightView.sample(new FarFlightView.Far(t, 1), 200, once);
        FarFlightView.Far f = new FarFlightView.Far(t, 1);
        for (long h = 0; h <= 200; h += 3) FarFlightView.sample(f, h, steps);
        FarFlightView.sample(f, 200, steps);
        assertEquals(points(once), points(steps));
    }

    @Test
    void modelReplacesTheDotBetweenTwoAndThreePixels() {
        assertEquals(0, FarFlightView.modelShare(0.5));
        assertEquals(0, FarFlightView.modelShare(FarModels.DOT_BELOW));
        assertEquals(0.5, FarFlightView.modelShare((FarModels.DOT_BELOW + FarModels.MODEL_FROM) / 2), 1e-12);
        assertEquals(1, FarFlightView.modelShare(FarModels.MODEL_FROM));
        assertEquals(1, FarFlightView.modelShare(300));
        double prev = 0;
        for (double px = FarModels.DOT_BELOW; px <= FarModels.MODEL_FROM; px += 0.01) {
            double k = FarFlightView.modelShare(px);
            assertTrue(k >= prev, "transition without jumps back: " + px);
            prev = k;
        }
        // simplified copies - with a margin against jitter at the border
        assertTrue(FarModels.COARSE_BELOW < FarModels.FULL_ABOVE);
        assertTrue(FarModels.MODEL_FROM < FarModels.COARSE_BELOW);
    }

    @Test
    void modelOutsideTheScreenIsNotDrawn() {
        // screen - cone in 30° from the middle to the corner, looking north (−Z)
        FarView view = new FarView(Vec3.ZERO, new Vector3f(0, 0, -1), new Vector3f(-1, 0, 0), new Vector3f(0, 1, 0), 0, 1000, PIXEL,
                Math.toRadians(30), 1, 1, new Vector3f(1, 1, 1), 20000, 192, 192, 0, Sight.Air.at(0, 20000));
        assertTrue(FarFlightView.inFrame(view, 0, 0, -500, 500, 2));
        assertTrue(FarFlightView.inFrame(view, at(29)[0], 0, at(29)[1], 500, 2));
        assertFalse(FarFlightView.inFrame(view, at(35)[0], 0, at(35)[1], 500, 2), "in 35° small model behind the edge");
        assertTrue(FarFlightView.inFrame(view, at(35)[0], 0, at(35)[1], 500, 60), "the wing B-2 in 60 blocks enters the frame at the edge");
        assertFalse(FarFlightView.inFrame(view, 0, 0, 500, 500, 2), "behind my back");
    }

    @Test
    void flameIsOneAcrossTheRenderDistanceEdge() {
        // the entity appears at the edge of the drawing: the core of the torch light is already all there, closer it is replaced by a jet of the same fraction,
        //  the path through the packets is always the whole light; highlight and veil - both (FarFlightView.collect)
        double world = 192;
        FarView view = new FarView(Vec3.ZERO, new Vector3f(0, 0, -1), new Vector3f(-1, 0, 0), new Vector3f(0, 1, 0), 0, 1000, PIXEL,
                Math.toRadians(30), 1, 1, new Vector3f(1, 1, 1), 20000, world, 192, 0, Sight.Air.at(0, 20000));
        for (double d = 0; d <= 2 * world; d += 4) {
            double jet = 1 - FarView.farShare(d, world), core = FarFlightView.flameCore(true, view, d);
            assertEquals(1, jet + core, 1e-12, "on " + d + ": jet and core together - one torch");
            assertEquals(1, FarFlightView.flameCore(false, view, d), 1e-12, "in packages - the whole world");
            if (d <= 0.8 * world) assertEquals(0, core, 1e-12, "near the core - jet");
            if (d >= world) assertEquals(1, core, 1e-12, "on the edge - like in packages");
        }
    }

    /** A point in 500 blocks at an angle deg from looking north: x and z. */
    private static double[] at(double deg) {
        return new double[]{500 * Math.sin(Math.toRadians(deg)), -500 * Math.cos(Math.toRadians(deg))};
    }

    /**
     * Grad trail covers the real burn segment at any flight speed (F6 decision): at game speed (~80 m/s), the motor burns
     * for 2 s, ~160 m, while the 9M22U trail is 680 m (680 m/s at burnout after 2 s, spec); it is laid down even after
     * the plume (not physical) and ends at the same distance. Material per meter is real consumption over real distance:
     * total smoke is what the fuel produces.
     */
    @Test
    void gradTrailCoversTheRealBurnPath() {
        Trail trail = far(WeaponType.ROCKET).stage(FlightPhase.BOOST).trail();
        assertNotNull(trail);
        assertEquals(680 * 2 / 2, trail.reach(), 1, "burnout area according to spec");
        assertEquals(2, trail.burn(), 1e-9);
        // while the phase is burning and after it - the same trace, until the end of the section
        assertEquals(trail, FarFlightView.laying(trail, null, 10));
        assertEquals(trail, FarFlightView.laying(null, trail, 160), "the game engine burned out at 160 m - the smoke is still rising");
        assertEquals(trail, FarFlightView.laying(null, trail, 600));
        assertNull(FarFlightView.laying(null, trail, trail.reach() + 1), "there is no trace of the burnt area");
        assertNull(FarFlightView.laying(trail, null, 1300), "at real speed the phase goes further than the section - the trail ends there");
        // for a projectile without a burnout path, the trail is in phase
        Trail booster = far(WeaponType.MISSILE).stage(FlightPhase.BOOST).trail();
        assertEquals(0, booster.reach());
        assertNull(FarFlightView.laying(null, booster, 10), "rocket booster: trail ends with phase");
        // substance: per meter - along the real path, not according to the speed of the projectile; for the entire area - all the fuel smoke
        double perMetre = trail.motor().smokeFlow() * trail.inverseSpeed(80, 3);
        assertEquals(trail.motor().smokeFlow() * 2, perMetre * trail.reach(), 1e-9, "smoke from all fuel - throughout the entire area");
        assertEquals(trail.inverseSpeed(80, 3), trail.inverseSpeed(680, 3), 1e-12, "and at any flight speed");
    }

    /**
     * A trail point's bend between its knots ({@code FarFlightView.bend}, {@link FarFlightView#knotAfter}) against the law at every
     * half tick of age, 0–150 s, in every stability class, light and strong wind, close and sparse points, high and near the
     * ground: off by under 3 % of the bend's swing, continuous at every knot (the law's own kinks, where an eddy octave fades in,
     * put a knot every tick 0.6 % off), at a seventeenth of a knot every tick's calls.
     */
    @Tag("manual")
    @Test
    void bendKnotsFollowTheLaw() {
        double[] tick = new double[2], knots = new double[2];
        StringBuilder at = new StringBuilder(), tickAt = new StringBuilder();
        knotsOff(k -> k + 1, tickAt, tick);
        knotsOff(FarFlightView::knotAfter, at, knots);
        System.out.printf(java.util.Locale.ROOT, "trail bend between knots: a knot every tick %.4f of the swing off (%s); the knots %.4f (%s)%n",
                tick[0], tickAt, knots[0], at);
        assertTrue(knots[0] < 0.03, "the bend between its knots is " + knots[0] + " of its swing off the law");
        assertTrue(knots[1] * 10 < tick[1], "knots " + knots[1] + " against " + tick[1] + " every tick");
    }

    /**
     * A trail's width, matter and albedo between knots ({@code FarFlightView.law}) against the law itself at every half tick, 0 to 150 s, for every weapon's trail, in still and in
     * strong wind, warm and stable air, with ice that lasts and ice that ends: off by under three thousandths of its width and one of its matter.
     */
    @Test
    void lookKnotsFollowTheLaw() {
        double[] law = new double[TrailModel.LOOK];
        double worst = 0, matter = 0;
        String at = "";
        for (WeaponType w : WeaponType.values()) for (FlightPhase phase : new FlightPhase[]{FlightPhase.BOOST, FlightPhase.CRUISE}) for (double wind : new double[]{0, 8}) for (double stability : new double[]{Stability.A, Stability.D, Stability.F})
            for (float ice : new float[]{0, 333.5f, 6000}) {
                Trail style = far(w).stage(phase).trail();
                if (style == null) continue;
                Air air = new Air(new Wind(30, wind), stability, 0.5);
                TrailPoints p = new TrailPoints();
                double inv = style.inverseSpeed(300, wind);
                int i = TrailPoints.index(p.add(0, 200, 0, 0, style, 0, 1, TrailPoints.NONE, (float) inv, 6000, ice, (float) wind, ice > 0 ? 2e-5f : 0,
                        (float) TrailModel.riseScale(style, inv, air.brunt()), (float) air.brunt(), (float) stability));
                p.engine[i] = .3f;
                for (double age = 0; age < 3000; age += .5) {
                    TrailModel.look(style, age / 20, p.inverse[i], p.ice[i] / 20, p.wind[i], p.excess[i], p.rise[i], p.brunt[i], p.stability[i], 1 - p.engine[i], 1, law);
                    FarFlightView.law(p, i, age, style, air);
                    double off = Math.abs(FarFlightView.LOOK[4] - law[4]) / law[4], e = law[5] > 0 ? Math.abs(FarFlightView.LOOK[5] - law[5]) / law[5] : FarFlightView.LOOK[5];
                    matter = Math.max(matter, e);
                    if (off > worst) {
                        worst = off;
                        at = w + ", wind " + wind + ", class " + stability + ", ice " + ice + ", age " + age;
                    }
                    assertEquals(law[6], FarFlightView.LOOK[6], 1e-3, "albedo, " + w + " at " + age);
                }
            }
        System.out.printf(java.util.Locale.ROOT, "trail look between knots: width %.5f off (%s), matter %.5f%n", worst, at, matter);
        assertTrue(worst < 3e-3, "width off by " + worst + " of itself: " + at);
        assertTrue(matter < 1e-3, "matter off by " + matter);
    }

    /** The knots a point keeps do not outlive what they were worked out from: its volume goes (effects turned off), or time goes back (a replay). */
    @Test
    void keptKnotsFollowTheVolumeAndTime() {
        Trail style = far(WeaponType.NUKE).stage(FlightPhase.BOOST).trail();
        Air air = new Air(new Wind(30, 5), Stability.D, 0.5);
        double inv = style.inverseSpeed(300, 5);
        double[] law = new double[TrailModel.LOOK];
        for (boolean volume : new boolean[]{true, false}) for (double age : new double[]{200.5, 205, 40.5, 219.5}) {
            TrailPoints p = new TrailPoints();
            int i = TrailPoints.index(p.add(0, 200, 0, 0, style, 0, 1, TrailPoints.NONE, (float) inv, 6000, 0, 5, 0, (float) TrailModel.riseScale(style, inv, air.brunt()),
                    (float) air.brunt(), (float) Stability.D));
            p.engine[i] = volume ? 1 : 0;
            FarFlightView.law(p, i, 200, style, air);
            if (volume) {
                assertEquals(0, FarFlightView.LOOK[5], 0, "the volume has all of it");
                p.whole();
            }
            FarFlightView.law(p, i, age, style, air);
            TrailModel.look(style, age / 20, p.inverse[i], 0, p.wind[i], 0, p.rise[i], p.brunt[i], p.stability[i], 1, 1, law);
            assertEquals(law[5], FarFlightView.LOOK[5], 1e-3 * law[5], "its matter at " + age);
            assertEquals(law[4], FarFlightView.LOOK[4], 3e-3 * law[4], "its width at " + age);
        }
    }

    /** The worst distance of the bend between knots after {@code next} from the law, in its swing, and the knots computed, into out. */
    private static void knotsOff(java.util.function.IntUnaryOperator next, StringBuilder at, double[] out) {
        double[] exact = new double[3], b0 = new double[3], b1 = new double[3];
        double worst = 0;
        long calls = 0;
        for (double stability = Stability.A; stability <= Stability.F; stability++)
            for (double wind : new double[]{1, 8})
                for (double spacing : new double[]{1, 6})
                    for (double clearance : new double[]{Double.POSITIVE_INFINITY, 12}) {
                        long seed = 0x51EDL + (long) (stability * 131 + wind * 17 + spacing * 7);
                        double s = 37 * spacing, swing = 0, off = 0, offAge = 0;
                        int k0 = 0, k1 = next.applyAsInt(0);
                        TrailModel.wander(seed, s, k0 / 20.0, stability, wind, spacing, clearance, b0);
                        TrailModel.wander(seed, s, k1 / 20.0, stability, wind, spacing, clearance, b1);
                        for (double age = 0.25; age < 3000; age += 0.5) {
                            while (age >= k1) {
                                k0 = k1;
                                k1 = next.applyAsInt(k0);
                                System.arraycopy(b1, 0, b0, 0, 3);
                                TrailModel.wander(seed, s, k1 / 20.0, stability, wind, spacing, clearance, b1);
                                calls++;
                            }
                            TrailModel.wander(seed, s, age / 20.0, stability, wind, spacing, clearance, exact);
                            double f = (age - k0) / (k1 - k0), d = 0, m = 0;
                            for (int c = 0; c < 3; c++) {
                                d += Math.pow(b0[c] + (b1[c] - b0[c]) * f - exact[c], 2);
                                m += exact[c] * exact[c];
                            }
                            if (Math.sqrt(d) > off) {
                                off = Math.sqrt(d);
                                offAge = age;
                            }
                            swing = Math.max(swing, Math.sqrt(m));
                        }
                        if (swing > 0 && off / swing > worst) {
                            worst = off / swing;
                            at.setLength(0);
                            at.append(String.format(java.util.Locale.ROOT, "class %.0f wind %.0f spacing %.0f clearance %s: %.3f m at %.0f ticks, swing %.2f m",
                                    stability, wind, spacing, clearance, off, offAge, swing));
                        }
                    }
        out[0] = worst;
        out[1] = calls;
    }

    /**
     * Packets arrive at uneven client ticks (one a tick late, the next on time), so the path's last tick runs 0.67× and 2× the
     * flight in turn; a point's matter per metre, and with it its rise and width, follows the flight's speed, never that tick
     * (neighbouring points of one column otherwise differ 1.5× in width: a zigzag of slabs).
     */
    @Test
    void trailMatterFollowsTheFlightNotPacketArrival() {
        double v = 10;
        FlightTrack t = new FlightTrack(ID, WeaponType.NUKE, false);
        // server ticks every 2; a packet arrives 0 or 1 client tick late in turn, carrying its server tick's place
        for (long server = 0, n = 0; server <= 200; server += 2, n++) {
            long arrival = server + (n % 2);
            t.record(arrival, new S2C.FarFlight(ID, WeaponType.NUKE.id(), false, false, true, new Vec3(0, 80 + server * v, 0),
                    new Vec3(0, v, 0), 0, -90, 0, FlightPhase.BOOST.ordinal(), (int) server, new Vec3(0, 40_000, 0)));
        }
        TrailPoints p = new TrailPoints();
        FarFlightView.sample(new FarFlightView.Far(t, 1), 200, p);
        int points = 0;
        for (long s = p.first(); s < p.end(); s++) {
            int i = TrailPoints.index(s);
            if (p.style[i] == null) continue;
            points++;
            assertEquals(1 / (v * 20), p.inverse[i], 0.01 / (v * 20), "seconds per metre at tick " + p.birth[i]);
        }
        assertTrue(points > 30, points + " points");
    }

    /**
     * The trail draws a node every point or, where its pieces span several points, every piece (up to {@link FarFlightView#PIECE_WIDTHS}
     * σ): bends shorter than a few nodes draw the straight pieces between them as zigzags (50 m bends on 128 m pieces: 10–110° turns
     * per node; bends four nodes long: triangle waves). Axis bends at the drawn nodes turn by a few degrees (median 3.2°, 95th
     * percentile 17.4°; cut by point steps at four per bend: 11.4°, 56.6°). What turns most is the law's own meander, which
     * every point keeps: the ~1 km eddies, the largest, alone bend the widest columns (128 m pieces: median 5.8°, 95th 25°), and
     * swing a minute-old trail in unstable air by 60–80 m.
     */
    @Test
    void trailBendsTurnLittleAtTheDrawnNodes() {
        double[] a = new double[3], b = new double[3], c = new double[3];
        List<Double> turns = new ArrayList<>();
        int straight = 0;
        Random r = new Random(7);
        // (point spacing, σ) at an ICBM trail's base and high up, a Shahed booster's and a slow trail's
        double[][] cases = {{12.5, 50}, {100, 20}, {25, 10}, {5, 3}};
        for (double[] k : cases)
            for (double stability = Stability.A; stability <= Stability.F; stability++)
                for (double age : new double[]{20, 45, 70})
                    for (int seed = 0; seed < 6; seed++) {
                        long sd = r.nextLong();
                        double node = Math.max(k[0], Math.scalb(1.0, Math.getExponent(FarFlightView.PIECE_WIDTHS * k[1])));
                        double spacing = FarFlightView.nodes(k[0], k[1]);
                        for (int j = 0; j < 40; j++) {
                            double s = 300 + j * node;
                            TrailModel.wander(sd, s, age, stability, 5, spacing, Double.POSITIVE_INFINITY, a);
                            if (a[0] == 0 && a[2] == 0) straight++;
                            TrailModel.wander(sd, s + node, age, stability, 5, spacing, Double.POSITIVE_INFINITY, b);
                            TrailModel.wander(sd, s + 2 * node, age, stability, 5, spacing, Double.POSITIVE_INFINITY, c);
                            // the path runs up along y; the bends move the nodes off it
                            double ux = b[0] - a[0], uy = node + b[1] - a[1], uz = b[2] - a[2];
                            double wx = c[0] - b[0], wy = node + c[1] - b[1], wz = c[2] - b[2];
                            double cos = (ux * wx + uy * wy + uz * wz) / Math.sqrt((ux * ux + uy * uy + uz * uz) * (wx * wx + wy * wy + wz * wz));
                            turns.add(Math.toDegrees(Math.acos(Math.clamp(cos, -1, 1))));
                        }
                    }
        turns.sort(null);
        double median = turns.get(turns.size() / 2), p95 = turns.get((int) (0.95 * turns.size()));
        assertEquals(0, straight, "points with no bend: the law's meander is drawn at every node step");
        assertTrue(median < 4, "median turn " + median + "°");
        assertTrue(p95 < 20, "95th percentile turn " + p95 + "°");
    }

    /** Of the trails only the Grad's is too thin to have a body of its own: it stays a tube. */
    @Test
    void onlyAThinTrailStaysATube() {
        assertEquals(0, body(ClientWeaponSpec.of(WeaponType.ROCKET).airframe(false).far().stage(FlightPhase.BOOST).trail(), 80));
        assertEquals(1, body(ClientWeaponSpec.of(WeaponType.DRONE).airframe(false).far().stage(FlightPhase.BOOST).trail(), 55));
        assertEquals(1, body(ClientWeaponSpec.of(WeaponType.MISSILE).airframe(false).far().stage(FlightPhase.BOOST).trail(), 70));
        assertEquals(1, body(ClientWeaponSpec.of(WeaponType.NUKE).airframe(false).far().stage(FlightPhase.BOOST).trail(), 500));
        assertEquals(1, body(ClientWeaponSpec.INTERCEPTOR.far().stage(FlightPhase.CRUISE).trail(), 280));
    }

    private static double body(TrailModel.Trail t, double speed) {
        double[] look = new double[TrailModel.LOOK];
        TrailModel.look(t, FarFlightView.GROWN, t.inverseSpeed(speed, 5), 0, 5, Air.SEA + 100, Air.CALM, look);
        return FarFlightView.body(look[1]);
    }
}
