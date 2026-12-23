package ua.zentix.scene.view;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.LightTexture;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Rain and snow after the effects layer. The game draws them no farther than ten blocks from the eye, before the layer, which then hid them: a
 * cloud of dust stood in the rain like a picture pasted over it. While the layer draws, the game's own call waits for it. A shader pack
 * draws weather in its own passes and a camera mod's view has its own target: there it stays where it was.
 */
public final class LateWeather {
    /** The game's own drawing of rain and snow. */
    public interface Call { void draw(LightTexture light, float partial, double x, double y, double z); }

    private record Held(Call call, LightTexture light, float partial, double x, double y, double z) {}

    private static @Nullable Held held;
    private static boolean drawing;

    private LateWeather() {}

    /** The game is about to draw the weather; true: not now, {@link #draw} will. */
    public static boolean hold(Call call, LightTexture light, float partial, double x, double y, double z) {
        if (drawing || !SeeThrough.wanted() || ShaderPack.on() || FxViews.secondary()) return false;
        held = new Held(call, light, partial, x, y, z);
        return true;
    }

    /** After the layer of the primary view, in any case: what was held is drawn. */
    public static void draw(RenderLevelStageEvent e) {
        Held h = held; held = null;
        if (h == null) return;
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix().set(e.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        drawing = true;
        try {
            h.call.draw(h.light, h.partial, h.x, h.y, h.z);
        } finally {
            drawing = false;
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            // the game clears the depth for the hand next
            RenderSystem.depthMask(true);
        }
    }
}
