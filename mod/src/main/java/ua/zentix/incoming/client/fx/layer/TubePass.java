package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.base.api.Sea;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.incoming.client.matter.Detonated;
import ua.zentix.incoming.client.nuclear.NukeLight;
import ua.zentix.incoming.client.nuclear.NukePall;
import ua.zentix.scene.light.Daylight;
import ua.zentix.scene.light.Sight;
import ua.zentix.scene.light.WorldLight;

import java.nio.FloatBuffer;

/**
 * What the layer's program needs for the frame's smoke tubes ({@link FxQuads#tube}): their numbers as a texture, the noise of their clumps, and the
 * light and air of the matter engine's picture, so that a trail does not change its look where one hands it to the other.
 */
final class TubePass {
    /** Texture units past the cached ones ({@code MatterPass} has 19–21). */
    static final int NOISE_UNIT = 22, DATA_UNIT = 23;
    /** Texels a tube, and across the texture ({@code fx.vsh} {@code tubeTexel}). */
    static final int TEXELS = 5, ROW = 1024;
    private static final int[] TEXTURES = new int[3], ROWS = new int[3];
    private static int ring, unpack;
    private static FloatBuffer data = MemoryUtil.memAllocFloat(4 * ROW);
    /** Light under which the eye loses colours, and how much of it is night ({@code MatterPicture.near}). */
    private static final float DUSK = .25f;

    private TubePass() {}

