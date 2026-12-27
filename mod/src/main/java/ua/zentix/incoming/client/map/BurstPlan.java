package ua.zentix.incoming.client.map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Visibility;
import ua.zentix.base.api.Wind;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.hud.HudDraw;
import ua.zentix.incoming.client.ui.Ui;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.ImpactPreview;

import java.util.List;

/** A burst not yet made, on a map: how far it breaks, burns and shatters, and where its fallout would go in the wind of that hour. */
public final class BurstPlan implements AutoCloseable {
    /** Rings drawn, from the widest. */
    public static final String[] RINGS = {"glass", "burn", "psi5"};
    private final FalloutLayer forecast;
    @Nullable
    private ImpactPreview preview;

    /** @param name of the fallout's texture: one per plan on the screen */
    public BurstPlan(String name) {
        forecast = new FalloutLayer(name);
    }

    /** The burst drawn from now on, in the weather and by the map scale of this world. */
    public void set(int yieldKt, boolean air) {
        ClientLevel level = Minecraft.getInstance().level;
        double visibility = level != null && level.isThundering() ? Visibility.THUNDER : level != null && level.isRaining() ? Visibility.RAIN : Visibility.CLEAR;
        double world = IncomingConfig.SERVER.effectsScale();
        if (preview == null || preview.yieldKt() != yieldKt || preview.air() != air || preview.visibility() != visibility || preview.scale() != world)
            preview = ImpactPreview.of(yieldKt, air, visibility, world);
    }

    /** Radius in blocks: {@code ball}, {@code psi5}, {@code psi1}, {@code burn}, {@code glass}. */
    public double radius(String key) {
        if (preview != null) for (ImpactPreview.Contour c : preview.contours()) if (c.key().startsWith(key)) return c.radius();
        return 0;
    }

    /** What the burst does and how far: white rings, the ball red. */
    public void rings(GuiGraphics g, int x, int y, double scale) {
        for (String k : RINGS) {
            float r = (float) (radius(k) * scale);
            if (r >= 6 && r < 4000) MapSymbols.ring(g, x + 0.5f, y + 0.5f, r, Ui.WHITE);
        }
        float ball = (float) Math.max(2, radius("ball") * scale);
        HudDraw.disc(g, x + 0.5f, y + 0.5f, ball + 1, Ui.BLACK);
        HudDraw.disc(g, x + 0.5f, y + 0.5f, ball, 0xFFFF3C28);
    }

    /** Fallout of a burst on the ground at {@code aim} in {@code seconds} from now; nothing for one in the air. */
    public void fallout(GuiGraphics g, MapProjection map, int left, int top, int right, int bottom, Vec3 aim, double ground, double seconds) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || preview == null || preview.air() || !IncomingConfig.SERVER.nukeFallout.get()) return;
        long burst = level.getGameTime() + Math.round(seconds * 20);
        // the wind turns slowly: a new forecast twice a minute is enough
        Wind wind = Wind.at(burst / 600 * 600);
        float world = (float) preview.scale();
        Detonation d = new Detonation(-1, new Vec3(aim.x, ground, aim.z), ground, preview.yieldKt(), true, burst, (float) wind.direction(), (float) wind.speed(),
                (float) preview.visibility(), 0, world, true, 1);
        forecast.draw(g, map, left, top, right, bottom, d, List.of(Math.round(aim.x), Math.round(aim.z), preview.yieldKt(), world, burst / 600), Double.NaN, Double.NaN, 0);
    }

    @Override
    public void close() {
        forecast.close();
    }
}
