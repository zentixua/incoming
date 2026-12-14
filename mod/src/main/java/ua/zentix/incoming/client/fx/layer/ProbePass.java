package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.TickTime;
import ua.zentix.incoming.client.fx.BlastTime;
import ua.zentix.incoming.client.fx.probe.BrickNoise;
import ua.zentix.incoming.client.fx.probe.Bricks;
import ua.zentix.incoming.client.fx.probe.GasCells;
import ua.zentix.incoming.client.fx.probe.ProbeMath;
import ua.zentix.incoming.client.fx.probe.SweepGrid;
import ua.zentix.incoming.client.fx.probe.PuffLedger;
import ua.zentix.incoming.client.fx.probe.SmokeProbe;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.util.Wind;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * The smoke matter probe's renderer, P2 of {@code docs/design/smoke-options.md} (section 9), only with
 * {@link SmokeProbe#ON}: the puffs of the worker's latest brick build ({@link Bricks}) go to the GPU once per build; a
 * compute pass per level (finest first) fills the brick atlas with the exact cell averages and the restriction of finer
 * bricks ({@code splat.csh}); one half-resolution march draws every brick ({@code march.fsh}); temporal resolve and
 * composite over the frame. Nothing depends on the eye but residency (none here: every brick is resident). OpenGL 4.3.
 * Once a second it logs the stats line the probe harness parses. Render thread only.
 */
public final class ProbePass {
    private ProbePass() {}

    /**
     * Resolve: weight of the current frame (about 16 frames' history, as volumetric clouds' temporal reprojection). The march
     * draws each sample's place, noise octave and phase at random, so one frame is a stochastic estimate; at 0.15, about six
     * frames, the step shells around the eye stayed as rings across a dense stem lit by the sun.
     */
    static final float BLEND = 0.06f;
    /** Atlas width and height in bricks. */
    static final int AX = 32, AY = 32;
    /** Dust albedo w' without drawn dust: a mid soil (display 0.6). */
    private static final float DUST_W = ua.zentix.incoming.client.fx.smoke.SmokeGrid.dustAlbedo(0.6f);
    /** This frame's light (the young cloud's): sun x, y, daylight, sun rgb, sky rgb. */
    private static final float[] LIGHT = new float[9];
    /** This frame's air ({@code NukePall.air}): air (4), airlight sky (3), fog and render distance (4). */
    private static final float[] AIR = new float[11];

    private static boolean failed, ready;
    private static int splat, sweep, march, resolve, composite, reduce;
    private static int vao, quad;
    private static int atlas, atlasZ, noise, keepTex, roomTex, sunSweep, skySweep, driftTex;
    /** Light sweep grids (sweep.csh): cells across and along the light; the basis (columns u, v, w), low corner and extent. */
    static final int SWEEP_UV = 64, SWEEP_W = 96;
    /**
     * Drift grid (sweep.csh Mode 1): cells per axis over the build's box, cubic bricks' drift in the lower half of its layers and
     * flat bricks' in the upper. The march moves its reads by this field, smooth across bricks: by each brick's own drift, two
     * neighbours with different drifts opened a gap (or a double layer) of their difference times the build's age at their
     * shared face, and a rising stem drew a face edge-on as a straight bright line.
     */
    static final int DRIFT_N = 32;
    private static final float[] SUN_BASIS = new float[9], SUN_LO = new float[3], SUN_SIZE = new float[3];
    /** The sweeps' read offsets toward their light ({@link SweepGrid#bias}). */
    private static float sunBias, skyBias;
    private static final float[] SKY_BASIS = {1, 0, 0, 0, 0, 1, 0, 1, 0}, SKY_LO = new float[3], SKY_SIZE = new float[3];
    private static int puffBuf, scaleBuf, brickBuf, listBuf, keyBuf, slotBuf, metaBuf;
    private static int marchFbo, resolveFbo, reduceFbo;
    private static int marchColor, marchStats, reduceTex, pbo;
    private static final int[] history = new int[2];
    private static int historyAt, w2, h2;
    private static boolean historyValid, pboPending;
    private static long uploadBytes, frames, lastSecond;
    private static final Matrix4f PREV = new Matrix4f();
    private static Vec3 prevEye = Vec3.ZERO;
    private static final Timer SPLAT = new Timer(), MARCH = new Timer(), COMPOSITE = new Timer();
    /** The build on the GPU, and its tick; the snapshot this frame draws. */
    private static SmokeProbe.Built onGpu;
    private static SmokeProbe.Snapshot frameSnap;
    private static int splats;
    /** Counters from the last reduction: mean and max samples per ray (rays in the box), reads per sample. */
    private static float samplesMean = -1, samplesMax = -1, readsPerSample = -1;
    private static float dustScalarFrame = 1;
    private static final float[] DUST = new float[3];
    private static byte[] lastRooms;
    /** Development: shaders recompiled when their sources change ({@code -Dincoming.smokeProbe.dev=true}). */
    private static final boolean DEV = Boolean.getBoolean("incoming.smokeProbe.dev");
    private static long devCheck;
    private static int devHash;

    /** The probe is on and has matter (puffs, or a room still holding some). */
    static boolean wants() {
        if (!SmokeProbe.ON || failed) return false;
        SmokeProbe.Snapshot s = SmokeProbe.snapshot();
        return s.count() > 0 || hasRooms(s);
    }

    /** Draws the probe's matter over the frame; {@code scene} is the world-distance texture ({@link SceneDepth}). */
    static void draw(ClientLevel level, int scene, Matrix4f viewProjection, Vec3 eye, float partial) {
        if (!SmokeProbe.ON || failed || scene < 0) {
            SmokeProbe.drawing(false);
            return;
        }
        int prevFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        if (DEV && ready && System.nanoTime() - devCheck > 2_000_000_000L) {
            devCheck = System.nanoTime();
            try {
                int h = (text("march.fsh") + text("splat.csh") + text("sweep.csh") + text("common.glsl") + text("bricks.glsl")).hashCode();
                if (devHash != 0 && h != devHash) {
                    String common = text("common.glsl"), bricks = text("bricks.glsl");
                    splat = computeProgram("splat.csh", common, bricks);
                    sweep = computeProgram("sweep.csh", common, bricks);
                    march = program("quad.vsh", "march.fsh", common, bricks);
                    onGpu = null;
                    Incoming.LOG.info("[smoke-probe] shaders reloaded");
                }
                devHash = h;
            } catch (IOException | RuntimeException e) {
                Incoming.LOG.error("[smoke-probe] shader reload failed", e);
            }
        }
        if (!ready && !init()) {
            restoreTarget(prevFbo, prevRead, viewport);
            SmokeProbe.drawing(false);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        int w = mc.getMainRenderTarget().width, h = mc.getMainRenderTarget().height;
        ensureTargets(Math.max(1, w / 2), Math.max(1, h / 2));
        int ex = (int) Math.floor(eye.x), ey = (int) Math.floor(eye.y), ez = (int) Math.floor(eye.z);
        GasCells.update(level, ex, ey, ez);
        uploadBytes += GasCells.takeUpload();
        SmokeProbe.Snapshot snap = SmokeProbe.snapshot();
        frameSnap = snap;
        uploadRooms(snap);
        light(level, eye, partial);
        SmokeProbe.Built built = snap.built();
        // the march draws rooms only along bricks: with no bricks nothing is marched, and resolving the last march would hold
        // a stale picture on the screen
        boolean any = built.set().count() > 0;
        if (!any) {
            restoreTarget(prevFbo, prevRead, viewport);
            SmokeProbe.drawing(true);
            historyValid = false;
            pboPending = false;
            second(snap);
            PREV.set(viewProjection);
            prevEye = eye;
            return;
        }
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._disableCull();
        GlStateManager._glBindVertexArray(vao);
        if (built.set().count() == 0) onGpu = null;
        else if (built != onGpu) {
            int t = SPLAT.begin();
            upload(built, partial);
            splatPass(built.set());
            sweepPasses(built);
            SPLAT.end(t);
            onGpu = built;
        }
        Matrix4f inv = new Matrix4f(viewProjection).invert();
        int t = MARCH.begin();
        if (onGpu != null) marchPass(scene, inv, eye, level, partial);
        MARCH.end(t);
        t = COMPOSITE.begin();
        resolvePass(inv, viewProjection, eye);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFbo);
        GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        compositePass();
        COMPOSITE.end(t);
        reducePass();
        restoreTarget(prevFbo, prevRead, viewport);
        GlStateManager._glBindVertexArray(0);
        BufferUploader.invalidate();
        GlStateManager._glUseProgram(0);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._enableDepthTest();
        GlStateManager._colorMask(true, true, true, true);
        PREV.set(viewProjection);
        prevEye = eye;
        historyValid = true;
        frames++;
        SmokeProbe.drawing(true);
        second(snap);
    }

    private static void restoreTarget(int drawFbo, int readFbo, int[] viewport) {
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
        GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
    }

    private static boolean hasRooms(SmokeProbe.Snapshot s) {
        for (float v : s.roomExt()) if (v > 1e-6f) return true;
        return false;
    }

    /**
     * A puff's noise anchor: log2 of its noise cell over the finest brick cell. The cell is an eighth of its sigma (the smaller
     * one; a flat puff's as {@link Bricks#levelOf}), so the octaves' periods (32, 16, 4 and 1 cells) are 4, 2, 1/2 and 1/8
     * sigma: billows inside each puff at its own size, as the young cloud's (hero.glsl: tile 4 sigma), and a big old puff
     * breaks into billows at its rim instead of reading as a ball cut at one contour (periods of 2-16 sigma did).
     */
    static float scale(double sh, double sv) {
        boolean flat = sv * 2 <= sh;
        double c = (flat ? Math.min(sh, Bricks.FLAT * sv) : Math.min(sh, sv)) / NOISE_SIGMAS;
        return (float) (Math.log(Math.max(c, NOISE_CELL_MIN) / Bricks.CELL0) / Math.log(2));
    }

    /** Sigmas per noise cell ({@link #scale}). */
    static final double NOISE_SIGMAS = 8;
    /** Finest noise cell, m (its finest octave fades to its mean under the footprint beyond a few metres). */
    static final double NOISE_CELL_MIN = 1.0 / 32;

    /**
     * The build's puffs, bricks, lists and table to the GPU. A strike's drawn share is applied here (render-thread state):
     * strikes the probe does not know draw nothing, a cap's smoke melts under its glowing ball as the young cloud's.
     */
    private static void upload(SmokeProbe.Built b, float partial) {
        Bricks.Set s = b.set();
        long[] ids = b.ids();
        double[] share = new double[ids.length], cap = new double[ids.length], tag = new double[ids.length], kernel = new double[ids.length];
        boolean[] guided = new boolean[ids.length];
        float[][] albedo = new float[ids.length][];
        ClientLevel level = Minecraft.getInstance().level;
        double sky = level == null ? 1 : ua.zentix.incoming.client.far.FarView.skyLuminance(level, partial);
        for (int i = 0; i < ids.length; i++) {
            share[i] = SmokeProbe.known(ids[i]) ? 1 : 0;
            cap[i] = SmokeProbe.capSmoke(ids[i], sky, partial);
            albedo[i] = SmokeProbe.albedo(ids[i]);
            guided[i] = SmokeProbe.guided(ids[i]);
            // the young cloud's cap kernel: its torus share in the tag's whole part (hundredths), its billow phase in the
            // fraction; matter per unit kernel volume over the domes' mean keep
            double torus = SmokeProbe.torus(ids[i]);
            tag[i] = CAP_TAG + Math.round(torus * 100) + 0.999 * SmokeProbe.phase(ids[i]);
            kernel[i] = 1 / (capVolume(torus) * capKeep);
        }
        float[] p = b.puffs();
        int n = b.count();
        // a guided strike's stem clumps span its stem from foot to top: the heights of their ends
        double[] stemLo = new double[ids.length], stemHi = new double[ids.length];
        java.util.Arrays.fill(stemLo, Double.POSITIVE_INFINITY);
        java.util.Arrays.fill(stemHi, Double.NEGATIVE_INFINITY);
        for (int i = 0; i < n; i++) {
            int o = i * PuffLedger.STRIDE, seed = (int) p[o + PuffLedger.HEAVY];
            if (p[o + PuffLedger.KIND] != PuffLedger.CLOUD || seed >= ids.length) continue;
            double y = p[o + PuffLedger.Y], half = 0.5 * p[o + PuffLedger.SV];
            stemLo[seed] = Math.min(stemLo[seed], y - half);
            stemHi[seed] = Math.max(stemHi[seed], y + half);
        }
        FloatBuffer pf = MemoryUtil.memAllocFloat(Math.max(1, n * 8));
        FloatBuffer sf = MemoryUtil.memAllocFloat(Math.max(1, n));
        float[] alb = new float[n];
        double[] dustOf = new double[n];
        double[] dust = new double[4];
        for (int i = 0; i < n; i++) {
            int o = i * PuffLedger.STRIDE, seed = (int) p[o + PuffLedger.HEAVY];
            double h = seed < share.length ? share[seed] : 1;
            boolean isCap = p[o + PuffLedger.KIND] == PuffLedger.CAP && seed < cap.length;
            if (isCap) h *= cap[seed] * kernel[seed];
            if (p[o + PuffLedger.KIND] == PuffLedger.CLOUD && seed < guided.length && guided[seed])
                // presentation: the young cloud's stem fades over the top 15 % of its length under the cap (hero.glsl
                // heroStemAt) while it rises; the stem clumps draw by the same share of the stem
                h *= stemFade(p[o + PuffLedger.Y], stemLo[seed], stemHi[seed]);
            float[] a = seed < albedo.length ? albedo[seed] : null;
            double dustE = (p[o + PuffLedger.FINE] + p[o + PuffLedger.COARSE]) * h;
            alb[i] = a == null ? DUST_W : (a[0] + a[1] + a[2]) / 3;
            dustOf[i] = dustE;
            if (a != null) for (int c = 0; c < 3; c++) dust[c] += a[c] * dustE;
            dust[3] += dustE;
            pf.put((float) (p[o + PuffLedger.X] - s.ox())).put((float) (p[o + PuffLedger.Y] - s.oy())).put((float) (p[o + PuffLedger.Z] - s.oz()))
                    .put(p[o + PuffLedger.SH]);
            pf.put(p[o + PuffLedger.SV]).put((float) (p[o + PuffLedger.SOOT] * h)).put((float) dustE).put(isCap ? (float) tag[seed] : 0f);
            sf.put(scale(p[o + PuffLedger.SH], p[o + PuffLedger.SV]));
        }
        for (int c = 0; c < 3; c++) DUST[c] = dust[3] > 0 ? (float) (dust[c] / dust[3]) : DUST_W;
        dustScalarFrame = (DUST[0] + DUST[1] + DUST[2]) / 3;
        pf.flip();
        sf.flip();
        uploadBytes += ssbo(puffBuf, pf) + ssbo(scaleBuf, sf);
        MemoryUtil.memFree(pf);
        MemoryUtil.memFree(sf);
        IntBuffer bi = MemoryUtil.memAllocInt(s.count() * 8);
        int[] br = s.bricks();
        for (int k = 0; k < s.count(); k++) {
            bi.put(br[k * Bricks.BI]).put(br[k * Bricks.BI + 1]).put(br[k * Bricks.BI + 2]).put(br[k * Bricks.BI + 3]);
            bi.put(br[k * Bricks.BI + 4]).put(br[k * Bricks.BI + 5]).put(0).put(0);
        }
        bi.flip();
        uploadBytes += ssbo(brickBuf, bi);
        MemoryUtil.memFree(bi);
        IntBuffer li = MemoryUtil.memAllocInt(Math.max(1, s.listCount()));
        li.put(s.list(), 0, s.listCount());
        if (s.listCount() == 0) li.put(0);
        li.flip();
        uploadBytes += ssbo(listBuf, li);
        MemoryUtil.memFree(li);
        IntBuffer ki = MemoryUtil.memAllocInt(s.keys().length);
        ki.put(s.keys()).flip();
        uploadBytes += ssbo(keyBuf, ki);
        MemoryUtil.memFree(ki);
        IntBuffer si = MemoryUtil.memAllocInt(s.slots().length);
        si.put(s.slots()).flip();
        uploadBytes += ssbo(slotBuf, si);
        MemoryUtil.memFree(si);
        // per brick: drift and finest level, then its dust's albedo (scalar, dust-weighted over the puffs listed for it)
        FloatBuffer mf = MemoryUtil.memAllocFloat(s.count() * 8);
        float[] drift = s.drift();
        int[] list = s.list();
        for (int k = 0; k < s.count(); k++) {
            mf.put(drift, k * 4, 4);
            int start = br[k * Bricks.BI + 4], len = br[k * Bricks.BI + 5];
            double da = 0, dw = 0;
            for (int j = start; j < start + len; j++) {
                int q = list[j];
                da += dustOf[q] * alb[q];
                dw += dustOf[q];
            }
            mf.put(dw > 0 ? (float) (da / dw) : dustScalarFrame).put(0f).put(0f).put(0f);
        }
        mf.flip();
        uploadBytes += ssbo(metaBuf, mf);
        MemoryUtil.memFree(mf);
        ensureAtlas(s.count());
    }

    /** Added to a cap instance's billow phase (times 0.999) with its torus share in hundredths ({@code common.glsl} PROBE_CAP_TAG). */
    static final double CAP_TAG = 2;
    /** The dome noise's mean keep on the cap edge ({@link BrickNoise#capKeep} at the rolled-up torus). */
    private static float capKeep = 1;

    /** The unit cap's volume by torus share 0, 0.1 ... 1 ({@link ProbeMath#capVolume}): a holder the probe-on path loads. */
    private static final class CapVolumes {
        static final double[] TABLE = new double[11];

        static {
            for (int i = 0; i < TABLE.length; i++) TABLE[i] = ProbeMath.capVolume(i / 10.0);
        }
    }

    static double capVolume(double torus) {
        double[] t = CapVolumes.TABLE;
        double f = Math.clamp(torus, 0, 1) * 10;
        int i = Math.min((int) f, 9);
        return t[i] + (t[i + 1] - t[i]) * (f - i);
    }

    /** The young cloud's stem top fade at height {@code y} of a stem whose clumps span {@code lo} to {@code hi}. */
    static double stemFade(double y, double lo, double hi) {
        if (!(hi - lo > 1e-6)) return 1;
        double t = Math.clamp(((y - lo) / (hi - lo) - 0.85) / 0.15, 0, 1);
        return 1 - t * t * (3 - 2 * t);
    }

    private static long ssbo(int buf, FloatBuffer data) {
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, buf);
        GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, data, GL15.GL_STREAM_DRAW);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
        return data.remaining() * 4L;
    }

    private static long ssbo(int buf, IntBuffer data) {
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, buf);
        GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, data, GL15.GL_STREAM_DRAW);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
        return data.remaining() * 4L;
    }

    /** The atlas holds at least {@code bricks} bricks (grows by whole layers of AX x AY bricks; never shrinks). */
    private static void ensureAtlas(int bricks) {
        int z = Math.max(1, (bricks + AX * AY - 1) / (AX * AY));
        if (atlas != 0 && z <= atlasZ) return;
        if (atlas != 0) GL11.glDeleteTextures(atlas);
        atlasZ = Math.max(z, atlasZ + 2);
        atlas = GL11.glGenTextures();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, atlas);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        for (int p : new int[] {GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T, GL12.GL_TEXTURE_WRAP_R})
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, p, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        // earlier errors are not ours: only the allocation's own is checked
        for (int i = 0; i < 16 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) {
            // drained
        }
        GL42.glTexStorage3D(GL12.GL_TEXTURE_3D, 1, GL30.GL_RGBA16F, AX * Bricks.TEX, AY * Bricks.TEX, atlasZ * Bricks.TEX);
        if (GL11.glGetError() == GL11.GL_OUT_OF_MEMORY) {
            failed = true;
            Incoming.LOG.error("[smoke-probe] no video memory for a {} MB atlas, probe drawing off",
                    (long) AX * AY * atlasZ * Bricks.TEX * Bricks.TEX * Bricks.TEX * 8 / (1024 * 1024));
        }
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
    }

    /** One compute dispatch per level, finest first: finer bricks are complete before a coarser one restricts them. */
    private static void splatPass(Bricks.Set s) {
        GlStateManager._glUseProgram(splat);
        bindBuffers();
        GL42.glBindImageTexture(0, atlas, 0, true, 0, GL15.GL_READ_WRITE, GL30.GL_RGBA16F);
        bind3D(11, noise, "Noise", splat);
        GL20.glUniform1i(loc(splat, "Cap"), s.capacity());
        GL20.glUniform3i(loc(splat, "AtlasBricks"), AX, AY, atlasZ);
        int[] start = s.levelStart();
        for (int l = 0; l <= Bricks.TOP; l++) {
            int count = start[l + 1] - start[l];
            if (count == 0) continue;
            GL20.glUniform1i(loc(splat, "First"), start[l]);
            GL20.glUniform1i(loc(splat, "Count"), count);
            GL43.glDispatchCompute(Math.min(count, 256), (count + 255) / 256, 1);
            GL42.glMemoryBarrier(GL42.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT);
        }
        GL42.glMemoryBarrier(GL42.GL_TEXTURE_FETCH_BARRIER_BIT);
        GL42.glBindImageTexture(0, 0, 0, true, 0, GL15.GL_READ_WRITE, GL30.GL_RGBA16F);
        unbind3D(11);
        splats++;
    }

    /**
     * The light sweeps over this build's box (smoke-options section 2, deep opacity maps): one along the sun, one along the
     * vertical for the sky above and the lit ground below. Once a build: the bricks change only then (4 Hz), and the march
     * reads one value of each per sample.
     */
    private static void sweepPasses(SmokeProbe.Built built) {
        Bricks.Set s = built.set();
        double[] box = s.box();
        float sx = LIGHT[0], sy = Math.max(LIGHT[1], 0.05f);
        SweepGrid.basis(sx, sy, 0, SUN_BASIS);
        GlStateManager._glUseProgram(sweep);
        bindBuffers();
        bind3D(10, atlas, "Atlas", sweep);
        GL20.glUniform1i(loc(sweep, "Cap"), s.capacity());
        GL20.glUniform3i(loc(sweep, "AtlasBricks"), AX, AY, atlasZ);
        GL20.glUniform3f(loc(sweep, "AtlasTexels"), AX * Bricks.TEX, AY * Bricks.TEX, atlasZ * Bricks.TEX);
        GL20.glUniform1f(loc(sweep, "FlatTop"), (float) flatTop(built));
        GL20.glUniform3i(loc(sweep, "Cells"), SWEEP_UV, SWEEP_UV, SWEEP_W);
        sunBias = sweepOne(sunSweep, box, SUN_BASIS, SUN_LO, SUN_SIZE);
        skyBias = sweepOne(skySweep, box, SKY_BASIS, SKY_LO, SKY_SIZE);
        GL20.glUniform1i(loc(sweep, "Mode"), 1);
        GL20.glUniform3f(loc(sweep, "BoxLo"), (float) box[0], (float) box[1], (float) box[2]);
        GL20.glUniform3f(loc(sweep, "BoxHi"), (float) box[3], (float) box[4], (float) box[5]);
        GL42.glBindImageTexture(2, driftTex, 0, true, 0, GL15.GL_WRITE_ONLY, GL30.GL_RGBA16F);
        GL43.glDispatchCompute(DRIFT_N / 8, DRIFT_N / 8, 2 * DRIFT_N);
        GL20.glUniform1i(loc(sweep, "Mode"), 0);
        GL42.glMemoryBarrier(GL42.GL_TEXTURE_FETCH_BARRIER_BIT);
        GL42.glBindImageTexture(2, 0, 0, true, 0, GL15.GL_WRITE_ONLY, GL30.GL_RGBA16F);
        GL42.glBindImageTexture(1, 0, 0, true, 0, GL15.GL_READ_WRITE, GL30.GL_RG32F);
        unbind3D(10);
        unbindBuffers();
    }

    /** Sweeps one grid; returns its read offset toward the light ({@link SweepGrid#bias}). */
    private static float sweepOne(int tex, double[] box, float[] basis, float[] lo, float[] size) {
        SweepGrid.bounds(box, basis, lo, size);
        GL42.glBindImageTexture(1, tex, 0, true, 0, GL15.GL_READ_WRITE, GL30.GL_RG32F);
        GL20.glUniformMatrix3fv(loc(sweep, "Basis"), false, basis);
        GL20.glUniform3fv(loc(sweep, "Lo"), lo);
        GL20.glUniform3fv(loc(sweep, "Size"), size);
        GL20.glUniform1i(loc(sweep, "Level"), SweepGrid.level(size, SWEEP_UV, SWEEP_W));
        GL43.glDispatchCompute((SWEEP_UV + 7) / 8, (SWEEP_UV + 7) / 8, 1);
        return SweepGrid.bias(size, SWEEP_UV, SWEEP_W);
    }

    private static int sweepTexture() {
        int t = GL11.glGenTextures();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, t);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        for (int p : new int[] {GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T, GL12.GL_TEXTURE_WRAP_R})
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, p, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        GL42.glTexStorage3D(GL12.GL_TEXTURE_3D, 1, GL30.GL_RG32F, SWEEP_UV, SWEEP_UV, SWEEP_W);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        return t;
    }

    private static int driftTexture() {
        int t = GL11.glGenTextures();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, t);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        for (int p : new int[] {GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T, GL12.GL_TEXTURE_WRAP_R})
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, p, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        GL42.glTexStorage3D(GL12.GL_TEXTURE_3D, 1, GL30.GL_RGBA16F, DRIFT_N, DRIFT_N, 2 * DRIFT_N);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        return t;
    }

    private static void bindBuffers() {
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 0, puffBuf);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 1, brickBuf);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 2, listBuf);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 3, keyBuf);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 4, slotBuf);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 5, scaleBuf);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 6, metaBuf);
    }

    private static void unbindBuffers() {
        for (int i = 0; i <= 6; i++) GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, i, 0);
    }

    /** Footprint of one march pixel per metre of distance: the angle between two neighbouring pixel rays. */
    static double pixelAngle(Matrix4f inv, int h) {
        Vector4f a = inv.transform(new Vector4f(0, 0, 1, 1)), b = inv.transform(new Vector4f(0, 2f / h, 1, 1));
        Vector3f da = new Vector3f(a.x / a.w, a.y / a.w, a.z / a.w).normalize(), db = new Vector3f(b.x / b.w, b.y / b.w, b.z / b.w).normalize();
        return da.angle(db);
    }

    private static void marchPass(int scene, Matrix4f inv, Vec3 eye, ClientLevel level, float partial) {
        Bricks.Set s = onGpu.set();
        GlStateManager._glUseProgram(march);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, marchFbo);
        GlStateManager._viewport(0, 0, w2, h2);
        GlStateManager._disableBlend();
        bindBuffers();
        bind2D(0, scene, "Depth", march);
        bind3D(10, atlas, "Atlas", march);
        bind3D(11, noise, "Noise", march);
        bind3D(12, GasCells.texture() > 0 ? GasCells.texture() : Empty3D.texture(), "Occ", march);
        bind3D(13, roomTex, "RoomIds", march);
        bind3D(14, keepTex, "Keep", march);
        bind3D(8, sunSweep, "SunSweep", march);
        bind3D(9, skySweep, "SkySweep", march);
        bind3D(15, driftTex, "Drift", march);
        GL20.glUniformMatrix3fv(loc(march, "SunBasis"), false, SUN_BASIS);
        GL20.glUniform3fv(loc(march, "SunLo"), SUN_LO);
        GL20.glUniform3fv(loc(march, "SunSize"), SUN_SIZE);
        GL20.glUniform1f(loc(march, "SunBias"), sunBias);
        GL20.glUniform1f(loc(march, "SkyBias"), skyBias);
        GL20.glUniformMatrix3fv(loc(march, "SkyBasis"), false, SKY_BASIS);
        GL20.glUniform3fv(loc(march, "SkyLo"), SKY_LO);
        GL20.glUniform3fv(loc(march, "SkySize"), SKY_SIZE);
        setMat(march, "InvViewProj", inv);
        Vector3f fwd = Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector();
        GL20.glUniform3f(loc(march, "Forward"), fwd.x(), fwd.y(), fwd.z());
        GL20.glUniform3f(loc(march, "Eye"), (float) (eye.x - s.ox()), (float) (eye.y - s.oy()), (float) (eye.z - s.oz()));
        double[] box = s.box();
        GL20.glUniform3f(loc(march, "BoxLo"), (float) box[0], (float) box[1], (float) box[2]);
        GL20.glUniform3f(loc(march, "BoxHi"), (float) box[3], (float) box[4], (float) box[5]);
        GL20.glUniform3f(loc(march, "AtlasTexels"), AX * Bricks.TEX, AY * Bricks.TEX, atlasZ * Bricks.TEX);
        GL20.glUniform3i(loc(march, "AtlasBricks"), AX, AY, atlasZ);
        GL20.glUniform1i(loc(march, "Cap"), s.capacity());
        double now = TickTime.at(BlastTime.ticks(), partial);
        GL20.glUniform1f(loc(march, "Dt"), (float) Math.clamp((now - onGpu.tick()) / 20.0, 0, 1));
        GL20.glUniform1f(loc(march, "PixelAngle"), (float) pixelAngle(inv, h2));
        GL20.glUniform1f(loc(march, "FlatTop"), (float) flatTop(onGpu));
        long game = level.getGameTime();
        Wind wind = Wind.at(game);
        double sea = ua.zentix.incoming.util.Terrain.sea(level);
        GL20.glUniform4f(loc(march, "Wind"), (float) (wind.speed() * wind.x()), (float) (wind.speed() * wind.z()), (float) Stability.alpha(Stability.D),
                (float) (sea - s.oy()));
        GL20.glUniform3f(loc(march, "NoiseOrigin"), (float) floorMod(s.ox(), 65536), (float) floorMod(s.oy(), 65536), (float) floorMod(s.oz(), 65536));
        GL20.glUniform1f(loc(march, "NoiseTime"), (float) floorMod((game + partial) / 20.0, 3600));
        GL20.glUniform3f(loc(march, "OccEye"), (float) floorMod(eye.x, 128), (float) floorMod(eye.y, 128), (float) floorMod(eye.z, 128));
        GL20.glUniform3f(loc(march, "OccMin"), (float) (GasCells.minX() - eye.x), (float) (GasCells.minY() - eye.y), (float) (GasCells.minZ() - eye.z));
        GL20.glUniform3f(loc(march, "OccMax"), (float) (GasCells.minX() + GasCells.SIZE - eye.x), (float) (GasCells.minY() + GasCells.SIZE - eye.y),
                (float) (GasCells.minZ() + GasCells.SIZE - eye.z));
        SmokeProbe.Snapshot sn = frameSnap;
        GL20.glUniform3f(loc(march, "RoomOrigin"), (float) (sn.roomX() - eye.x), (float) (sn.roomY() - eye.y), (float) (sn.roomZ() - eye.z));
        GL20.glUniform3f(loc(march, "RoomSize"), sn.roomIds() != null ? SmokeProbe.ROOM_X : 0, SmokeProbe.ROOM_Y, SmokeProbe.ROOM_Z);
        GL20.glUniform1fv(loc(march, "RoomExt"), sn.roomExt());
        Vector3f sun = new Vector3f(LIGHT[0], LIGHT[1], 0).normalize();
        GL20.glUniform4f(loc(march, "SunDir"), sun.x(), sun.y(), sun.z(), LIGHT[2]);
        GL20.glUniform3f(loc(march, "SunLight"), LIGHT[3], LIGHT[4], LIGHT[5]);
        GL20.glUniform3f(loc(march, "SkyLight"), LIGHT[6], LIGHT[7], LIGHT[8]);
        GL20.glUniform3f(loc(march, "DustAlbedo"), DUST[0], DUST[1], DUST[2]);
        GL20.glUniform1f(loc(march, "Frame"), (float) (frames % 1024));
        GL20.glUniform4f(loc(march, "Air"), AIR[0], AIR[1], AIR[2], AIR[3]);
        GL20.glUniform3f(loc(march, "AirSky"), AIR[4], AIR[5], AIR[6]);
        GL20.glUniform4f(loc(march, "AirFog"), AIR[7], AIR[8], AIR[9], AIR[10]);
        GL20.glUniform1f(loc(march, "Shown"), 1);
        drawQuad();
        unbind3D(8, 9, 10, 11, 12, 13, 14, 15);
        unbindBuffers();
    }

    /** Top of the flat bricks (relative to the origin): the flat puffs' reach plus a cell. */
    private static double flatTop(SmokeProbe.Built b) {
        double top = -1e9;
        int[] lv = b.set().level();
        float[] p = b.puffs();
        for (int i = 0; i < b.count(); i++) {
            if ((lv[i] & 16) == 0) continue;
            int o = i * PuffLedger.STRIDE;
            top = Math.max(top, p[o + PuffLedger.Y] + Bricks.REACH * p[o + PuffLedger.SV] + Bricks.cell(lv[i] & 15));
        }
        return top - b.set().oy();
    }

    private static void resolvePass(Matrix4f inv, Matrix4f vp, Vec3 eye) {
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
        GL20.glUniform1f(loc(resolve, "Blend"), BLEND);
        drawQuad();
        historyAt = 1 - historyAt;
    }

    private static void compositePass() {
        GlStateManager._glUseProgram(composite);
        bind2D(0, history[historyAt], "Resolved", composite);
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
        GlStateManager._colorMask(true, true, true, false);
        drawQuad();
        GlStateManager._colorMask(true, true, true, true);
        GlStateManager._disableBlend();
    }

    private static long lastReduce;

    /** Once a second: the march's counters (samples per ray, reads per sample) read back a second late without waiting. */
    private static void reducePass() {
        long nowNs = System.nanoTime();
        if (nowNs - lastReduce < 1_000_000_000L) return;
        lastReduce = nowNs;
        if (pboPending) {
            GlStateManager._glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo);
            ByteBuffer b = GL15.glMapBuffer(GL21.GL_PIXEL_PACK_BUFFER, GL15.GL_READ_ONLY);
            if (b != null) {
                FloatBuffer v = b.order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();
                float sum = v.get(0), count = v.get(1), rd = v.get(2), max = v.get(3);
                samplesMean = count > 0 ? sum / count : -1;
                samplesMax = count > 0 ? max : -1;
                readsPerSample = sum > 0 ? rd / sum : -1;
                GL15.glUnmapBuffer(GL21.GL_PIXEL_PACK_BUFFER);
            }
            GlStateManager._glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
        }
        GlStateManager._glUseProgram(reduce);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, reduceFbo);
        GlStateManager._viewport(0, 0, 1, 1);
        bind2D(0, marchStats, "Stats", reduce);
        drawQuad();
        GlStateManager._glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo);
        GL11.glReadPixels(0, 0, 1, 1, GL11.GL_RGBA, GL11.GL_FLOAT, 0L);
        GlStateManager._glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
        pboPending = true;
    }

    private static void uploadRooms(SmokeProbe.Snapshot s) {
        byte[] ids = s.roomIds();
        if (ids == null || ids == lastRooms) return;
        lastRooms = ids;
        ByteBuffer b = MemoryUtil.memAlloc(ids.length);
        b.put(ids).flip();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, roomTex);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL30.GL_R8, SmokeProbe.ROOM_X, SmokeProbe.ROOM_Z, SmokeProbe.ROOM_Y, 0, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, b);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        MemoryUtil.memFree(b);
        uploadBytes += ids.length;
    }

    private static long framesAtSecond;

    /** Once a second: the stats line the probe harness parses (counters of smoke-options section 9). */
    private static void second(SmokeProbe.Snapshot snap) {
        long now = System.nanoTime();
        if (lastSecond == 0) lastSecond = now;
        if (now - lastSecond < 1_000_000_000L) return;
        double secs = (now - lastSecond) / 1e9;
        lastSecond = now;
        long fr = Math.max(1, frames - framesAtSecond);
        framesAtSecond = frames;
        for (Timer t : new Timer[] {SPLAT, MARCH, COMPOSITE}) t.second();
        double worker = SmokeProbe.takeWorkerMs(), build = SmokeProbe.takeBuildMs();
        long steps = SmokeProbe.takeSteps();
        double upload = uploadBytes / 1024.0 / fr;
        uploadBytes = 0;
        Bricks.Set s = snap.built().set();
        Incoming.LOG.info(String.format(Locale.ROOT,
                "[smoke-probe] t=%.1f puffs=%d bricks=%d cells=%d lists=%d bias=%d splats=%d samplesMean=%.1f samplesMax=%.0f readsPerSample=%.2f"
                        + " splatMs=%.3f marchMs=%.3f composeMs=%.3f workerMsPerS=%.1f buildMsPerS=%.1f uploadKB=%.1f vramMB=%.1f steps=%d fps=%.0f strikes=%d",
                BlastTime.ticks() / 20.0, snap.count(), s.count(), s.cells(), s.listCount(), s.bias(), splats, samplesMean, samplesMax, readsPerSample,
                SPLAT.mean, MARCH.mean, COMPOSITE.mean, worker / secs, build / secs, upload, vramMB(s), steps, fr / secs, SmokeProbe.strikes()));
        splats = 0;
    }

    static double vramMB(Bricks.Set s) {
        double atlasB = (double) AX * AY * atlasZ * Bricks.TEX * Bricks.TEX * Bricks.TEX * 8;
        double bufs = s.count() * (32.0 + 16) + s.listCount() * 4.0 + s.capacity() * 20.0 + (double) s.level().length * 36;
        double fixed = 128.0 * 128 * 128 * 3 + SmokeProbe.ROOM_X * SmokeProbe.ROOM_Y * SmokeProbe.ROOM_Z + (double) w2 * h2 * 8 * 4;
        return (atlasB + bufs + fixed) / (1024 * 1024);
    }

    // --- GL plumbing ---

    private static int loc(int program, String name) {
        return GL20.glGetUniformLocation(program, name);
    }

    private static final FloatBuffer MAT = BufferUtils.createFloatBuffer(16);

    private static void setMat(int program, String name, Matrix4f m) {
        MAT.clear();
        m.get(MAT);
        GL20.glUniformMatrix4fv(loc(program, name), false, MAT);
    }

    private static void bind2D(int unit, int tex, String name, int program) {
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
        GlStateManager._bindTexture(tex);
        GL20.glUniform1i(loc(program, name), unit);
    }

    private static void bind3D(int unit, int tex, String name, int program) {
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, tex);
        GL20.glUniform1i(loc(program, name), unit);
    }

    private static void unbind3D(int... units) {
        for (int u : units) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + u);
            GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        }
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
    }

    private static void drawQuad() {
        GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
    }

    private static double floorMod(double v, double m) {
        return v - Math.floor(v / m) * m;
    }

    /** The frame's sun and sky as the young cloud's volume takes them (NukePall.sun; the hero's sky on matter in the open). */
    private static void light(ClientLevel level, Vec3 eye, float partial) {
        float[] sun = new float[6];
        ua.zentix.incoming.client.nuclear.NukePall.sun(level, eye, partial, sun);
        System.arraycopy(sun, 0, LIGHT, 0, 6);
        ua.zentix.incoming.client.nuclear.NukePall.air(level, eye, partial, AIR);
        Vector3f sky = ua.zentix.incoming.client.far.FarView.sky(Minecraft.getInstance().gameRenderer.lightTexture(), level, partial, new Vector3f());
        float up = Math.max(sun[1], 0);
        for (int c = 0; c < 3; c++) {
            float lin = (float) Math.pow(Math.max(sky.get(c), 0), 2.2);
            LIGHT[6 + c] = Math.max(lin - sun[3 + c] * up, 0.1f * lin);
        }
    }

    private static boolean init() {
        try {
            if (!GL.getCapabilities().OpenGL43) throw new IllegalStateException("needs OpenGL 4.3 (compute, storage buffers)");
            String common = text("common.glsl"), bricks = text("bricks.glsl");
            splat = computeProgram("splat.csh", common, bricks);
            sweep = computeProgram("sweep.csh", common, bricks);
            march = program("quad.vsh", "march.fsh", common, bricks);
            resolve = program("quad.vsh", "resolve.fsh", common, bricks);
            composite = program("quad.vsh", "composite.fsh", common, bricks);
            reduce = program("quad.vsh", "reduce.fsh", common, bricks);
            vao = GL30.glGenVertexArrays();
            GlStateManager._glBindVertexArray(vao);
            quad = GL15.glGenBuffers();
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, quad);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, new float[] {0, 0, 1, 0, 0, 1, 1, 1}, GL15.GL_STATIC_DRAW);
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 8, 0);
            GlStateManager._glBindVertexArray(0);
            BufferUploader.invalidate();
            puffBuf = GL15.glGenBuffers();
            scaleBuf = GL15.glGenBuffers();
            brickBuf = GL15.glGenBuffers();
            listBuf = GL15.glGenBuffers();
            keyBuf = GL15.glGenBuffers();
            slotBuf = GL15.glGenBuffers();
            metaBuf = GL15.glGenBuffers();
            roomTex = texture3D(SmokeProbe.ROOM_X, SmokeProbe.ROOM_Z, SmokeProbe.ROOM_Y);
            byte[] nz = BrickNoise.volume();
            noise = noiseTexture(nz);
            keepTex = keepTexture(BrickNoise.factor(nz));
            sunSweep = sweepTexture();
            skySweep = sweepTexture();
            driftTex = driftTexture();
            capKeep = (float) BrickNoise.capKeep(nz, SmokeProbe.TORUS_ROLLED);
            marchFbo = GL30.glGenFramebuffers();
            resolveFbo = GL30.glGenFramebuffers();
            reduceFbo = GL30.glGenFramebuffers();
            reduceTex = texture2D(1, 1, GL30.GL_RGBA32F, GL11.GL_NEAREST);
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, reduceFbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, reduceTex, 0);
            pbo = GL15.glGenBuffers();
            GlStateManager._glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo);
            GL15.glBufferData(GL21.GL_PIXEL_PACK_BUFFER, 16, GL15.GL_STREAM_READ);
            GlStateManager._glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
            ready = true;
            Incoming.LOG.info("[smoke-probe] renderer ready (P2 world bricks): {} {}", GL11.glGetString(GL11.GL_RENDERER), GL11.glGetString(GL11.GL_VERSION));
            return true;
        } catch (RuntimeException | IOException e) {
            failed = true;
            Incoming.LOG.error("[smoke-probe] renderer failed, probe drawing off", e);
            return false;
        }
    }

    private static void ensureTargets(int w, int h) {
        if (w == w2 && h == h2) return;
        for (int t : new int[] {marchColor, marchStats, history[0], history[1]}) if (t > 0) GlStateManager._deleteTexture(t);
        w2 = w;
        h2 = h;
        marchColor = texture2D(w, h, GL30.GL_RGBA16F, GL11.GL_LINEAR);
        marchStats = texture2D(w, h, GL30.GL_RGBA32F, GL11.GL_NEAREST);
        history[0] = texture2D(w, h, GL30.GL_RGBA16F, GL11.GL_LINEAR);
        history[1] = texture2D(w, h, GL30.GL_RGBA16F, GL11.GL_LINEAR);
        int prev = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, marchFbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, marchColor, 0);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT1, GL11.GL_TEXTURE_2D, marchStats, 0);
        GL20.glDrawBuffers(new int[] {GL30.GL_COLOR_ATTACHMENT0, GL30.GL_COLOR_ATTACHMENT1});
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, prev);
        historyValid = false;
    }

    private static int texture2D(int w, int h, int internal, int filter) {
        int t = GlStateManager._genTexture();
        GlStateManager._bindTexture(t);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internal, w, h, 0, GL11.GL_RGBA, GL11.GL_FLOAT, (FloatBuffer) null);
        GlStateManager._bindTexture(0);
        return t;
    }

    /** R8 3D texture, zero, nearest. */
    private static int texture3D(int w, int h, int d) {
        int t = GL11.glGenTextures();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, t);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        for (int p : new int[] {GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T, GL12.GL_TEXTURE_WRAP_R})
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, p, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        ByteBuffer zero = MemoryUtil.memCalloc(w * h * d);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL30.GL_R8, w, h, d, 0, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, zero);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
        MemoryUtil.memFree(zero);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        return t;
    }

    /** The brick noise ({@link BrickNoise#volume}), RGBA8, tiling, trilinear. */
    private static int noiseTexture(byte[] v) {
        int n = BrickNoise.N;
        ByteBuffer b = MemoryUtil.memAlloc(v.length);
        b.put(v).flip();
        int t = GL11.glGenTextures();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, t);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        for (int p : new int[] {GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T, GL12.GL_TEXTURE_WRAP_R}) GL11.glTexParameteri(GL12.GL_TEXTURE_3D, p, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL11.GL_RGBA8, n, n, n, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, b);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        MemoryUtil.memFree(b);
        return t;
    }

    /** The erosion's factor table ({@link BrickNoise#factor}), R32F 3D: density along x, octave spread y, optical depth z. */
    private static int keepTexture(float[] k) {
        FloatBuffer b = MemoryUtil.memAllocFloat(k.length);
        b.put(k).flip();
        int t = GL11.glGenTextures();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, t);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        for (int p : new int[] {GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T, GL12.GL_TEXTURE_WRAP_R})
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, p, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL30.GL_R32F, BrickNoise.KEEP_V, BrickNoise.KEEP_S, BrickNoise.KEEP_T, 0, GL11.GL_RED,
                GL11.GL_FLOAT, b);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        MemoryUtil.memFree(b);
        return t;
    }

    private static String text(String name) throws IOException {
        try (InputStream in = ProbePass.class.getResourceAsStream("/assets/incoming/shaders/probe/" + name)) {
            if (in == null) throw new IOException("missing probe shader " + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String source(String file, String common, String bricks) throws IOException {
        return text(file).replace("#include common", common).replace("#include bricks", bricks);
    }

    private static int program(String vsh, String fsh, String common, String bricks) throws IOException {
        int v = shader(GL20.GL_VERTEX_SHADER, source(vsh, common, bricks), vsh);
        int f = shader(GL20.GL_FRAGMENT_SHADER, source(fsh, common, bricks), fsh);
        int p = GL20.glCreateProgram();
        GL20.glAttachShader(p, v);
        GL20.glAttachShader(p, f);
        GL20.glBindAttribLocation(p, 0, "Corner");
        GL30.glBindFragDataLocation(p, 0, "fragColor");
        GL30.glBindFragDataLocation(p, 1, "fragStats");
        GL20.glLinkProgram(p);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException("link " + fsh + ": " + GL20.glGetProgramInfoLog(p));
        GL20.glDeleteShader(v);
        GL20.glDeleteShader(f);
        return p;
    }

    private static int computeProgram(String csh, String common, String bricks) throws IOException {
        int c = shader(GL43.GL_COMPUTE_SHADER, source(csh, common, bricks), csh);
        int p = GL20.glCreateProgram();
        GL20.glAttachShader(p, c);
        GL20.glLinkProgram(p);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException("link " + csh + ": " + GL20.glGetProgramInfoLog(p));
        GL20.glDeleteShader(c);
        return p;
    }

    private static int shader(int type, String src, String name) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, src);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == 0) throw new IllegalStateException("compile " + name + ": " + GL20.glGetShaderInfoLog(s));
        return s;
    }

    /** GPU time of one pass by GL_TIMESTAMP pairs in a ring, read when ready (never GL_TIME_ELAPSED: one query in GL). */
    static final class Timer {
        private static final int RING = 4;
        private final int[] q = new int[2 * RING];
        private final boolean[] issued = new boolean[RING];
        private int at;
        private double sum;
        private int n;
        double mean;

        int begin() {
            if (q[0] == 0) for (int i = 0; i < q.length; i++) q[i] = GL15.glGenQueries();
            poll();
            if (issued[at]) return -1;
            GL33.glQueryCounter(q[2 * at], GL33.GL_TIMESTAMP);
            return at;
        }

        void end(int pair) {
            if (pair < 0) return;
            GL33.glQueryCounter(q[2 * pair + 1], GL33.GL_TIMESTAMP);
            issued[pair] = true;
            at = (pair + 1) % RING;
        }

        private void poll() {
            for (int i = 0; i < RING; i++) {
                if (!issued[i] || GL15.glGetQueryObjecti(q[2 * i + 1], GL15.GL_QUERY_RESULT_AVAILABLE) == 0) continue;
                long a = GL33.glGetQueryObjecti64(q[2 * i], GL15.GL_QUERY_RESULT), b = GL33.glGetQueryObjecti64(q[2 * i + 1], GL15.GL_QUERY_RESULT);
                sum += Math.max(0, b - a) / 1e6;
                n++;
                issued[i] = false;
            }
        }

        void second() {
            poll();
            mean = n > 0 ? sum / n : 0;
            sum = 0;
            n = 0;
        }
    }
}
