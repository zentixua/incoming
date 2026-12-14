package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.fx.grid.GridGpu;
import ua.zentix.incoming.client.fx.grid.GridProbe;
import ua.zentix.incoming.client.fx.probe.ProbeMath;

/**
 * Probe P1's renderer, only with {@link GridProbe#ON}: steps the strikes' grids to the frame ({@link GridProbe#advance}),
 * then one half-resolution march through their bricks ({@code shaders/grid/march.fsh}) with the matter probe's light and
 * air, its temporal resolve and composite over the frame. Raw GL programs; render thread only. Once a second it logs the
 * march's GPU time with the grid's stats line.
 */
public final class GridPass {
    private GridPass() {}

    /** Grids drawn at most (the nearest). */
    static final int MAX_GRIDS = 32;
    /** Floats per grid in the march's table ({@code march.fsh} {@code Grid}). */
    private static final int GRID_FLOATS = 24;
    /** The detail noise's period divides this: the eye's position modulo it keeps the noise's world anchor in float range. */
    private static final double NOISE_WRAP = 4096;
    private static boolean failed, ready;
    private static int march, resolve, composite, vao, quad, gridBuf, mapBuf, noise;
    private static int marchFbo, resolveFbo, marchColor, marchStats, w2, h2;
    private static final int[] history = new int[2];
    private static int historyAt;
    private static boolean historyValid;
    private static final Matrix4f PREV = new Matrix4f();
    private static Vec3 prevEye = Vec3.ZERO, drawEye = Vec3.ZERO;
    private static long frames;
    private static final ProbePass.Timer MARCH = new ProbePass.Timer();
    private static long lastSecond;

    static boolean wants() {
        return GridProbe.ON && !failed && GridProbe.any();
    }

