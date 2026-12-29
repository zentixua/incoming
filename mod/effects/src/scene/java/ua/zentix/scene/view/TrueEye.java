package ua.zentix.scene.view;

import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/**
 * Where a frame was really seen from. The sway of a walking player's view moves the eye up to .1 m off the camera: the game has it in the projection, Iris with
 * a pack in the view, the product is one. Whoever asks along a ray what stands there has to begin at this eye: from the camera's place, and with the ray's way
 * read from a point close before it, all it draws swings by tens of degrees with each step.
 *
 * @param at in the world
 * @param camera from places relative to {@code at} to the screen
 */
public record TrueEye(Vec3 at, Matrix4f camera) {
    public static TrueEye of(RenderLevelStageEvent e) {
        return of(e.getProjectionMatrix(), e.getModelViewMatrix(), e.getCamera().getPosition());
    }

    /** @param modelView from places relative to {@code camera} */
    static TrueEye of(Matrix4fc projection, Matrix4fc modelView, Vec3 camera) {
        Vector3f off = offset(projection, modelView, new Vector3f());
        return new TrueEye(camera.add(off.x, off.y, off.z), new Matrix4f(projection).mul(modelView).translate(off));
    }

    /** From the camera to the eye; a view without a centre (orthographic) has it at the camera. */
    public static Vector3f offset(Matrix4fc projection, Matrix4fc modelView, Vector3f to) {
        Matrix4f m = new Matrix4f(projection).mul(modelView);
        // all rays side by side: by rounding there would be a centre, anywhere
        if (Math.abs(m.m03()) + Math.abs(m.m13()) + Math.abs(m.m23()) < 1e-6f) return to.zero();
        m.perspectiveOrigin(to);
        return to.isFinite() ? to : to.zero();
    }
}
