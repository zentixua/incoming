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
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.base.api.DustTop;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.map.TerrainTiles;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.FloatBuffer;
import java.util.function.LongSupplier;

/**
 * Where the rounds of a salvo may land: a round mark laid on the land by the frame's distance picture ({@code SceneDepth}), a light tint with one
 * edge of the same width on the screen at any distance. A pass of the effects layer: it has the far land of Voxy and Distant Horizons as the near
 * one, comes after a shader pack, and lies under the smoke. Crowns, poles and wires do not bear it, the ground behind them does ({@link SpreadGround}).
 */
public final class SpreadZone {
    /** Red, green, blue and strength at the edge. */
    private static final float[] TINT = {0xE2 / 255f, 0x32 / 255f, 0x20 / 255f, 0.36f}, EDGE = {1, 0x5A / 255f, 0x48 / 255f, 1};
    /** Reading the ground takes no longer a frame, ns; before the zone is first seen it may take more. */
    private static final long NANOS = 1_000_000, FIRST = 2_000_000;
    /** The zone comes up in this time once all its ground is read, ns, and is not drawn on ground that is not: over a half-read wood it would lie on the crowns first and jump off them. */
    private static final long FADE = 150_000_000;
    /** The map goes to the card no oftener, ns. */
    private static final long APART = 50_000_000;

    @Nullable
    private static ShaderInstance shader;
    private static final SpreadGround GROUND = new SpreadGround();
    private static WeakReference<ClientLevel> world = new WeakReference<>(null);
    private static int fine = -1, coarse = -1, unpack;
    /** The map on the card: its corner and side, blocks; when it was laid, and whether the ground is another since. */
    private static int fromX, fromZ, side;
    private static long laid;
    /** Time by which {@link #APART} is kept; a film sets its own (development, {@code SightPart}). */
    static LongSupplier clock = System::nanoTime;
    /** Spent since the start, for whoever measures: reading, laying, ns, and how often it was laid. Render thread. */
    static final long[] SPENT = new long[3];
    private static boolean due;
    /** Since when the ground under the zone is known; 0: it is not, and the zone is not drawn. */
    private static long whole;
    private static final Matrix4f INVERSE = new Matrix4f();

    private SpreadZone() {}

