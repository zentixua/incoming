package ua.zentix.scene;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.zentix.matter.Matter;
import ua.zentix.matter.Surroundings;
import ua.zentix.scene.view.LodDepth;
import ua.zentix.scene.view.SceneDepth;
import ua.zentix.scene.view.SeeThrough;

/** Draws the matter after the level where no mod lends an engine of its own ({@link Scene#host}), in vanilla light. */
final class PlainScene implements Surroundings, Scene.Host {
    private final Matter matter = new Matter(this);

    PlainScene() {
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
    @Override public double now(float partial) { return (ticks + partial) / 20.; }
    @Override public Wind wind(ClientLevel level, double ago) {
        var w = ua.zentix.base.api.Wind.at(level.getGameTime() - Math.round(ago * 20)).low();
        return new Wind(w.x() * w.speed(), w.z() * w.speed());
    }
    @Override public void lights(Lamps to) { Scene.lights(to); }
    @Override public ua.zentix.matter.source.Dust kind(net.minecraft.world.level.block.state.BlockState block) { return Scene.ground(block); }
    @Override public Sky sky(Matter.Frame f) {
        float a = f.level().getSunAngle(f.partial()); Vector3f sun = new Vector3f(-Mth.sin(a), Mth.cos(a), 0); double up = Math.max(sun.y, .03);
        float[] beam = new float[3], sky = new float[3], share = {.17f, .20f, .27f}, thick = {.09f, .13f, .24f}, c = RenderSystem.getShaderFogColor();
        float day = Mth.clamp((sun.y + .1f) * 5, 0, 1);
        for (int i = 0; i < 3; i++) { beam[i] = (float) ((1 - share[i]) * Math.exp(-thick[i] / up)) * day; sky[i] = share[i] * (float) Math.max(.35, Math.min(1, up * 1.6)) * (.1f + .9f * day); }
        // the moon stands across from the sun; vanilla's night is this bright and this blue
        if (sun.y < -.1f) { sun.negate(); float up2 = Mth.clamp(sun.y * 3, 0, 1); beam = new float[]{.022f * up2, .027f * up2, .04f * up2}; sky = new float[]{.010f, .013f, .022f}; }
        return new Sky(sun, beam, sky, new float[]{lin(c[0]), lin(c[1]), lin(c[2])}, new float[]{1.6e-4f, 1.2e-5f, 0, 1 / 1200f}, null);
    }
    private static float lin(float v) { return (float) Math.pow(Math.max(v, 0), 2.2); }

    // ---- the pass ----
    /** The world's fog, taken while the world draws: start and end, m, whether an upright drum. */
    private float fogStart, fogEnd;
    private boolean drum;

    private void tick(ClientTickEvent.Post e) {
        var mc = Minecraft.getInstance(); if (mc.level != null && !mc.isPaused() && mc.level.tickRateManager().runsNormally()) ticks++;
        matter.tick(mc.level);
    }

    private void render(RenderLevelStageEvent e) {
        var mc = Minecraft.getInstance();
        // a view through another camera would move the matter on a second time
        if (mc.level == null || e.getCamera() != mc.gameRenderer.getMainCamera()) return;
        var stage = e.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            fogStart = RenderSystem.getShaderFogStart(); fogEnd = RenderSystem.getShaderFogEnd(); drum = RenderSystem.getShaderFogShape() == FogShape.CYLINDER;
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || stage == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            SeeThrough.capture(e);
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            boolean wants = matter.wants(); SeeThrough.drew(wants);
            try { if (wants) draw(mc, e); } finally { SeeThrough.endFrame(); LodDepth.endFrame(); }
        }
    }

    private void draw(Minecraft mc, RenderLevelStageEvent e) {
        var target = mc.getMainRenderTarget(); target.bindWrite(true);
        int distance = SceneDepth.update(e.getProjectionMatrix(), target.getDepthTextureId(), target.width, target.height, true);
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false); double world = mc.gameRenderer.getRenderDistance();
        // the fog that only closes the edge of the drawn world hides nothing nearer
        float[] fog = fogEnd > fogStart && fogStart < .5 * world ? new float[]{fogStart, fogEnd, drum ? 1 : 0} : new float[3];
        SceneDepth.bindLayer();
        try {
            matter.draw(matter.view(), new Matter.Frame(mc.level, e.getCamera().getPosition(), partial, new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix()),
                    target.width, target.height, true, 1, distance, SceneDepth.see() ? SceneDepth.glass() : 0, 0, new float[32], fog));
        } finally {
            SceneDepth.unbindLayer();
            // the pass leaves depth writes off, and the game clears the depth for the hand next
            RenderSystem.depthMask(true);
        }
        target.bindWrite(true);
    }
}
