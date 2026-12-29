package ua.zentix.incoming.client.aim;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.base.api.DustTop;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.map.TerrainTiles;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.FloatBuffer;

/**
 * Where the rounds of a salvo may land: a round mark laid on the land by the frame's distance picture ({@code SceneDepth}), a light tint with one
 * edge of the same width on the screen at any distance. A pass of the effects layer: it has the far land of Voxy and Distant Horizons as the near
 * one, comes after a shader pack, and lies under the smoke. Crowns, poles and wires do not bear it, the ground behind them does ({@link SpreadGround}).
 */
public final class SpreadZone {
    /** Red, green, blue and strength at the edge. */
    private static final float[] TINT = {0xE2 / 255f, 0x32 / 255f, 0x20 / 255f, 0.36f}, EDGE = {1, 0x5A / 255f, 0x48 / 255f, 1};
    /** Reading the ground takes no longer a frame, ns. */
    private static final long NANOS = 1_000_000;

    @Nullable
    private static ShaderInstance shader;
    private static final SpreadGround GROUND = new SpreadGround();
    private static WeakReference<ClientLevel> world = new WeakReference<>(null);
    private static int fine = -1, coarse = -1;
    private static final Matrix4f INVERSE = new Matrix4f();

    private SpreadZone() {}

    public static void registerShaders(RegisterShadersEvent e) {
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("spread_zone"), DefaultVertexFormat.POSITION), s -> shader = s);
        } catch (IOException ex) {
            shader = null;
            Incoming.LOG.error("Aim zone shader failed to load: the sight does not mark where a salvo may land", ex);
        }
    }

    /** The sight is down: the ground is read anew next time. */
    static void close() {
        GROUND.clear();
        world.clear();
        if (fine >= 0) RenderSystem.deleteTexture(fine);
        if (coarse >= 0) RenderSystem.deleteTexture(coarse);
        fine = coarse = -1;
    }

    /** This frame has a zone: the player's own view with the sight up and a salvo that spreads. */
    public static boolean wanted() {
        return shader != null && Designator.zone() != null;
    }

    /** @param scene the frame's distance picture; after it nothing of the state is as it was but the matrices */
    public static void draw(RenderLevelStageEvent e, int scene) {
        ShaderInstance s = shader;
        Designator.Zone zone = Designator.zone();
        ClientLevel level = Minecraft.getInstance().level;
        if (s == null || zone == null || level == null || scene < 0) return;
        ground(level, zone);
        Vec3 cam = e.getCamera().getPosition();
        // most of a unit of the interface wide whatever the zoom, two pixels at least
        double unit = Minecraft.getInstance().getWindow().getGuiScale();
        RenderSystem.setShader(() -> s);
        RenderSystem.setShaderTexture(0, scene);
        RenderSystem.setShaderTexture(1, fine);
        RenderSystem.setShaderTexture(2, coarse);
        s.safeGetUniform("InvProj").set(INVERSE.set(e.getProjectionMatrix()).invert());
        s.safeGetUniform("InvView").set(INVERSE.set(e.getModelViewMatrix()).invert());
        s.safeGetUniform("Zone").set((float) (zone.centre().x - cam.x), (float) (zone.centre().z - cam.z), (float) zone.radius(), (float) Math.max(1, 0.4 * unit));
        s.safeGetUniform("Ground").set((float) (GROUND.fromX() * 16 - cam.x), (float) cam.y, (float) (GROUND.fromZ() * 16 - cam.z), (float) GROUND.side());
        s.safeGetUniform("Tint").set(TINT);
        s.safeGetUniform("Edge").set(EDGE);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0);
        b.addVertex(1, -1, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(-1, 1, 0);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableDepthTest();
    }

    /** What is firm round the place, on the card. Chunks the client has, else what the far land's own mod told; nothing is loaded for it. */
    private static void ground(ClientLevel level, Designator.Zone zone) {
        if (world.get() != level) {
            GROUND.clear();
            world = new WeakReference<>(level);
        }
        if (!GROUND.read(zone.centre().x, zone.centre().z, zone.radius(), level.getGameTime(), NANOS, (x, z, out) -> tops(level, x, z, out)) && fine >= 0) return;
        int side = GROUND.side(), wide = side / SpreadGround.COARSE;
        FloatBuffer a = MemoryUtil.memAllocFloat(side * side), b = MemoryUtil.memAllocFloat(wide * wide);
        try {
            GROUND.lay(a, b);
            fine = upload(fine, side, a);
            coarse = upload(coarse, wide, b);
        } finally {
            MemoryUtil.memFree(a);
            MemoryUtil.memFree(b);
        }
    }

    private static void tops(ClientLevel level, int cx, int cz, short[] out) {
        LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, false);
        for (int i = 0; i < 256; i++) {
            int x = cx * 16 + (i & 15), z = cz * 16 + (i >> 4);
            double top = chunk == null ? TerrainTiles.dustGround(x, z) : DustTop.top(chunk, x, z) + 1;
            out[i] = (short) (Double.isNaN(top) ? SpreadGround.UNKNOWN : Math.round(top));
        }
    }

    private static int upload(int texture, int side, FloatBuffer from) {
        if (texture < 0) texture = GlStateManager._genTexture();
        GlStateManager._bindTexture(texture);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_NEAREST);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_NEAREST);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R32F, side, side, 0, GL11.GL_RED, GL11.GL_FLOAT, from);
        return texture;
    }
}
