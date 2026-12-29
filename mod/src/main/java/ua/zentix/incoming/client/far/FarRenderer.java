package ua.zentix.incoming.client.far;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import ua.zentix.base.api.Sea;
import ua.zentix.incoming.client.fx.layer.FxLayer;
import ua.zentix.incoming.client.fx.layer.HeatPass;
import ua.zentix.incoming.client.fx.layer.FxLights;
import ua.zentix.incoming.client.fx.layer.FxQuads;
import ua.zentix.incoming.client.fx.layer.SourceProbes;
import ua.zentix.incoming.client.nuclear.NukeRenderer;
import ua.zentix.incoming.client.render.FarDraw;
import ua.zentix.scene.light.Sight;
import ua.zentix.scene.light.WorldLight;

import java.util.Arrays;

/**
 * Distant projectiles and blasts: no particles or entities beyond render distance, and under Iris shaders only
 * the after-world stage is visible. Frame: visible {@link FarBlasts} and {@link FarFlightView} collected into
 * {@link FarSprites} as quads in shared effects-layer pass ({@link FxLayer}) with near particles; projectile
 * models render into their own atlas ({@code FarModels}), tiles as quads in the same pass.
 */
public final class FarRenderer {
    private static final FarSprites SPRITES = new FarSprites();
    /** Billows, dots, lights, ribbons and models in last frame (scenario line). */
    private static int[] LAST_FRAME = new int[5];

    private static boolean smokePlanner;

    private FarRenderer() {}

    /** Client tick (unpaused). */
    public static void tick() {
        // strikes resent by the server first: their clouds join this tick's events
        ClientStrikeClouds.tick();
        FarBlasts.tick();
        FarFlightView.tick();
    }

    private static volatile boolean scenarioHidden;

    /** Client scenarios only: true draws no distant visuals (a clean background frame for a frame probe). */
    public static void scenarioHidden(boolean on) {
        scenarioHidden = on;
    }

    /**
     * Distant objects into effects-layer frame; fireballs also light frame particles ({@code lights}); bright
     * sources get visibility probes for their glare and veil ({@code probes}).
     */
    public static void collect(FarView view, FxQuads out, FxLights lights, SourceProbes probes, float direct) {
        // smoke plans off the client thread (-Dincoming.smoke.inline=true: on it, as before, for comparison)
        if (!smokePlanner && !ua.zentix.scene.view.FxViews.secondary()) {
            smokePlanner = true;
            if (!Boolean.getBoolean("incoming.smoke.inline")) SmokeRibbons.planner(SmokeRibbons.worker());
        }
        SPRITES.begin(view, out, probes, direct);
        if (scenarioHidden) {
            SPRITES.counts(LAST_FRAME);
            return;
        }
        // every thin smoke source's strips to the ribbons
        SmokeTubes.begin();
        if (SmokeTubes.on) SmokeTubes.collect(view, out);
        else SmokeRibbons.collect(view, SPRITES);
        if (!FarBlasts.isEmpty() || !FarFlightView.isEmpty()) {
            FarBlasts.collect(view, SPRITES, lights);
            FarFlightView.collect(view, SPRITES, lights);
        }
        SmokeTubes.finish(out);
        FarFlares.collect(view, SPRITES);
        // cloud billows, tube clusters and frame veils share one budget, after projectile trails
        SmokeRibbons.flush();
        // distant fuel-fire flames where flame particles are already absent
        ua.zentix.incoming.client.fx.FireSmoke.far(view, SPRITES);
        // frame entity plume jets: after world, not through entity pipeline, or shader pack recolours them
        ua.zentix.incoming.client.render.PlumeRenderer.collect(view, SPRITES);
        NukeRenderer.fireballs(view, SPRITES, lights);
        ua.zentix.incoming.client.nuclear.IcbmArrivalRenderer.collect(view, SPRITES);
        SPRITES.counts(LAST_FRAME);
    }

    /**
     * Frame models into atlas, after {@link #collect}, before quad drawing. Atlas texture (0 — no atlas yet).
     */
    public static int renderModels() {
        SPRITES.models.render();
        return SPRITES.models.texture();
    }

    /**
     * First frame in world (and after resource reload): model atlas, meshes in GPU memory and one render each
     * before first distant projectile ({@code FarModels#warmup}).
     */
    public static void warmup() {
        SPRITES.models.warmup();
    }

    /** The {@code n}-th of a strike's trails, laid into quads nobody draws ({@link SmokeTubes#warm}). After the frame's own. */
    public static void warm(FarView view, int puffs, int n, FxQuads into) {
        into.begin(view.left(), view.up());
        SPRITES.begin(view, into, null, 1);
        if (SmokeTubes.on) SmokeTubes.warm(view, puffs, n, into);
        else SmokeRibbons.warm(view, puffs, n, SPRITES);
        ua.zentix.incoming.client.fx.layer.FxLayer.rehearseOrder(into);
    }

