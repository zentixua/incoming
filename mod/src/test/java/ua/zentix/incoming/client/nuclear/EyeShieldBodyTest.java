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
            for (double s : new double[]{0.3, 0.6, 1}) {
                EyeShield.Flinch f = EyeShield.flinch(s, 0, 1);
                for (double t = 0; t < f.ends(); t += 0.05) {
                    EyeShieldBody.Pose p = standing(yaw, pitch, 0.3, side);
                    EyeShield.Arm a = new EyeShield.Sum().add(f, t, 1).arm();
                    EyeShieldBody.apply(p, a, side, 1);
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

    /** At full cover the forearm crosses before the eyes, the hand past the far temple; the head is bowed, the body leans. */
    @Test
    void theForearmLiesAcrossTheEyes() {
        for (int side : new int[]{1, -1}) {
            EyeShieldBody.Pose p = standing(0, 0, 0, side);
            EyeShieldBody.apply(p, new EyeShield.Arm(1, 1, 0, 0, 0), side, 1);
            double bow = Math.toDegrees(p.headPitch);
            assertTrue(bow >= 34 && bow <= 50, "bowed by " + bow);
            assertTrue(p.bodyPitch > 0.2, "leans");
            // past the far eye and above both, from where the light comes
            Vector3f eyes = place(p.headX, p.headY, p.headZ, p.headPitch, p.headYaw, p.headRoll).transformPosition(new Vector3f(0, -4, -4));
            Vector3f hand = place(p.arm.x, p.arm.y, p.arm.z, p.arm.pitch, p.arm.yaw, p.arm.roll).transformPosition(new Vector3f(side, 10, 0));
            assertTrue((hand.x - eyes.x) * side < -3, "hand at " + hand + ", eyes at " + eyes);
            assertTrue(hand.y < eyes.y - 1 && hand.y > eyes.y - 6 && hand.z < eyes.z - 4, "hand at " + hand + ", eyes at " + eyes);
        }
    }

    @Test
    void anArmThatIsDownChangesNothing() {
        EyeShieldBody.Pose p = standing(20, 10, 0.4, 1);
        EyeShieldBody.apply(p, EyeShield.Arm.DOWN, 1, 1);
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
