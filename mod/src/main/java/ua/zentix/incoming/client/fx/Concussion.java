package ua.zentix.incoming.client.fx;

import com.google.gson.JsonSyntaxException;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.logging.LogUtils;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.slf4j.Logger;
import ua.zentix.base.api.sound.Exposure;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.TickTime;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.BodySway;
import ua.zentix.incoming.nuclear.model.ConcussionDose;
import ua.zentix.incoming.nuclear.model.HearingModel;
import ua.zentix.incoming.nuclear.model.ShockAtBody;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Screen concussion — <b>presentation</b> (visual principle: the image is presentation, facts stay unchanged): a deafening wave
 * muddles the image for a second or two — blur, lost colour, dark edges. It starts, grows and fades by the model
 * ({@link ConcussionDose}: dose by the front at the head, hearing threshold shift and head motion; below threshold — 0; time
 * response from front arrival and its duration); the appearance — blur, greyness, edges — is presentation here.
 * <p>
 * Blur follows the response cubed, so it leaves earlier (by one second) than greyness and dark edges; greyness preserves bright
 * colour (fire, sky): the surroundings dim, rather than the blast itself. Salvo hits add as fractions:
 * 1 − Π(1 − response), capped at full strength. Strength — {@code screen_effects} setting × vanilla Distortion Effects
 * (Distortion Effects).
 * <p>
 * Drawn by a GUI layer below the HUD ({@link #render}) — a vanilla post-processing pass ({@link PostChain}, like menu
 * background blur) with one custom program {@code incoming:concussion}: two Gaussian passes along the axes, the second with colour loss
 * and dark edges. A wide blur ({@link #WIDE_PX}) leaves nothing finer than two pixels: it is made at half the size and only laid on the frame at
 * full ({@link Wide}), the same picture by a seventh of the reads. Like vanilla overlays (pumpkin, portal), hidden with F1.
 */
public final class Concussion {
    private static final Logger LOG = LogUtils.getLogger();
    /** Post-processing pass. */
    private static final net.minecraft.resources.ResourceLocation CHAIN = Incoming.id("shaders/post/concussion.json");
    /** Full-level blur — Gaussian σ, pixels at frame height 1080 (scales with frame height). Presentation. */
    static final double BLUR_PX = 5;
    /** Full-level colour loss: fraction toward grey of the same luminance (less for bright colours, shader). Presentation. */
    static final double GREY = 0.7;
    /** Full-level dark edges: fraction of light lost at frame corners. Presentation. */
    static final double EDGE = 0.55;
    /** Below this level the screen stays unchanged: no blur, greyness and edges below a display step (1/255) everywhere. */
    static final double FLOOR = 5e-3;
    /** From this blur on, σ in the frame's pixels, it is made at half the size. */
    static final double WIDE_PX = 2;
    /** Variance, pixels², that going to half the size and back adds by itself ({@link #halved}). */
    static final double HALVING = 0.92;
    /** Beyond this simultaneous hit count the oldest is removed (level is a sum of fractions; its cap stays unchanged). */
    private static final int HITS_MAX = 16;

    /** One hit: from {@code from} (fractional client ticks) — front arrival at the body; dose 0..1, response duration, s. */
    private record Hit(double from, double dose, double seconds) {}

    private static final List<Hit> HITS = new ArrayList<>();
    private static long ticks;
    /** Last hit (client scenario line). */
    private static String last = "-";
    @Nullable
    private static PostChain chain;
    @Nullable
    private static Wide wide;
    /** Pass creation failed (missing shader): do not retry every frame until a resource reload. */
    private static boolean broken;
    private static int width, height;

    private Concussion() {}

    /**
     * Front reached the body: concussion dose {@code dose} (0..1, {@link ConcussionDose#dose}), {@code late} — ticks
     * since it passed the body (0..1). Returns response duration, s (0 — no dose).
     */
    public static double hit(double dose, double late) {
        double d = Mth.clamp(dose, 0, 1);
        if (!(d > 0)) return 0;
        double seconds = ConcussionDose.durationSeconds(d);
        if (!(seconds > 0)) return 0;
        if (HITS.size() >= HITS_MAX) HITS.remove(0);
        HITS.add(new Hit(ticks - Mth.clamp(late, 0, 1), d, seconds));
        last = String.format(Locale.ROOT, "dose %.3f for %.2f s", d, seconds);
        return seconds;
    }

    /**
     * Conventional blast front at the body ({@link BlastHit}): dose from head front {@code shock}, hearing threshold shift
     * {@code shiftDb} and head motion {@code head} (body and neck, {@link BodySway}; null — no body sway), {@code late} —
     * ticks since it passed the body. Returns the dose.
     */
    static double front(ShockAtBody shock, double shiftDb, @Nullable BodySway.Motion head, double late) {
        double dose = ConcussionDose.dose(shock, shiftDb, head == null ? 0 : headPeak(head));
        hit(dose, late);
        return dose;
    }

    /**
     * Front of the nuclear burst {@code d} at the body {@code body}, seen at {@code now} ticks of the burst, by the same law: {@code headRadians} — how
     * far the wave leaned the head. Returns the dose.
     */
    public static double front(Detonation d, Vec3 body, double headRadians, double now) {
        double slant = body.distanceTo(d.burst());
        ShockAtBody shock = NearLitter.nuclear(d, body, slant);
        double dose = ConcussionDose.dose(shock, HearingModel.shift(Exposure.of(shock.pressurePa(), shock.positiveSeconds())), headRadians);
        hit(dose, now - d.arrivalTicks(slant));
        return dose;
    }

    /** Maximum head rotation, rad: body lean and neck-mounted head motion added at the same samples. */
    static double headPeak(BodySway.Motion m) {
        double peak = 0;
        double[] body = m.body(), neck = m.neck();
        for (int i = 0; i < body.length; i++) peak = Math.max(peak, Math.abs(body[i] + (neck != null && i < neck.length ? neck[i] : 0)));
        return peak;
    }

    /** Concussion level 0..1 at time {@code t} ticks: combined response of all hits, 1 − Π(1 − response). */
    static double level(double t) {
        double clear = 1;
        for (Hit h : HITS) clear *= 1 - Mth.clamp(ConcussionDose.strength(h.dose, (t - h.from) / 20), 0, 1);
        return 1 - clear;
    }

    /**
     * Screen effects at {@code level} (already multiplied by settings) and frame height {@code frameHeight} px:
     * {blur σ, px; grey fraction; corner darkness fraction}.
     */
    static double[] look(double level, int frameHeight) {
        double l = Mth.clamp(level, 0, 1);
        return new double[]{BLUR_PX * l * l * l * frameHeight / 1080.0, GREY * l, EDGE * l};
    }

    /** σ of the passes at half the size, in their own pixels, that together with the halving blur the frame by {@code sigma} pixels. */
    static double halved(double sigma) {
        return Math.sqrt(Math.max(0, sigma * sigma - HALVING)) / 2;
    }

    /** Texture reads a pixel of the frame costs at blur {@code sigma}, all passes together (the loop of {@code concussion.fsh}). */
    static double reads(double sigma) {
        return sigma >= WIDE_PX ? (1 + 2 * along(halved(sigma))) / 4.0 + 1 : 2 * along(sigma);
    }

    private static int along(double sigma) {
        return sigma < 0.2 ? 1 : 1 + 2 * (((int) Math.ceil(3 * sigma) + 1) / 2);
    }

    /** Settings multiplier: {@code screen_effects} × vanilla Distortion Effects. */
    static double strength(double screenEffects, double distortion) {
        return Mth.clamp(screenEffects, 0, 1) * Mth.clamp(distortion, 0, 1);
    }

    /** Last hit and current level (client scenario line). */
    public static String describe() {
        return String.format(Locale.ROOT, "%s level %.3f", last, level(ticks));
    }

    public static void tick() {
        ticks++;
        HITS.removeIf(h -> (ticks - h.from) / 20 >= h.seconds);
    }

    public static void reset() {
        HITS.clear();
        ticks = 0;
        last = "-";
    }

    /** GUI layer below the HUD. */
    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        boolean ready = broken || chain != null && main.width == width && main.height == height;
        if (HITS.isEmpty() && ready) return;
        double k = strength(IncomingConfig.CLIENT.screenEffects.get(), mc.options.screenEffectScale().get());
        if (!(k > 0)) return;
        double level = k * level(TickTime.at(ticks, delta.getGameTimeDeltaPartialTick(false)));
        // the pass and its frame-sized buffer are made, and it is drawn once at level 0 (the picture stays as it is), on
        // entering the world: made in the frame of the first hit, they lengthened the very frame of the blast
        if (level < FLOOR) {
            if (ready) return;
            level = 0;
        }
        PostChain post = chain(mc, main);
        if (post == null) return;
        double[] look = look(level, main.height);
        // flush everything the GUI already drew below this layer (camera overlays) into the frame before the pass: blur it too
        g.flush();
        if (look[0] >= WIDE_PX && wide != null) {
            wide.draw(main, look);
        } else {
            post.setUniform("Radius", (float) look[0]);
            post.setUniform("Grey", (float) look[1]);
            post.setUniform("Edge", (float) look[2]);
            post.process(delta.getGameTimeDeltaTicks());
            if (!ready && wide != null) wide.warm(main);
        }
        // the view too: the half-sized passes left theirs
        main.bindWrite(true);
    }

    /** Post-processing pass for frame {@code main} (created on entering the world, sized with the frame); null — creation failed. */
    @Nullable
    private static PostChain chain(Minecraft mc, RenderTarget main) {
        if (chain == null && !broken) {
            try {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, CHAIN);
                width = height = -1;
            } catch (IOException | JsonSyntaxException e) {
                broken = true;
                LOG.warn("Concussion on screen is off: {} did not load", CHAIN, e);
            }
        }
        if (chain != null && (main.width != width || main.height != height)) {
            width = main.width;
            height = main.height;
            chain.resize(width, height);
            if (wide != null) wide.close();
            wide = null;
            try {
                wide = new Wide(mc.getResourceManager(), main);
            } catch (IOException e) {
                LOG.warn("The wide blur of the concussion is made at full size: its passes did not load", e);
            }
        }
        return chain;
    }

    /**
     * The passes of a wide blur: step across and up, in pixels of what the pass reads, and whether it is the last. First the frame halved, two pixels to one by one read: a blur that
     * read the frame itself in steps of two would pass over every other pair of pixels, and thin lines came out as combs.
     */
    static final float[][] WIDE_PASSES = {{0, 0, 0}, {1, 0, 0}, {0, 1, 0}, {0, 0, 1}};

    /** A wide blur by the same program: the frame halved, across and up at that size, then once over the frame with the colour loss and the edges. */
    private static final class Wide implements AutoCloseable {
        private final RenderTarget one, two;
        private final List<PostPass> passes = new ArrayList<>();

        Wide(ResourceManager manager, RenderTarget main) throws IOException {
            int w = (main.width + 1) / 2, h = (main.height + 1) / 2;
            one = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            two = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            one.setFilterMode(GL11C.GL_LINEAR);
            two.setFilterMode(GL11C.GL_LINEAR);
            RenderTarget[] way = {main, one, two, one, main};
            try {
                for (int i = 0; i < WIDE_PASSES.length; i++) {
                    PostPass p = new PostPass(manager, "incoming:concussion", way[i], way[i + 1], true);
                    passes.add(p);
                    p.setOrthoMatrix(new Matrix4f().setOrtho(0, way[i + 1].width, 0, way[i + 1].height, 0.1f, 1000));
                    p.getEffect().safeGetUniform("BlurDir").set(WIDE_PASSES[i][0], WIDE_PASSES[i][1]);
                    p.getEffect().safeGetUniform("Final").set(WIDE_PASSES[i][2]);
                    p.getEffect().safeGetUniform("Radius").set(0f);
                }
            } catch (IOException | RuntimeException e) {
                close();
                throw e;
            }
        }

        void draw(RenderTarget main, double[] look) {
            for (int i = 1; i <= 2; i++) passes.get(i).getEffect().safeGetUniform("Radius").set((float) halved(look[0]));
            PostPass lay = passes.getLast();
            lay.getEffect().safeGetUniform("Grey").set((float) look[1]);
            lay.getEffect().safeGetUniform("Edge").set((float) look[2]);
            warm(main);
            lay.process(0);
        }

        /** The passes that do not touch the frame. */
        void warm(RenderTarget main) {
            main.setFilterMode(GL11C.GL_LINEAR);
            passes.get(0).process(0);
            main.setFilterMode(GL11C.GL_NEAREST);
            passes.get(1).process(0);
            passes.get(2).process(0);
        }

        @Override
        public void close() {
            passes.forEach(PostPass::close);
            one.destroyBuffers();
            two.destroyBuffers();
        }
    }

    /** Resource reload (F3+T, pack change): rebuild the pass from new shaders. */
    public static final ResourceManagerReloadListener RELOAD = (ResourceManager manager) -> {
        if (chain != null) chain.close();
        if (wide != null) wide.close();
        chain = null;
        wide = null;
        broken = false;
    };
}
