package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.client.TickTime;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.fx.BlastTime;
import ua.zentix.incoming.client.fx.probe.ProbeMath;
import ua.zentix.incoming.client.fx.probe.GasCells;
import ua.zentix.incoming.client.fx.probe.PuffLedger;
import ua.zentix.incoming.client.fx.probe.SmokeProbe;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

/**
 * The smoke matter probe's renderer ({@code docs/design/smoke-matter.md} section 9), only with {@link SmokeProbe#ON}: the
 * clipmap filled on the GPU slice by slice (exact cell averages), froxel injection (exact per-slice optical depths), one
 * half-resolution march with closed-form haze, temporal resolve, composite over the frame. Its own GL programs
 * ({@code shaders/probe}, not {@code core}: Veil does not recompile them and they share no sampler budget with the pall).
 * Once a second it logs the stats line the probe harness parses. Render thread only.
 */
public final class ProbePass {
    private ProbePass() {}

    static final int CELLS = 128, STACK = 3 * 130, LEVELS = 3;
    static final double[] CELL = {1, 2, 4};
    /**
     * The splat-size cap: a puff goes to a level only if its 4 sigma footprint touches no more cells than a ball of this
     * many cells' sigma (fill cost is cells touched: a flat ground-dust ring of sigma_h 40 m, sigma_v 1.2 m costs a tenth of
     * that ball and stays in the grid, where walls and rooms hold it; read back in 4 m cells it draws about 2.4 m sigma tall).
     */
    static final double SPLAT_CELLS = 8;
    /** The cap's cell count: {@link #fillCells} of a ball of {@link #SPLAT_CELLS} cells' sigma (the same for every level). */
    static final double SPLAT_COST = fillCells(SPLAT_CELLS, SPLAT_CELLS, 1);
    /** Diagnosis switches ({@code -Dincoming.smokeProbe.diag=flatNear,flatFar}): smooth puffs in the clipmap or froxels. */
    static final String DIAG = System.getProperty("incoming.smokeProbe.diag", "");
    static final int FX = 512, FY = 288, FZ = 64;
    static final float FROXEL_NEAR = 1, FROXEL_FAR = 4096;
    /** Haze: puffs at least this wide go to the closed form, at most {@link #HAZE} of them. */
    static final double HAZE_SIGMA = 48;
    static final int HAZE = 32;
    /** Floats per instance: centre (3), sigma_h, sigma_v, extinction, soot extinction, billow phase. */
    static final int INST = 8;
    static final int SLAB = 16, FSLAB = 8;
    /** Resolve: weight of the current frame (history 0.85: a 180 degree turn is clean in ~15 frames). */
    static final float BLEND = 0.15f;
    /** Presentation: albedos (dust beige, soot dark) and light scale, est. */
    /** Dust albedo w' without drawn dust: a mid soil (display 0.6). */
    private static final float DUST_W = ua.zentix.incoming.client.fx.smoke.SmokeGrid.dustAlbedo(0.6f);
    /** This frame's light (the young cloud's: {@code NukePall.sun}, {@code SmokeFrame}'s hero sky): sun x, y, daylight, sun rgb, sky rgb. */
    private static final float[] LIGHT = new float[9];

