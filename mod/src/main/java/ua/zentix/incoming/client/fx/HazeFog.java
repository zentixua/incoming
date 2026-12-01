package ua.zentix.incoming.client.fx;

import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;
import ua.zentix.incoming.client.far.FarBlasts;
import ua.zentix.incoming.client.fx.layer.FxViews;

import java.util.Locale;

/**
 * Presentation (technique "soft"): the long-lived haze of conventional strikes as Minecraft's own fog. Old clouds hand
 * their cap and stem matter over from puffs to this haze ({@code FarBlasts.handover}); its extinction around the eye is the
 * sum of their caps' Gaussians ({@code FarBlasts.haze}), the same matter, place, drift, spread and thinning as the model.
 * The fog takes it as the larger of the extinction at the eye and the mean extinction between the ground under the eye and
 * the eye (a camera above the layer looks down through it). Vanilla fog is linear: its end is put at 2/σ, where its mean
 * transmittance equals Beer–Lambert's over the whole path (∫(1 − d/end) = end/2 = 1/σ), its start toward 0 by the same
 * share as the haze takes the fog over; its colour moves toward the haze's thick-layer colour lit as the vanilla fog is
 * (luminance of the fog over {@link #CLEAR_FOG}, est.). Vanilla, Iris packs that read the fog uniforms and distant
 * terrain drawn in the vanilla fog take it alike; the effects layer dims and tints its quads by the same fog.
 */
public final class HazeFog {
    /** Luminance of the vanilla daytime fog colour that an albedo-1 haze would match (est.: the sky's horizon by day). */
    static final float CLEAR_FOG = 0.8f;

    private static final double[] HAZE = new double[6];
    private static long frame = -1;
    /** The frame's haze: extinction the fog uses, 1/m; colour on screen; share of the fog the haze takes. */
    private static double sigma;
    private static float hr, hg, hb;

    private HazeFog() {
    }

    /** The frame's haze at the camera (once per frame: colour and every fog setup of the frame read it). */
    private static void update(Vec3 eye, float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            sigma = 0;
            return;
        }
        long now = level.getGameTime() * 1000L + Math.round(partial * 999);
        if (now == frame) return;
        frame = now;
        sigma = 0;
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(eye.x), Mth.floor(eye.z));
        FarBlasts.haze(level, eye.x, eye.y, eye.z, ground, partial, HAZE);
        double below = eye.y > ground ? HAZE[1] / Math.max(eye.y - ground, 1) : 0;
        sigma = Math.max(HAZE[0], below);
        if (HAZE[5] > 0) {
            hr = (float) (HAZE[2] / HAZE[5]);
            hg = (float) (HAZE[3] / HAZE[5]);
            hb = (float) (HAZE[4] / HAZE[5]);
        }
    }

    /** Fog end the haze alone gives, blocks (infinite — none). */
    static double end() {
        return sigma > 1e-7 ? 2 / sigma : Double.POSITIVE_INFINITY;
    }

    /** Share of the fog the haze takes against the vanilla fog end: 0 — none, 1 — all of it. */
    static float share(float vanillaEnd) {
        double end = end();
        return end >= vanillaEnd ? 0 : (float) (1 - end / vanillaEnd);
    }

    public static void fogColor(ViewportEvent.ComputeFogColor e) {
        if (FxViews.skipped()) return;
        update(e.getCamera().getPosition(), (float) e.getPartialTick());
        float s = share(Minecraft.getInstance().gameRenderer.getRenderDistance());
        if (s <= 0) return;
        float r = e.getRed(), g = e.getGreen(), b = e.getBlue();
        float lum = 0.2126f * r + 0.7152f * g + 0.0722f * b, lit = lum / CLEAR_FOG;
        e.setRed(Mth.lerp(s, r, Math.min(1, hr * lit)));
        e.setGreen(Mth.lerp(s, g, Math.min(1, hg * lit)));
        e.setBlue(Mth.lerp(s, b, Math.min(1, hb * lit)));
    }

    public static void fog(ViewportEvent.RenderFog e) {
        if (FxViews.skipped()) return;
        update(e.getCamera().getPosition(), (float) e.getPartialTick());
        float far = e.getFarPlaneDistance(), s = share(far);
        if (s <= 0) return;
        float end = (float) end();
        e.setFarPlaneDistance(end);
        e.setNearPlaneDistance(Math.min(e.getNearPlaneDistance() * (1 - s), end));
        e.setFogShape(FogShape.SPHERE);
        e.setCanceled(true);
    }

    public static String describe() {
        return String.format(Locale.ROOT, "haze σ %.2e/m, fog end %.0f m, colour %.2f %.2f %.2f", sigma, Math.min(end(), 1e6), hr, hg, hb);
    }
}
