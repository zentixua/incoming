package ua.zentix.matter;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/** What one view keeps between its frames: its pictures and its last camera. One for the player's eye, one for each camera feed. */
public final class MatterView {
    @Nullable MatterPicture.Screen screen;
    /** When its pictures follow the frame's size. */
    final Resting size = new Resting();
    int frame;
    long last;
    /** Time of the matter shown in the view's last frame, s: the past is found by how far it moved since, not by how long the frame took. */
    double lastShown;
    boolean drawn;
    /** Share of the open sky's light at the eye, going over from block to block; below 0: not known yet. */
    float outside = -1;
    /** Last frame's camera: its projection and its eye. */
    final Matrix4f was = new Matrix4f();
    @Nullable Vec3 wasEye;

    /** Frees its pictures and forgets where its camera was; the next frame with matter makes them anew. */
    public void close() { if (screen != null) screen.close(); screen = null; wasEye = null; drawn = false; outside = -1; }
}
