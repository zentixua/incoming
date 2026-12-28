package ua.zentix.incoming.client.nuclear;

import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * The body of a player who shields the eyes ({@link EyeShield}), in the player model's own space (pixels, y down, −z forward, the neck at the
 * origin), without Minecraft: head bowed and turned a little aside, a lean from the hips, the arm across before the eyes. The arm has no
 * elbow, so the torso turns its shoulder forward, and the arm is aimed from there past the face ({@code EyeShieldBodyTest}: never
 * through the head or a helmet).
 */
final class EyeShieldBody {
    /** What the movement changes; filled from the model and written back. Angles are radians, places pixels. */
    static final class Pose {
        float headX, headY, headZ, headPitch, headYaw, headRoll;
        float bodyY, bodyZ, bodyPitch, bodyYaw, bodyRoll;
        final Limb arm = new Limb(), other = new Limb();
    }

    static final class Limb {
        float x, y, z, pitch, yaw, roll;
    }

    /** How far the torso turns to bring the shoulder before the face, radians. */
    private static final float TWIST = 0.6f;
    /** Hips. */
    private static final float HIP = 12;

    private EyeShieldBody() {}

    /**
     * @param side 1 the left arm, −1 the right one
     * @param room how much of the lean this body has room for, 0..1 (wings and packs on the back do not follow a leaning body; a sneaking one leans already)
     */
    static void apply(Pose p, EyeShield.Arm a, int side, float room) {
        float lift = (float) a.lift(), cover = (float) a.cover(), up = Math.min(1, lift);
        // the head: bowed, toward the light and not to the feet, drawn in a little and turned into the crook of the arm
        p.headPitch = p.headPitch * (1 - 0.88f * up) + 0.56f * cover + 0.06f * up + 0.06f * (float) a.y();
        p.headYaw = clamp(p.headYaw, lerp(up, 1.6f, 0.1f)) - side * (0.40f * cover + 0.04f * (float) a.x());
        p.headZ += 2.4f * cover;
        p.headRoll += side * 0.10f * cover;

        // the torso turns that shoulder forward, for there is no elbow to bring the arm across; what the turn does not give the shoulder does itself.
        // The numbers here and the point the arm is aimed at are found by search, so that it lies as near to the face as a helmet allows
        float twist = side * room * TWIST * cover, c = (float) Math.cos(twist), n = (float) Math.sin(twist);
        for (Limb l : new Limb[]{p.arm, p.other}) {
            float x = l.x, z = l.z;
            l.x = x * c + z * n;
            l.z = z * c - x * n;
        }
        Limb arm = p.arm;
        float k = Math.min(1, cover / Math.max(lift, 1e-4f));
        arm.x += side * 0.6f * cover;
        arm.y -= 2.5f * cover;
        arm.z -= 2.4f * cover + 1.3f * up + 5 * ((float) Math.sin(TWIST * cover) - side * n);
        lean(p, twist, room * (0.22f * cover + 0.05f * up) + 0.015f * room * (float) a.y());

        Vector3f across = aim(p, arm, -side * 2.3f, -6.6f, -7.3f);
        // open: before the chest under the chin, the eyes over it; never straight ahead, which is a salute
        Vector3f to = new Vector3f(-side * 0.60f, 0.36f, -0.71f).lerp(across, k).normalize();
        float pitch = -(float) Math.acos(clamp(to.y, 1)), yaw = (float) Math.atan2(-to.x, -to.z);
        arm.pitch = lerp(lift, arm.pitch, pitch + 0.07f * (float) a.y());
        // inward first, then up; and down the same way
        arm.yaw = lerp((float) EyeShield.smooth(lift / 0.45), arm.yaw, yaw + 0.08f * (float) a.x());
        arm.roll = lerp(up, arm.roll, 0.06f * (float) a.roll());
    }

    /** From the shoulder to a point given in the head's own space. */
    private static Vector3f aim(Pose p, Limb from, float x, float y, float z) {
        Vector3f v = new Vector3f(x, y, z).rotateX(p.headPitch).rotateY(p.headYaw).rotateZ(p.headRoll);
        return v.add(p.headX - from.x, p.headY - from.y, p.headZ - from.z).normalize();
    }

    /** Everything above the hips turns forward about them. */
    private static void lean(Pose p, float twist, float angle) {
        float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
        float y = p.headY - HIP, z = p.headZ;
        p.headY = HIP + y * c - z * s;
        p.headZ = y * s + z * c;
        y = p.bodyY - HIP;
        z = p.bodyZ;
        p.bodyY = HIP + y * c - z * s;
        p.bodyZ = y * s + z * c;
        // turned first, then leaned: the hips stay over the legs
        Vector3f turned = new Matrix3f().rotateX(p.bodyPitch + angle).rotateY(p.bodyYaw + twist).getEulerAnglesZYX(new Vector3f());
        p.bodyPitch = turned.x;
        p.bodyYaw = turned.y;
        p.bodyRoll = turned.z;
        for (Limb l : new Limb[]{p.arm, p.other}) {
            y = l.y - HIP;
            z = l.z;
            l.y = HIP + y * c - z * s;
            l.z = y * s + z * c;
        }
    }

    private static float lerp(float k, float a, float b) {
        return a + (b - a) * k;
    }

    private static float clamp(float v, float most) {
        return Math.max(-most, Math.min(most, v));
    }
}