    private static boolean failed, ready;
    private static int fill, froxel, march, resolve, composite, reduce;
    private static int vao, quad, instances;
    private static int clip, froxels, noise, roomTex;
    /** The billow erosion's mean keep over a Gaussian ball for the probe's noise ({@link ProbeMath#keepBall}). */
    private static float keep = 1;
    /** The same over a Gaussian disc, for the froxels ({@link ProbeMath#keepDisc}). */
    private static float keepDisc = 1;
    /** The cap kernel's edge shift: its mean keep at full roll-up ({@link ProbeMath#capKeep}). */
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
        int i = (int) Math.min(9, Math.floor(f));
        return t[i] + (t[i + 1] - t[i]) * (f - i);
    }
    /** This frame's air ({@code NukePall.air}): air (4), airlight sky (3), fog and render distance (4). */
    private static final float[] AIR = new float[11];
    private static int fillFbo, marchFbo, resolveFbo, reduceFbo;
    private static int marchColor, marchStats, reduceTex, pbo;
    private static final int[] history = new int[2];
    private static int historyAt, w2, h2;
    private static boolean historyValid, pboPending;
    private static final boolean[][] dirty = new boolean[LEVELS][CELLS];
    private static final boolean[] froxelDirty = new boolean[FZ];
    private static FloatBuffer buffer;
    private static long uploadBytes, frames, lastSecond;
    private static final Matrix4f PREV = new Matrix4f();
    private static Vec3 prevEye = Vec3.ZERO;
    private static final Timer FILL = new Timer(), FROXEL = new Timer(), MARCH = new Timer(), HAZE_T = new Timer(), COMPOSITE = new Timer();
    private static float nearShare = -1;
    private static long lastReduce = Long.MIN_VALUE / 2;
    private static int lastPuffs, lastRoomsVersion = -1;
    private static byte[] lastRooms;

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
        // the layer's own target and viewport, restored after every pass (init and target creation bind FBOs too)
        int prevFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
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
        SmokeProbe.froxelPerM = froxelPerM(viewProjection);
        Frame f = collect(snap, eye, partial);
        light(level, eye, partial);
        // rooms hold the puffs' matter: drawn while any strike is listed
        boolean any = f.count > 0 || f.hazeCount > 0 || f.hMax > 0 && hasRooms(snap);
        if (!any) {
            restoreTarget(prevFbo, prevRead, viewport);
            SmokeProbe.drawing(true);
            historyValid = false;
            nearShare = -1;
            pboPending = false;
            second(snap, f);
            PREV.set(viewProjection);
            prevEye = eye;
            return;
        }
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._disableCull();
        GlStateManager._glBindVertexArray(vao);
        int t = FILL.begin();
        fillClipmap(f);
        FILL.end(t);
        t = FROXEL.begin();
        injectFroxels(f, viewProjection);
        FROXEL.end(t);
        Matrix4f inv = new Matrix4f(viewProjection).invert();
        t = MARCH.begin();
        marchPass(f, scene, inv, viewProjection, eye, level, partial, 0);
        MARCH.end(t);
        if (HAZE_T.due()) {
            // once a second: the closed-form haze alone (its own GPU time), then the full march again for the frame
            int ht = HAZE_T.begin();
            marchPass(f, scene, inv, viewProjection, eye, level, partial, 1);
            HAZE_T.end(ht);
            marchPass(f, scene, inv, viewProjection, eye, level, partial, 0);
        }
        t = COMPOSITE.begin();
        resolvePass(inv, viewProjection, eye);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFbo);
        GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        compositePass();
        COMPOSITE.end(t);
        // once a second of wall time, whatever the frame rate
        long nowNs = System.nanoTime();
        if (nowNs - lastReduce >= 1_000_000_000L) {
            lastReduce = nowNs;
            reducePass();
        }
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
        second(snap, f);
    }

    /** The snapshot this frame draws (rooms, ids and their indoor matter from one publication). */
    private static SmokeProbe.Snapshot frameSnap;

    private static void restoreTarget(int drawFbo, int readFbo, int[] viewport) {
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
        GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
    }

    private static boolean hasRooms(SmokeProbe.Snapshot s) {
        for (float v : s.roomExt()) if (v > 1e-6f) return true;
        return false;
    }

    /** The frame's puffs sorted into levels, froxels and haze, eye-relative. */
    static final class Frame {
        int count, hazeCount;
        final double[][] origin = new double[LEVELS][3];
        /** Per level and slab: instance floats; froxel slabs likewise. */
        final float[][][] slabs = new float[LEVELS][CELLS / SLAB][];
        final int[][] slabCount = new int[LEVELS][CELLS / SLAB];
        final float[][] fslabs = new float[FZ / FSLAB][];
        final int[] fslabCount = new int[FZ / FSLAB];
        final float[] hazeA = new float[HAZE * 4], hazeB = new float[HAZE * 4];
        int inClip, inFroxel;
        /** Dust albedo w' of the drawn matter: its strikes' cap dust, weighted by drawn extinction (one dust a frame). */
        final float[] dustW = new float[3];
        /** Largest drawn strike share this frame (1 with any strike listed) and the nearest drawn puff's distance, m (stats line). */
        double hMax, dMin = Double.POSITIVE_INFINITY;
        /** Drawn extinction in the clipmap and in all (stats line: the grid's share of the matter). */
        double eClip, eAll;
        /** Outermost clipmap level holding matter (-1: none; the march skips empty space beyond it). */
        int outer = -1;
    }

    private static Frame collect(SmokeProbe.Snapshot s, Vec3 eye, float partial) {
        Frame f = new Frame();
        for (int k = 0; k < LEVELS; k++) {
            double c = CELL[k];
            f.origin[k][0] = Math.floor(eye.x / c) * c - CELLS / 2.0 * c - eye.x;
            f.origin[k][1] = Math.floor(eye.y / c) * c - CELLS / 2.0 * c - eye.y;
            f.origin[k][2] = Math.floor(eye.z / c) * c - CELLS / 2.0 * c - eye.z;
        }
        double dtS = Math.clamp((TickTime.at(BlastTime.ticks(), partial) - s.tick()) / 20.0, 0, 0.5);
        double[] share = new double[s.ids().length], capShown = new double[share.length];
        boolean[] guided = new boolean[share.length];
        float[][] albedo = new float[share.length][];
        double froxelPerM = SmokeProbe.froxelPerM;
        net.minecraft.client.multiplayer.ClientLevel level = Minecraft.getInstance().level;
        double sky = level == null ? 1 : ua.zentix.incoming.client.far.FarView.skyLuminance(level, partial);
        for (int i = 0; i < share.length; i++) {
            // every strike the ledger lists draws whole from its blast (no handover); its cap's smoke by the glowing ball's share
            share[i] = SmokeProbe.known(s.ids()[i]) ? 1 : 0;
            capShown[i] = SmokeProbe.capSmoke(s.ids()[i], sky, partial);
            guided[i] = SmokeProbe.guided(s.ids()[i]);
            f.hMax = Math.max(f.hMax, share[i]);
            albedo[i] = SmokeProbe.albedo(s.ids()[i]);
        }
        double[] dust = new double[4];
        Minecraft mc = Minecraft.getInstance();
        Vector3f fwd = mc.gameRenderer.getMainCamera().getLookVector();
        // wide puffs outside the clipmap: the HAZE heaviest go to the closed form, the rest to froxels
        java.util.List<double[]> wide = new java.util.ArrayList<>();
        double[][] caps = new double[share.length][];
        float[] p = s.puffs();
        // a strike's stem clumps span its stem from foot to top: the heights of their centres
        double[] stemLo = new double[share.length], stemHi = new double[share.length];
        java.util.Arrays.fill(stemLo, Double.POSITIVE_INFINITY);
        java.util.Arrays.fill(stemHi, Double.NEGATIVE_INFINITY);
        for (int i = 0; i < s.count(); i++) {
            int o = i * PuffLedger.STRIDE, seed = (int) p[o + PuffLedger.HEAVY];
            if (p[o + PuffLedger.KIND] != PuffLedger.CLOUD || seed >= share.length) continue;
            // the stem's pieces are spaced by their sigma along it: its ends lie half a sigma past the end clumps' centres
            double y = p[o + PuffLedger.Y] + p[o + PuffLedger.VY] * dtS, half = 0.5 * (p[o + PuffLedger.SV] + p[o + PuffLedger.GV] * dtS);
            stemLo[seed] = Math.min(stemLo[seed], y - half);
            stemHi[seed] = Math.max(stemHi[seed], y + half);
        }
        for (int i = 0; i < s.count(); i++) {
            int o = i * PuffLedger.STRIDE;
            int seed = (int) p[o + PuffLedger.HEAVY];
            double h = seed < share.length ? share[seed] : 1;
            // the glowing ball is the fire body (its own path): it melts the cap's drawn smoke, the ledger's matter is kept
            if (p[o + PuffLedger.KIND] == PuffLedger.CAP && seed < share.length) h *= capShown[seed];
            double e = (p[o + PuffLedger.SOOT] + p[o + PuffLedger.FINE] + p[o + PuffLedger.COARSE]) * h;
            if (e <= 0) continue;
            double soot = p[o + PuffLedger.SOOT] * h;
            if (seed < albedo.length) for (int c = 0; c < 3; c++) dust[c] += albedo[seed][c] * (e - soot);
            dust[3] += e - soot;
            double x = p[o + PuffLedger.X] + p[o + PuffLedger.AGE] * dtS - eye.x;
            double y = p[o + PuffLedger.Y] + p[o + PuffLedger.VY] * dtS - eye.y;
            double z = p[o + PuffLedger.Z] + p[o + PuffLedger.RISE] * dtS - eye.z;
            double sh = p[o + PuffLedger.SH] + p[o + PuffLedger.GH] * dtS, sv = p[o + PuffLedger.SV] + p[o + PuffLedger.GV] * dtS;
            double noise = p[o + PuffLedger.NOISE];
            f.count++;
            f.eAll += e;
            f.dMin = Math.min(f.dMin, Math.sqrt(x * x + y * y + z * z));
            if (p[o + PuffLedger.KIND] == PuffLedger.CAP && seed < share.length) {
                // a strike's cap layers draw together (the young cloud's cap kernel): their joint moments
                double[] c = caps[seed];
                if (c == null) {
                    c = caps[seed] = new double[CAP_SUMS];
                    // one billow phase per strike for its whole life (a row's phase changed with merges and removals)
                    c[10] = SmokeProbe.phase(s.ids()[seed]);
                }
                c[0] += e;
                c[1] += soot;
                c[2] += e * x;
                c[3] += e * y;
                c[4] += e * z;
                c[5] += e * x * x;
                c[6] += e * y * y;
                c[7] += e * z * z;
                c[8] += e * sh * sh;
                c[9] += e * sv * sv;
                continue;
            }
            if (p[o + PuffLedger.KIND] == PuffLedger.CLOUD && seed < share.length && guided[seed]) {
                // presentation: the young cloud's stem fades over the top 15 % of its length under the cap (hero.glsl
                // heroStemAt: 1 - smoothstep(0.85, 1, h)) while it rises; the probe's stem clumps draw by the same share of
                // the stem (its ends half a clump sigma past the end clumps)
                double fade = stemFade(y + eye.y, stemLo[seed], stemHi[seed]);
                if (fade <= 0) continue;
                e *= fade;
                soot *= fade;
            }
            place(f, fwd, wide, s, eye.y, seed, x, y, z, sh, sv, e, soot, noise, e);
        }
        for (int seed = 0; seed < caps.length; seed++) {
            double[] c = caps[seed];
            if (c == null || c[0] <= 0) continue;
            double w = c[0], x = c[2] / w, y = c[3] / w, z = c[4] / w;
            // per axis: the layers' own sigma squared plus the spread of their centres (HeroShape's cap: a layer stack's
            // second moment)
            double vx = Math.max(c[5] / w - x * x, 0), vy = Math.max(c[6] / w - y * y, 0), vz = Math.max(c[7] / w - z * z, 0);
            double sh = Math.sqrt(c[8] / w + 0.5 * (vx + vz)), sv = Math.sqrt(c[9] / w + vy);
            // the young cloud's cap shape: its torus share in the tag's whole part (hundredths), the matter per unit cap volume
            double torus = SmokeProbe.torus(s.ids()[seed]), v = capVolume(torus);
            // the plateau where its layer resolves it (a cap radius over two of its cells or froxels), the joint Gaussian
            // of the same moments where it does not (a sub-froxel plateau was caught or missed by whole columns), between
            // them both by the ratio
            double plateau = capResolved(x, y, z, sh, sv, froxelPerM);
            if (plateau > 0) place(f, fwd, wide, s, eye.y, seed, x, y, z, sh, sv, plateau * w / v, plateau * c[1] / v,
                    CAP_TAG + Math.round(torus * 100) + 0.999 * c[10], plateau * w);
            if (plateau < 1) place(f, fwd, wide, s, eye.y, seed, x, y, z, sh, sv, (1 - plateau) * w, (1 - plateau) * c[1], c[10], (1 - plateau) * w);
        }
        wide.sort((a, b) -> Double.compare(b[5], a[5]));
        for (int i = 0; i < wide.size(); i++) {
            double[] q = wide.get(i);
            if (i >= HAZE) {
                froxel(f, fwd, new double[] {q[0], q[1], q[2], q[3]}, new double[] {q[4], q[5], q[8], q[7]});
                continue;
            }
            for (int c = 0; c < 4; c++) {
                f.hazeA[i * 4 + c] = (float) q[c];
                f.hazeB[i * 4 + c] = (float) q[4 + c];
            }
            f.hazeCount++;
        }
        for (int c = 0; c < 3; c++) f.dustW[c] = dust[3] > 0 ? (float) (dust[c] / dust[3]) : DUST_W;
        return f;
    }




    /**
     * The share of a cap drawn as its plateau: none while its radius (2.29 sigma_h) is within one cell of its layer (the
     * clipmap's cell by {@link #clipNear}, else the froxel's lateral size), whole from two cells.
     */
    static double capResolved(double x, double y, double z, double sh, double sv, double froxelPerM) {
        double near = clipNear(x, y, z, sh, sv), d = Math.sqrt(x * x + y * y + z * z);
        double cell = near * CELL[0] + (1 - near) * d * froxelPerM;
        return ProbeMath.smoothstep(ProbeMath.CAP_R * Math.min(sh, sv) / Math.max(cell, 1e-6) - 1);
    }

    /** The young cloud's stem top fade at height {@code y} of a stem whose clumps span {@code lo} to {@code hi}. */
    static double stemFade(double y, double lo, double hi) {
        if (!(hi - lo > 1e-6)) return 1;
        double t = Math.clamp(((y - lo) / (hi - lo) - 0.85) / 0.15, 0, 1);
        return 1 - t * t * (3 - 2 * t);
    }

    /** Sums per strike's cap: extinction, soot, first and second moments of the centres, sigma moments, billow phase. */
    private static final int CAP_SUMS = 11;
    /**
     * Added to a cap instance's billow phase (times 0.999) with its torus share in hundredths: the shaders draw it with the
     * cap kernel ({@code common.glsl} PROBE_CAP_TAG, probeCapTag); its extinction and soot are per unit cap volume.
     */
    static final double CAP_TAG = 2;

    /**
     * One drawn puff (eye-relative centre) into the finest clipmap level that holds it, else the closed-form haze (wide
     * Gaussians only: a cap keeps its kernel in the froxels), else the froxels.
     */
    private static void place(Frame f, Vector3f fwd, java.util.List<double[]> wide, SmokeProbe.Snapshot s, double eyeY, int seed, double x, double y,
                              double z, double sh, double sv, double e, double soot, double noise, double whole) {
        int level = -1;
        for (int k = 0; k < LEVELS && level < 0; k++) {
            double c = CELL[k], lo = 0, hi = CELLS * c;
            if (fillCells(sh, sv, c) > SPLAT_COST) continue;
            double qx = x - f.origin[k][0], qy = y - f.origin[k][1], qz = z - f.origin[k][2];
            // a cap's plateau with its billows reaches 3.5 sigma, a Gaussian's footprint 3
            double r = noise >= CAP_TAG ? 3.5 : 3;
            if (qx - r * sh >= lo && qx + r * sh <= hi && qz - r * sh >= lo && qz + r * sh <= hi && qy - r * sv >= lo && qy + r * sv <= hi) level = k;
        }
        double w = level < 0 ? 0 : Math.min(clipNear(x, y, z, sh, sv),
                level < LEVELS - 1 ? 1 : clipShare(f.origin[level], CELL[level], x, y, z, sh, sv));
        if (w > 0) {
            double c = CELL[level];
            double qx = x - f.origin[level][0], qy = y - f.origin[level][1], qz = z - f.origin[level][2];
            int s0 = (int) Math.max(0, Math.floor((qy - 4 * sv - c) / c)), s1 = (int) Math.min(CELLS - 1, Math.floor((qy + 4 * sv + c) / c));
            for (int b = s0 / SLAB; b <= s1 / SLAB; b++) put(f.slabs[level], f.slabCount[level], b, qx, qy, qz, sh, sv, e * w, soot * w, noise);
            f.inClip++;
            f.eClip += whole * w;
            f.outer = Math.max(f.outer, level);
            if (w >= 1) return;
        }
        // the rest of a puff leaving the clipmap draws in the far layers: one puff, its matter split, never a step
        double rest = 1 - w;
        if (sh >= HAZE_SIGMA && noise < CAP_TAG) {
            wide.add(new double[] {x, y, z, sh, sv, e * rest, floorOf(s, seed) - eyeY, soot / e, noise});
            return;
        }
        froxel(f, fwd, new double[] {x, y, z, sh}, new double[] {sv, e * rest, noise, soot / e});
    }

    /** Distance, m, from the eye to a puff's near edge (2 sigma) within which the clipmap draws it whole, and the band beyond. */
    static final double CLIP_SHARP = 40, CLIP_BAND = 30;

    /**
     * The share of a puff the clipmap draws by distance: whole while its near edge (2 sigma) is within {@link #CLIP_SHARP}
     * m of the eye, none past {@link #CLIP_BAND} m more. The clipmap's cells are many pixels wide farther out (a 1 m cell is
     * 9 px at 57 m in a 70 degree, 720-row view; the young cloud's cap drawn in 2 m cells at 90 m was a smooth blurred ball)
     * while a froxel is about two pixels at any distance: near matter, walls and rooms take the grid, the rest the froxels.
     * Puffs around the eye stay in the grid however large.
     */
    static double clipNear(double x, double y, double z, double sh, double sv) {
        double near = Math.sqrt(x * x + y * y + z * z) - 2 * Math.max(sh, sv);
        return 1 - ProbeMath.smoothstep((near - CLIP_SHARP) / CLIP_BAND);
    }

    /** Width of the band a puff crosses from the outer clipmap level to the far layers, in that level's extent. */
    static final double SWITCH_BAND = 0.12;

    /**
     * The share of a puff the outer clipmap level (origin {@code o}, cell {@code c}) draws: whole well inside, falling
     * smoothly to none as its 3 sigma box nears the level's edge (a band of {@link #SWITCH_BAND} of the extent) or its
     * fill grows to {@link #SPLAT_COST} (by its share of it); the rest draws in the froxels or the haze. A puff crossing the
     * distance switch moves its matter between layers over seconds instead of at once.
     */
    static double clipShare(double[] o, double c, double x, double y, double z, double sh, double sv) {
        double hi = CELLS * c, band = SWITCH_BAND * hi;
        double qx = x - o[0], qy = y - o[1], qz = z - o[2];
        double margin = Math.min(Math.min(Math.min(qx - 3 * sh, hi - qx - 3 * sh), Math.min(qz - 3 * sh, hi - qz - 3 * sh)),
                Math.min(qy - 3 * sv, hi - qy - 3 * sv));
        double cost = 1 - fillCells(sh, sv, c) / SPLAT_COST;
        return ProbeMath.smoothstep(Math.min(margin / band, cost));
    }

    /** Cells a puff's 4 sigma footprint touches in a level of cell {@code c} (the fill's cost, clipped to the level's box). */
    static double fillCells(double sh, double sv, double c) {
        double across = Math.min(CELLS, 8 * sh / c + 1), up = Math.min(CELLS, (8 * sv + 2 * c) / c);
        return across * across * up;
    }

    /** The floor under a puff's strike: the haze's image plane (the probe's floor is per strike). */
    private static double floorOf(SmokeProbe.Snapshot s, int seed) {
        return SmokeProbe.floor(seed < s.ids().length ? s.ids()[seed] : 0);
    }

    private static void froxel(Frame f, Vector3f fwd, double[] a, double[] b) {
        double x = a[0], y = a[1], z = a[2], sh = a[3], sv = b[0], e = b[1], soot = b[3] * e, noise = b[2];
        // a cap's plateau with its billows reaches 3.4 sigma (froxel.vsh)
        double r = (noise >= CAP_TAG ? 3.5 : 3) * Math.max(sh, sv), depth = x * fwd.x() + y * fwd.y() + z * fwd.z();
        if (depth + r < FROXEL_NEAR) return;
        int s0 = (int) Math.max(0, Math.floor(slice(depth - r))), s1 = (int) Math.min(FZ - 1, Math.floor(slice(depth + r)));
        if (s0 > FZ - 1) return;
        for (int k = s0 / FSLAB; k <= s1 / FSLAB; k++) put(f.fslabs, f.fslabCount, k, x, y, z, sh, sv, e, soot, noise);
        f.inFroxel++;
    }

    static double slice(double depth) {
        return Math.log(Math.max(depth, FROXEL_NEAR) / FROXEL_NEAR) / Math.log(FROXEL_FAR / FROXEL_NEAR) * FZ;
    }

    static double edge(int slice) {
        return FROXEL_NEAR * Math.exp(slice / (double) FZ * Math.log(FROXEL_FAR / FROXEL_NEAR));
    }

    private static void put(float[][] slabs, int[] counts, int b, double x, double y, double z, double sh, double sv, double e, double soot, double noise) {
        float[] a = slabs[b];
        int n = counts[b];
        if (a == null) a = slabs[b] = new float[64 * INST];
        else if ((n + 1) * INST > a.length) a = slabs[b] = Arrays.copyOf(a, a.length * 2);
        int o = n * INST;
        a[o] = (float) x;
        a[o + 1] = (float) y;
        a[o + 2] = (float) z;
        a[o + 3] = (float) sh;
        a[o + 4] = (float) sv;
        a[o + 5] = (float) e;
        a[o + 6] = (float) soot;
        a[o + 7] = (float) noise;
        counts[b] = n + 1;
    }

    /** Uploads slab instance lists into one buffer; returns the float offset of each slab. */
    private static int[] upload(float[][] slabs, int[] counts) {
        int total = 0;
        for (int n : counts) total += n;
        int[] at = new int[counts.length];
        if (buffer == null || buffer.capacity() < total * INST) {
            if (buffer != null) MemoryUtil.memFree(buffer);
            buffer = MemoryUtil.memAllocFloat(Math.max(total * INST, 4096));
        }
        buffer.clear();
        int o = 0;
        for (int b = 0; b < counts.length; b++) {
            at[b] = o;
            if (counts[b] > 0) buffer.put(slabs[b], 0, counts[b] * INST);
            o += counts[b] * INST;
        }
        buffer.flip();
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, instances);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, (long) Math.max(total, 1) * INST * 4, GL15.GL_STREAM_DRAW);
        if (total > 0) GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0, buffer);
        uploadBytes += (long) total * INST * 4;
        return at;
    }

    private static void instanceAt(int floatOffset) {
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, instances);
        GL20.glVertexAttribPointer(1, 4, GL11.GL_FLOAT, false, INST * 4, (long) floatOffset * 4);
        GL20.glVertexAttribPointer(2, 4, GL11.GL_FLOAT, false, INST * 4, (long) floatOffset * 4 + 16);
    }

    private static void fillClipmap(Frame f) {
        GlStateManager._glUseProgram(fill);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, fillFbo);
        GlStateManager._viewport(0, 0, CELLS, CELLS);
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
        GlStateManager._clearColor(0, 0, 0, 0);
        GL20.glUniform1f(GL20.glGetUniformLocation(fill, "Cells"), CELLS);
        GL20.glUniform1f(GL20.glGetUniformLocation(fill, "Keep"), keep);
        boolean flatNear = DIAG.contains("flatNear");
        GL20.glUniform1f(GL20.glGetUniformLocation(fill, "Billows"), flatNear ? 0 : 1);
        GL20.glUniform1f(GL20.glGetUniformLocation(fill, "CapKeep"), flatNear ? 1 : capKeep);
        bind3D(14, noise, "Noise", fill);
        for (int k = 0; k < LEVELS; k++) {
            int[] at = upload(f.slabs[k], f.slabCount[k]);
            float c = (float) CELL[k];
            GL20.glUniform1f(GL20.glGetUniformLocation(fill, "Cell"), c);
            int sliceLoc = GL20.glGetUniformLocation(fill, "SliceY");
            for (int s = 0; s < CELLS; s++) {
                int n = f.slabCount[k][s / SLAB];
                if (n == 0 && !dirty[k][s]) continue;
                GL30.glFramebufferTextureLayer(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, clip, 0, k * 130 + 1 + s);
                GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
                dirty[k][s] = n > 0;
                if (n == 0) continue;
                GL20.glUniform1f(sliceLoc, s * c);
                instanceAt(at[s / SLAB]);
                GL31.glDrawArraysInstanced(GL11.GL_TRIANGLE_STRIP, 0, 4, n);
            }
        }
        unbind3D(14);
    }

    /**
     * The froxel's lateral size per metre of distance in this frame (field of view, zoom, aspect): the larger of a row and a
     * column, so a cap's resolvability ({@link #capResolved}) holds both ways on any screen. Set every frame.
     */
    static double froxelPerM(Matrix4f viewProjection) {
        double sx = Math.sqrt(viewProjection.m00() * viewProjection.m00() + viewProjection.m10() * viewProjection.m10() + viewProjection.m20() * viewProjection.m20());
        double sy = Math.sqrt(viewProjection.m01() * viewProjection.m01() + viewProjection.m11() * viewProjection.m11() + viewProjection.m21() * viewProjection.m21());
        return Math.max(2.0 / (sy * FY), 2.0 / (sx * FX));
    }

    private static void injectFroxels(Frame f, Matrix4f viewProjection) {
        GlStateManager._glUseProgram(froxel);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, fillFbo);
        GlStateManager._viewport(0, 0, FX, FY);
        int[] at = upload(f.fslabs, f.fslabCount);
        Minecraft mc = Minecraft.getInstance();
        Vector3f fwd = mc.gameRenderer.getMainCamera().getLookVector();
        Vector3f sun = sunDir();
        setMat(froxel, "ViewProj", viewProjection);
        setMat(froxel, "InvViewProj", new Matrix4f(viewProjection).invert());
        GL20.glUniform3f(GL20.glGetUniformLocation(froxel, "Forward"), fwd.x(), fwd.y(), fwd.z());
        GL20.glUniform2f(GL20.glGetUniformLocation(froxel, "Size"), FX, FY);
        // the view-projection carries the camera rotation: projection scales are the lengths of its first two rows
        // (a rotation's rows are unit vectors), never its diagonal (zero when facing east or west, or looking up)
        float sx = (float) Math.sqrt(viewProjection.m00() * viewProjection.m00() + viewProjection.m10() * viewProjection.m10() + viewProjection.m20() * viewProjection.m20());
        float sy = (float) Math.sqrt(viewProjection.m01() * viewProjection.m01() + viewProjection.m11() * viewProjection.m11() + viewProjection.m21() * viewProjection.m21());
        GL20.glUniform2f(GL20.glGetUniformLocation(froxel, "ProjScale"), sx, sy);
        // the froxel's lateral size: the larger of a row and a column
        GL20.glUniform1f(GL20.glGetUniformLocation(froxel, "PixelAngle"), (float) SmokeProbe.froxelPerM);
        GL20.glUniform3f(GL20.glGetUniformLocation(froxel, "SunDir"), sun.x(), sun.y(), sun.z());
        GL20.glUniform1f(GL20.glGetUniformLocation(froxel, "Keep"), keepDisc);
        boolean flatFar = DIAG.contains("flatFar");
        GL20.glUniform1f(GL20.glGetUniformLocation(froxel, "Billows"), flatFar ? 0 : 1);
        GL20.glUniform1f(GL20.glGetUniformLocation(froxel, "CapKeep"), flatFar ? 1 : capKeep);
        bind3D(14, noise, "Noise", froxel);
        int depths = GL20.glGetUniformLocation(froxel, "Depths");
        for (int s = 0; s < FZ; s++) {
            int n = f.fslabCount[s / FSLAB];
            if (n == 0 && !froxelDirty[s]) continue;
            GL30.glFramebufferTextureLayer(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, froxels, 0, s);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            froxelDirty[s] = n > 0;
            if (n == 0) continue;
            GL20.glUniform2f(depths, (float) edge(s), (float) edge(s + 1));
            instanceAt(at[s / FSLAB]);
            GL31.glDrawArraysInstanced(GL11.GL_TRIANGLE_STRIP, 0, 4, n);
        }
        unbind3D(14);
        GlStateManager._disableBlend();
    }

    private static void marchPass(Frame f, int scene, Matrix4f inv, Matrix4f vp, Vec3 eye, ClientLevel level, float partial, int mode) {
        GlStateManager._glUseProgram(march);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, marchFbo);
        GlStateManager._viewport(0, 0, w2, h2);
        GlStateManager._disableBlend();
        bind2D(0, scene, "Depth", march);
        bind3D(10, clip, "Clip", march);
        bind3D(11, froxels, "Froxel", march);
        bind3D(12, GasCells.texture() > 0 ? GasCells.texture() : Empty3D.texture(), "Occ", march);
        bind3D(13, roomTex, "RoomIds", march);
        setMat(march, "InvViewProj", inv);
        Minecraft mc = Minecraft.getInstance();
        Vector3f fwd = mc.gameRenderer.getMainCamera().getLookVector();
        GL20.glUniform3f(loc(march, "Forward"), fwd.x(), fwd.y(), fwd.z());
        for (int k = 0; k < LEVELS; k++)
            GL20.glUniform4f(loc(march, "Level" + k), (float) f.origin[k][0], (float) f.origin[k][1], (float) f.origin[k][2], (float) CELL[k]);
        // empty-space skipping: the near loop runs to the outermost level with matter (rooms live in level 0's box),
        // the froxel loop only when froxels hold some
        int outer = f.hMax > 0 && hasRooms(frameSnap) ? Math.max(f.outer, 0) : f.outer;
        int ok = Math.max(outer, 0);
        GL20.glUniform4f(loc(march, "ClipOuter"), (float) f.origin[ok][0], (float) f.origin[ok][1], (float) f.origin[ok][2], (float) CELL[ok]);
        GL20.glUniform1f(loc(march, "ClipOn"), outer >= 0 ? 1 : 0);
        GL20.glUniform1f(loc(march, "FroxelOn"), f.inFroxel > 0 ? 1 : 0);
        GL20.glUniform3f(loc(march, "OccEye"), (float) floorMod(eye.x, 128), (float) floorMod(eye.y, 128), (float) floorMod(eye.z, 128));
        GL20.glUniform3f(loc(march, "OccMin"), (float) (GasCells.minX() - eye.x), (float) (GasCells.minY() - eye.y), (float) (GasCells.minZ() - eye.z));
        GL20.glUniform3f(loc(march, "OccMax"), (float) (GasCells.minX() + GasCells.SIZE - eye.x), (float) (GasCells.minY() + GasCells.SIZE - eye.y),
                (float) (GasCells.minZ() + GasCells.SIZE - eye.z));
        SmokeProbe.Snapshot s = frameSnap;
        GL20.glUniform3f(loc(march, "RoomOrigin"), (float) (s.roomX() - eye.x), (float) (s.roomY() - eye.y), (float) (s.roomZ() - eye.z));
        GL20.glUniform3f(loc(march, "RoomSize"), s.roomIds() != null ? SmokeProbe.ROOM_X : 0, SmokeProbe.ROOM_Y, SmokeProbe.ROOM_Z);
        // presentation of one state: indoor matter at the largest drawn share (rooms are not split by strike in the probe)
        float[] ext = s.roomExt().clone();
        for (int i = 0; i < ext.length; i++) ext[i] *= (float) f.hMax;
        GL20.glUniform1fv(loc(march, "RoomExt"), ext);
        GL20.glUniform3f(loc(march, "FroxelSize"), FX, FY, FZ);
        GL20.glUniform3f(loc(march, "FroxelDepth"), FROXEL_NEAR, FROXEL_FAR, (float) Math.log(FROXEL_FAR / FROXEL_NEAR));
        GL20.glUniform1i(loc(march, "HazeCount"), f.hazeCount);
        GL20.glUniform4fv(loc(march, "HazeA"), f.hazeA);
        GL20.glUniform4fv(loc(march, "HazeB"), f.hazeB);
        Vector3f sun = sunDir();
        GL20.glUniform4f(loc(march, "SunDir"), sun.x(), sun.y(), sun.z(), LIGHT[2]);
        GL20.glUniform3f(loc(march, "SunLight"), LIGHT[3], LIGHT[4], LIGHT[5]);
        GL20.glUniform3f(loc(march, "SkyLight"), LIGHT[6], LIGHT[7], LIGHT[8]);
        GL20.glUniform3f(loc(march, "DustAlbedo"), f.dustW[0], f.dustW[1], f.dustW[2]);
        GL20.glUniform1f(loc(march, "Frame"), (float) (frames % 1024));
        GL20.glUniform1f(loc(march, "Mode"), mode);
        GL20.glUniform4f(loc(march, "Air"), AIR[0], AIR[1], AIR[2], AIR[3]);
        GL20.glUniform3f(loc(march, "AirSky"), AIR[4], AIR[5], AIR[6]);
        GL20.glUniform4f(loc(march, "AirFog"), AIR[7], AIR[8], AIR[9], AIR[10]);
        GL20.glUniform1f(loc(march, "Shown"), 1);
        drawQuad();
        unbind3D(10, 11, 12, 13);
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

    private static void reducePass() {
        // read the previous reduction (a second old) without waiting, then reduce this frame
        if (pboPending) {
            GlStateManager._glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo);
            ByteBuffer b = GL15.glMapBuffer(GL21.GL_PIXEL_PACK_BUFFER, GL15.GL_READ_ONLY);
            if (b != null) {
                FloatBuffer v = b.order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();
                float sumShare = v.get(0), count = v.get(1);
                nearShare = count > 0 ? sumShare / count : -1;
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

    /** Once a second: the stats line the probe harness parses. */
    private static void second(SmokeProbe.Snapshot snap, Frame f) {
        long now = System.nanoTime();
        if (lastSecond == 0) lastSecond = now;
        if (now - lastSecond < 1_000_000_000L) return;
        double secs = (now - lastSecond) / 1e9;
        lastSecond = now;
        long fr = Math.max(1, framesInSecond());
        for (Timer t : new Timer[] {FILL, FROXEL, MARCH, HAZE_T, COMPOSITE}) t.second();
        double cpu = SmokeProbe.takeWorkerMs() / fr;
        long steps = SmokeProbe.takeSteps();
        double upload = uploadBytes / 1024.0 / fr;
        uploadBytes = 0;
        lastPuffs = snap.count();
        Incoming.LOG.info(String.format(Locale.ROOT,
                "[smoke-probe] t=%.1f puffs=%d nearShare=%.3f gridShare=%.3f clipmapFillMs=%.3f froxelMs=%.3f marchMs=%.3f hazeMs=%.3f cpuMs=%.3f uploadKB=%.1f vramMB=%.1f"
                        + " (clip=%d froxel=%d haze=%d steps=%d composeMs=%.3f fps=%.0f hMax=%.2f dMin=%.0f strikes=%d)",
                BlastTime.ticks() / 20.0, snap.count(), nearShare, f.eAll > 0 ? f.eClip / f.eAll : -1, FILL.mean, FROXEL.mean, MARCH.mean, HAZE_T.mean, cpu, upload, vramMB(), f.inClip,
                f.inFroxel, f.hazeCount, steps, COMPOSITE.mean, fr / secs, f.hMax, f.dMin, SmokeProbe.strikes()));
    }

    private static long framesAtSecond;

    private static long framesInSecond() {
        long n = frames - framesAtSecond;
        framesAtSecond = frames;
        return n;
    }

    static double vramMB() {
        double clipB = (double) CELLS * CELLS * STACK * 4, froxB = (double) FX * FY * FZ * 8, occ = 128.0 * 128 * 128;
        double rooms = SmokeProbe.ROOM_X * SmokeProbe.ROOM_Y * SmokeProbe.ROOM_Z, noiseB = 32.0 * 32 * 32;
        double targets = (double) w2 * h2 * 8 * 4;
        return (clipB + froxB + occ + rooms + noiseB + targets) / (1024 * 1024);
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
        GL20.glDisableVertexAttribArray(1);
        GL20.glDisableVertexAttribArray(2);
        GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
        GL20.glEnableVertexAttribArray(1);
        GL20.glEnableVertexAttribArray(2);
    }

    private static double floorMod(double v, double m) {
        return v - Math.floor(v / m) * m;
    }

    private static Vector3f sunDir() {
        return new Vector3f(LIGHT[0], LIGHT[1], 0).normalize();
    }

    /**
     * The frame's sun and sky as the young cloud's volume takes them, so the crossfade changes no light: sun from
     * {@code NukePall.sun}; sky on matter in the open as {@code SmokeFrame} sets the hero's (the open-sky light map, linear,
     * less the sun on a white horizontal wall, at least a tenth of it).
     */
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
            if (!GL.getCapabilities().OpenGL32) throw new IllegalStateException("needs OpenGL 3.2");
            String common = text("common.glsl");
            fill = program("fill.vsh", "fill.fsh", common);
            froxel = program("froxel.vsh", "froxel.fsh", common);
            march = program("quad.vsh", "march.fsh", common);
            resolve = program("quad.vsh", "resolve.fsh", common);
            composite = program("quad.vsh", "composite.fsh", common);
            reduce = program("quad.vsh", "reduce.fsh", common);
            vao = GL30.glGenVertexArrays();
            GlStateManager._glBindVertexArray(vao);
            quad = GL15.glGenBuffers();
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, quad);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, new float[] {0, 0, 1, 0, 0, 1, 1, 1}, GL15.GL_STATIC_DRAW);
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 8, 0);
            instances = GL15.glGenBuffers();
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, instances);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, 4096, GL15.GL_STREAM_DRAW);
            GL20.glEnableVertexAttribArray(1);
            GL20.glEnableVertexAttribArray(2);
            GL20.glVertexAttribPointer(1, 4, GL11.GL_FLOAT, false, INST * 4, 0);
            GL20.glVertexAttribPointer(2, 4, GL11.GL_FLOAT, false, INST * 4, 16);
            GL33.glVertexAttribDivisor(1, 1);
            GL33.glVertexAttribDivisor(2, 1);
            GlStateManager._glBindVertexArray(0);
            BufferUploader.invalidate();
            clip = texture3D(CELLS, CELLS, STACK, GL30.GL_RG16F, GL30.GL_RG, GL11.GL_LINEAR, GL12.GL_CLAMP_TO_EDGE);
            froxels = texture3D(FX, FY, FZ, GL30.GL_RGBA16F, GL11.GL_RGBA, GL11.GL_LINEAR, GL12.GL_CLAMP_TO_EDGE);
            roomTex = texture3D(SmokeProbe.ROOM_X, SmokeProbe.ROOM_Z, SmokeProbe.ROOM_Y, GL30.GL_R8, GL11.GL_RED, GL11.GL_NEAREST, GL12.GL_CLAMP_TO_EDGE);
            byte[] nz = ProbeMath.noise();
            noise = noiseTexture(nz);
            keep = (float) ProbeMath.keepBall(nz);
            keepDisc = (float) ProbeMath.keepDisc(nz);
            capKeep = (float) ProbeMath.capKeep(nz, SmokeProbe.TORUS_ROLLED);
            fillFbo = GL30.glGenFramebuffers();
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, fillFbo);
            // every slice zero once: guard slices stay zero, filled slices are cleared when written
            GlStateManager._clearColor(0, 0, 0, 0);
            for (int s = 0; s < STACK; s++) {
                GL30.glFramebufferTextureLayer(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, clip, 0, s);
                if (s == 0 && GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE)
                    throw new IllegalStateException("3D slice target incomplete: " + GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER));
                GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            }
            for (int s = 0; s < FZ; s++) {
                GL30.glFramebufferTextureLayer(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, froxels, 0, s);
                GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            }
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
            Incoming.LOG.info("[smoke-probe] renderer ready: {} {}", GL11.glGetString(GL11.GL_RENDERER), GL11.glGetString(GL11.GL_VERSION));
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
        marchStats = texture2D(w, h, GL30.GL_RGBA16F, GL11.GL_NEAREST);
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

    private static int texture3D(int w, int h, int d, int internal, int format, int filter, int wrap) {
        int t = GL11.glGenTextures();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, t);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_S, wrap);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_T, wrap);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_WRAP_R, wrap);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        // byte textures start zero; float ones are cleared slice by slice through the fill target
        ByteBuffer zero = internal == GL30.GL_R8 ? MemoryUtil.memCalloc(w * h * d) : null;
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, internal, w, h, d, 0, format, zero != null ? GL11.GL_UNSIGNED_BYTE : GL30.GL_HALF_FLOAT, zero);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
        if (zero != null) MemoryUtil.memFree(zero);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        return t;
    }

    /** The probe's tiling value noise ({@link ProbeMath#noise}), R8. */
    private static int noiseTexture(byte[] v) {
        int n = ProbeMath.NOISE_N;
        ByteBuffer b = MemoryUtil.memAlloc(v.length);
        b.put(v).flip();
        int t = GL11.glGenTextures();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, t);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        for (int p : new int[] {GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T, GL12.GL_TEXTURE_WRAP_R}) GL11.glTexParameteri(GL12.GL_TEXTURE_3D, p, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL30.GL_R8, n, n, n, 0, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, b);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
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

    private static int program(String vsh, String fsh, String common) throws IOException {
        int v = shader(GL20.GL_VERTEX_SHADER, text(vsh).replace("#include common", common), vsh);
        int f = shader(GL20.GL_FRAGMENT_SHADER, text(fsh).replace("#include common", common), fsh);
        int p = GL20.glCreateProgram();
        GL20.glAttachShader(p, v);
        GL20.glAttachShader(p, f);
        GL20.glBindAttribLocation(p, 0, "Corner");
        GL20.glBindAttribLocation(p, 1, "Puff");
        GL20.glBindAttribLocation(p, 2, "Matter");
        GL30.glBindFragDataLocation(p, 0, "fragColor");
        GL30.glBindFragDataLocation(p, 1, "fragStats");
        GL20.glLinkProgram(p);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException("link " + fsh + ": " + GL20.glGetProgramInfoLog(p));
        GL20.glDeleteShader(v);
        GL20.glDeleteShader(f);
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
        private long lastDue;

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

        /** Once a second: true for the frame that measures a once-a-second pass. */
        boolean due() {
            long now = System.nanoTime();
            if (now - lastDue < 1_000_000_000L) return false;
            lastDue = now;
            return true;
        }

        void second() {
            poll();
            mean = n > 0 ? sum / n : 0;
            sum = 0;
            n = 0;
        }
    }
}
