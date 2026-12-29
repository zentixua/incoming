package ua.zentix.incoming.client.fx;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.model.BodySway;
import ua.zentix.incoming.nuclear.model.HobBlast;
import ua.zentix.incoming.nuclear.model.Yield;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CameraShakeTest {
    private static final int STEP = BodySway.RATE / 20;

    /** Offsets of a running level: the shake's and the body's partial tick are one. */
    private static double[] offsets(double partial, double yaw, double pitch, double roll, double body, double k) {
        return CameraShake.offsets(partial, partial, yaw, pitch, roll, body, k);
    }

    /**
     * Wave on the ground, where the pressure is {@code psi}, from the air blast {@code kt} at the best height: {velocity pressure along the
     *  ground, Pa; positive phase, s; front pressure, Pa}.
     */
    private static double[] wave(double psi, double kt) {
        double h = Yield.optimalBurstHeight(kt), g = HobBlast.rangeFor(psi, h, kt);
        return new double[]{1000 * BlastModel.dynamicPressureKpa(BlastModel.kpa(psi)) * HobBlast.alongGround(g, h, kt), HobBlast.positivePhaseSeconds(g, h, kt),
                1000 * BlastModel.kpa(psi)};
    }

    /** Wave {@code psi} from {@code kt} shook the player who is looking at the rate 0 (at +z); {@code away} - from the explosion to him. */
    private static double[] sway(double psi, double kt, Vec3 away) {
        double[] w = wave(psi, kt);
        return CameraShake.sway(w[2], w[0], 1, w[1], 0, away, 0);
    }

    /**
     * The nuclear wave tilts the camera in the wind from the explosion: the explosion in front - tilts, behind - tilts down, on the right -
     *  tilts to the left, tilting the body. The wind blows along the ground from the epicenter: the height of the explosion above the player does not change the direction
     *  (the share of the pressure along the ground is given by the wave itself, {@code Detonation.dynamicPressureKpa}).
     */
    @Test
    void nukeWindLeansAwayFromTheBurst() {
        CameraShake.reset();
        double peak = Math.toDegrees(BodySway.peak(sway(0.6, 2, new Vec3(0, 0, -1)), 0));
        assertTrue(peak > 0.5 && peak < Math.toDegrees(BodySway.BACK), "0,6 psi: " + peak);
        assertEquals(-peak, extreme(0.6, 2, new Vec3(0, 0, -1), 1)[0], 1e-6, "explosion ahead - back");
        assertEquals(peak, extreme(0.6, 2, new Vec3(0, 0, 1), 1)[1], 1e-6, "explosion behind - down");
        assertEquals(-peak, extreme(0.6, 2, new Vec3(1, 0, 0), 1)[2], 1e-6, "explosion right - left");
        assertEquals(-peak, extreme(0.6, 2, new Vec3(0, -1, -1), 1)[0], 1e-6, "above your head in front - also back");
    }

    /**
     * The tilt of the body turns the camera around the horizontal of the world across the tilt, as it is, in any view: the heading, pitch and
     *  roll, which are given by shaking, in {@code Camera.setRotation} give exactly this rotation. Looking straight down, tilting to the side
     *  takes the gaze to the side (the head in one direction, looking along the body in the other), rather than rotating the picture.
     */
    @Test
    void viewTurnsWithTheBody() {
        for (Vec3 away : new Vec3[]{new Vec3(1, 0, 0), new Vec3(-1, 0, 1), new Vec3(0.3, -0.5, -1)}) {
            for (double yaw : new double[]{0, 30, -135}) {
                for (double pitch : new double[]{-90, -45, 0, 30, 60, 85, 89.9, 90}) {
                    for (double roll : new double[]{0, 10}) {
                        CameraShake.reset();
                        double[] w = wave(1, 2), t = CameraShake.sway(w[2], w[0], 1, w[1], 0, away, yaw);
                        int top = 0;
                        for (int i = 0; i < t.length; i++) if (t[i] > t[top]) top = i;
                        for (int tick = 0; tick < top / STEP; tick++) CameraShake.tick(true, true);
                        double[] o = offsets((top % STEP) / (double) STEP, yaw, pitch, roll, yaw, 1);
                        Vector3d[] got = camera(yaw + o[0], pitch + o[1], roll + o[2]), was = camera(yaw, pitch, roll);
                        double flat = Math.hypot(away.x, away.z);
                        Quaterniond lean = new Quaterniond().rotationAxis(t[top], away.z / flat, 0, -away.x / flat);
                        String what = "from the explosion " + away + ", course " + yaw + ", pitch " + pitch + ", roll " + roll;
                        assertEquals(0, angle(got[0], was[0].rotate(lean)), 1e-6, what + ": look");
                        assertEquals(0, angle(got[1], was[1].rotate(lean)), 1e-6, what + ": top");
                    }
                }
            }
        }
        // straight down, explosion to the right: the head is carried to the left, and the gaze along the body goes to the right (−x with a heading of 0) to the tilt of the body
        CameraShake.reset();
        double[] t = sway(1, 2, new Vec3(1, 0, 0));
        int top = 0;
        for (int i = 0; i < t.length; i++) if (t[i] > t[top]) top = i;
        for (int tick = 0; tick < top / STEP; tick++) CameraShake.tick(true, true);
        double[] o = offsets((top % STEP) / (double) STEP, 0, 90, 0, 0, 1);
        Vector3d look = camera(o[0], 90 + o[1], o[2])[0];
        assertEquals(Math.toDegrees(t[top]), angle(look, new Vector3d(0, -1, 0)), 1e-6);
        assertTrue(look.x < 0, "looking down to the right: " + look);
        CameraShake.reset();
    }

    /**
     * The camera does not go further than the stability limit: facing a strong wave - no more than 4,5° back, back - no more than 8°
     *  forward, sideways - 8°, obliquely - along the ellipse between them; and it gets to her. Two waves together - no further either. From the edge of
     *  the body straightens, and does not fall to the other edge: with 3 psi back to the explosion - less 2° (reverse wind of rarefaction).
     * Shaking is weaker in the settings - the tilt is weaker.
     */
    @Test
    void nukeWindStopsAtTheBalanceLimit() {
        assertEquals(-Math.toDegrees(BodySway.BACK), extreme(5, 15, new Vec3(0, 0, -1), 1)[0], 1e-6);
        assertEquals(Math.toDegrees(BodySway.FORWARD), extreme(5, 15, new Vec3(0, 0, 1), 1)[1], 1e-6);
        assertEquals(-Math.toDegrees(BodySway.SIDE), extreme(5, 15, new Vec3(1, 0, 0), 1)[2], 1e-6);
        double[] behind = extreme(3, 15, new Vec3(0, 0, 1), 1);
        assertEquals(Math.toDegrees(BodySway.FORWARD), behind[1], 1e-6);
        assertTrue(behind[0] > -2, "3 psi: back " + behind[0]);
        // explosion behind on the right: tilt forward and left - on an ellipse; two waves - also on it
        for (int waves = 1; waves <= 2; waves++) {
            CameraShake.reset();
            Vec3 away = new Vec3(1, 0, 1);
            for (int i = 0; i < waves; i++) sway(5, 15, away);
            double edge = Math.toDegrees(CameraShake.edge(0, away.x / Math.sqrt(2), away.z / Math.sqrt(2))), most = 0;
            for (int tick = 0; tick < 20 * 20; tick++) {
                double[] o = offsets(0, 0, 0, 0, 0, 1);
                most = Math.max(most, angle(camera(o[0], o[1], o[2])[1], new Vector3d(0, 1, 0)) / edge);
                CameraShake.tick(true, true);
            }
            assertEquals(1, most, 1e-9, waves + " waves: obliquely - up to the ellipse and no further");
        }
        // half force in settings - half incline
        assertEquals(-0.5 * Math.toDegrees(BodySway.BACK), extreme(5, 15, new Vec3(0, 0, -1), 0.5)[0], 1e-6);
        assertEquals(0.5 * extreme(1, 2, new Vec3(0, 0, -1), 1)[0], extreme(1, 2, new Vec3(0, 0, -1), 0.5)[0], 1e-6);
    }

    /**
     * Without jerks: up to 2 psi (for 15 kt is already the limit) at any heading, and looking almost vertically, behind the frame in 1/10 tick the camera
     *  rotates by less than half a degree, and in 1 psi - no faster than 30°/s (the body swings in seconds); after
     *  the body has straightened, there is no turning. The stronger the pressure throws the body towards the border in hundredths of a second - and so does the camera.
     */
    @Test
    void nukeWindDoesNotJerkAndEnds() {
        for (double kt : new double[]{2, 15}) {
            for (double psi : new double[]{0.5, 1, 2}) {
                for (double pitch : new double[]{30, 89.9}) {
                    for (double yaw = 0; yaw < 360; yaw += 45) {
                        CameraShake.reset();
                        double[] w = wave(psi, kt), t = CameraShake.sway(w[2], w[0], 1, w[1], 0, new Vec3(0.3, -0.2, 1), yaw);
                        double most = 0;
                        Quaterniond prev = null;
                        for (int tick = 0; tick * STEP < t.length + 20; tick++) {
                            for (int f = 0; f < 10; f++) {
                                double[] o = offsets(f / 10.0, yaw, pitch, 0, yaw, 1);
                                Quaterniond q = rotation(yaw + o[0], pitch + o[1], o[2]);
                                if (prev != null) most = Math.max(most, Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(q.dot(prev))))));
                                prev = q;
                            }
                            CameraShake.tick(true, true);
                        }
                        String what = kt + " kt, " + psi + " psi, course " + yaw + ", pitch " + pitch;
                        assertTrue(most < 0.5, what + ": " + most + "° per frame");
                        if (psi == 1) assertTrue(most * 200 < 30, what + ": " + most * 200 + " °/s");
                        double[] o = offsets(0.5, yaw, pitch, 0, yaw, 1);
                        assertEquals(0, Math.abs(o[0]) + Math.abs(o[1]) + Math.abs(o[2]), 1e-12, what + ": the body is straightened, but the camera is not");
                    }
                }
            }
        }
        CameraShake.reset();
    }

    /**
     * Tilt - the player’s body: the camera not on him (the projectile camera) does not show the tilt; the limit of stability is based on where
     *  the body is looking, not the camera: the third-person front view is looking back, and with its back to the explosion the body is leaning forward to 8°.
     */
    @Test
    void leanIsTheBodys() {
        CameraShake.reset();
        sway(5, 15, new Vec3(0, 0, 1));
        double front = 0;
        for (int tick = 0; tick < 20 * 20; tick++) {
            double[] o = offsets(0.5, 0, 0, 0, Double.NaN, 1);
            assertEquals(0, Math.abs(o[0]) + Math.abs(o[1]) + Math.abs(o[2]), 1e-12, "camera is not on the player");
            o = offsets(0.5, 180, 0, 0, 0, 1);
            front = Math.max(front, angle(camera(180 + o[0], o[1], o[2])[1], new Vector3d(0, 1, 0)));
            CameraShake.tick(true, true);
        }
        assertEquals(Math.toDegrees(BodySway.FORWARD), front, 1e-6, "front view: border - bodies");
        CameraShake.reset();
    }

    /** The second wave falls on top of what remains of the first: without a jump at the moment of arrival, then the slopes add up. */
    @Test
    void wavesAdd() {
        CameraShake.reset();
        double[] first = sway(1, 2, new Vec3(0, 0, 1));
        for (int i = 0; i < 10; i++) CameraShake.tick(true, true);
        double before = offsets(0, 0, 0, 0, 0, 1)[1];
        double[] second = sway(0.5, 2, new Vec3(0, 0, 1));
        assertEquals(before, offsets(0, 0, 0, 0, 0, 1)[1], 1e-9, "at the moment of arrival");
        for (int i = 0; i < 10; i++) CameraShake.tick(true, true);
        assertEquals(Math.toDegrees(first[20 * STEP] + second[10 * STEP]), offsets(0, 0, 0, 0, 0, 1)[1], 1e-9);
        CameraShake.reset();
    }

    /**
     * The impact is from the arrival of the front to the body, and not from the tick in which it was noticed: the front passed the body half a point ago - in the first
     *  frame of this tick the body is already tilting half a point; from arrival - from the very beginning (not from 0, not later).
     */
    @Test
    void swayStartsWhenTheFrontPassed() {
        CameraShake.reset();
        double[] w = wave(1, 2), t = CameraShake.sway(w[2], w[0], 1, w[1], 0.5, new Vec3(0, 0, 1), 0);
        double half = Math.toDegrees(t[STEP / 2] + (t[STEP / 2 + 1] - t[STEP / 2]) * (STEP / 2.0 - STEP / 2));
        assertEquals(half, offsets(0, 0, 0, 0, 0, 1)[1], 1e-9);
        assertTrue(half > 0, "half a blow is already a tilt");
        CameraShake.reset();
    }

    /** Airborne (jumping), the body has no foot support: tilt fades in a quarter second and returns on landing. */
    @Test
    void noLeanInTheAir() {
        CameraShake.reset();
        double[] t = sway(1, 2, new Vec3(0, 0, 1));
        for (int i = 0; i < 10; i++) CameraShake.tick(true, true);
        assertTrue(offsets(0, 0, 0, 0, 0, 1)[1] > 0.1);
        for (int i = 0; i < 6; i++) CameraShake.tick(false, true);
        assertEquals(0, offsets(0.5, 0, 0, 0, 0, 1)[1], 1e-12);
        for (int i = 0; i < 6; i++) CameraShake.tick(true, true);
        assertEquals(Math.toDegrees(t[22 * STEP]), offsets(0, 0, 0, 0, 0, 1)[1], 1e-9);
        CameraShake.reset();
    }

    /**
     * {@code /tick freeze} and a paused replay hold the blast's lean and the ground jolt where they stood (no tick of
     * the level, no tick of the shake), and the shake resumes from there: after the hold it equals a shake that never
     * stopped, at the same count of running ticks.
     */
    @Test
    void frozenLevelHoldsTheShake() {
        CameraShake.reset();
        sway(1, 2, new Vec3(0, 0, 1));
        CameraShake.ground(1, 1.5, 0, 7);
        for (int i = 0; i < 10; i++) CameraShake.tick(true, true);
        double[] held = offsets(0.5, 0, 0, 0, 0, 1);
        assertTrue(Math.abs(held[1]) > 0.01, "a shake to hold: " + held[1]);
        for (int i = 0; i < 200; i++) CameraShake.tick(true, false);
        double[] after = offsets(0.5, 0, 0, 0, 0, 1);
        for (int k = 0; k < 3; k++) assertEquals(held[k], after[k], 0, "axis " + k + " stood still");
        for (int i = 0; i < 10; i++) CameraShake.tick(true, true);
        double[] resumed = offsets(0.25, 0, 0, 0, 0, 1);
        CameraShake.reset();
        sway(1, 2, new Vec3(0, 0, 1));
        CameraShake.ground(1, 1.5, 0, 7);
        for (int i = 0; i < 20; i++) CameraShake.tick(true, true);
        double[] straight = offsets(0.25, 0, 0, 0, 0, 1);
        for (int k = 0; k < 3; k++) assertEquals(straight[k], resumed[k], 1e-12, "axis " + k + " resumed where it stood");
        CameraShake.reset();
    }

    /**
     * Review probe (PR #776, round 1): foot support is the body's and ticks under {@code /tick freeze}, so a jump
     * during a held lean must fade it per frame, not in steps at each client tick. The shake's partial is 1.0 while
     * frozen; foot support takes the camera's. Before the fix one partial served both: the held lean (4.31° at 1 psi
     * from 2 kt) stepped by 1.08° once per tick and stood still between.
     */
    @Test
    void heldLeanFollowsAJumpSmoothlyUnderFreeze() {
        CameraShake.reset();
        double kt = 2, psi = 1, h = Yield.optimalBurstHeight(kt), g = HobBlast.rangeFor(psi, h, kt);
        CameraShake.sway(1000 * BlastModel.kpa(psi),
                1000 * BlastModel.dynamicPressureKpa(BlastModel.kpa(psi)) * HobBlast.alongGround(g, h, kt), 1,
                HobBlast.positivePhaseSeconds(g, h, kt), 0, new Vec3(0, 0, 1), 0);
        for (int i = 0; i < 10; i++) CameraShake.tick(true, true);
        double lean = Math.abs(CameraShake.offsets(1, 1, 0, 0, 0, 0, 1)[1]);
        assertTrue(lean > 0.1, "a lean to hold: " + lean);
        // frozen: the player jumps; frames at camera partials 0, 0.1 … 1 in each of two frozen ticks
        double last = Double.NaN, maxStep = 0;
        for (int tick = 0; tick < 2; tick++) {
            CameraShake.tick(false, false);
            for (int f = 0; f <= 10; f++) {
                double o = CameraShake.offsets(1, f / 10.0, 0, 0, 0, 0, 1)[1];
                if (!Double.isNaN(last)) maxStep = Math.max(maxStep, Math.abs(o - last));
                last = o;
            }
        }
        CameraShake.reset();
        assertTrue(maxStep < 0.1 * lean, "foot-support step per frame " + maxStep + "° of a " + lean + "° lean");
        assertTrue(Math.abs(last) < 0.9 * lean, "the jump still fades the lean: " + last);
    }

    /**
     * A {@code psi} wave from {@code kt} with shake strength {@code k}: minimum and maximum pitch and minimum roll
     * while the body rocks, heading 0 (toward +z): {min pitch, max pitch, min roll}.
     */
    private static double[] extreme(double psi, double kt, Vec3 away, double k) {
        CameraShake.reset();
        double[] t = sway(psi, kt, away), e = {0, 0, 0};
        for (int tick = 0; tick * STEP < t.length; tick++) {
            for (int f = 0; f < 10; f++) {
                double[] o = offsets(f / 10.0, 0, 0, 0, 0, k);
                e[0] = Math.min(e[0], o[1]);
                e[1] = Math.max(e[1], o[1]);
                e[2] = Math.min(e[2], o[2]);
            }
            CameraShake.tick(true, true);
        }
        CameraShake.reset();
        return e;
    }

    /**
     * The camera rotation, as {@code Camera.setRotation} builds it, is in double: in float the course of JOML is about 0 (half the angle
     *  is about 90°, the cosine is from the sine) itself is mistaken up to three hundredths of a degrees.
     */
    private static Quaterniond rotation(double yaw, double pitch, double roll) {
        return new Quaterniond().rotationYXZ(Math.PI - Math.toRadians(yaw), -Math.toRadians(pitch), -Math.toRadians(roll));
    }

    /** Camera: {forward, up}. */
    private static Vector3d[] camera(double yaw, double pitch, double roll) {
        Quaterniond q = rotation(yaw, pitch, roll);
        return new Vector3d[]{new Vector3d(0, 0, -1).rotate(q), new Vector3d(0, 1, 0).rotate(q)};
    }

    /** Angle between directions, °. */
    private static double angle(Vector3d a, Vector3d b) {
        return Math.toDegrees(Math.atan2(new Vector3d(a).cross(b).length(), a.dot(b)));
    }

    /**
     * Regular explosion (complaint 23.10: “the camera doesn’t swing, it just gets hit a little and knocked down”): Shahed in 100 m behind
     *  back - the camera shakes, shakes its head on its neck (several swings back and forth), returns to zero with attenuation and between
     *  frames (by 1/6 tick) does not jump more than the hit speed allows. The nuclear wave does not hit the neck (this
     *  step did not change its picture).
     */
    @Test
    void conventionalBlastRocksTheCameraAndItSettles() {
        CameraShake.reset();
        double kg = 50, m = 100, pa = 1000 * BlastModel.surfaceOverpressureKpa(m, kg), tp = BlastModel.chemicalPhaseSeconds(m, kg, true);
        BodySway.Motion motion = CameraShake.sway(pa, 1000 * BlastModel.dynamicPressureKpa(pa / 1000), 1, tp, tp, 0, new Vec3(0, 0, 1), 0, true);
        double strength = CameraShake.tremor(pa, BlastModel.chemicalImpulse(m, kg, true), 0, 3);
        assertTrue(motion.neck().length == motion.body().length && motion.body().length > 20 && strength > 0);
        // Over 1/120 s the camera moves no more than the neck impulse and fastest tremor allow.
        double kick = Math.toDegrees(Math.abs(motion.body()[1] + motion.neck()[1])) * BodySway.RATE / 120
                + 2 * Math.PI * 1.73 * CameraShake.TREMOR_HZ_WEAK * 1.1 * CameraShake.TREMOR_PITCH * strength / 120, last = 0, most = 0;
        int turns = 0, sign = 0;
        for (int tick = 0; tick < 20 * 6; tick++) {
            for (int k = 0; k < 6; k++) {
                double pitch = offsets(k / 6.0, 0, 0, 0, 0, 1)[1];
                assertTrue(Math.abs(pitch - last) <= 1.05 * kick + 1e-9, "jump in tick " + tick + ": " + last + " → " + pitch);
                int s2 = (int) Math.signum(pitch);
                if (s2 != 0 && s2 != sign) {
                    if (sign != 0) turns++;
                    sign = s2;
                }
                most = Math.max(most, Math.abs(pitch));
                last = pitch;
            }
            CameraShake.tick(true, true);
        }
        assertTrue(turns >= 2, "swings: sign changes " + turns);
        assertTrue(most > 1, "scope " + most);
        assertEquals(0, offsets(0, 0, 0, 0, 0, 1)[1], 1e-9, "came back");
        CameraShake.reset();
        double[] w = wave(1, 2);
        assertEquals(null, CameraShake.sway(w[2], w[0], 1, w[1], w[1], 0, new Vec3(0, 0, 1), 0, false).neck(), "the nuke - no neck");
    }

    /**
     * Shock jitter (presentation, complaint 23.10: “the camera only pushes”): none below 140 dB, full with 5 psi; Shahed in 20/50/100 m
     *  trembles stronger closer, longer for a strong impulse - and no weaker than 3.4.1 (in 50 and 100 m there was 1,5° course); starts
     *  from zero, fades to zero, without a jerk between frames.
     */
    @Test
    void blastTremorFollowsThePressure() {
        assertEquals(0, CameraShake.tremorStrength(CameraShake.TREMOR_LOW_PA * 0.9), 1e-12);
        assertEquals(1, CameraShake.tremorStrength(CameraShake.TREMOR_HIGH_PA * 1.1), 1e-12);
        double kg = 30, last = 2;
        double[] peaks = new double[3];
        int k = 0;
        for (double m : new double[]{20, 50, 100}) {
            CameraShake.reset();
            double pa = 1000 * BlastModel.surfaceOverpressureKpa(m, kg), impulse = BlastModel.chemicalImpulse(m, kg, true);
            double s = CameraShake.tremor(pa, impulse, 0, 7);
            assertTrue(s < last, m + " m: " + s);
            last = s;
            double seconds = CameraShake.tremorSeconds(impulse), prev = 0, most = 0, step = 1.0 / 120;
            assertTrue(seconds >= CameraShake.TREMOR_SHORT && seconds <= CameraShake.TREMOR_LONG);
            for (double t = 0; t <= seconds + 0.1; t += step) {
                double yaw = CameraShake.tremorAt(20 * t)[0];
                assertTrue(Math.abs(yaw - prev) <= 2 * Math.PI * 1.73 * CameraShake.TREMOR_HZ_WEAK * 1.1 * CameraShake.TREMOR_YAW * s * step + 1e-9,
                        m + " m, " + t + " s: jerk");
                most = Math.max(most, Math.abs(yaw));
                prev = yaw;
            }
            assertEquals(0, CameraShake.tremorAt(0)[0], 1e-12, "from scratch");
            assertEquals(0, CameraShake.tremorAt(20 * (seconds + 0.01))[0], 1e-12, "went out");
            peaks[k++] = most;
        }
        assertTrue(peaks[0] > peaks[1] && peaks[1] > peaks[2], java.util.Arrays.toString(peaks));
        assertTrue(peaks[1] >= 1.5 && peaks[2] >= 1.2, "50 m: " + peaks[1] + "°, 100 m: " + peaks[2] + "° (3.4.1 — 1,5°)");
        assertTrue(CameraShake.tremorSeconds(BlastModel.chemicalImpulse(100, 450, true)) > CameraShake.tremorSeconds(BlastModel.chemicalImpulse(100, 30, true)));
        CameraShake.reset();
    }

    private static final Vec3 BURST = new Vec3(0, 64, 0);

    /** Burst on the ground of {@code kt}. */
    private static Detonation burst(double kt) {
        return new Detonation(1, BURST, 64, kt, true, 0, 0f, 6.7f, 20_000, 7, 1f, true, 1f);
    }

    /** Most rotation of the view, °, and its greatest speed, °/s, in the first second behind the front of {@code kt} at {@code m} metres, setting {@code k}. */
    private static double[] first(double kt, double m, double k, boolean lean, boolean jolt) {
        CameraShake.reset();
        Detonation d = burst(kt);
        Vec3 body = new Vec3(0, 65.6, m);
        double now = d.arrivalTicks(body.distanceTo(BURST)), tp = d.positivePhaseSeconds(body);
        if (lean) CameraShake.sway(1000 * d.overpressureKpa(body), 1000 * d.dynamicPressureKpa(body), 1, tp * d.scale(), tp, 0, body.subtract(BURST), 180, false);
        if (jolt) CameraShake.tremor(d.shock(body, 1), now, d.seed());
        double most = 0, fast = 0, yaw = 0, pitch = 0;
        for (int tick = 0; tick < 20; tick++) {
            for (int f = 0; f < 10; f++) {
                double[] o = offsets(f / 10.0, 180, 0, 0, 180, k);
                most = Math.max(most, Math.hypot(o[0], o[1]));
                fast = Math.max(fast, 200 * Math.hypot(o[0] - yaw, o[1] - pitch));
                yaw = o[0];
                pitch = o[1];
            }
            CameraShake.tick(true, true);
        }
        CameraShake.reset();
        return new double[]{most, fast};
    }

    /** The front of a nuclear burst throws the view in the very tick it passes the body, from the fraction of the tick at which it did; before it nothing moves. */
    @Test
    void nuclearFrontStartsTheShakeInItsTick() {
        for (double[] c : new double[][]{{100, 5500}, {15, 1000}, {15, 3000}, {1000, 11000}}) {
            CameraShake.reset();
            Detonation d = burst(c[0]);
            Vec3 body = new Vec3(0, 65.6, c[1]);
            double arrival = d.arrivalTicks(body.distanceTo(BURST)), late = Math.ceil(arrival) - arrival;
            assertTrue(CameraShake.tremor(d.shock(body, 1), Math.ceil(arrival), d.seed()) > 0.5, c[0] + " kt at " + c[1] + " m");
            assertEquals(0, Math.hypot(CameraShake.tremorAt(-late)[0], CameraShake.tremorAt(-late)[1]), 1e-9, "starts from rest");
            assertTrue(Math.abs(CameraShake.tremorAt(1 - late)[0]) > 1, "one tick after the front: " + CameraShake.tremorAt(1 - late)[0] + "°");
        }
        CameraShake.reset();
    }

    /** {@code NukeSounds} gives the front to the shake where it meets the body, whether or not the body stands (no Minecraft here: by the source). */
    @Test
    void nuclearFrontAtTheBodyReachesTheShake() throws java.io.IOException {
        String src = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/ua/zentix/incoming/client/nuclear/NukeSounds.java"));
        int hit = src.indexOf("private void hit(LocalPlayer p, Vec3 body) {");
        assertTrue(hit > 0 && src.substring(hit, src.indexOf("\n        }", hit)).contains("CameraShake.tremor(shock, a.ticks(0), d.seed());"), "jolt");
        assertTrue(src.substring(hit, src.indexOf("\n        }", hit)).contains("NukeDust.tear(a, body, shock, open);"), "litter");
        int leaned = src.indexOf(" sway(p, body,", hit), stunned = src.indexOf("Concussion.front(shock, Math.toRadians(swayPeak), a.ticks(0));", hit);
        assertTrue(leaned > 0 && stunned > leaned && stunned < src.indexOf("\n        }", hit), "concussion, after the lean it counts in");
        assertTrue(src.indexOf("ShockAtBody shock = d.shock(body, open);", hit) > 0 && src.indexOf("hurtEars(shock.pressurePa(), shock.positiveSeconds(),", hit) > 0, "one pressure for all, the ears too");
    }

    /** Over pressure and impulse the law has no step; a wave that pushes for seconds throws slower and wider and spends itself sooner, an ordinary bomb's front does not. */
    @Test
    void heavyWaveThrowsSlowerAndWider() {
        for (double kg : new double[]{50, 450, 2423}) for (double m = 21; m < 300; m += 1) assertEquals(0, CameraShake.heavy(BlastModel.chemicalImpulse(m, kg, true)), kg + " kg at " + m + " m");
        double last = 0;
        for (double i = 1; i < 1e5; i *= 1.02) {
            double h = CameraShake.heavy(i);
            assertTrue(h >= last && h - last < 0.03, "step at " + i);
            last = h;
        }
        assertEquals(1, last);
        double[] bomb = swings(35_000, 300), wave = swings(35_000, 10_000);
        assertTrue(wave[0] > 1.2 * bomb[0], "wider: " + wave[0] + " over " + bomb[0]);
        assertTrue(wave[1] < 0.6 * bomb[1], "slower: turns " + wave[1] + " against " + bomb[1]);
        assertTrue(wave[2] < 0.25 * wave[0], "died away after .7 s: " + wave[2] + " of " + wave[0]);
        // over distance: weaker all the way, no step
        for (double kt : new double[]{15, 100, 1000}) {
            double before = Double.NaN;
            for (double m = 1000; m < 30_000; m *= 1.02) {
                double now = first(kt, m, 1, false, true)[0];
                assertTrue(Double.isNaN(before) || now < before * 1.02 + 0.02 && now > before - 0.4, kt + " kt at " + m + " m: " + before + " → " + now);
                before = now;
            }
        }
    }

    /** {Widest yaw, °; changes of its side in the first second; widest after .7 s}. */
    private static double[] swings(double pa, double impulse) {
        CameraShake.reset();
        CameraShake.tremor(pa, impulse, 0, 7);
        double most = 0, tail = 0, turns = 0, before = 0;
        for (double t = 0.05; t < 34; t += 0.05) {
            double yaw = CameraShake.tremorAt(t)[0];
            most = Math.max(most, Math.abs(yaw));
            if (t > 14) tail = Math.max(tail, Math.abs(yaw));
            if (t < 20 && yaw * before < 0) turns++;
            before = yaw;
        }
        CameraShake.reset();
        return new double[]{most, turns, tail};
    }

    /** A strong wave jolts, a far weak one shivers; with the shake at nothing nothing moves; in the gentle style the first second is what the lean alone made it. */
    @Test
    void joltOfTheNuclearFrontKeepsToItsPlace() {
        assertTrue(first(100, 5500, 1, false, true)[0] > 4 && first(15, 1000, 1, false, true)[0] > 6);
        double[] far = first(15, 12_000, 1, true, true);
        assertTrue(far[0] > 0.3 && far[0] < 1.5, "15 kt at 12 km: " + far[0]);
        assertEquals(0, first(15, 1000, 0, true, true)[0], 0);
        for (double[] c : new double[][]{{100, 5500}, {15, 1000}, {15, 3000}, {1000, 11000}, {15, 12_000}, {5, 5000}, {1, 1500}})
            org.junit.jupiter.api.Assertions.assertArrayEquals(first(c[0], c[1], CameraShake.GENTLE, true, false), first(c[0], c[1], CameraShake.GENTLE, true, true), 1e-9,
                    "gentle: " + c[0] + " kt at " + c[1] + " m");
        // a bomb's tremor keeps its share of the setting
        CameraShake.reset();
        CameraShake.tremor(35_000, 300, 0, 7);
        assertEquals(CameraShake.GENTLE * offsets(0.5, 0, 0, 0, 0, 1)[0], offsets(0.5, 0, 0, 0, 0, CameraShake.GENTLE)[0], 1e-9);
        // and a nuclear front among many bombs does not let them shake more there
        for (int i = 0; i < 6; i++) CameraShake.tremor(60_000, 300, 0, 7);
        double bombs = offsets(0.6, 0, 0, 0, 0, CameraShake.GENTLE)[0];
        Vec3 body = new Vec3(0, 65.6, 1000);
        CameraShake.tremor(burst(15).shock(body, 1), burst(15).arrivalTicks(body.distanceTo(BURST)), 7);
        assertEquals(bombs, offsets(0.6, 0, 0, 0, 0, CameraShake.GENTLE)[0], 1e-9);
        CameraShake.reset();
    }

    /** A new front on top of tremors that are at the cap already does not make the view jump. */
    @Test
    void frontsOnTopOfEachOtherDoNotJerk() {
        java.util.Random r = new java.util.Random(3);
        for (int run = 0; run < 300; run++) {
            CameraShake.reset();
            for (int tick = 0; tick < 12; tick++) {
                double[] before = CameraShake.tremorAt(tick);
                CameraShake.tremor(60_000, r.nextBoolean() ? 300 : 12_000, 0, r.nextLong());
                double[] now = CameraShake.tremorAt(tick), soon = CameraShake.tremorAt(tick + 0.02);
                for (int i = 0; i < 2; i++) {
                    assertEquals(before[i], now[i], 1e-9, "run " + run + " tick " + tick);
                    // a millisecond on: no more than the swings of all of them together, the cap's opening among them
                    assertTrue(Math.abs(soon[i] - now[i]) < 0.6 * (tick + 1), "run " + run + " tick " + tick + ": " + now[i] + " → " + soon[i]);
                }
                CameraShake.tick(true, true);
            }
        }
        CameraShake.reset();
    }

    /** Both hands come in one pose: it is moved once, in each view anew. */
    @Test
    void bothHandsAreMovedOnce() {
        var one = new com.mojang.blaze3d.vertex.PoseStack();
        var two = new com.mojang.blaze3d.vertex.PoseStack();
        var main = net.minecraft.world.InteractionHand.MAIN_HAND;
        var other = net.minecraft.world.InteractionHand.OFF_HAND;
        assertTrue(CameraShake.first(one, main) && !CameraShake.first(one, other));
        assertTrue(CameraShake.first(two, main) && CameraShake.first(one, main), "a view without the other hand");
        assertTrue(!CameraShake.first(one, other) && CameraShake.first(two, other) && CameraShake.first(two, other), "the other hand alone");
    }

    /** The hand lags behind the throw of a heavy wave, from rest to rest and without a jerk; a bomb's rattle leaves it alone. */
    @Test
    void heldItemLagsBehindTheThrow() {
        CameraShake.reset();
        CameraShake.tremor(35_000, 300, 0, 7);
        for (double t = 0; t < 40; t += 0.1) assertEquals(0, CameraShake.held(t, 1)[0], 0);
        CameraShake.reset();
        CameraShake.tremor(35_000, 10_000, 0, 7);
        // the hand and the view it lags behind may part at 2π·f·A each: over .1 tick
        double full = CameraShake.HELD_SHARE * CameraShake.TREMOR_YAW * CameraShake.HEAVY_WIDE, steepest = 2 * full * 2 * Math.PI * 1.1 * CameraShake.HEAVY_HZ * (0.7 + 0.3 * 1.73) / 200;
        double most = 0, before = 0;
        for (double t = 0; t < 40; t += 0.1) {
            double yaw = CameraShake.held(t, 1)[0];
            assertTrue(Math.abs(yaw - before) <= steepest, "jerk at " + t + ": " + before + " → " + yaw);
            most = Math.max(most, Math.abs(yaw));
            before = yaw;
        }
        assertTrue(most > 1 && most <= full, "most " + most);
        assertEquals(0, CameraShake.held(0, 1)[0], 0);
        assertEquals(0, CameraShake.held(40, 1)[0], 0);
        assertEquals(0, CameraShake.held(2, 0)[0], 0, "no shake, no lag");
        CameraShake.reset();
    }

    /** Shaking listens to vanilla “Screen distortion” (availability): in 0 the camera does not shake at any of its settings. */
    @Test
    void distortionEffectsScaleTheShake() {
        assertEquals(1, CameraShake.strength(1, 1));
        assertEquals(0, CameraShake.strength(2, 0));
        assertEquals(1, CameraShake.strength(2, 0.5), 1e-12);
        assertEquals(1, CameraShake.strength(1, 1.5), 1e-12, "vanilla doesn't give more than that");
    }

    /**
     * Ground push: from zero to zero without jumps, up and down (nod) stronger than sideways, weaker - less; There is no shock in the
     *  projectile camera (as well as impact vibration).
     */
    @Test
    void groundJoltNodsWithoutSteps() {
        CameraShake.reset();
        CameraShake.ground(1, 2, 0, 7);
        double[] start = CameraShake.groundAt(0);
        assertEquals(0, start[0], 1e-12);
        assertEquals(0, start[1], 1e-12);
        double pitch = 0, yaw = 0, before = 0, steepest = 0;
        for (double t = 0; t <= 40; t += 0.05) {
            double[] g = CameraShake.groundAt(t);
            pitch = Math.max(pitch, Math.abs(g[1]));
            yaw = Math.max(yaw, Math.abs(g[0]));
            steepest = Math.max(steepest, Math.abs(g[1] - before));
            before = g[1];
        }
        assertTrue(pitch > yaw, "nod " + pitch + " against sideways swing " + yaw);
        assertTrue(pitch <= CameraShake.GROUND_PITCH + 1e-9);
        // nod speed - no more than 2π·f·A (per 0,05 tick - 1/400 s)
        assertTrue(steepest <= 2 * Math.PI * 1.1 * CameraShake.GROUND_HZ * CameraShake.GROUND_PITCH / 400 * 1.05, "jerk " + steepest);
        assertEquals(0, CameraShake.groundAt(40)[1], 1e-12, "towards the end - zero");
        CameraShake.reset();
        CameraShake.ground(0.3, 2, 0, 7);
        double weak = 0;
        for (double t = 0; t <= 40; t += 0.05) weak = Math.max(weak, Math.abs(CameraShake.groundAt(t)[1]));
        assertTrue(weak < pitch, weak + " against " + pitch);
        assertEquals(0, offsets(5, 0, 0, 0, Double.NaN, 1)[1], 1e-12, "the projectile camera does not nod");
        CameraShake.reset();
    }

    /** The ground's trembling comes and goes without a jump, stays small beside the jolt of a front, and is over as soon as nobody asks for it. */
    @Test
    void tremblingIsSmallAndNeverJumps() {
        CameraShake.reset();
        double last = 0, most = 0;
        for (int tick = 0; tick < 200; tick++) {
            if (tick < 150) CameraShake.tremble(tick / 150.0);
            CameraShake.tick(true, true);
            for (int f = 0; f < 10; f++) {
                double pitch = offsets(f / 10.0, 0, 0, 0, 0, 1)[1];
                assertTrue(Math.abs(pitch - last) < 0.5, "a jump of " + (pitch - last) + " at " + tick);
                most = Math.max(most, Math.abs(pitch));
                last = pitch;
            }
        }
        assertTrue(most > 0.8 && most <= CameraShake.GROUND_PITCH, "strongest " + most);
        assertTrue(most < 0.5 * CameraShake.TREMOR_PITCH, "a front's jolt is the strongest");
        assertEquals(0, offsets(0.5, 0, 0, 0, 0, 1)[1], "over");
        CameraShake.tremble(1);
        CameraShake.tick(true, true);
        CameraShake.tick(true, true);
        assertEquals(0, offsets(0.5, 0, 0, 0, 0, 0)[1], 1e-12, "camera shake off");
        CameraShake.reset();
        assertEquals(0, offsets(0.5, 0, 0, 0, 0, 1)[1]);
    }

    /** However far the shake is turned down, the ground before a nuclear front stays under the front's own jolt; in the gentle style both are gone. */
    @Test
    void theFrontIsStrongerThanTheGroundBeforeIt() {
        Detonation d = Detonation.forecast(Vec3.ZERO, 15, false, 1, 0);
        Vec3 body = new Vec3(1500, 0, 0);
        for (double k : new double[]{1, 0.5, 0.3, 0.2, 0.15}) {
            CameraShake.reset();
            double ground = 0, front = 0;
            for (int tick = 0; tick < 60; tick++) {
                CameraShake.tremble(0.5);
                if (tick == 5) CameraShake.ground(0.5, 0.6, 0, true, 7);
                CameraShake.tick(true, true);
                for (int f = 0; f < 5; f++) ground = Math.max(ground, Math.abs(offsets(f / 5.0, 0, 0, 0, 0, k)[1]));
            }
            CameraShake.reset();
            CameraShake.tremor(d.shock(body, 1), d.arrivalTicks(1500), d.seed());
            for (int tick = 0; tick < 30; tick++) {
                CameraShake.tick(true, true);
                for (int f = 0; f < 5; f++) front = Math.max(front, Math.abs(offsets(f / 5.0, 0, 0, 0, 0, k)[1]));
            }
            if (k > CameraShake.GENTLE) assertTrue(front > 2 * ground, k + ": " + front + " and " + ground);
            else assertEquals(0, ground, 1e-12, "gentle");
        }
        CameraShake.reset();
    }
}
