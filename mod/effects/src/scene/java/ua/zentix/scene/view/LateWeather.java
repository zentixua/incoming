package ua.zentix.scene.view;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Rain and snow after the effects layer. The game draws them no farther than ten blocks from the eye, before the layer, which then hid them: a
 * cloud of dust stood in the rain like a picture pasted over it. While the layer draws, the game's own call waits for it. A shader pack
 * and Fabulous graphics draw weather in passes of their own (after Fabulous the frame has no depth of the world left), a camera mod's view has its
 * own target: there it stays where it was.
 */
public final class LateWeather {
    /** The game's own drawing of rain and snow. */
    public interface Call { void draw(LightTexture light, float partial, double x, double y, double z); }

    private record Held(Call call, LightTexture light, float partial, double x, double y, double z, float fogStart, float fogEnd, FogShape fogShape, float[] fog) {}

    private static @Nullable Held held;
    private static boolean drawing;

    private LateWeather() {}

    /** The game is about to draw the weather; true: not now, {@link #draw} will. */
    public static boolean hold(Call call, LightTexture light, float partial, double x, double y, double z) {
        if (drawing || !SeeThrough.wanted() || ShaderPack.on() || Minecraft.useShaderTransparency() || FxViews.secondary()) return false;
        held = new Held(call, light, partial, x, y, z, RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd(), RenderSystem.getShaderFogShape(),
                RenderSystem.getShaderFogColor().clone());
        return true;
    }

    /** After the layer of the primary view, in any case: what was held is drawn. */
    public static void draw(RenderLevelStageEvent e) {
        Held h = held; held = null;
        if (h == null) return;
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix().set(e.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        // the world's fog (blindness, water) is off by now
        float start = RenderSystem.getShaderFogStart(), end = RenderSystem.getShaderFogEnd(); FogShape shape = RenderSystem.getShaderFogShape();
        float[] fog = RenderSystem.getShaderFogColor().clone();
        fog(h.fogStart, h.fogEnd, h.fogShape, h.fog);
        drawing = true;
        try {
            h.call.draw(h.light, h.partial, h.x, h.y, h.z);
        } finally {
            drawing = false;
            fog(start, end, shape, fog);
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            // the game clears the depth for the hand next
            RenderSystem.depthMask(true);
        }
    }

    private static void fog(float start, float end, FogShape shape, float[] colour) {
        RenderSystem.setShaderFogStart(start); RenderSystem.setShaderFogEnd(end); RenderSystem.setShaderFogShape(shape);
        RenderSystem.setShaderFogColor(colour[0], colour[1], colour[2], colour[3]);
    }
}