    public static void registerShaders(RegisterShadersEvent e) {
        try {
            e.registerShader(new ua.zentix.scene.view.OwnShader(e.getResourceProvider(), Incoming.id("spread_zone"), DefaultVertexFormat.POSITION, ua.zentix.incoming.client.fx.layer.LayerUnits.ALL), s -> shader = s);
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
        due = false;
        whole = 0;
    }

    /** @param scene the frame's distance picture; after it nothing of the state is as it was but the matrices */
    static void draw(RenderLevelStageEvent e, int scene) {
        Designator.Zone zone = Designator.zone();
        ClientLevel level = Minecraft.getInstance().level;
        if (shader == null || zone == null || level == null) return;
        ground(level, zone);
        if (whole == 0) return;
        Vec3 cam = e.getCamera().getPosition();
        float clouds = level.effects().getCloudHeight();
        shader.safeGetUniform("Ground").set((float) (fromX - cam.x), (float) cam.y, (float) (fromZ - cam.z), (float) side);
        float shown = Math.clamp((clock.getAsLong() - whole) / (float) FADE, 0, 1);
        shader.safeGetUniform("Shown").set(shown * shown * (3 - 2 * shown));
        shader.safeGetUniform("Clouds").set(Float.isNaN(clouds) ? 1e6f : clouds - 2);
        // most of a unit of the interface wide whatever the zoom, two pixels at least
        pass(e, scene, (float) (zone.centre().x - cam.x), (float) (zone.centre().z - cam.z), (float) zone.radius(),
                (float) Math.max(1, 0.4 * Minecraft.getInstance().getWindow().getGuiScale()));
    }

    /** The first draw links the program: done with a zone that is nowhere, before the sight is first raised. */
    static void rehearse(RenderLevelStageEvent e, int scene) {
        if (shader == null) return;
        shader.safeGetUniform("Ground").set(0f, 0f, 0f, 0f);
        pass(e, scene, 1e7f, 1e7f, 0, 1);
    }

    private static void pass(RenderLevelStageEvent e, int scene, float x, float z, float radius, float half) {
        ShaderInstance s = shader;
        RenderSystem.setShader(() -> s);
        RenderSystem.setShaderTexture(0, scene);
        RenderSystem.setShaderTexture(1, fine >= 0 ? fine : scene);
        RenderSystem.setShaderTexture(2, coarse >= 0 ? coarse : scene);
        s.safeGetUniform("InvProj").set(INVERSE.set(e.getProjectionMatrix()).invert());
        s.safeGetUniform("InvView").set(INVERSE.set(e.getModelViewMatrix()).invert());
        s.safeGetUniform("Zone").set(x, z, radius, half);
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
            whole = 0;
            world = new WeakReference<>(level);
        }
        long start = System.nanoTime();
        due |= GROUND.read(zone.centre().x, zone.centre().z, zone.radius(), Minecraft.getInstance().gui.getGuiTicks(), whole == 0 ? FIRST : NANOS, (x, z, out) -> tops(level, x, z, out));
        long read = System.nanoTime(), now = clock.getAsLong();
        SPENT[0] += read - start;
        // once up it stays while the ground under the circle itself is known: what is read ahead round it may lag
        if (!GROUND.known(zone.centre().x, zone.centre().z, zone.radius())) {
            whole = 0;
            return;
        }
        if (whole == 0) {
            // crowns before the circle are seen through to it: their ground too, but not what lies behind or beside it
            Vec3 at = zone.centre(), eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            double way = Math.max(1, Math.hypot(eye.x - at.x, eye.z - at.z)), by = Math.min(way, TerrainTiles.SIGHT_ROUND) / way;
            if (!GROUND.complete() || !GROUND.known(at.x + (eye.x - at.x) * by, at.z + (eye.z - at.z) * by, zone.radius())) return;
            whole = now;
        }
        // the whole map at once is a few milliseconds at the widest: not each frame while it fills
        if (fine >= 0 && (!due || now - laid < (GROUND.complete() ? APART : 4 * APART))) return;
        due = false;
        laid = now;
        fromX = GROUND.fromX() * 16;
        fromZ = GROUND.fromZ() * 16;
        side = GROUND.side();
        int wide = side / SpreadGround.COARSE;
        FloatBuffer a = MemoryUtil.memAllocFloat(side * side), b = MemoryUtil.memAllocFloat(wide * wide);
        try {
            GROUND.lay(a, b);
            fine = upload(fine, side, a);
            coarse = upload(coarse, wide, b);
        } finally {
            MemoryUtil.memFree(a);
            MemoryUtil.memFree(b);
        }
        SPENT[1] += System.nanoTime() - read;
        SPENT[2]++;
    }

    private static boolean tops(ClientLevel level, int cx, int cz, short[] out) {
        LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, false);
        for (int i = 0; i < 256; i++) {
            int x = cx * 16 + (i & 15), z = cz * 16 + (i >> 4);
            double top = chunk == null ? TerrainTiles.sightGround(x, z) : DustTop.top(chunk, x, z) + 1;
            out[i] = (short) (Double.isNaN(top) ? SpreadGround.UNKNOWN : Math.round(top));
        }
        return chunk != null || TerrainTiles.sightRead(cx, cz);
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
        // through a buffer: from the program's memory a driver may hold the frame (HalfPass.upload)
        if (unpack == 0) unpack = GL15.glGenBuffers();
        GlStateManager._glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, unpack);
        GL15.glBufferData(GL21.GL_PIXEL_UNPACK_BUFFER, from, GL15.GL_STREAM_DRAW);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R32F, side, side, 0, GL11.GL_RED, GL11.GL_FLOAT, 0L);
        GlStateManager._glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
        return texture;
    }
}
