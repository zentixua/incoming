package ua.zentix.incoming.client.nuclear;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The pose in numbers of the player's model: pixels, y down, −z forward. */
class EyeShieldBodyTest {
    private static EyeShieldBody.Pose standing(double yaw, double pitch, double swing, int side) {
        EyeShieldBody.Pose p = new EyeShieldBody.Pose();
        p.headYaw = (float) Math.toRadians(yaw);
        p.headPitch = (float) Math.toRadians(pitch);
        p.arm.x = 5 * side;
        p.other.x = -5 * side;
        p.arm.y = p.other.y = 2;
        p.arm.pitch = (float) swing;
        p.other.pitch = (float) -swing;
        p.arm.roll = -0.05f * side;
        return p;
    }

    private static Matrix4f place(float x, float y, float z, float pitch, float yaw, float roll) {
        return new Matrix4f().translate(x, y, z).rotateZYX(roll, yaw, pitch);
    }

    /** Points of the arm's box from {@code from} px below the shoulder to the hand that lie inside the head's box grown by {@code grown}. */
    private static double inside(EyeShieldBody.Pose p, int side, float from, float grown) {
        Matrix4f arm = place(p.arm.x, p.arm.y, p.arm.z, p.arm.pitch, p.arm.yaw, p.arm.roll);
        Matrix4f head = place(p.headX, p.headY, p.headZ, p.headPitch, p.headYaw, p.headRoll).invert();
        double deepest = 0;
        for (float y = from; y <= 10; y += 0.5f) for (float x = -1; x <= 3; x += 0.5f) for (float z = -2; z <= 2; z += 0.5f) {
            Vector3f v = head.transformPosition(arm.transformPosition(new Vector3f(x * side, y, z)));
            double d = Math.min(Math.min(4 + grown - Math.abs(v.x), 4 + grown - Math.abs(v.z)), Math.min(v.y + 8 + grown, grown - v.y));
            deepest = Math.max(deepest, d);
        }
        return deepest;
    }

    @Test
    void theArmNeverPassesThroughTheHeadOrAHelmet() {
        for (int side : new int[]{1, -1}) for (double yaw = -50; yaw <= 50; yaw += 25) for (double pitch = -40; pitch <= 40; pitch += 20) {
            for (double s : new double[]{0.3, 1}) for (var take : EyeShieldTest.takes()) {
                for (double t = 0; t < 7.5; t += 0.05) {
                    EyeShieldBody.Pose p = standing(yaw, pitch, 0.3, side);
                    EyeShieldTest.Now a = EyeShieldTest.at(take, t, 13, 15, s, ua.zentix.incoming.Atmosphere.Length.LONG, take.left() != side > 0);
                    EyeShieldBody.apply(p, a.pose(), a.much(), side, 1);
                    String when = "side " + side + ", head " + yaw + "/" + pitch + ", strength " + s + " at " + t + " s: ";
                    // the skin's hat is half a pixel off the head, a helmet a whole one: at the worst turn of the head the arm grazes the
                    // head by half a pixel for a moment on its way up
                    double hat = inside(p, side, 3, 0.5f), helmet = inside(p, side, 3, 1);
                    assertTrue(hat < 1, when + hat + " px in the hat");
                    assertTrue(helmet < 1.5, when + helmet + " px in the helmet");
                }
            }
        }
    }

    /** At full cover the hand's end is before the middle between the eyes; the head is bowed, the body leans. */
    @Test
    void theHandIsBeforeTheMiddleOfTheEyes() {
        for (int side : new int[]{1, -1}) for (var take : EyeShieldTest.takes()) {
            EyeShieldBody.Pose p = standing(0, 0, 0, side);
            EyeShieldBody.apply(p, take.at(2.5, 0, take.left() != side > 0), 1, side, 1);
            double bow = Math.toDegrees(p.headPitch);
            assertTrue(bow >= 24 && bow <= 50, "bowed by " + bow);
            assertTrue(p.bodyPitch > 0.2, "leans");
            // the hand's end is before the middle between the eyes as the level light has it, and the arm goes across and up rather than along the look
            Matrix4f head = place(p.headX, p.headY, p.headZ, p.headPitch, p.headYaw, p.headRoll), arm = place(p.arm.x, p.arm.y, p.arm.z, p.arm.pitch, p.arm.yaw, p.arm.roll);
            Vector3f mid = head.transformPosition(new Vector3f(0, -4, -4)), way = arm.transformDirection(new Vector3f(0, 1, 0));
            assertTrue(-way.x * side > 0.55 && way.y < -0.15 && way.z > -0.72, "goes " + way);
            Matrix4f box = new Matrix4f(arm).invert();
            boolean hidden = false;
            for (float z = mid.z - 0.5f; z > mid.z - 9; z -= 0.25f) {
                Vector3f v = box.transformPosition(new Vector3f(mid.x, mid.y, z));
                hidden |= v.y > 4 && v.y < 10 && Math.abs(v.z) < 2 && v.x * side > -1 && v.x * side < 2;
            }
            assertTrue(hidden, "the light finds the eyes, their middle at " + mid + ", the arm goes " + way);
        }
    }

