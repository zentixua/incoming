package ua.zentix.incoming.client.nuclear;

import org.joml.Vector3f;

/**
 * The body of a player who shields the eyes ({@link EyeShield}), in the player model's own space (pixels, y down, −z forward, the neck at the
 * origin), without Minecraft: head bowed and turned a little aside, a lean from the hips, the arm across before the eyes. The arm has no
 * elbow, so its shoulder comes a little forward, and the arm is aimed from there past the face ({@code EyeShieldBodyTest}: never
 * through the head or a helmet).
 */
final class EyeShieldBody {
    /** What the movement changes; filled from the model and written back. Angles are radians, places pixels. */
    static final class Pose {
        float headX, headY, headZ, headPitch, headYaw, headRoll;
        float bodyY, bodyZ, bodyPitch;
        final Limb arm = new Limb(), other = new Limb();
    }

    static final class Limb {
        float x, y, z, pitch, yaw, roll;
    }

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
        p.headPitch = p.headPitch * (1 - 0.88f * up) + 0.60f * cover + 0.06f * up + 0.05f * (float) a.y() + 0.04f * (float) a.pull();
        p.headYaw = clamp(p.headYaw, lerp(up, 1.6f, 0.1f)) - side * (0.30f * cover + 0.04f * (float) a.x());
        p.headZ += 1.2f * cover;
        p.headRoll += side * 0.10f * cover;

        lean(p, room * (0.22f * cover + 0.05f * up) + 0.015f * room * (float) a.y());

        Limb arm = p.arm;
        float k = Math.min(1, cover / Math.max(lift, 1e-4f));
        // level across the eyes: the shoulder comes up, inward and well before the chest, for there is no elbow to do it; it and the point the arm is aimed at
        // are found by search, so that the arm crosses the line of sight as near to the face as a helmet allows
        arm.x -= side * 0.5f * cover;
        arm.y -= 1.3f * cover - 0.5f * (float) a.sag();
        arm.z -= 4.2f * cover + 1.3f * up;
        Vector3f across = aim(p, arm, -side * 4, -3.0f + 0.8f * (float) a.sag(), -6.8f);
        // open: before the chest under the chin, the eyes over it; never straight ahead, which is a salute
        Vector3f to = new Vector3f(-side * 0.60f, 0.36f, -0.71f).lerp(across, k).normalize();
        float pitch = -(float) Math.acos(clamp(to.y, 1)), yaw = (float) Math.atan2(-to.x, -to.z);
        arm.pitch = lerp(lift, arm.pitch, pitch + 0.06f * (float) a.y());
        // inward first, then up; and down the same way
        arm.yaw = lerp((float) EyeShield.smooth(lift / 0.45), arm.yaw, yaw + 0.07f * (float) a.x());
        arm.roll = lerp(up, arm.roll, 0.06f * (float) a.roll());
    }

    /** From the shoulder to a point given in the head's own space. */
    private static Vector3f aim(Pose p, Limb from, float x, float y, float z) {
        Vector3f v = new Vector3f(x, y, z).rotateX(p.headPitch).rotateY(p.headYaw).rotateZ(p.headRoll);
        return v.add(p.headX - from.x, p.headY - from.y, p.headZ - from.z).normalize();
    }

    /** Everything above the hips turns forward about them. */
    private static void lean(Pose p, float angle) {
        float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
        float y = p.headY - HIP, z = p.headZ;
        p.headY = HIP + y * c - z * s;
        p.headZ = y * s + z * c;
        y = p.bodyY - HIP;
        z = p.bodyZ;
        p.bodyY = HIP + y * c - z * s;
        p.bodyZ = y * s + z * c;
        p.bodyPitch += angle;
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
