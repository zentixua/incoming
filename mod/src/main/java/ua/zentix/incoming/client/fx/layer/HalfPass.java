package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.Incoming;

import java.nio.FloatBuffer;
import java.util.Arrays;
import ua.zentix.scene.view.SceneDepth;
import ua.zentix.scene.view.FxViews;

/**
 * Soft quads at half resolution (off-screen particles, GPU Gems 3 ch. 23; low-resolution translucency of Unreal and
 * Unity): the layer's thin smoke and glare in the eye (a smooth halo of pure light) at least {@link #WIDE}
 * pixels across go into a half-resolution target, then onto the frame with depth-aware upsampling
 * ({@code fx_half_composite}): a wide trail runs its noise on four times the fragments at full resolution, and night glare
 * covers most of the frame. Narrower quads stay at full resolution.
 * <p>
 * Order stays the layer's far-to-near order on every tile ({@link Plan}): behind a tile's last full-resolution quad (fire,
 * a particle, a thin trail) the soft quads draw at full resolution in order, in front of it into the target, laid onto the
 * frame once after every full-resolution quad ({@link #flush}) — fire inside smoke stays behind the smoke in front of it
 * and in front of the smoke behind it. Hardware depth is absent in the target: smoke behind the world fades by the world
 * distance ({@code fx.fsh}, from a checkerboard min/max half-resolution copy, {@code fx_half_depth}), exactly as its soft
 * edge does.
 */
final class HalfPass {
    /** Frame pixels across a quad's narrower edge for half resolution: thinner ones stay full. */
    static final double WIDE = 24;
    /** Frame pixels per tile side (the plan's unit). Even: a tile holds whole half-resolution pixels. */
    static final int TILE = 64;

    @Nullable
    static ShaderInstance depthShader, composite;

    /** What the pass keeps of one view of the world; another view has its own ({@link ViewState}). */
    private static final class State {
        int accum = -1, accumFbo = -1, depth = -1, depthFbo = -1, width, height, ring;
        /**
         * The see-through surface of each half-resolution pixel (RGBA8, {@code see.glsl}): taken from the frame pixel its
         * distances come from ({@code fx_half_depth}), so smoke at a window's edge takes the tint of the place it is hidden by.
         */
        int glass = -1;
        /** Tile cut textures (a ring: the one written this frame is not one a previous frame may still read). */
        int[] cuts = {-1, -1, -1}, cutW = new int[3], cutH = new int[3];
        FloatBuffer cutData = MemoryUtil.memAllocFloat(1);
        /** Clip rectangles of quads split by tile, NDC (texel k % 1024, k / 1024), a ring as the cuts. */
        int[] rects = {-1, -1, -1}, rectRows = new int[3];
        FloatBuffer rectData = MemoryUtil.memAllocFloat(4);
        boolean failed;
        Plan PLAN = new Plan();
        /** Per sorted quad: may draw at half resolution, and its tiles x0, y0, x1, y1 (inclusive; x0 > x1 — off screen). */
        boolean[] soft = new boolean[0];
        /** They are this frame's. */
        boolean screened;
        int[] tiles = new int[0], trails = new int[0];
        int[] VIEWPORT = new int[4];
        /** Last frame: quads by kind and lays, for the scenario line. */
        int lastLow, lastFull, lastFlushes, lastScene = -1;
        /** This frame drew through the plan (the drain frame's parts follow it). */
        boolean planned;

        void close() {
            FxViews.textures(accum, depth, glass); FxViews.textures(cuts); FxViews.textures(rects);
            FxViews.framebuffers(accumFbo, depthFbo);
            org.lwjgl.system.MemoryUtil.memFree(cutData); org.lwjgl.system.MemoryUtil.memFree(rectData);
        }
    }

    private static State S = new State();

    /** Unpack buffer of the cut and rectangle uploads (0 — not yet made); every view's uploads go through it. */
    private static int unpack;
    static final int RECT_ROW = 1024;
    /** A frame of the warm-up ({@code FxLayer.rehearse}): each program draws, however little. */
    static boolean rehearsing;
    /**
     * Render-thread time of the cut and rectangle uploads: mean and longest per half-pass draw (every view's) over the last
     * whole second; a second without draws reads 0.
     */
    private static long uploadNanos, uploadMax, uploadSince;
    private static int uploadFrames;
    private static double lastUploadMean, lastUploadMax;