    static void draw(ClientLevel level, int scene, Matrix4f viewProjection, Vec3 eye, float partial) {
        if (!GridProbe.ON || failed || scene < 0) {
            GridProbe.drawing(false);
            return;
        }
        int prevFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        try {
            GridProbe.advance(level);
            if (GridGpu.failed() || !ready && !init()) {
                GridProbe.drawing(false);
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            ensureTargets(Math.max(1, mc.getMainRenderTarget().width / 2), Math.max(1, mc.getMainRenderTarget().height / 2));
            drawEye = eye;
            int count = upload(eye);
            GridProbe.drawing(true);
            if (count == 0) {
                historyValid = false;
                PREV.set(viewProjection);
                prevEye = eye;
                return;
            }
            ProbePass.light(level, eye, partial);
            GlStateManager._disableDepthTest();
            GlStateManager._depthMask(false);
            GlStateManager._disableCull();
            GlStateManager._glBindVertexArray(vao);
            Matrix4f inv = new Matrix4f(viewProjection).invert();
            int t = MARCH.begin();
            marchPass(scene, inv, count);
            MARCH.end(t);
            resolvePass(inv, eye);
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFbo);
            GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            GlStateManager._glUseProgram(composite);
            bind2D(0, history[historyAt], "Resolved", composite);
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
            GlStateManager._colorMask(true, true, true, false);
            drawQuad();
            GlStateManager._colorMask(true, true, true, true);
            GlStateManager._disableBlend();
            PREV.set(viewProjection);
            prevEye = eye;
            historyValid = true;
            frames++;
            second(count);
        } finally {
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevFbo);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
            GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            GlStateManager._glBindVertexArray(0);
            BufferUploader.invalidate();
            GlStateManager._glUseProgram(0);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._enableDepthTest();
            GlStateManager._colorMask(true, true, true, true);
        }
    }

    private static final float[] DUST = new float[3];

    /** Grid table and brick maps of the nearest grids, eye-relative; returns the count. */
    private static int upload(Vec3 eye) {
        record G(long id, double d, int parity, double cell, int[] min, int[] size, int[] map, float[] dust, int bricks, double[] detail, double shown) {}
        List<G> list = new ArrayList<>();
        for (var l : GridProbe.live()) {
            double shown = 1 - GridProbe.handoff(l.id());
            if (l.bricks().isEmpty() || shown <= 0) continue;
            int[] mn = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, mx = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
            for (long k : l.bricks().keySet()) {
                int[] b = GridProbe.brickOf(k);
                for (int a = 0; a < 3; a++) {
                    mn[a] = Math.min(mn[a], b[a]);
                    mx[a] = Math.max(mx[a], b[a]);
                }
            }
            int[] size = {mx[0] - mn[0] + 1, mx[1] - mn[1] + 1, mx[2] - mn[2] + 1};
            int[] map = new int[size[0] * size[1] * size[2]];
            for (var e : l.bricks().entrySet()) {
                int[] b = GridProbe.brickOf(e.getKey());
                map[b[0] - mn[0] + size[0] * (b[1] - mn[1] + size[1] * (b[2] - mn[2]))] = e.getValue() + 1;
            }
            double span = 16 * l.cell();
            double cx = (mn[0] + 0.5 * size[0]) * span - eye.x, cy = (mn[1] + 0.5 * size[1]) * span - eye.y, cz = (mn[2] + 0.5 * size[2]) * span - eye.z;
            float[] dust = {l.look().dustR(), l.look().dustG(), l.look().dustB()};
            list.add(new G(l.id(), Math.sqrt(cx * cx + cy * cy + cz * cz), l.parity(), l.cell(), mn, size, map, dust, l.bricks().size(), l.detail(), shown));
        }
        list.sort((a, b) -> Double.compare(a.d, b.d));
        int n = Math.min(MAX_GRIDS, list.size());
        List<Long> taken = new ArrayList<>(n);
        for (int i = 0; i < n; i++) taken.add(list.get(i).id);
        GridProbe.marched(taken);
        if (n == 0) return 0;
        FloatBuffer gb = MemoryUtil.memAllocFloat(n * GRID_FLOATS);
        int total = 0;
        for (int i = 0; i < n; i++) total += list.get(i).map.length;
        IntBuffer mb = MemoryUtil.memAllocInt(Math.max(1, total));
        int off = 0;
        double dw = 0;
        DUST[0] = DUST[1] = DUST[2] = 0;
        for (int i = 0; i < n; i++) {
            G g = list.get(i);
            double span = 16 * g.cell;
            gb.put((float) (g.min[0] * span - eye.x)).put((float) (g.min[1] * span - eye.y)).put((float) (g.min[2] * span - eye.z)).put((float) g.cell);
            gb.put(Float.intBitsToFloat(g.size[0])).put(Float.intBitsToFloat(g.size[1])).put(Float.intBitsToFloat(g.size[2])).put(Float.intBitsToFloat(off));
            gb.put(Float.intBitsToFloat(g.parity)).put(0f).put(0f).put(0f);
            double[] t = g.detail;
            gb.put((float) (t[0] - eye.x)).put((float) (t[1] - eye.y)).put((float) (t[2] - eye.z)).put((float) t[3]);
            gb.put((float) t[4]).put((float) t[5]).put((float) t[6]).put((float) t[7]);
            gb.put((float) t[8]).put((float) t[9]).put((float) t[10]).put((float) g.shown);
            mb.put(g.map);
            off += g.map.length;
            for (int c = 0; c < 3; c++) DUST[c] += g.dust[c] * g.bricks;
            dw += g.bricks;
        }
        for (int c = 0; c < 3; c++) DUST[c] /= (float) Math.max(dw, 1);
        gb.flip();
        mb.flip();
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, gridBuf);
        GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, gb, GL15.GL_STREAM_DRAW);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, mapBuf);
        GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, mb, GL15.GL_STREAM_DRAW);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
        MemoryUtil.memFree(gb);
        MemoryUtil.memFree(mb);
        return n;
    }

    private static void marchPass(int scene, Matrix4f inv, int count) {
        GlStateManager._glUseProgram(march);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, marchFbo);
        GlStateManager._viewport(0, 0, w2, h2);
        GlStateManager._disableBlend();
        bind2D(0, scene, "Depth", march);
        bind3D(10, GridGpu.POOL[0], "Pool0", march);
        bind3D(11, GridGpu.POOL[1], "Pool1", march);
        bind3D(12, noise, "Noise", march);
        Vec3 e = drawEye;
        GL20.glUniform3f(loc(march, "EyeWrap"), (float) Math.floorMod((long) Math.floor(e.x), (long) NOISE_WRAP) + (float) (e.x - Math.floor(e.x)),
                (float) Math.floorMod((long) Math.floor(e.y), (long) NOISE_WRAP) + (float) (e.y - Math.floor(e.y)),
                (float) Math.floorMod((long) Math.floor(e.z), (long) NOISE_WRAP) + (float) (e.z - Math.floor(e.z)));
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 10, gridBuf);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 11, mapBuf);
        GL20.glUniform1i(loc(march, "GridCount"), count);
        setMat(march, "InvViewProj", inv);
        Vector3f fwd = Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector();
        GL20.glUniform3f(loc(march, "Forward"), fwd.x(), fwd.y(), fwd.z());
        float[] l = ProbePass.LIGHT, a = ProbePass.AIR;
        Vector3f sun = ProbePass.sunDir();
        GL20.glUniform4f(loc(march, "SunDir"), sun.x(), sun.y(), sun.z(), l[2]);
        GL20.glUniform3f(loc(march, "SunLight"), l[3], l[4], l[5]);
        GL20.glUniform3f(loc(march, "SkyLight"), l[6], l[7], l[8]);
        GL20.glUniform3f(loc(march, "DustAlbedo"), DUST[0], DUST[1], DUST[2]);
        GL20.glUniform1f(loc(march, "Frame"), (float) (frames % 1024));
        GL20.glUniform4f(loc(march, "Air"), a[0], a[1], a[2], a[3]);
        GL20.glUniform3f(loc(march, "AirSky"), a[4], a[5], a[6]);
        GL20.glUniform4f(loc(march, "AirFog"), a[7], a[8], a[9], a[10]);
        GL20.glUniform1f(loc(march, "Shown"), 1);
        drawQuad();
        unbind3D(10, 11, 12);
    }

    private static void resolvePass(Matrix4f inv, Vec3 eye) {
        int src = history[historyAt], dst = history[1 - historyAt];
        GlStateManager._glUseProgram(resolve);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, resolveFbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, dst, 0);
        GlStateManager._viewport(0, 0, w2, h2);
        bind2D(0, marchColor, "Current", resolve);
        bind2D(1, marchStats, "Stats", resolve);
        bind2D(2, src, "History", resolve);
        setMat(resolve, "InvViewProj", inv);
        Matrix4f prev = new Matrix4f(PREV).translate((float) (eye.x - prevEye.x), (float) (eye.y - prevEye.y), (float) (eye.z - prevEye.z));
        setMat(resolve, "PrevViewProj", prev);
        GL20.glUniform1f(loc(resolve, "HistoryValid"), historyValid ? 1 : 0);
        GL20.glUniform1f(loc(resolve, "Blend"), ProbePass.BLEND);
        drawQuad();
        historyAt = 1 - historyAt;
    }

    private static void second(int count) {
        long now = System.nanoTime();
        if (now - lastSecond < 1_000_000_000L) return;
        lastSecond = now;
        MARCH.second();
        Incoming.LOG.info(String.format(Locale.ROOT, "[smoke-grid] drawn %d march %.2f ms (GPU, llvmpipe: CPU) %dx%d", count, MARCH.mean, w2, h2));
    }

    private static boolean init() {
        try {
            String common = ProbePass.text("common.glsl");
            march = program(ProbePass.text("quad.vsh"), gridText("march.fsh").replace("#include common", common), "march.fsh");
            resolve = program(ProbePass.text("quad.vsh"), ProbePass.text("resolve.fsh"), "resolve.fsh");
            composite = program(ProbePass.text("quad.vsh"), ProbePass.text("composite.fsh"), "composite.fsh");
            // the frame may leave unpack offsets set (texture uploads set row length and skips): the noise reads from zero
            for (int u : new int[] {GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS, GL11.GL_UNPACK_SKIP_PIXELS, GL12.GL_UNPACK_IMAGE_HEIGHT,
                    GL12.GL_UNPACK_SKIP_IMAGES})
                GlStateManager._pixelStore(u, 0);
            GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
            noise = ProbePass.noiseTexture(ProbeMath.noise());
            int err = GL11.glGetError();
            if (err != 0) Incoming.LOG.warn("[smoke-grid] noise upload: GL error {}", err);
            vao = GL30.glGenVertexArrays();
            GlStateManager._glBindVertexArray(vao);
            quad = GL15.glGenBuffers();
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, quad);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, new float[] {0, 0, 1, 0, 0, 1, 1, 1}, GL15.GL_STATIC_DRAW);
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 8, 0);
            GlStateManager._glBindVertexArray(0);
            BufferUploader.invalidate();
            gridBuf = GL15.glGenBuffers();
            mapBuf = GL15.glGenBuffers();
            marchFbo = GL30.glGenFramebuffers();
            resolveFbo = GL30.glGenFramebuffers();
            ready = true;
            Incoming.LOG.info("[smoke-grid] renderer ready");
            return true;
        } catch (RuntimeException | IOException e) {
            failed = true;
            Incoming.LOG.error("[smoke-grid] renderer failed, grid drawing off", e);
            return false;
        }
    }

    private static String gridText(String name) throws IOException {
        try (var in = GridPass.class.getResourceAsStream("/assets/incoming/shaders/grid/" + name)) {
            if (in == null) throw new IOException("missing grid shader " + name);
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    private static int program(String vsh, String fsh, String name) {
        int v = ProbePass.shader(GL20.GL_VERTEX_SHADER, vsh, "quad.vsh");
        int f = ProbePass.shader(GL20.GL_FRAGMENT_SHADER, fsh, name);
        int p = GL20.glCreateProgram();
        GL20.glAttachShader(p, v);
        GL20.glAttachShader(p, f);
        GL20.glBindAttribLocation(p, 0, "Corner");
        GL30.glBindFragDataLocation(p, 0, "fragColor");
        GL30.glBindFragDataLocation(p, 1, "fragStats");
        GL20.glLinkProgram(p);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException("link " + name + ": " + GL20.glGetProgramInfoLog(p));
        GL20.glDeleteShader(v);
        GL20.glDeleteShader(f);
        return p;
    }

    private static void ensureTargets(int w, int h) {
        if (w == w2 && h == h2) return;
        for (int t : new int[] {marchColor, marchStats, history[0], history[1]}) if (t > 0) GlStateManager._deleteTexture(t);
        w2 = w;
        h2 = h;
        marchColor = ProbePass.texture2D(w, h, GL30.GL_RGBA16F, GL11.GL_LINEAR);
        marchStats = ProbePass.texture2D(w, h, GL30.GL_RGBA16F, GL11.GL_NEAREST);
        history[0] = ProbePass.texture2D(w, h, GL30.GL_RGBA16F, GL11.GL_LINEAR);
        history[1] = ProbePass.texture2D(w, h, GL30.GL_RGBA16F, GL11.GL_LINEAR);
        int prev = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, marchFbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, marchColor, 0);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT1, GL11.GL_TEXTURE_2D, marchStats, 0);
        GL20.glDrawBuffers(new int[] {GL30.GL_COLOR_ATTACHMENT0, GL30.GL_COLOR_ATTACHMENT1});
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, prev);
        historyValid = false;
    }

    private static int loc(int program, String name) {
        return GL20.glGetUniformLocation(program, name);
    }

    private static final FloatBuffer MAT = BufferUtils.createFloatBuffer(16);

    private static void setMat(int program, String name, Matrix4f m) {
        m.get(MAT);
        GL20.glUniformMatrix4fv(loc(program, name), false, MAT);
    }

    private static void bind2D(int unit, int tex, String name, int program) {
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
        GlStateManager._bindTexture(tex);
        GL20.glUniform1i(loc(program, name), unit);
    }

    private static void bind3D(int unit, int tex, String name, int program) {
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, tex);
        GL20.glUniform1i(loc(program, name), unit);
    }

    private static void unbind3D(int... units) {
        for (int u : units) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + u);
            GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        }
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    private static void drawQuad() {
        GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
    }
}
