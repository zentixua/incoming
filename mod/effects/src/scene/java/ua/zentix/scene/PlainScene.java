package ua.zentix.scene;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import ua.zentix.base.api.CleanAir;
import ua.zentix.base.api.DustTop;
import ua.zentix.base.api.Sea;
import ua.zentix.base.api.Trace;
import ua.zentix.matter.Matter;
import ua.zentix.matter.MatterSettings;
import ua.zentix.matter.MatterView;
import ua.zentix.matter.Surroundings;
import ua.zentix.scene.light.PackAir;
import ua.zentix.scene.light.Sight;
import ua.zentix.scene.light.WorldLight;
import ua.zentix.scene.view.FxViews;
import ua.zentix.scene.view.LateWeather;
import ua.zentix.scene.view.LodDepth;
import ua.zentix.scene.view.OpenAir;
import ua.zentix.scene.view.OwnLight;
import ua.zentix.scene.view.SceneDepth;
import ua.zentix.scene.view.SeeThrough;
import ua.zentix.scene.view.TrueEye;

/** Draws the matter after the level, in the player's view and in camera feeds, where no mod lends an engine of its own ({@link Scene#host}). */
final class PlainScene implements Surroundings, Scene.Host {
    private final Matter matter = new Matter(this);

    PlainScene() {
        FxViews.keep(Kept::new);
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::render);
    }

    @Override public Matter matter() { return matter; }
    @Override public double now() { return now(0); }

    // ---- what the engine asks ----
    /**
     * Ticks of the client, which stand with a pause or a frozen world. Not the world's own time: a server that lags sets that back, and the smoke would stand
     * still until it is made up for.
     */
    private long ticks;
    @Override public double now(float partial) { return (ticks + (double) partial) / 20.; }
    @Override public Wind wind(ClientLevel level, double ago) {
        var w = ua.zentix.base.api.Wind.at(level.getGameTime() - Math.round(ago * 20)).low();
        return new Wind(w.x() * w.speed(), w.z() * w.speed());
    }
    @Override public void lights(Lamps to) { Scene.lights(to); }
    @Override public ua.zentix.matter.source.Dust kind(net.minecraft.world.level.block.state.BlockState block) { return Scene.ground(block); }
    @Override public int top(LevelChunk chunk, int x, int z) { return DustTop.top(chunk, x, z); }
    @Override public double cleared() { return CleanAir.ago(Minecraft.getInstance().level); }
    @Override public int sea(ClientLevel level) { return Sea.of(level); }
    @Override public Sky sky(Matter.Frame f) { return WorldLight.sky(f, fog.colour); }

    @Override public MatterSettings settings() { return SmokeSetting.spend(SmokeSetting.now()); }
    @Override public boolean watched() { return Trace.on(); }
    @Override public void told(String what, double a, double b, String text) { Trace.write("smoke." + what, null, a, b, text); }
    @Override public boolean on() { return SmokeSetting.now() != SmokeSetting.Quality.OFF; }

    /** One line for the player: the world mods go on, only their smoke is gone. */
    @Override
    public void off(Failure why) {
        String line = switch (why) { case NO_GL -> "no_gl"; case STALLED -> "gpu_off"; case RESTS -> "gpu_rests"; case BROKEN -> "failed"; };
        Minecraft.getInstance().gui.getChat().addMessage(Component.translatable("zentix_effects.smoke." + line).withStyle(ChatFormatting.YELLOW));
    }

    // ---- the pass ----
    /** What the view being drawn keeps. */
    private MatterView view = matter.view();
    private Fog fog = new Fog();

    /** The world's fog, taken while the world draws: start and end, m, whether an upright drum, and its colour. */
    private static final class Fog {
        float start, end;
        boolean drum;
        final float[] colour = new float[4];

        void take() {
            start = RenderSystem.getShaderFogStart(); end = RenderSystem.getShaderFogEnd(); drum = RenderSystem.getShaderFogShape() == FogShape.CYLINDER;
            System.arraycopy(RenderSystem.getShaderFogColor(), 0, colour, 0, 4);
        }
    }

    /** Another view's own: distances, light round its eye, picture, fog. */
    private final class Kept implements FxViews.Kept {
        final SceneDepth.ViewState depth = new SceneDepth.ViewState();
        final OpenAir.ViewState air = new OpenAir.ViewState();
        final OwnLight.ViewState flames = new OwnLight.ViewState();
        MatterView its = new MatterView();
        Fog itsFog = new Fog();

        @Override
        public void swap() {
            depth.swap(); air.swap(); flames.swap();
            MatterView v = view; view = its; its = v;
            Fog f = fog; fog = itsFog; itsFog = f;
        }

        @Override public void close() { depth.close(); air.close(); flames.close(); its.close(); }
    }

    private void tick(ClientTickEvent.Post e) {
        var mc = Minecraft.getInstance(); if (mc.level != null && !mc.isPaused() && mc.level.tickRateManager().runsNormally()) ticks++;
        matter.tick(mc.level);
    }

    private void render(RenderLevelStageEvent e) {
        if (Minecraft.getInstance().level == null) return;
        var stage = e.getStage();
        if (FxViews.secondary(e.getCamera())) {
            if (stage == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                FxViews.capture(e);
                if (!FxViews.skipped()) fog.take();
            } else if (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                FxViews.saveTarget();
                try {
                    var its = FxViews.event(e);
                    if (its != null && matter.wants()) draw(its);
                } finally {
                    FxViews.restoreTarget();
                    FxViews.end();
                }
            }
            return;
        }
        // inside another view's draw the player's own stages are not the player's
        if (stage == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || stage == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            if (!FxViews.secondary()) SeeThrough.capture(e);
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            FxViews.resumePrimary(); fog.take();
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            FxViews.resumePrimary();
            matter.drawn(); boolean wants = matter.wants(); SeeThrough.drew(wants);
            try { if (wants) draw(e); } finally { SeeThrough.endFrame(); LodDepth.endFrame(); LateWeather.draw(e); }
        }
    }

    private void draw(RenderLevelStageEvent e) {
        var mc = Minecraft.getInstance(); var target = mc.getMainRenderTarget(); boolean own = !FxViews.secondary();
        int width = FxViews.width(target.width), height = FxViews.height(target.height);
        if (own) target.bindWrite(true);
        SceneDepth.clouds(e.getModelViewMatrix(), (float) (mc.level.effects().getCloudHeight() - e.getCamera().getPosition().y), fog.start, fog.end, fog.drum);
        int distance = SceneDepth.update(e.getProjectionMatrix(), FxViews.depth(target.getDepthTextureId()), width, height, own);
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false); double world = FxViews.world(mc.gameRenderer.getRenderDistance());
        // the fog that only closes the edge of the drawn world hides nothing nearer
        float[] thick = fog.end > fog.start && fog.start < .5 * world ? new float[]{fog.start, fog.end, fog.drum ? 1 : 0} : new float[3];
        Matrix4f camera = new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        if (own) PackAir.look(mc.level, distance, camera, width, height, partial, thick[1] > 0);
        // the smoke's rays begin at the eye, which the sway of a walk moves off the camera
        TrueEye eye = TrueEye.of(e);
        SceneDepth.bindLayer();
        try {
            matter.draw(view, new Matter.Frame(mc.level, eye.at(), partial, eye.camera(),
                    width, height, own, Sight.exposure(WorldLight.ambient(mc.level, partial), 0), distance, SceneDepth.see() ? SceneDepth.glass() : 0, 0, new float[32], OwnLight.take(), thick, SceneDepth.edge(fog.start, fog.end, fog.drum, world)));
        } finally {
            SceneDepth.unbindLayer();
            // the pass leaves depth writes off, and the game clears the depth for the hand next
            RenderSystem.depthMask(true);
        }
        if (own) target.bindWrite(true);
    }
}