    private HalfPass() {}

    /**
     * Where each quad draws, per tile; pure, checked by {@code HalfPassTest}. A tile's cut is the sorted place of its last
     * full-resolution quad (fire, particles, a thin trail; −1 — none). On a tile, a soft quad behind (or at) the cut
     * draws in the frame in order, one in front of it into the target, and the target is laid onto the frame once, after
     * every full-resolution quad: each tile gets its full-resolution quads in order, then its half-resolution smoke in order
     * on top — the layer's order exactly. A quad over tiles with different cuts draws in both, each fragment by its tile.
     * One lay a frame: a lay waits for everything drawn into the target, and laying before each fire inside smoke (35–56
     * lays in a 40-strike raid) cost more than it saved; deciding whole quads instead of tiles chained nearly every soft
     * quad behind some fire to full resolution.
     */
    static final class Plan {
        /**
         * Where a quad draws: frame whole, frame behind the cut, target whole, target in front of the cut, frame after the
         * lay (nearer than every soft quad: glare in the eye, particles at the camera).
         */
        static final int FRAME = 1, FRAME_BEHIND = 2, TARGET = 4, TARGET_FRONT = 8, LATE = 16;
        int tilesX, tilesY;
        /**
         * First sorted place after the last soft quad: the target is laid there, and the quads from it on draw over it
         * in order. Night glare in the eye is the nearest quad of the frame and covers most of it: with the lay at the
         * end, every soft quad behind it stayed at full resolution.
         */
        int late;
        /** Each tile's cut. */
        float[] cut = new float[0];
        /** Tiles holding half-resolution smoke (laid at the end). */
        long[] pending = new long[0];
        boolean any;
        int[] where = new int[0];
        /** Per split quad: bounding rectangles (x0, y0, x1, y1 inclusive) of its tiles behind and in front of their cuts. */
        int[] behind = new int[0], ahead = new int[0];

        void begin(int tilesX, int tilesY) {
            this.tilesX = tilesX;
            this.tilesY = tilesY;
            int count = tilesX * tilesY, words = (count + 63) / 64;
            if (cut.length < count) cut = new float[count];
            if (pending.length < words) pending = new long[words];
            Arrays.fill(cut, 0, count, -1);
            Arrays.fill(pending, 0);
            any = false;
        }

        /**
         * Quads 0..n−1 in the layer's order (far to near), tile rectangles in t (x0, y0, x1, y1 inclusive; x0 > x1 off
         * screen), {@code soft[k]} — may draw at half resolution: fills {@link #where}.
         */
        void classify(boolean[] soft, int[] t, int n) {
            classify(soft, t, null, n);
        }

        /**
         * As {@link #classify(boolean[], int[], int)}, with each quad's trail ({@code trail[k]}: a trail's trail key, 0 — no
         * trail; null — none at all): on every tile one trail draws in one pass ({@link #oneTrailOnePass}).
         */
        void classify(boolean[] soft, int[] t, @Nullable int[] trail, int n) {
            if (where.length < n) {
                where = new int[Math.max(n, 2 * where.length)];
                behind = new int[4 * where.length];
                ahead = new int[4 * where.length];
            }
            late = 0;
            for (int k = 0; k < n; k++) if (soft[k]) late = k + 1;
            for (int k = late; k < n; k++) where[k] = LATE;
            for (int k = 0; k < late; k++) {
                if (soft[k]) continue;
                for (int y = t[4 * k + 1]; y <= t[4 * k + 3]; y++) {
                    for (int x = t[4 * k]; x <= t[4 * k + 2]; x++) cut[y * tilesX + x] = k;
                }
            }
            if (trail != null) oneTrailOnePass(t, trail, n);
            for (int k = 0; k < late; k++) {
                if (!soft[k] || t[4 * k] > t[4 * k + 2]) {
                    where[k] = FRAME;
                    continue;
                }
                boolean back = false, front = false;
                int bx0 = Integer.MAX_VALUE, by0 = Integer.MAX_VALUE, bx1 = -1, by1 = -1;
                int fx0 = Integer.MAX_VALUE, fy0 = Integer.MAX_VALUE, fx1 = -1, fy1 = -1;
                for (int y = t[4 * k + 1]; y <= t[4 * k + 3]; y++) {
                    for (int x = t[4 * k]; x <= t[4 * k + 2]; x++) {
                        int i = y * tilesX + x;
                        if (k <= cut[i]) {
                            back = true;
                            bx0 = Math.min(bx0, x);
                            by0 = Math.min(by0, y);
                            bx1 = Math.max(bx1, x);
                            by1 = Math.max(by1, y);
                        } else {
                            front = true;
                            fx0 = Math.min(fx0, x);
                            fy0 = Math.min(fy0, y);
                            fx1 = Math.max(fx1, x);
                            fy1 = Math.max(fy1, y);
                            pending[i >>> 6] |= 1L << (i & 63);
                        }
                    }
                }
                any |= front;
                where[k] = !front ? FRAME : !back ? TARGET : FRAME_BEHIND | TARGET_FRONT;
                behind[4 * k] = bx0;
                behind[4 * k + 1] = by0;
                behind[4 * k + 2] = bx1;
                behind[4 * k + 3] = by1;
                ahead[4 * k] = fx0;
                ahead[4 * k + 1] = fy0;
                ahead[4 * k + 2] = fx1;
                ahead[4 * k + 3] = fy1;
            }
        }

