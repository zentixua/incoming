package ua.zentix.scene;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import java.nio.FloatBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.*;
import ua.zentix.matter.Matter;
import ua.zentix.matter.Surroundings;

/** The volume drawn plainly, for the parts' own labs: after the level, vanilla light, no shader packs. The mod's real layer takes its place. */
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
    private int program, buffer, distance, vao, w, h, inverse;
    private void tick(ClientTickEvent.Post e) {
        var mc = Minecraft.getInstance(); if (mc.level != null && !mc.isPaused() && mc.level.tickRateManager().runsNormally()) ticks++;
        matter.tick(mc.level);
    }
    private void render(RenderLevelStageEvent e) {
        var mc = Minecraft.getInstance(); if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || mc.level == null || !matter.wants()) return;
        var target = mc.getMainRenderTarget(); Matrix4f projection = new Matrix4f(e.getProjectionMatrix());
        distances(target.getDepthTextureId(), target.width, target.height, new Matrix4f(projection).invert()); target.bindWrite(true);
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        matter.draw(matter.view(), new Matter.Frame(mc.level, e.getCamera().getPosition(), partial, projection.mul(e.getModelViewMatrix()), target.width, target.height, true, 1, distance, 0, 0, new float[32], new float[3]));
        target.bindWrite(true);
    }
    /** Metres to the world behind each pixel, along the view; the sky is far. */
    private void distances(int depth, int width, int height, Matrix4f unproject) {
        if (program == 0) {
            program = GL20.glCreateProgram();
            for (String[] s : new String[][]{{"v", "#version 330\nvoid main(){vec2 p=vec2(gl_VertexID==1?3.:-1.,gl_VertexID==2?3.:-1.);gl_Position=vec4(p,0.,1.);}"},
                    {"f", "#version 330\nuniform sampler2D D;uniform mat4 I;out vec2 o;void main(){ivec2 p=ivec2(gl_FragCoord.xy);float d=texelFetch(D,p,0).r;vec2 n=gl_FragCoord.xy/vec2(textureSize(D,0))*2.-1.;vec4 v=I*vec4(n,d*2.-1.,1.);o=vec2(d>=1.?1e9:-v.z/v.w);}"}}) {
                int sh = GL20.glCreateShader(s[0].equals("v") ? GL20.GL_VERTEX_SHADER : GL20.GL_FRAGMENT_SHADER); GL20.glShaderSource(sh, s[1]); GL20.glCompileShader(sh);
                if (GL20.glGetShaderi(sh, GL20.GL_COMPILE_STATUS) == 0) throw new IllegalStateException(GL20.glGetShaderInfoLog(sh)); GL20.glAttachShader(program, sh);
            }
            GL20.glLinkProgram(program); inverse = GL20.glGetUniformLocation(program, "I"); vao = GL30.glGenVertexArrays(); buffer = GL30.glGenFramebuffers();
        }
        if (width != w || height != h) {
            w = width; h = height; if (distance != 0) GlStateManager._deleteTexture(distance); distance = GlStateManager._genTexture(); GlStateManager._bindTexture(distance);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RG32F, w, h, 0, GL30.GL_RG, GL11.GL_FLOAT, (FloatBuffer) null);
            for (int[] p : new int[][]{{GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST}, {GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST}, {GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE}, {GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE}}) GL11.glTexParameteri(GL11.GL_TEXTURE_2D, p[0], p[1]);
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, buffer); GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, distance, 0);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, buffer); GlStateManager._viewport(0, 0, w, h); GlStateManager._disableBlend(); GlStateManager._disableDepthTest(); GlStateManager._disableCull(); GlStateManager._colorMask(true, true, true, true);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0); GlStateManager._bindTexture(depth); GlStateManager._glBindVertexArray(vao); GlStateManager._glUseProgram(program);
        GL20.glUniformMatrix4fv(inverse, false, unproject.get(new float[16])); GL20.glUniform1i(GL20.glGetUniformLocation(program, "D"), 0); GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GlStateManager._glUseProgram(0); GlStateManager._glBindVertexArray(0); BufferUploader.invalidate(); GlStateManager._enableDepthTest(); GlStateManager._enableCull();
    }
}
