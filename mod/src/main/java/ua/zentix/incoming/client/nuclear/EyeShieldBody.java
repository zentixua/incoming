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

    /** Of the actor's bow, for a neck that is a point; the turn into the arm beside a part of the actor's own, radians; and how far the head draws back, pixels. */
    private static final float BOW = 0.75f, TURN = 0.26f, BACK = 2.3f;
    /** The shoulder's shift, pixels, and the point the arm goes to from the middle between the eyes. */
    private static final float IN = 0.5f, FORWARD = 2.1f, ACROSS = 2.8f, OVER = 0.6f, AHEAD = 3.8f;

    private EyeShieldBody() {}

    /**
     * @param c    the capture's channels ({@link EyeShieldTakes}), for that arm
     * @param much how much of them, 0..1
     * @param side 1 the left arm, −1 the right one
     * @param room how much of the lean this body has room for, 0..1 (wings and packs on the back do not follow a leaning body; a sneaking one leans already)
     */
    static void apply(Pose p, float[] c, float much, int side, float room) {
        float lift = Math.clamp(c[EyeShieldTakes.RAISED], 0, 1.1f) * much, up = Math.min(1, lift);
        // up first, then across: past the face, not through it
        float cover = lift * (float) EyeShield.smooth((lift - 0.55f) / 0.40f);
        // the head as the actor's: bowed, turned aside and tilted, not to the feet for one who looked down already
        p.headPitch = p.headPitch * (1 - 0.88f * up) + BOW * c[EyeShieldTakes.BOW] * (0.12f * up + 0.88f * Math.min(1, cover));
        p.headYaw = clamp(p.headYaw, lerp(up, 1.6f, 0.1f)) - (side * TURN + 0.3f * c[EyeShieldTakes.ASIDE]) * cover;
        p.headRoll -= c[EyeShieldTakes.TILT] * 0.3f * cover;
        p.headZ += BACK * cover;

        lean(p, room * 0.75f * c[EyeShieldTakes.LEAN] * cover);

        // the hand's own sway, of a real arm's size on this one
        float swayX = c[EyeShieldTakes.SWAY] * 100 / 3 * cover, swayY = c[EyeShieldTakes.SWAY + 1] * 100 / 3 * cover;
        Limb arm = p.arm;
        float k = Math.min(1, cover / Math.max(lift, 1e-4f));
        // the arm stays on its shoulder, which only turns a little in and forward, as in the game's own poses; from there it goes up and across, and the head bowed and turned into it
        // brings the eyes behind the hand. The numbers are found by search against the head's box and a helmet's
        arm.x -= side * IN * cover;
        // less where the torso does not lean with it
        arm.z -= FORWARD * (0.3f + 0.7f * room) * cover;
        Vector3f across = head(p, 0, -4, -4).add(-side * ACROSS - 0.25f * clamp(swayX, 2) - arm.x, OVER - 0.2f * clamp(swayY, 2) - arm.y, -AHEAD - arm.z).normalize();
        // open: before the chest under the chin, the eyes over it; never straight ahead, which is a salute
        Vector3f to = new Vector3f(-side * 0.60f, 0.36f, -0.71f).lerp(across, k).normalize();
        float pitch = -(float) Math.acos(clamp(to.y, 1)), yaw = (float) Math.atan2(-to.x, -to.z);
        arm.pitch = lerp(Math.min(1, lift), arm.pitch, pitch);
        // inward first, then up; and down the same way
        arm.yaw = lerp((float) EyeShield.smooth(lift / 0.45), arm.yaw, yaw);
        arm.roll = lerp(up, arm.roll, 0);
        // the free arm drawn back and in, as the actor's
        p.other.pitch = lerp(0.7f * up, p.other.pitch, -c[EyeShieldTakes.SWING]);
        p.other.roll = lerp(0.7f * up, p.other.roll, side * c[EyeShieldTakes.SPREAD] * 0.6f);
    }

    /** Where a point of the head is on the body. */
    private static Vector3f head(Pose p, float x, float y, float z) {
        return new Vector3f(x, y, z).rotateX(p.headPitch).rotateY(p.headYaw).rotateZ(p.headRoll).add(p.headX, p.headY, p.headZ);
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