        boolean laid(int i) {
            return (pending[i >>> 6] & 1L << (i & 63)) != 0;
        }

        /** Per tile (prefix sums, tilesX·tilesY + 1) the trail pieces over it: sorted places and trail keys, place order. */
        private int[] tileStart = new int[0], entryPlace = new int[0], entryTrail = new int[0];
        /** Trails already at full resolution on the tile being settled (a bit per key). */
        private long[] full = new long[0];

        /**
         * One trail, one pass on each tile: where any piece of a trail draws at full resolution on a tile (a thin piece, one behind
         * the tile's cut, one after the lay), the tile's cut moves up to that trail's nearest piece there, so all its pieces
         * on the tile draw in the frame (and every soft quad behind them, the layer's order). A trail's pieces meet edge to
         * edge at their nodes: one piece at half resolution beside its neighbour at full drew the node's edge through the
         * upsampler's bilinear ramp against a sharp one, a thin light line across the trail at every flip (the root of a far
         * column measures 23–30 px against {@link #WIDE}: three flips on one root). Raised this way a trail changes pass only
         * on a tile line, where the upsampler never mixes tiles with different cuts and a tile holds whole half-resolution
         * pixels. Repeated until no cut moves: a raised cut can bring another trail's piece to full resolution.
         */
        private void oneTrailOnePass(int[] t, int[] trail, int n) {
            int count = tilesX * tilesY;
            if (tileStart.length < count + 1) tileStart = new int[count + 1];
            Arrays.fill(tileStart, 0, count + 1, 0);
            int entries = 0;
            for (int k = 0; k < n; k++) {
                if (trail[k] == 0 || t[4 * k] > t[4 * k + 2]) continue;
                for (int y = t[4 * k + 1]; y <= t[4 * k + 3]; y++) {
                    for (int x = t[4 * k]; x <= t[4 * k + 2]; x++) tileStart[y * tilesX + x + 1]++;
                }
            }
            for (int i = 0; i < count; i++) {
                entries += tileStart[i + 1];
                tileStart[i + 1] = entries;
            }
            if (entries == 0) return;
            if (entryPlace.length < entries) {
                entryPlace = new int[Math.max(entries, 2 * entryPlace.length)];
                entryTrail = new int[entryPlace.length];
            }
            // fill in place order: each tile's run then lists its pieces far to near; tileStart[i] walks to tile i's end
            for (int k = 0; k < n; k++) {
                if (trail[k] == 0 || t[4 * k] > t[4 * k + 2]) continue;
                for (int y = t[4 * k + 1]; y <= t[4 * k + 3]; y++) {
                    for (int x = t[4 * k]; x <= t[4 * k + 2]; x++) {
                        int e = tileStart[y * tilesX + x]++;
                        entryPlace[e] = k;
                        entryTrail[e] = trail[k];
                    }
                }
            }
            int words = (maxKey(trail, n) >>> 6) + 1;
            if (full.length < words) full = new long[words];
            for (int i = count - 1; i >= 0; i--) {
                int from = i == 0 ? 0 : tileStart[i - 1], to = tileStart[i];
                if (from == to) continue;
                float c = cut[i];
                while (true) {
                    Arrays.fill(full, 0, words, 0);
                    boolean anyFull = false;
                    for (int e = from; e < to; e++) {
                        int k = entryPlace[e];
                        if (k <= c || k >= late) {
                            full[entryTrail[e] >>> 6] |= 1L << (entryTrail[e] & 63);
                            anyFull = true;
                        }
                    }
                    if (!anyFull) break;
                    float raised = c;
                    for (int e = from; e < to; e++) {
                        int k = entryPlace[e];
                        if (k < late && k > raised && (full[entryTrail[e] >>> 6] & 1L << (entryTrail[e] & 63)) != 0) raised = k;
                    }
                    if (raised == c) break;
                    c = raised;
                }
                cut[i] = c;
            }
        }

