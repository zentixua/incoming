package ua.zentix.scene.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/** What is asked along a ray from the frame's eye stands on the screen where the game draws the same place, in every phase of a step. */
class TrueEyeTest {
    private static final int WIDE = 2560, HIGH = 1600;

    /** {@code GameRenderer.bobView}. */
    private static Matrix4f sway(double phase, double by) {
        double s = Math.sin(phase * Math.PI), c = Math.cos(phase * Math.PI);
        return new Matrix4f().translate((float) (s * by * .5), (float) -Math.abs(c * by), 0).rotateZ((float) Math.toRadians(s * by * 3))
                .rotateX((float) Math.toRadians(Math.abs(Math.cos(phase * Math.PI - .2) * by) * 5));
    }

    /** Pixels between a place as blocks are drawn and as a flame is, whose ray goes through a point close before the eye (draw.fsh). */
    private static double off(Matrix4f projection, Matrix4f view, Vec3 camera, Vec3 place) {
        TrueEye eye = TrueEye.of(projection, view, camera);
        Vector3f far = place.subtract(camera).toVector3f();
        Vector4f c = new Matrix4f(projection).mul(view).transform(new Vector4f(far, 1));
        float x = c.x / c.w, y = c.y / c.w;
        Vector4f b = new Matrix4f(eye.camera()).invert().transform(new Vector4f(x, y, 0, 1));
        Vector3f d = new Vector3f(b.x / b.w, b.y / b.w, b.z / b.w).normalize(), to = place.subtract(eye.at()).toVector3f();
        // the ray's nearest point to the place, and where that is on the screen
        Vector4f q = eye.camera().transform(new Vector4f(d.mul(to.dot(d)), 1));
        return Math.hypot((q.x / q.w - x) * WIDE / 2, (q.y / q.w - y) * HIGH / 2);
    }

    @Test
    void raysMeetWhatTheGameDraws() {
        Matrix4f lens = new Matrix4f().perspective((float) Math.toRadians(70), (float) WIDE / HIGH, .05f, 1024), turn = new Matrix4f().rotateX(.2f).rotateY(2.4f);
        Vec3 camera = new Vec3(1200.3, 71.6, -845.7);
        for (int i = 0; i < 16; i++) {
            Matrix4f sway = sway(i / 8., .1);
            // the game has the sway in the projection, Iris with a pack in the view
            Matrix4f[][] both = {{new Matrix4f(lens).mul(sway), turn}, {lens, new Matrix4f(sway).mul(turn)}};
            for (Matrix4f[] m : both) {
                for (float[] at : new float[][] {{0, 0, -2}, {1, -1, -5}, {-6, 2, -12}, {20, 5, -60}}) {
                    Vector3f o = new Matrix4f(turn).invert().transformPosition(new Vector3f(at));
                    assertEquals(0, off(m[0], m[1], camera, camera.add(o.x, o.y, o.z)), .5, "phase " + i / 8. + ", " + at[2] + " m");
                }
            }
        }
    }

    @Test
    void aViewWithoutACentreHasItAtTheCamera() {
        for (int i = 0; i < 200; i++) {
            Vector3f o = TrueEye.offset(new Matrix4f().ortho(-10, 10, -6, 6, .05f, 1024), new Matrix4f().rotateX(i * .013f).rotateY(i * .37f), new Vector3f(1, 2, 3));
            assertEquals(0, o.length());
        }
    }
}