    /** The frame's tubes ({@code count} of them, {@link #TEXELS} × 4 numbers each) to the card. */
    static void upload(float[] numbers, int count) {
        if (count == 0) return;
        int rows = (count * TEXELS + ROW - 1) / ROW, floats = rows * ROW * 4;
        ring = (ring + 1) % TEXTURES.length;
        if (data.capacity() < floats) {
            MemoryUtil.memFree(data);
            data = MemoryUtil.memAllocFloat(2 * floats);
        }
        data.clear();
        data.put(numbers, 0, count * TEXELS * 4);
        while (data.position() < floats) data.put(0);
        data.flip();
        if (TEXTURES[ring] == 0) TEXTURES[ring] = GL11.glGenTextures();
        int was = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, TEXTURES[ring]);
        for (int p : new int[]{GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_PIXELS, GL11.GL_UNPACK_SKIP_ROWS}) GlStateManager._pixelStore(p, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        if (ROWS[ring] < rows) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GlConst.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GlConst.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL, 0);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, ROW, 2 * rows, 0, GL11.GL_RGBA, GL11.GL_FLOAT, (FloatBuffer) null);
            ROWS[ring] = 2 * rows;
        }
        // through the unpack buffer, as HalfPass: from client memory the driver holds the thread
        if (unpack == 0) unpack = GL15.glGenBuffers();
        GlStateManager._glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, unpack);
        GL15.glBufferData(GL21.GL_PIXEL_UNPACK_BUFFER, data, GL15.GL_STREAM_DRAW);
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, ROW, rows, GL11.GL_RGBA, GL11.GL_FLOAT, 0L);
        GlStateManager._glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, was);
    }

    /** The textures of the program ({@code sampler3D} beside {@code sampler2D} may never share a unit, so with no tubes too); after {@link #upload}. */
    static void bind() {
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + DATA_UNIT);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, TEXTURES[ring]);
        GlStateManager._activeTexture(unit);
        TubeNoise.bind();
    }

    /** The sun, the sky and the air as the engine is told them ({@code OurSurroundings.sky}, {@code WorldLight.sky}, {@code MatterPicture.near}). */
    static void light(ShaderInstance s, ClientLevel level, FarView view, FxFrame.Fog fog) {
        float[] at = new float[4], sun = new float[3], sky = new float[3], open = new float[3], haze = new float[3], far = ua.zentix.scene.light.PackAir.far(level, view.partial(), fog.color, 0, 0, true);
        NukePall.sun(level, view.camera(), view.partial(), at);
        Vector3f o = WorldLight.open(Minecraft.getInstance().gameRenderer.lightTexture(), level, view.partial(), new Vector3f());
        for (int c = 0; c < 3; c++) {
            open[c] = (float) Math.pow(Math.max(o.get(c), 0), 2.2) * at[3];
            haze[c] = (float) Math.pow(Math.max(far[c], 0), 2.2) * at[3];
        }
        Daylight.part(at[1], at[2], open, sun, sky);
        for (int c = 0; c < 3; c++) sun[c] *= 1.6f;
        Sight.Air air = Sight.Air.far(view.camera().y - Sea.of(level), view.range());
        float l = Math.max((float) Math.hypot(at[0], at[1]), 1e-6f);
        s.safeGetUniform("TubeSun").set(at[0] / l, at[1] / l, 0f);
        s.safeGetUniform("TubeSunC").set(sun[0], sun[1], sun[2]);
        s.safeGetUniform("TubeSkyC").set(sky[0], sky[1], sky[2]);
        float[] thick = fog.thick(view.world()), white = thick[1] > 0 ? null : WorldLight.packWhite(level, view.partial(), at[1], at[2]);
        s.safeGetUniform("TubeWhite").set(white == null ? 1 : white[0], white == null ? 1 : white[1], white == null ? 1 : white[2]);
        Vector3f map = WorldLight.lightmap(Minecraft.getInstance().gameRenderer.lightTexture(), new Vector3f());
        s.safeGetUniform("TubeOpen").set((float) Math.pow(Math.max(map.x, 0), 2.2) * at[3], (float) Math.pow(Math.max(map.y, 0), 2.2) * at[3], (float) Math.pow(Math.max(map.z, 0), 2.2) * at[3]);
        s.safeGetUniform("FxPixel").set((float) view.pixel());
        float[] a = {(float) air.haze(), (float) air.clean(), (float) air.weather(), (float) (1 / Sight.HAZE_HEIGHT)}; float pack = ua.zentix.scene.light.PackAir.thicken(view.camera().y, a); float[] near = near(sun, sky, a, haze);
        for (int c = 0; c < 3; c++) near[c] += (haze[c] - near[c]) * pack;
        s.safeGetUniform("TubeAir").set(a[0], a[1], a[2], a[3]);
        s.safeGetUniform("TubeHaze").set(haze[0], haze[1], haze[2], 0f);
        s.safeGetUniform("TubeNear").set(near[0], near[1], near[2], near[3]);
        s.safeGetUniform("TubeMost").set((float) (Detonated.FAR * NukeLight.ceiling(Double.MAX_VALUE)));
        s.safeGetUniform("TubeFog").set(thick[0], thick[1], thick[2], 0f);
    }

    /** {@code MatterPicture.near}, which is the engine's own: light of the air before the matter; w: how much it is night. */
    static float[] near(float[] sun, float[] sky, float[] air, float[] haze) {
        float[] h = {.874f, 1, 1.244f}, clean = {.655f, 1, 1.98f}, y = {.2126f, .7152f, .0722f}, c = new float[4];
        float sum = 0, far = 0, light = 0;
        for (int i = 0; i < 3; i++) {
            c[i] = (sun[i] / 1.6f + sky[i]) * (air[0] * h[i] + air[1] * clean[i] + air[2]);
            sum += c[i] * y[i];
            far += haze[i] * y[i];
            light += (sun[i] + sky[i]) * y[i];
        }
        float n = Math.clamp((light - .1f) / (DUSK - .1f), 0, 1);
        c[3] = 1 - n * n * (3 - 2 * n);
        for (int i = 0; i < 3; i++) {
            c[i] *= far / Math.max(sum, 1e-9f);
            if (light < DUSK) c[i] += (haze[i] - c[i]) * c[3];
        }
        return c;
    }
}