        private static int maxKey(int[] trail, int n) {
            int m = 0;
            for (int k = 0; k < n; k++) m = Math.max(m, trail[k]);
            return m;
        }
    }

    /** The half-resolution see-through surfaces ({@link State#glass}); −1 — none made. */
    static int glass() {
        return S.glass;
    }

    /** The half pass can run this frame (shaders loaded, targets not failed, world distance present). */
    private static boolean usable(int scene, int w, int h) {
        return !S.failed && depthShader != null && composite != null && scene >= 0 && w >= 4 && h >= 4;
    }

    /** PassTargets for a w×h frame and the half-resolution world distance from {@code scene}; false — no half pass this frame. */
    private static boolean begin(int scene, int w, int h) {
        if (!usable(scene, w, h)) return false;
        int hw = (w + 1) / 2, hh = (h + 1) / 2;
        int draw = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (hw != S.width || hh != S.height || S.accum < 0) {
            if (S.accum < 0) {
                S.accumFbo = GlStateManager.glGenFramebuffers();
                S.depthFbo = GlStateManager.glGenFramebuffers();
                for (int i = 0; i < S.cuts.length; i++) S.cuts[i] = GlStateManager._genTexture();
                for (int i = 0; i < S.rects.length; i++) S.rects[i] = GlStateManager._genTexture();
            }
            S.accum = PassTargets.texture(S.accum, GL30.GL_RGBA16F, hw, hh, GL11.GL_NEAREST);
            // r: world distance (the soft edge), g: to the nearest surface, see-through or not (the composite's key)
            S.depth = PassTargets.texture(S.depth, GL30.GL_RG32F, hw, hh, GL11.GL_NEAREST);
            S.glass = PassTargets.texture(S.glass, GL11.GL_RGBA8, hw, hh, GL11.GL_NEAREST);
            boolean ok = PassTargets.attach(S.accumFbo, S.accum) && PassTargets.attach(S.depthFbo, S.depth, S.glass);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
            if (!ok) {
                Incoming.LOG.error("Effects layer: half-resolution smoke target {}×{} not created, smoke at full resolution", hw, hh);
                S.failed = true;
                return false;
            }
            S.width = hw;
            S.height = hh;
        }
        // world distance at half resolution, then an empty target
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, S.VIEWPORT);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, S.depthFbo);
        GlStateManager._viewport(0, 0, S.width, S.height);
        RenderSystem.disableBlend();
        int was = RenderSystem.getShaderTexture(1);
        RenderSystem.setShaderTexture(1, scene);
        SceneDepth.bindSee(depthShader);
        fullScreen(depthShader);
        RenderSystem.setShaderTexture(1, was);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, S.accumFbo);
        GlStateManager._colorMask(true, true, true, true);
        GlStateManager._clearColor(0, 0, 0, 1);
        GlStateManager._clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        GlStateManager._viewport(S.VIEWPORT[0], S.VIEWPORT[1], S.VIEWPORT[2], S.VIEWPORT[3]);
        return true;
    }

    private static void fullScreen(ShaderInstance s) {
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0);
        b.addVertex(1, -1, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(-1, 1, 0);
        MeshData mesh = b.build();
        if (mesh == null) return;
        s.setDefaultUniforms(VertexFormat.Mode.QUADS, RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(),
                Minecraft.getInstance().getWindow());
        FxViews.screenSize(s);
        s.apply();
        BufferUploader.draw(mesh);
        s.clear();
    }

    /** The order and the plan of quads nobody draws ({@code StrikeRehearsal}), after the frame's own. */
    static void rehearse(FxQuads q, Matrix4fc viewProjection, int w, int h) {
        int n = q.size();
        if (n == 0) return;
        q.order();
        boolean[] half = new boolean[n];
        int[] at = new int[4 * n], trail = new int[n];
        S.PLAN.begin((w + TILE - 1) / TILE, (h + TILE - 1) / TILE);
        q.screen(viewProjection, w, h, TILE, WIDE, half, at, trail);
        S.PLAN.classify(half, at, trail, n);
    }

    /**
     * Draw the layer's quads (sorted and uploaded, {@link FxQuads#prepare}) onto the bound w×h frame:
     * full-resolution quads and smoke behind its tile's cut onto the frame, smoke in front of it into the target, then the
     * target onto the frame. {@code scene} is the world distance texture; {@code viewProjection} maps the quads'
     * eye-relative vertices to clip space. The layer's state is restored afterwards.
     */
    static void draw(FxQuads q, LayerPrograms s, int scene, Matrix4fc viewProjection, int w, int h) {
        int n = q.size();
        S.lastLow = S.lastFull = S.lastFlushes = 0;
        S.planned = S.screened = false;
        if (n == 0) return;
        Plan plan = S.PLAN;
        if (usable(scene, w, h)) {
            if (S.soft.length < n) {
                S.soft = new boolean[Math.max(n, 2 * S.soft.length)];
                S.tiles = new int[4 * S.soft.length];
                S.trails = new int[S.soft.length];
            }
            plan.begin((w + TILE - 1) / TILE, (h + TILE - 1) / TILE);
            q.screen(viewProjection, w, h, TILE, WIDE, S.soft, S.tiles, S.trails);
            plan.classify(S.soft, S.tiles, S.trails, n);
            S.screened = true;
        }
        // nothing for the target (or no target): the layer as it always drew, without the half pass's fixed cost
        if (!usable(scene, w, h) || !plan.any || !begin(scene, w, h)) {
            q.drawRange(s, 0, n, -1, 0, -1, TILE);
            S.lastFull = n;
            return;
        }
        int main = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, S.VIEWPORT);
        long t0 = System.nanoTime();
        uploadCut(plan);
        uploadRects(plan, n, w, h);
        long t1 = System.nanoTime();
        uploaded(t1 - t0, t1);
        S.planned = true;
        S.lastScene = scene;
        try {
            // the frame's quads in order, then the target's: neither reads the other until the lay. One call each: every
            // quad clips to its rectangle for the pass (empty — dropped before raster), each fragment keeps its tile's side
            int rows = rectRows(n);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main);
            GlStateManager._viewport(S.VIEWPORT[0], S.VIEWPORT[1], S.VIEWPORT[2], S.VIEWPORT[3]);
            layerBlend();
            int late = plan.late;
            q.drawRange(s, 0, late, -1, 1, S.cuts[S.ring], TILE, S.rects[S.ring], 0);
            if (plan.any) {
                GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, S.accumFbo);
                GlStateManager._viewport(0, 0, S.width, S.height);
                // light adds over what is behind, transmittance multiplies
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                        GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                q.drawRange(s, 0, late, S.depth, 2, S.cuts[S.ring], TILE, S.rects[S.ring], rows);
                flush(main, scene);
                S.lastFlushes = 1;
            }
            // nearer than all smoke: over it, in order
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main);
            GlStateManager._viewport(S.VIEWPORT[0], S.VIEWPORT[1], S.VIEWPORT[2], S.VIEWPORT[3]);
            layerBlend();
            q.drawRange(s, late, n, -1, 0, -1, TILE);
            for (int k = 0; k < n; k++) {
                if ((plan.where[k] & (Plan.FRAME | Plan.FRAME_BEHIND | Plan.LATE)) != 0) S.lastFull++;
                if ((plan.where[k] & (Plan.TARGET | Plan.TARGET_FRONT)) != 0) S.lastLow++;
            }
        } finally {
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main);
            GlStateManager._viewport(S.VIEWPORT[0], S.VIEWPORT[1], S.VIEWPORT[2], S.VIEWPORT[3]);
            layerBlend();
        }
    }

    /**
     * Sorted places from..to of the frame's quads in runs for the layer's two programs ({@link LayerPrograms#runs}): a tube counts only where it draws in this pass
     * ({@code split} as in {@link FxQuads#drawRange}), and a stretch without one is worth a program of its own from as many pixels
     * as a quarter of the frame has; {@code pixel}: how many of the frame's one of the pass is across. Another program costs the processor some 20 µs.
     */
    static void runs(FxQuads q, int from, int to, int split, float pixel, LayerPrograms.Run run) {
        if (to <= from) return;
        if (q.tubes() == 0 || !S.screened) {
            run.draw(q.tubes() > 0, from, to);
            return;
        }
        int here = split == 1 ? Plan.FRAME | Plan.FRAME_BEHIND : split == 2 ? Plan.TARGET | Plan.TARGET_FRONT : -1;
        int[] t = S.tiles;
        LayerPrograms.runs(from, to, k -> S.trails[k] != 0 && (S.PLAN.where[k] & here) != 0 && t[4 * k] <= t[4 * k + 2],
                k -> (S.PLAN.where[k] & here) == 0 ? 0 : Math.max(0, t[4 * k + 2] - t[4 * k] + 1) * Math.max(0, t[4 * k + 3] - t[4 * k + 1] + 1),
                rehearsing ? 0 : (int) (S.PLAN.tilesX * S.PLAN.tilesY / 4 * pixel * pixel), run);
    }

    private static void layerBlend() {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
    }

    /** This frame's tile cuts into the next texture of the ring (an upload never waits for a frame still drawing). */
    private static void uploadCut(Plan plan) {
        S.ring = (S.ring + 1) % S.cuts.length;
        int count = plan.tilesX * plan.tilesY;
        if (S.cutData.capacity() < count) {
            MemoryUtil.memFree(S.cutData);
            S.cutData = MemoryUtil.memAllocFloat(count);
        }
        FloatBuffer b = S.cutData;
        b.clear();
        b.put(plan.cut, 0, count).flip();
        if (S.cutW[S.ring] != plan.tilesX || S.cutH[S.ring] != plan.tilesY) {
            PassTargets.texture(S.cuts[S.ring], GL30.GL_R32F, plan.tilesX, plan.tilesY, GL11.GL_NEAREST);
            S.cutW[S.ring] = plan.tilesX;
            S.cutH[S.ring] = plan.tilesY;
        }
        GlStateManager._bindTexture(S.cuts[S.ring]);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        upload(b, plan.tilesX, plan.tilesY, GL11.GL_RED);
    }

    /**
     * b (w×h texels of format, floats) into the bound texture through the unpack buffer: new storage on every call (the
     * driver keeps the old one while the GPU still reads it), the copy itself on the GPU. From client memory the NVIDIA
     * driver held the render thread in the rectangles' upload 14–18 ms a frame (200–340 ms a second) while a 1 Mt front
     * crossed a city camera at 3 km; through the buffer both uploads take 0.03–0.4 ms. The unpack binding returns to 0:
     * other uploads read client memory.
     */
    private static void upload(FloatBuffer b, int w, int h, int format) {
        if (unpack == 0) unpack = GL15.glGenBuffers();
        GlStateManager._glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, unpack);
        GL15.glBufferData(GL21.GL_PIXEL_UNPACK_BUFFER, b, GL15.GL_STREAM_DRAW);
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, w, h, format, GL11.GL_FLOAT, 0L);
        GlStateManager._glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
    }

    private static int rectRows(int n) {
        return (n + RECT_ROW - 1) / RECT_ROW;
    }

    /**
     * Clip rectangles of this frame's quads for both passes into the ring's texture (frame pass in rows from 0, target
     * pass after them): whole, a split quad's tiles on that side, or empty (the quad draws only in the other pass).
     */
    private static void uploadRects(Plan plan, int n, int w, int h) {
        int rows = rectRows(n), floats = 4 * 2 * rows * RECT_ROW;
        if (S.rectData.capacity() < floats) {
            MemoryUtil.memFree(S.rectData);
            S.rectData = MemoryUtil.memAllocFloat(floats);
        }
        FloatBuffer b = S.rectData;
        b.clear();
        for (int pass = 0; pass < 2; pass++) {
            int whole = pass == 0 ? Plan.FRAME : Plan.TARGET;
            int[] side = pass == 0 ? plan.behind : plan.ahead;
            for (int k = 0; k < n; k++) {
                int where = plan.where[k];
                if ((where & whole) != 0) {
                    b.put(-2).put(-2).put(2).put(2);
                } else if (where == (Plan.FRAME_BEHIND | Plan.TARGET_FRONT)) {
                    b.put(2f * side[4 * k] * TILE / w - 1).put(2f * side[4 * k + 1] * TILE / h - 1)
                            .put(2f * Math.min((side[4 * k + 2] + 1) * TILE, w) / w - 1).put(2f * Math.min((side[4 * k + 3] + 1) * TILE, h) / h - 1);
                } else {
                    b.put(2).put(2).put(-2).put(-2);
                }
            }
            while (b.position() < 4 * (pass + 1) * rows * RECT_ROW) b.put(0);
        }
        b.flip();
        if (S.rectRows[S.ring] < 2 * rows) {
            int size = Math.max(2 * rows, 2 * S.rectRows[S.ring]);
            PassTargets.texture(S.rects[S.ring], GL30.GL_RGBA32F, RECT_ROW, size, GL11.GL_NEAREST);
            S.rectRows[S.ring] = size;
        }
        GlStateManager._bindTexture(S.rects[S.ring]);
        upload(b, RECT_ROW, 2 * rows, GL11.GL_RGBA);
    }

    /** Lay the target onto the frame over the tiles holding its smoke (rows of adjacent tiles as one rectangle). */
    private static void flush(int main, int scene) {
        ShaderInstance c = composite;
        Plan plan = S.PLAN;
        int fw = S.VIEWPORT[2], fh = S.VIEWPORT[3];
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main);
        GlStateManager._viewport(S.VIEWPORT[0], S.VIEWPORT[1], S.VIEWPORT[2], S.VIEWPORT[3]);
        RenderSystem.enableBlend();
        // frame × transmittance + smoke light; the frame's alpha stays
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.SRC_ALPHA,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        for (int y = 0; y < plan.tilesY; y++) {
            for (int x = 0; x < plan.tilesX; ) {
                if (!plan.laid(y * plan.tilesX + x)) {
                    x++;
                    continue;
                }
                int from = x;
                while (x < plan.tilesX && plan.laid(y * plan.tilesX + x)) x++;
                float x0 = 2f * from * TILE / fw - 1, x1 = 2f * Math.min(x * TILE, fw) / fw - 1;
                float y0 = 2f * y * TILE / fh - 1, y1 = 2f * Math.min((y + 1) * TILE, fh) / fh - 1;
                b.addVertex(x0, y0, 0);
                b.addVertex(x1, y0, 0);
                b.addVertex(x1, y1, 0);
                b.addVertex(x0, y1, 0);
            }
        }
        MeshData mesh = b.build();
        if (mesh == null) return;
        if (c == null) {
            mesh.close();
            return;
        }
        int t0 = RenderSystem.getShaderTexture(0), t1 = RenderSystem.getShaderTexture(1), t2 = RenderSystem.getShaderTexture(2),
                t3 = RenderSystem.getShaderTexture(3);
        RenderSystem.setShaderTexture(0, S.accum);
        RenderSystem.setShaderTexture(1, S.depth);
        RenderSystem.setShaderTexture(2, scene);
        RenderSystem.setShaderTexture(3, S.cuts[S.ring]);
        c.safeGetUniform("HalfTile").set((float) TILE);
        c.setDefaultUniforms(VertexFormat.Mode.QUADS, RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(),
                Minecraft.getInstance().getWindow());
        // like every full-frame pass of the layer: the frame's depth is not the composite's business
        RenderSystem.disableDepthTest();
        c.apply();
        BufferUploader.draw(mesh);
        c.clear();
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderTexture(0, t0);
        RenderSystem.setShaderTexture(1, t1);
        RenderSystem.setShaderTexture(2, t2);
        RenderSystem.setShaderTexture(3, t3);
    }

    /**
     * Drain frame ({@link LayerTimes}): each part of the layer alone as this frame drew it — its quads in the frame behind
     * their tiles' cuts, the rest into the target, laid onto the frame; samples of the target count four frame pixels.
     * false — this frame drew no half-resolution smoke (the parts draw as usual).
     */
    static boolean drawParts(FxQuads q, LayerPrograms s, LayerTimes.PartClock clock) {
        if (!S.planned) return false;
        int n = q.size(), rows = rectRows(n);
        int main = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int[][] runs = q.partRuns();
        clock.start();
        try {
            for (int p = 0; p < runs.length; p++) {
                int[] r = runs[p];
                int quads = 0;
                boolean target = false;
                for (int i = 0; i < r.length; i += 2) {
                    quads += r[i + 1];
                    for (int k = r[i]; k < r[i] + r[i + 1] && !target; k++) target = (S.PLAN.where[k] & (Plan.TARGET | Plan.TARGET_FRONT)) != 0;
                }
                int[] before = clip(r, 0, S.PLAN.late), after = clip(r, S.PLAN.late, n);
                ShaderInstance program = FxQuads.program(s, p);
                clock.begin(p);
                GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main);
                GlStateManager._viewport(S.VIEWPORT[0], S.VIEWPORT[1], S.VIEWPORT[2], S.VIEWPORT[3]);
                layerBlend();
                q.passBegin(program, -1, 1, S.cuts[S.ring], TILE, S.rects[S.ring], 0);
                FxQuads.multiDraw(before);
                q.passEnd(program, S.rects[S.ring]);
                q.passBegin(program, -1, 0, -1, TILE, -1, 0);
                FxQuads.multiDraw(after);
                q.passEnd(program, -1);
                clock.half(p);
                GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, S.accumFbo);
                GlStateManager._viewport(0, 0, S.width, S.height);
                GlStateManager._clearColor(0, 0, 0, 1);
                GlStateManager._clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                        GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                q.passBegin(program, S.depth, 2, S.cuts[S.ring], TILE, S.rects[S.ring], rows);
                FxQuads.multiDraw(before);
                q.passEnd(program, S.rects[S.ring]);
                clock.halfDone(p);
                if (target) flush(main, S.lastScene);
                clock.end(p, quads, r.length / 2);
            }
        } finally {
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main);
            GlStateManager._viewport(S.VIEWPORT[0], S.VIEWPORT[1], S.VIEWPORT[2], S.VIEWPORT[3]);
            layerBlend();
        }
        return true;
    }

    /** Runs r (pairs start, length) cut to sorted places [from, to). */
    private static int[] clip(int[] r, int from, int to) {
        int[] out = new int[r.length];
        int m = 0;
        for (int i = 0; i < r.length; i += 2) {
            int a = Math.max(r[i], from), b = Math.min(r[i] + r[i + 1], to);
            if (b <= a) continue;
            out[m++] = a;
            out[m++] = b - a;
        }
        return Arrays.copyOf(out, m);
    }

    /** One draw's uploads took nanos, ending at now (System.nanoTime). */
    static void uploaded(long nanos, long now) {
        second(now);
        uploadNanos += nanos;
        uploadMax = Math.max(uploadMax, nanos);
        uploadFrames++;
    }

    /** Close the window once a second has passed since it opened (from a draw or from the line itself). */
    static void second(long now) {
        if (now - uploadSince < 1_000_000_000L) return;
        lastUploadMean = uploadFrames == 0 ? 0 : uploadNanos / 1e6 / uploadFrames;
        lastUploadMax = uploadMax / 1e6;
        uploadNanos = uploadMax = uploadFrames = 0;
        uploadSince = now;
    }

    /** For the scenario line. */
    static String describe() {
        return describe(System.nanoTime());
    }

    static String describe(long now) {
        second(now);
        return String.format(java.util.Locale.ROOT, "half-resolution smoke %d quads, full %d (a quad over both kinds of tiles counts in each), lays %d, "
                + "uploads %.3f ms a draw (longest %.3f, all views)", S.lastLow, S.lastFull, S.lastFlushes, lastUploadMean, lastUploadMax);
    }

    /** Saved only for secondary views; swapping leaves the primary draw path and operation order unchanged. */
    public static final class ViewState {
        private State own = new State();

        void close() { own.close(); }

        public void swap() {
            State now = S;
            S = own;
            own = now;
        }
    }
}