    /** Frame data needed by all distant visuals and effects layer. */
    public static FarView view(RenderLevelStageEvent e, Minecraft mc, ClientLevel level) {
        Camera camera = e.getCamera();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        // projection: m11 = 1 / tan(fovY / 2) — vertical pixel angle
        double pixel = 2 / (e.getProjectionMatrix().m11() * Math.max(1, ua.zentix.scene.view.FxViews.height(mc.getWindow().getHeight())));
        double edge = Math.atan(0.5 * pixel * Math.hypot(ua.zentix.scene.view.FxViews.width(mc.getWindow().getWidth()), ua.zentix.scene.view.FxViews.height(mc.getWindow().getHeight())));
        float ambient = FarView.ambient(level, partial);
        double exposure = FarView.exposure(level, partial);
        Vec3 eye = FarDraw.eye(e);
        double range = Sight.range(level.getRainLevel(partial), level.getThunderLevel(partial));
        // copies: the camera's vectors are live until the next frame, and the smoke planner reads this view off the client
        // thread; the storage is the filling smoke Draw's, which no plan reads until it is sealed
        org.joml.Vector3f[] basis = SmokeRibbons.cameraBasis();
        basis[0].set(camera.getLookVector());
        basis[1].set(camera.getLeftVector());
        basis[2].set(camera.getUpVector());
        return new FarView(eye, basis[0], basis[1], basis[2], partial,
                FarView.depthFar(), pixel, edge, ambient, exposure, WorldLight.open(mc.gameRenderer.lightTexture(), level, partial, new org.joml.Vector3f()), range, ua.zentix.scene.view.FxViews.world(mc.options.getEffectiveRenderDistance() * 16.0),
                level.effects().getCloudHeight(), level.getRainLevel(partial), Sight.Air.at(eye.y - Sea.of(level), range),
                ua.zentix.incoming.client.fx.layer.FxLayer.daySun(level, partial));
    }

    /**
     * Current distant state in one line (client scenarios log it): blasts and sound, projectiles, last rendered
     * frame's sprites and entire effects-layer frame time. Empty — nothing distant.
     */
    public static String describe() {
        if (FarBlasts.isEmpty() && FarFlightView.isEmpty()) return "";
        return "blasts: " + FarBlasts.describe() + "; projectiles: " + FarFlightView.describe() + "; frame: points " + LAST_FRAME[0]
                + ", lights " + LAST_FRAME[1] + ", ribbons " + LAST_FRAME[2] + ", models " + LAST_FRAME[3] + ", veils " + LAST_FRAME[4] + "; layer: "
                + FxLayer.describeTiming();
    }

    /** Frame projectile plumes light world ({@link HeatPass}): air air, 1/block. */
    public static void heat(HeatPass.Frame heat, double air) {
        FarFlightView.heat(heat, air);
    }

    /** Projectile plume light at eye in previous frame ({@link HeatPass.Frame#eye}). */
    public static double flamesAtEye() {
        return FarFlightView.flamesAtEye();
    }

    /** World exit or dimension change. */
    public static void reset() {
        HeatPass.forget();
        FarBlasts.reset();
        FarFlightView.reset();
        FarFlares.reset();
        ua.zentix.incoming.client.render.PlumeRenderer.reset();
        SmokeRibbons.reset();
        Arrays.fill(LAST_FRAME, 0);
    }

    /**
     * Frame fill by ribbons (screens, with overlap) after and before the budget, veil Gaussians, ribbon pieces drawn
     * ({@link SmokeRibbons#FILL_BUDGET}).
     */
    public static String describeSmoke() {
        return String.format(java.util.Locale.ROOT,
                "fill %.2f screens (budget %.0f, kept %.2f, before the budget %.2f), veil gaussians %d, ribbon pieces %d, plan %.2f ms off-thread",
                SmokeRibbons.lastFill(), SmokeRibbons.FILL_BUDGET, SmokeRibbons.lastFloor(), SmokeRibbons.lastRaw(), SmokeRibbons.lastVeils(),
                SmokeRibbons.lastItems(), SmokeRibbons.lastPlanMillis())
                + ", veil set " + SmokeRibbons.lastVeilGaussians();
    }

    /** Saved only for secondary views; swapping leaves the primary draw path and operation order unchanged. */
    public static final class ViewState {
        private int[] LAST_FRAME = new int[5];
        private boolean smokePlanner;

        public void swap() {
            int[] oldLAST_FRAME = FarRenderer.LAST_FRAME;
            FarRenderer.LAST_FRAME = LAST_FRAME;
            LAST_FRAME = oldLAST_FRAME;
            boolean oldsmokePlanner = FarRenderer.smokePlanner;
            FarRenderer.smokePlanner = smokePlanner;
            smokePlanner = oldsmokePlanner;
        }
    }
}
