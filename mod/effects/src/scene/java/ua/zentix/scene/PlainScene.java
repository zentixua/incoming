package ua.zentix.scene;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import ua.zentix.base.api.DustTop;
import ua.zentix.base.api.Sea;
import ua.zentix.matter.Matter;
import ua.zentix.matter.Surroundings;
import ua.zentix.scene.light.WorldLight;
import ua.zentix.scene.view.LodDepth;
import ua.zentix.scene.view.SceneDepth;
import ua.zentix.scene.view.SeeThrough;

/** Draws the matter after the level where no mod lends an engine of its own ({@link Scene#host}). */
final class PlainScene implements Surroundings, Scene.Host {
    private final Matter matter = new Matter(this);

    PlainScene() {
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::render);
    }

    @Override public Matter matter() { return matter; }
    @Override public double now() { return now(0); }

    // ---- what the engine asks ----
    @Override public double now(float partial) { var l = Minecraft.getInstance().level; return l == null ? 0 : (l.getGameTime() + partial) / 20.; }
    @Override public Wind wind(ClientLevel level, double ago) {
        var w = ua.zentix.base.api.Wind.at(level.getGameTime() - Math.round(ago * 20)).low();
        return new Wind(w.x() * w.speed(), w.z() * w.speed());
    }
    @Override public void lights(Lamps to) { Scene.lights(to); }
    @Override public ua.zentix.matter.source.Dust kind(net.minecraft.world.level.block.state.BlockState block) { return Scene.ground(block); }
    @Override public int top(LevelChunk chunk, int x, int z) { return DustTop.top(chunk, x, z); }
    @Override public int sea(ClientLevel level) { return Sea.of(level); }
    @Override public Sky sky(Matter.Frame f) { return WorldLight.sky(f, fogColour); }

    // ---- the pass ----
    /** The world's fog, taken while the world draws: start and end, m, whether an upright drum. */
    private float fogStart, fogEnd;
    private boolean drum;
    private final float[] fogColour = new float[4];

    private void tick(ClientTickEvent.Post e) { matter.tick(Minecraft.getInstance().level); }

    private void render(RenderLevelStageEvent e) {
        var mc = Minecraft.getInstance();
        // a view through another camera would move the matter on a second time
        if (mc.level == null || e.getCamera() != mc.gameRenderer.getMainCamera()) return;
        var stage = e.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            fogStart = RenderSystem.getShaderFogStart(); fogEnd = RenderSystem.getShaderFogEnd(); drum = RenderSystem.getShaderFogShape() == FogShape.CYLINDER;
            System.arraycopy(RenderSystem.getShaderFogColor(), 0, fogColour, 0, 4);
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