    /** No fall: the arm turns down evenly over most of the way out. */
    @Test
    void theArmSinksEvenly() {
        for (var take : EyeShieldTest.takes()) {
            int side = take.left() ? 1 : -1;
            Vector3f before = null;
            for (double t = 3.2; t < 6.5; t += 0.05) {
                EyeShieldBody.Pose p = standing(0, 0, 0, side);
                EyeShieldTest.Now a = EyeShieldTest.at(take, t, 13, 15, 1, ua.zentix.incoming.Atmosphere.Length.LONG, false);
                EyeShieldBody.apply(p, a.pose(), a.much(), side, 1);
                Vector3f way = place(0, 0, 0, p.arm.pitch, p.arm.yaw, p.arm.roll).transformDirection(new Vector3f(0, 1, 0));
                if (before != null) assertTrue(Math.toDegrees(way.angle(before)) / 0.05 < 145, "met at " + take.met() + ": " + Math.toDegrees(way.angle(before)) / 0.05 + " degrees a second at " + t);
                before = way;
            }
        }
    }

    /** The sleeve is on the torso at every moment: no daylight between them from any side, for either width of the arm. */
    @Test
    void theArmStaysOnItsShoulder() {
        for (int side : new int[]{1, -1}) for (var take : EyeShieldTest.takes()) for (int width : new int[]{3, 4}) for (boolean sneaking : new boolean[]{false, true}) for (double t = 0; t < 7.5; t += 0.05) {
            EyeShieldBody.Pose p = standing(0, 0, 0.3, side);
            // as HumanoidModel poses one who sneaks
            if (sneaking) {
                p.bodyPitch = 0.5f;
                p.bodyY = 3.2f;
                p.headY = 4.2f;
                p.arm.y = p.other.y = 5.2f;
                p.arm.pitch += 0.4f;
            }
            EyeShieldTest.Now a = EyeShieldTest.at(take, t, 13, 15, 1, ua.zentix.incoming.Atmosphere.Length.LONG, take.left() != side > 0);
            EyeShieldBody.apply(p, a.pose(), a.much(), side, sneaking ? 0.35f : 1);
            Matrix4f arm = place(p.arm.x, p.arm.y, p.arm.z, p.arm.pitch, p.arm.yaw, p.arm.roll), torso = place(0, p.bodyY, p.bodyZ, p.bodyPitch, 0, 0).invert();
            int on = 0;
            for (float y = -2; y <= 2; y += 0.5f) for (float x = -1; x <= width - 1; x += 0.5f) for (float z = -2; z <= 2; z += 0.5f) {
                Vector3f v = torso.transformPosition(arm.transformPosition(new Vector3f(x * side, y, z)));
                if (Math.abs(v.x) <= 4.1 && v.y >= -0.1 && v.y <= 12 && Math.abs(v.z) <= 2.1) on++;
            }
            assertTrue(on >= 25, "side " + side + ", width " + width + (sneaking ? ", sneaking" : "") + " at " + t + " s: only " + on + " points of the sleeve on the torso");
        }
    }

    @Test
    void anArmThatIsDownChangesNothing() {
        EyeShieldBody.Pose p = standing(20, 10, 0.4, 1);
        EyeShieldBody.apply(p, EyeShieldTakes.of(true).getFirst().at(2, 0, false), 0, 1, 1);
        EyeShieldBody.Pose q = standing(20, 10, 0.4, 1);
        assertEquals(q.headPitch, p.headPitch, 1e-6);
        assertEquals(q.headYaw, p.headYaw, 1e-6);
        assertEquals(q.headY, p.headY, 1e-5);
        assertEquals(q.arm.pitch, p.arm.pitch, 1e-6);
        assertEquals(q.arm.x, p.arm.x, 1e-6);
        assertEquals(q.arm.y, p.arm.y, 1e-5);
        assertEquals(0, p.bodyPitch);
    }
}
