package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.GlUtil;
import com.mojang.blaze3d.shaders.ProgramManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import ua.zentix.incoming.client.nuclear.NukeBallSurface;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.nuclear.MushroomField;
import ua.zentix.incoming.compat.FlashbackReplay;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;

/**
 * Post-shock pall as a volume, in three effects layer passes (before particle quads):
 * <ol>
 *     <li>{@code fx_pall} — one ray per reduced-resolution frame pixel (half or quarter, {@link Quality}) through the detonation's
 *     fire-zone haze ({@code client/nuclear/PallField}: radial table) × 3D noise ({@link VolumeNoise}); step origin
 *     shifted by blue noise ({@link BlueNoise}) and between frames;</li>
 *     <li>{@code fx_pall_resolve} — temporal accumulation: reproject history by world depth behind the pixel, clamp to
 *     neighbouring values (grain fades, without motion trails);</li>
 *     <li>{@code fx_pall_composite} — composite: pall light plus the world behind it, attenuated and shadowed by the pall (shadow from the
 *     noiseless field at each pixel); upsample by world-distance similarity weights (sharp building
 *     edges).</li>
 * </ol>
 * Layer quads then draw with their share of pall in front ({@code fx.vsh}: same field and table, without
 * noise). The ground dust, spray and base surge are not the pall's: {@link DustWallPass} draws them, and the composite inserts
 * its output.
 * <p>
 * Above a burning city, the same passes draw the firestorm ({@code client/nuclear/FireStorm}): each detonation slot has a
 * fire map ({@link Fire}, RGBA16F source cells with mip levels — clusters of light and smoke sources):
 * rays draw smoke columns, upward glow on pall and smoke, fire whirls; composite draws flames on city surfaces
 * (by world distance behind the pixel, including Distant Horizons LOD); layer quads receive firelight from below.
 * <p>
 * Same rays draw frame mushrooms as volumes ({@code mushroom.glsl}, {@code client/nuclear/MushroomField}): mushroom table
 * (RGBA32F, one mushroom row and one black-body light row) shared by rays, accumulation (reprojection by mushroom distance) and layer
 * quads (mushroom occlusion in front of the particle). Mushroom draws even without pall or with pall disabled in settings (then at
 * LOW): no other mushroom renderer.
 * <p>
 * By day mushrooms shadow the world: shadow map before rays ({@code fx_mush_shadow}, tile
 * {@link MushroomField#SHADOW}² per mushroom in a plane perpendicular to the sun: sunlight fraction transmitted to three
 * heights, as direct beam and forward scattering); composite samples it at each world pixel ({@code fx_pall_composite}).
 * <p>
 * Custom textures — three reduced-resolution frames (RGBA16F), 128×2 table, 256×5 mushroom table (RGBA32F), 128×512 mushroom shadow
 * map (RGBA16F, 0.5 MB), noise 64³ (RG8) and 64² (R8): together under 2.5 MB at 1080p; fire maps up to 0.7 MB per slot (side up to 256 cells), terrain/water/ground maps under the pall — 128 KB per slot. Noise computed in the background on the first
 * detonation (about one second); no pall until ready.
 * <p>
 * Detail holds its own budget ({@link Detail}): GPU pass times measured by OpenGL timestamps, read after
 * a few frames (no waiting); while above the setting's budget ({@link Quality#budget}), step count and rays per frame
 * decrease ({@link #LADDER}, down to the LOW setting); with headroom, detail returns toward the setting. In client scenarios
 * and Flashback video export, frames are not real-time: a slow frame costs nothing there, so detail always
 * follows the setting ({@link Detail#pin}). {@code SCENARIO pall} line — {@link #describe}.
 */
public final class PallPass {
    /** Radial table nodes (texture width). */
    public static final int WIDTH = 128;
    /** Table rows: the haze of two detonations ({@code PallField.row}). */
    public static final int ROWS = 2 * ua.zentix.incoming.client.nuclear.PallField.ROWS;
    /**
     * 3D noise texture unit: after the twelve 2D units bound by {@code ShaderInstance}
     * ({@code Sampler0}–{@code Sampler11}).
     */
    private static final int NOISE_UNIT = 12;
    /** Maximum accumulation reprojection distance in blocks (sky behind the pall). */
    private static final float REPROJECT_MAX = 600;
    /** Eye displacement beyond this in one frame invalidates history (teleport, projectile camera). */
    private static final double JUMP = 30;
    /**
     * History weight at a pixel taking a new ray (temporal accumulation, {@code fx_pall_resolve}), interleaved or not: a pixel
     * averages about ten of its own jittered rays. With interleave n a pixel takes a ray only every n² frames; giving that ray
     * the weight of n² ordinary frames instead (0.9^16 = 0.19 at n = 4) left a pixel showing nearly a single ray — grain on thin
     * cloud edges against the sky (laptop frames 07.11: noise p95 10 against 3–4 without interleave; 0.9: 3–4). A change the
     * neighbour bounds do not catch takes 10·n² frames.
     */
    private static final double HISTORY = 0.9;

    /**
     * Near pall volume ({@code pall.glsl}: {@code froxelNear}; {@code fx_pall_froxel}, {@code fx_pall_froxel_sum}): view-axis
     * depth of its far boundary and of its first slice boundary, blocks. The dust a player stands in is a screen-aligned volume
     * of {@code PALL_FROXEL_SLICES} slices to this depth, as engines draw fog around the camera; rays draw only the pall
     * beyond it. Rays drawing it too, at half resolution with screen-space history (a sixteenth of the rays per frame on
     * Artem's laptop), showed a lattice that burned in on a still view, rims around blocks and half-second trails behind trees
     * as the view turned (08.11). Slices grow by (256 / 1)^(1/64) = 1.09: a slice is a tenth of its distance deep, 25 blocks
     * at the far boundary, where a cell at 8 pixels of a 1600-pixel frame is 1.7 blocks wide.
     */
    static final float VOLUME_FAR = 256, VOLUME_NEAR = 1;
    /** Client scenarios: false lays see-through surfaces' pall as without hero volumes (the A/B of fx_pall_composite mediumTo). */
    public static boolean heroesSeen = true;
    /** Slices and atlas columns (pall.glsl: {@code PALL_FROXEL_SLICES}, {@code PALL_FROXEL_COLUMNS}). */
    static final int VOLUME_SLICES = 64, VOLUME_COLUMNS = 8;
    /** Current point's share of a volume cell each frame (the rest is the cell's reprojected value): about ten points per cell. */
    static final float VOLUME_CURRENT = 0.1f;

    /**
     * Pall quality setting — finest {@link #LADDER} rung: frame downscale factor, steps per ray and ray interleave. LOW
     * costs what the former LOW (quarter frame, 20 steps) did: half frame, a quarter of its rays per frame.
     */
    public enum Quality {
        OFF(0, 0, 1, 0, 0, 0, 0), LOW(2, 22, 2, 16, 7, 3, 2), MEDIUM(2, 28, 1, 12, 15, 5, 4), HIGH(2, 48, 1, 8, 24, 8, 4);

        final int factor, steps, interleave;
        /** Near volume cell width in full-frame pixels ({@link #VOLUME_FAR}). */
        final int tile;
        /**
         * GPU budget in ms for the whole volume. Calibration on the RTX 4060 Laptop at 2560×1600 uses pall-only
         * timings in a 150 kt firestorm: LOW 2.5–6.1 ms, MEDIUM 6.2–12.5, HIGH 4.8–19.2 (PallDetailTest).
         * The dust wave's pass also contributes to each measured window when it is in view.
         */
        final double budget;
        /**
         * GPU budget in ms for a frame whose pall holds only the conventional blast cloud volumes ({@link Frame#heroesOnly}): their
         * frame cost justified by what they show (Artem 02.12: a small cost for volume smoke is fine, the FPS must be justified)
         * against main's puffs at 2.7–4.6 ms of the whole layer at 100 strikes (scene bench, 2560×1600) (est.).
         */
        final double heroBudget;
        /**
         * Density samples a pixel of the conventional volumes takes in all, per ray step of the rung ({@code hero.glsl}
         * {@code PallHeroBudget}); past them every crossing takes a bounded cost: a lower setting is cheaper on every rung, the
         * floor included. MEDIUM and HIGH keep the whole-life volumes' own four (at 2 a raid's street drew the crowd's two samples
         * where the four drew its clouds: speckle and a denser haze in exported frames, which follow the setting's rung); the rungs
         * below LOW take half ({@link #draw}).
         */
        final double heroSamples;

        Quality(int factor, int steps, int interleave, int tile, double budget, double heroBudget, double heroSamples) {
            this.factor = factor;
            this.steps = steps;
            this.interleave = interleave;
            this.tile = tile;
            this.budget = budget;
            this.heroBudget = heroBudget;
            this.heroSamples = heroSamples;
        }

        /** {@link #LADDER} rung for this quality (OFF — −1). */
        int step() {
            for (int i = 0; i < LADDER.length; i++) {
                if (LADDER[i].factor == factor && LADDER[i].steps == steps && LADDER[i].interleave == interleave) return i;
            }
            return -1;
        }
    }

    /**
     * Detail rung: ray frame downscale factor, steps per ray and interleave n — each frame traces one ray pixel of every
     * n × n block, the others keep their reprojected history ({@code fx_pall_resolve}): a still frame is the same,
     * changes reach every pixel within n² frames. {@code volume}: the near volume's cells take a new point every
     * {@code volume}-th frame, in turn, at the share that keeps the cell's time constant ({@link #volumeShare}), and keep their
     * reprojected value between ({@code fx_pall_froxel}).
     */
    record Step(int factor, int steps, int interleave, int wallDiv, int wallSteps, int volume) {
        /** Relative frame cost: rays — pixels / (factor · interleave)², each with its steps. */
        double cost() {
            return steps / (double) (factor * factor * interleave * interleave);
        }

        double wallPixels() {
            return 1.0 / (wallDiv * wallDiv);
        }

        double wallCost() {
            return wallSteps * wallPixels();
        }

        /**
         * Relative cost of the near volume's medium pass for the setting's cell width {@code base}: its cells on this rung
         * ({@link #volumeTile}), a cell's reprojection and its turn test every frame ({@link #VOLUME_KEEP}), the evaluation every
         * {@code volume}-th frame.
         */
        double volumeCost(int base) {
            double cells = (double) base / volumeTile(base);
            return cells * cells * (VOLUME_KEEP + (1 - VOLUME_KEEP) / volume);
        }

        /**
         * Near volume cell width on this rung for the setting's {@code base}: the floor rungs (a quarter of the slices a frame)
         * take cells a third wider (MEDIUM 12 → 16 px, HIGH 8 → 11, LOW 16 → 21: about (3/4)² of the cells)
         */
        int volumeTile(int base) {
            return volume >= 4 ? Math.round(base * 4f / 3f) : base;
        }

        /** Log form: {@code 1/2 × 28 steps}, with {@code , rays 1/4 per frame} when interleaved. */
        String describe() {
            return String.format(Locale.ROOT, "1/%d × %d steps%s%s", factor, steps, interleave > 1 ? ", rays 1/" + interleave * interleave + " per frame" : "",
                    volume > 1 ? ", near volume 1/" + volume + " per frame" : "");
        }
    }


    /**
     * Near volume cost share that every cell pays every frame (reprojection, turn): at Artem's Zearth scene (+165 s) a quarter of
     * the slices a frame cost 2.44–2.49 ms against 5.28 for all of them, MEDIUM (0.29); 5.1–5.2 against 12.2, HIGH (0.23).
     */
    static final double VOLUME_KEEP = 0.3;

    /** A near-volume cell's share for its new point when it takes one every {@code n}-th frame: the same e-fold time per frame. */
    static float volumeShare(int n) {
        return (float) (1 - Math.pow(1 - VOLUME_CURRENT, n));
    }

    /**
     * Detail rungs from HIGH down: each costs 0.5 to 0.85 of the previous one. Rays thin out by interleave before the
     * frame coarsens: the same rays per frame at half frame and n = 2 as at quarter frame, but a still view keeps the
     * half-frame detail. Step count and interleave change without a new history. The frame never drops below half: rungs
     * at a third and a quarter of the frame (Artem's laptop 08.11, 2560×1600: 1–3 ms) drew distant ridges as stairs of
     * 8–16-pixel blocks and grain on everything far. Rays never thin below n = 2: rungs with a ninth or a sixteenth of the
     * rays per frame (n = 3, 4) drew the cellular lattice that burns in when the view stands still (each untraced pixel pulled
     * toward its block's bounds for n² frames; Artem 08.11, measured |dL| ×4.3 from n = 1 to the floor). The settings' own
     * rungs (HIGH 0, MEDIUM 2, LOW 8) keep their pictures; below LOW the rays and the dust march take fewer steps, the near volume updates a
     * quarter of its slices a frame:
     * at Artem's Zearth scene (28.11, MEDIUM, 2560×1600, +165 s) the old floor cost 27 ms against the 15 ms budget, 19 of
     * them in parts no rung touched.
     */
    static final Step[] LADDER = {
            rung(0, 48, 1, 1), rung(1, 36, 1, 1), rung(2, 28, 1, 1),
            rung(3, 22, 1, 1), rung(4, 64, 2, 1), rung(5, 48, 2, 1),
            rung(6, 36, 2, 1), rung(7, 28, 2, 1), rung(8, 22, 2, 1),
            rung(9, 16, 2, 4), rung(10, 12, 2, 4)
    };

    // Keep the preset pictures. Interpolate the step cap by rung distance between HIGH (0), MEDIUM (2) and LOW (8); below LOW
    // 8 fewer a rung.
    private static Step rung(int index, int raySteps, int interleave, int volume) {
        int steps = index <= 2 ? 128 - index * (128 - 104) / 2 : index <= 8 ? 104 - Math.round((index - 2) * (104 - 96) / 6f) : 96 - 8 * (index - 8);
        // (the last rung marches the dust at a seventh: 2.83 → 2.26 ms at Artem's Zearth scene, +165 s held)
        int divisor = index < 2 ? 4 : index <= 5 ? 5 : index <= 9 ? 6 : 7;
        return new Step(2, raySteps, interleave, divisor, steps, volume);
    }

    /**
     * Ray pixel of each n × n block per frame, in turn (n = 1–2): far apart in consecutive frames (ordered dither), so a
     * moving edge refreshes evenly.
     */
    static final int[][] ORDER = {{0}, {0, 3, 1, 2}};

    /**
     * Detail rung by GPU pass time: above the setting's budget ({@link Quality#budget}) over two consecutive half-second averages
     * (each with at least four measurements; one window above {@link #FAR_OVER} budgets is enough) — switch to a rung estimated to
     * fit; headroom — one rung up if its estimated cost is at most {@link #UP_SHARE} of budget for two consecutive windows and
     * {@link #HOLD_NS} has passed since the last change (four times longer after an increase immediately followed by a decrease).
     * Estimates scale pall rays by samples, wall rays by samples, wall resolve by pixels and the near volume's medium pass by its
     * slices a frame ({@link Step#volumeCost}). The sums, accumulation and composites do not depend on the rung, and scaling them
     * too kept a dropped rung down for minutes (laptop 08.11). No higher than the setting and no lower than the last rung; pinned ({@link #pin}) — setting rung, unaffected by
     * measurements. No world or OpenGL — unit test.
     */
    static final class Detail {
        static final double UP_SHARE = 0.9, FAR_OVER = 1.25;
        static final long WINDOW_NS = 500_000_000L, HOLD_NS = 3_000_000_000L, QUIET_NS = 1_000_000_000L;
        static final int MIN_SAMPLES = 4, CALM_WINDOWS = 2;
        /**
         * A turn: the view's net rotation over TURN_SPAN_NS at TURN_DEG_S or more (camera shake oscillates within the span: ground
         * shake 5.1 Hz ±1.6° never counts, the strongest tremor ±5° for 0.3–1.7 s at most spends credit). Its windows may not step the rung down, for at most TURN_CREDIT_NS of windows, earned back one to
         * one by windows without a turn: a turn's disocclusion cost ends with it, while bursts of turning, shake or a slow frame
         * rate soon spend the credit and are judged as any other frames.
         */
        static final double TURN_DEG_S = 30;
        static final long TURN_SPAN_NS = 250_000_000L, TURN_CREDIT_NS = 2_500_000_000L;
        private final Vector3f anchor = new Vector3f();
        private long anchorAt = Long.MIN_VALUE, credit = TURN_CREDIT_NS;
        /** The view of the frame being drawn turns ({@link #look}); kept per timestamp pair ({@link #issued}). */
        boolean turning;
        private final boolean[] turned = new boolean[RING];
        private boolean windowTurned;

        /** Current and finest rung (from setting); −1 — not set yet. */
        int level = -1, ceiling = -1;
        /** GPU time per frame above which detail steps down, ms (the setting's {@link Quality#budget}). */
        double budget;
        /** Rung generation by change count: measurements before a change are ignored. */
        int generation;
        /** Rung changes caused by measurements. */
        int changes;
        /** Last window average, ms. */
        double lastMean;
        /** Rung pinned to the setting ({@link #pin}). */
        boolean pinned;
        /** Held at the last rung for the session ({@link #floor}): {@link GpuWatch} saw a frame far past any budget. */
        boolean floored;
        private double sum, raySum, wallMarchSum, wallResolveSum, nearSum;
        private int samples, calm, over;
        private long windowStart, holdUntil, raisedAt = Long.MIN_VALUE, quietUntil = Long.MIN_VALUE;
        private boolean skip;

        /** Near volume cell width of the setting ({@link Quality#tile}): the rungs' near-volume costs scale by its cells. */
        int tile = Quality.MEDIUM.tile;

        /** The setting ({@link #setting}) and whether the measured frames hold the conventional volumes alone ({@link #heroes}). */
        private Quality quality = Quality.MEDIUM;
        private boolean heroes;

        /**
         * The frames' kind: the conventional volumes alone take their own budget ({@link Quality#heroBudget}); a frame with
         * nuclear matter the setting's.
         */
        void heroes(boolean alone) {
            if (alone == heroes) return;
            heroes = alone;
            budget = alone ? quality.heroBudget : quality.budget;
            // the window holds the other kind's frames: judged against this budget, a nuclear pall's last frames dropped a raid's
            // rung at once and it climbed back for seconds
            restart();
        }

        /** Setting: its rung (ceiling) and budget; a new rung — switch to it immediately. */
        void setting(Quality q) {
            quality = q;
            budget = heroes ? q.heroBudget : q.budget;
            tile = q.tile;
            int c = q.step();
            if (c == ceiling) return;
            ceiling = c;
            set(c);
        }

        /**
         * Pin rung to setting or release it: non-real-time frames (client scenario, Flashback video
         * export) — a slow frame must not reduce detail. true — changed (rung at ceiling, measurements
         * reset).
         */
        boolean pin(boolean on) {
            if (on == pinned) return false;
            pinned = on;
            calm = 0;
            over = 0;
            if (ceiling >= 0) set(ceiling);
            return true;
        }

        /**
         * Ignore earlier measurements (pall out of view, frame size changed): pending timestamp pairs belong
         * to the previous generation; first frame afterwards has cold caches.
         */
        void restart() {
            calm = 0;
            over = 0;
            if (ceiling >= 0) set(level);
        }

        /**
         * Frame measurement: whole pall {@code ms} of which rays {@code rayMs}, at rung generation {@code gen}, time {@code now} (ns);
         * true — rung changed.
         */
        boolean sample(double ms, double rayMs, double wallMarchMs, double wallResolveMs, int gen, long now) {
            return sample(ms, rayMs, wallMarchMs, wallResolveMs, 0, gen, now);
        }

        /** As above, with the near volume's medium pass {@code nearMs} (it follows the rung's {@link Step#volume}). */
        boolean sample(double ms, double rayMs, double wallMarchMs, double wallResolveMs, double nearMs, int gen, long now) {
            return sample(ms, rayMs, wallMarchMs, wallResolveMs, nearMs, gen, false, now);
        }

        /** As above, for a frame whose view turned ({@link #turning} when its pair was issued). */
        boolean sample(double ms, double rayMs, double wallMarchMs, double wallResolveMs, double nearMs, int gen, boolean turn, long now) {
            if (gen != generation || ceiling < 0 || pinned) return false;
            if (now < quietUntil) {
                samples = 0;
                return false;
            }
            // first rung frame has new framebuffers and cold caches
            if (skip) {
                skip = false;
                return false;
            }
            if (samples == 0) windowStart = now;
            windowTurned |= turn;
            sum += ms;
            raySum += Math.min(Math.max(rayMs, 0), ms);
            wallMarchSum += wallMarchMs;
            wallResolveSum += wallResolveMs;
            nearSum += Math.max(nearMs, 0);
            samples++;
            if (samples < MIN_SAMPLES || now - windowStart < WINDOW_NS) return false;
            double mean = sum / samples, rays = raySum / samples;
            double wallMarch = wallMarchSum / samples, wallResolve = wallResolveSum / samples, near = nearSum / samples;
            lastMean = mean;
            sum = 0;
            raySum = wallMarchSum = wallResolveSum = nearSum = 0;
            samples = 0;
            // a turning view's frames pay the accumulation's disocclusion (young history, new cells) only while it turns: a
            // step down decided from them lands as the view comes to rest and holds the still cloud on a coarse rung for
            // HOLD_NS and more. Sandbox, a cruise-missile cloud, 360° in 2 s at MEDIUM: turn frames 1.22× the still view, the
            // worst window 1.37×, so a rung the ladder had climbed to (≤ UP_SHARE) dropped for 3.7 s, 12 s after a recent climb.
            long span = now - windowStart;
            boolean spare = windowTurned && credit >= span;
            if (spare) credit -= span;
            else if (!windowTurned) credit = Math.min(TURN_CREDIT_NS, credit + span);
            windowTurned = false;
            int floor = LADDER.length - 1;
            if (!spare) over = mean > budget ? over + 1 : 0;
            if (!spare && mean > budget && level < floor && (over >= 2 || mean > FAR_OVER * budget)) {
                int to = level + 1;
                while (to < floor && estimate(mean, rays, wallMarch, wallResolve, near, to) > budget) to++;
                over = 0;
                // an increase exceeded capacity — delay the next increase
                holdUntil = now + (raisedAt != Long.MIN_VALUE && now - raisedAt < 2 * HOLD_NS ? 4 * HOLD_NS : HOLD_NS);
                calm = 0;
                set(to);
                changes++;
                return true;
            }
            if (level > ceiling && now >= holdUntil && estimate(mean, rays, wallMarch, wallResolve, near, level - 1) <= UP_SHARE * budget) {
                if (++calm >= CALM_WINDOWS) {
                    calm = 0;
                    holdUntil = now + HOLD_NS;
                    raisedAt = now;
                    set(level - 1);
                    changes++;
                    return true;
                }
            } else {
                calm = 0;
            }
            return false;
        }

        private double estimate(double mean, double rays, double wallMarch, double wallResolve, double near, int to) {
            Step from = LADDER[level], next = LADDER[to];
            return mean + rays * (next.cost() / from.cost() - 1)
                    + wallMarch * (next.wallCost() / from.wallCost() - 1)
                    + wallResolve * (next.wallPixels() / from.wallPixels() - 1)
                    + near * (next.volumeCost(tile) / from.volumeCost(tile) - 1);
        }

        /**
         * The view changed its kind at {@code now} (a game-mode switch: spectator turns off the world's occlusion culling and
         * the renderer rebuilds its chunk graph): the frames of the next {@link #QUIET_NS} measure that rebuild, not the
         * volume's cost, and are not counted. In Artem's Zearth and Newisle sessions (28.11) MEDIUM went from rung 4 and 3
         * to the floor within 2–5 s of switching to spectator.
         */
        void viewChanged(long now) {
            restart();
            quietUntil = now + QUIET_NS;
        }

        /** The frame's view direction {@code forward} (unit) at {@code now}: {@link #turning} by the net rotation over a span. */
        void look(Vector3f forward, long now) {
            if (anchorAt == Long.MIN_VALUE || now - anchorAt > 4 * TURN_SPAN_NS) {
                // first frame, or the pall was out of view: no rate to take
                anchor.set(forward);
                anchorAt = now;
                turning = false;
                return;
            }
            if (now - anchorAt < TURN_SPAN_NS) return;
            turning = Math.toDegrees(anchor.angle(forward)) >= TURN_DEG_S * (now - anchorAt) * 1e-9;
            anchor.set(forward);
            anchorAt = now;
        }

        /** Timestamp pair {@code pair} issued for the frame being drawn: it keeps that frame's {@link #turning}. */
        void issued(int pair) {
            turned[pair] = turning;
        }

        /** Whether the frame of timestamp pair {@code pair} turned. */
        boolean turned(int pair) {
            return turned[pair];
        }

        /** Last rung from now on, whatever the setting, pin or measurements ask ({@link GpuWatch#FLOOR_MS}). */
        void floor() {
            floored = true;
            set(LADDER.length - 1);
            changes++;
        }

        /** Diagnostics ({@link DustWallDiag#rung}): this rung, pinned. */
        void force(int to) {
            set(to);
        }

        private void set(int to) {
            level = floored ? LADDER.length - 1 : Math.max(ceiling, Math.min(LADDER.length - 1, to));
            generation++;
            skip = true;
            sum = 0;
            raySum = wallMarchSum = wallResolveSum = nearSum = 0;
            samples = 0;
            windowTurned = false;
        }
    }

    /** Slot firestorm ({@code client/nuclear/FireStorm}): shader parameters and fire map. */
    public static final class Fire {
        /** Fire slot ({@code pall.glsl}); zeroes — no storm for this slot. */
        public final Matrix4f params = new Matrix4f().zero();
        /** Fire map: RGBA per cell, side {@link #side}, x fastest; null — no storm. */
        @Nullable
        public float[] map;
        public int side;
        /** Map owner and fill generation: reload texture only when either changes. */
        @Nullable
        public Object source;
        public int version;

        public void clear() {
            params.zero();
            map = null;
            source = null;
            side = version = 0;
        }

        boolean on() {
            return map != null && side > 0 && params.m00() > 0;
        }
    }

    /**
     * Terrain and water beneath a slot's pall ({@code client/nuclear/PallGround}): endpoint for rays without a world hit, and
     * pall material (dust over land, spray over water, thinner dust over hard ground). Map of height above epicentre ground (R), water
     * fraction (G) and hard-ground fraction (B), RGBA16F with bilinear sampling, clamped edges.
     */
    public static final class Ground {
        /** Map half-side, bottom and top (above epicentre ground), cell size — blocks ({@code pall.glsl}); zeroes — no map. */
        public final Vector4f params = new Vector4f();
        /** Height, water and hard-ground fractions, 0 per cell (four numbers), side {@link #side}, x fastest; null — no map. */
        @Nullable
        public float[] map;
        public int side;
        /** Map owner and fill generation: reload texture only when either changes. */
        @Nullable
        public Object source;
        public int version;

        public void clear() {
            params.zero();
            map = null;
            source = null;
            side = version = 0;
        }

        public boolean on() {
            return map != null && side > 0 && params.x > 0;
        }
    }

    /** Frame pall — renderer input ({@code client/nuclear/NukePall#frame}). */
    public static final class Frame {
        /** The dust wave's pass inputs ({@link DustWallPass}); inactive — no dust wave this frame. */
        public final DustWallPass.Frame dustWall = new DustWallPass.Frame();
        /** Detonation slots ({@code pall.glsl}): at most two most prominent. */
        public final Matrix4f slot0 = new Matrix4f().zero(), slot1 = new Matrix4f().zero();
        /** Field table: {@link #ROWS} rows of {@link #WIDTH} nodes, RGBA. */
        public final float[] table = new float[ROWS * WIDTH * 4];
        /** Eye-relative bounds of all slots, blocks. */
        public final Vector3f min = new Vector3f(), max = new Vector3f();
        /** Direction to sun and daytime strength 0..1. */
        public final Vector4f sun = new Vector4f();
        /**
         * Sun and sky light — linear (white wall at noon — 1, {@code client/nuclear/PallLight}); fire glow beneath
         * haze — on a screen white wall, added over {@link #base}.
         */
        public final Vector3f sunLight = new Vector3f(), skyLight = new Vector3f(), fireLight = new Vector3f();
        /**
         * Sun light above the air, linear ({@code NukePall.Sky.top}; xyz): matter gets it through the air of its beam
         * ({@code fx_pall}: {@code pallSunBeam}); zero once the sun is below the horizon of the highest matter (no sun branch, no
         * shadow map). w — the eye's altitude above sea level ({@code util/Terrain.sea}), blocks: a point's altitude is its
         * eye-relative y plus it ({@code pallSunHeight}).
         */
        public final Vector4f sunTop = new Vector4f();

        /** The sun lights some height this frame: its beam above the air is not zero. */
        public boolean sunUp() {
            return sunTop.x > 0 || sunTop.y > 0 || sunTop.z > 0;
        }
        /** Screen frame skylight on a white wall: 1 by day, at night like dust wall billows ({@code FarView.ambient}). */
        public float base = 1;
        /**
         * Ball and fire light on slot pall ({@code client/nuclear/CloudPuffs#pallLight}): glow — cap radius, fire
         * glow, cap centre wind drift and fire zone edge (blocks); hot — black-body light at visible cap
         * temperature (rgb, linear, white wall at noon — 1), centre height above epicentre ground (blocks, w).
         * Zeroes — no glow.
         */
        public final Vector4f glow0 = new Vector4f(), glow1 = new Vector4f(), hot0 = new Vector4f(), hot1 = new Vector4f();
        /** Fire glow strength on dust under frame skylight ({@code CloudPuffs#glowOnSmoke}). */
        public float glowOnSmoke;
        /** Thin pall screen colour (rgb) — for layer quads before particles; w — 1 if pall exists. */
        public final Vector4f ambient = new Vector4f();
        /**
         * The pall's own medium at the eye (the haze; never the dust pass's ground dust): local extinction (1/block), vertical optical
         * depths above the eye and below it to ground — ray range ({@code pallClip} in {@code fx_pall}: nothing visible beyond ray
         * depth 12). Zeroes — no ray cutoff.
         */
        public final Vector3f eyeDust = new Vector3f();
        public Quality quality = Quality.MEDIUM;
        /** Slot firestorms. */
        public final Fire fire0 = new Fire(), fire1 = new Fire();
        /** Eye-relative storm bounds (columns, glow, whirls), blocks: denser ray steps there; min > max — no storm. */
        public final Vector3f fireMin = new Vector3f(), fireMax = new Vector3f();
        /**
         * Frame fire whirls (up to four, one column each): base (eye-relative x, z, ground y) and core
         * radius; height, strength 0..1 (0 — no whirl), seconds since start, rotation ±1; wind lean (x, z per block of
         * height), flame, seed.
         */
        public final Matrix4f whirlPos = new Matrix4f().zero(), whirlShape = new Matrix4f().zero(), whirlLean = new Matrix4f().zero();
        /** Terrain and water beneath slot pall. */
        public final Ground ground0 = new Ground(), ground1 = new Ground();
        /**
         * Frame air ({@code pall.glsl}: {@code PallAir}; {@code MushroomField#air}): haze, clear air and weather at the
         * eye, 1/block, and 1 / haze height scale, 1/block — distant mushroom, pall and wall fade through intervening haze.
         */
        public final Vector4f air = new Vector4f();
        /**
         * Airlight ({@code pallAirLight} in fx_pall): vanilla's drawn sky without sun, moon and stars, on screen — its sky colour
         * ({@code airSky}) on the disc 16 above the eye, fogged into the fog colour ({@code airFog.xyz}) by the sky fog;
         * {@code airFog.w} = the render distance (sky fog end, blocks).
         */
        public final Vector3f airSky = new Vector3f();
        public final Vector4f airFog = new Vector4f();
        /** Slot Wilson cloud ({@code client/nuclear/BlastWall#slot}, {@code pall.glsl}: {@code pallWilson}; z = 0 — no cloud). */
        public final Vector4f wilson0 = new Vector4f(), wilson1 = new Vector4f();
        /**
         * Frame world extends at least this many horizontal blocks from the eye (render distance): a ray into the void passed through it
         * without a hit — terrain beneath the pall ({@link Ground}) clips it only farther away.
         */
        public float floorFrom;
        /**
         * Frame mushrooms ({@code mushroom.glsl}): mushroom rows of the {@link MushroomField#WIDTH} × {@link MushroomField#ROWS} table
         * (black-body light row unneeded here — already in VRAM), and count.
         */
        public final float[] mushrooms = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
        public int mushroomCount;
        /** Hero volumes in the table's row {@link MushroomField#HERO_ROW} ({@code HeroVolumes}, {@code hero.glsl}), and count. */
        public int heroCount;
        /** Rows of the clouds' ground blocks ({@link MushroomField#GROUND_ROW}, {@code LowGround}) this frame holds. */
        public int groundRows;
        /**
         * Sky light on hero volumes, linear (white horizontal wall = 1): the puffs' law, light on matter under open sky as on
         * blocks there (FarView.sky: the light map's open-sky value with the clouds' tint) less the sun's share on that wall,
         * which the hero adds by its own term ({@code SmokeFrame.frame}).
         */
        public final Vector3f heroSky = new Vector3f();

        /** The single-burst program keeps the general ray's depth order, including Wilson shells, for one dry burst. */
        boolean singleRay() {
            return dustWall.active && slot0.m13() > 0.5f && slot1.m13() == 0 && !fire1.on()
                    && slot0.m33() == 0 && mushroomCount == 1 && heroCount == 0
                    && whirlShape.m01() == 0 && whirlShape.m11() == 0 && whirlShape.m21() == 0 && whirlShape.m31() == 0;
        }

        /**
         * Nothing but hero volumes in the frame (no nuclear slot, dust wave, mushroom, fire, whirl, Wilson cloud):
         * the near volume holds no matter (heroes march from the eye in the rays, never in its cells), so its passes are skipped
         * and its sums read as clear air ({@link #draw}).
         */
        boolean heroesOnly() {
            return heroCount > 0 && mushroomCount == 0 && !dustWall.active && slot0.m13() == 0 && slot1.m13() == 0
                    && !fire0.on() && !fire1.on() && wilson0.w == 0 && wilson1.w == 0
                    && whirlShape.m01() == 0 && whirlShape.m11() == 0 && whirlShape.m21() == 0 && whirlShape.m31() == 0;
        }

        private boolean hasLitFoot() {
            for (int k = 0; k < mushroomCount; k++) {
                int at = k * MushroomField.WIDTH * 4;
                if (mushrooms[at + MushroomField.FOOT * 4 + 2] > 0 && mushrooms[at + 11 * 4 + 3] > 0) return true;
            }
            return false;
        }

        /** Apparent light brightness multiplier under frame skylight ({@code Sight.adapted}): mushroom glow. */
        public float exposure = 1, bodyExposure = 1;
        /**
         * Fireballs lighting the frame world ({@code MushroomField.balls}): centres/radii, light and air extinction by
         * column; whether any emits light (otherwise composite skips them and does not copy the frame).
         */
        public final Matrix4f balls = new Matrix4f().zero(), ballLight = new Matrix4f().zero();
        public boolean ballsLit;
        /**
         * The frame's one exposure under a nuclear flash ({@code NukeLight}, DESIGN fireball-light §4.1): daylight multiplier,
         * daylight share of the sky (the eye's veil), amber dome strength; and the eye-relative direction of that dome.
         */
        public final Vector4f flash = new Vector4f(1, 0, 0, 0), amber = new Vector4f(0, 1, 0, 0);
        /** Open-sky light on a white block as Minecraft draws it (lightmap: sky 15, blocks 0), on screen. */
        public final Vector3f openSky = new Vector3f(1);
        /**
         * Minecraft block face shading ({@code ClientLevel.getShade}): top, bottom, north/south, west/east. Already
         * in the world pixel; composite removes it from the block colour under fireball light.
         */
        public final Vector4f faceShade = new Vector4f(1, 0.5f, 0.8f, 0.6f);
        /**
         * Fireballs lighting the conventional volumes ({@code fx_pall}: {@code SmokeBalls}, {@code SmokeBallLight};
         * {@code FarBlasts.fireballs}, {@code FireSmoke.lights}).
         */
        public final Matrix4f smokeBalls = new Matrix4f().zero(), smokeBallLight = new Matrix4f().zero();
    }

    @Nullable
    static ShaderInstance singleMarch, march, resolve, composite, shadow, footLighting, mushTaus, froxel, froxelSum, mix, heroLight;
    /**
     * The conventional volumes alone ({@code fx_pall_hero}), for a frame with nothing else for the pall ({@link Frame#heroesOnly}):
     * the same volumes as the general ray without the nuclear parts' registers (null: the general ray draws them).
     */
    @Nullable
    static ShaderInstance heroMarch;
    /**
     * The screen grid's medium ({@code fx_hero_froxel}): in frames of the conventional volumes alone every volume goes into the
     * near volume's froxels, summed by {@link #froxelSum} and read by the
     * volumes' ray in depth order ({@code hero.glsl} heroGridTo); null: every volume in the ray.
     */
    static ShaderInstance heroFroxel;
    /**
     * The medium volume holds the screen grid's cells (else the pall's): a frame of the other kind starts its volume fresh. The
     * grid's far boundary of the frame that wrote it ({@code HeroTiles.gridFar}): the next reads it in its own slicing.
     */
    private static boolean volumeGrid;
    /** The screen grid's sums ({@link #gridSum}) hold the last frame's. */
    private static boolean sumsGrid;
    /** The screen grid's sums: the near volume's sum atlas of its own (VOLUME[2] stays clear air in such frames), size of VOLUME[2]. */
    private static int gridSum = -1, gridSumFbo = -1, gridSumW, gridSumH;
    private static float volumeGridFar = HeroTiles.GRID_FAR_MIN;
    /**
     * The screen grid's sums of this view's last drawn frame for what lies behind the strike smoke ({@link #bindFront}: layer quads,
     * source probes, their bloom), −1 none; their slicing ({@code pall_front.glsl} HeroFrontF) and the full frame's size. On their
     * own texture unit: the layer's twelve named samplers are taken.
     */
    private static int frontGrid = -1, frontGridW, frontGridH;
    private static final Vector4f FRONT_GRID = new Vector4f();
    static final int HERO_FRONT_UNIT = 14;
    /**
     * The conventional volumes' light cache ({@code fx_hero_light}, hero.glsl {@code heroLit}): {@link #HERO_LIGHT_N}³ nodes of
     * each volume's box in {@link #HERO_LIGHT_GROUPS} groups of four envelope depths, packed as (volume, height layer, x) ×
     * (volume row, group, z), linear within a layer. Baked once a frame before the rays, by every view for itself (the views
     * draw one after another), so it is one texture, not one a view.
     */
    static final int HERO_LIGHT_N = 12, HERO_LIGHT_GROUPS = 3, HERO_LIGHT_UNIT = 18;
    private static int heroLightMap = -1, heroLightFbo = -1;
    static final int FOOT_LIGHT_AZ = 64, FOOT_LIGHT_R = 16, FOOT_LIGHT_H = 32;
    /** Mushroom mean depth grid ({@code fx_mush_taus}): cells across x and z and height layers per mushroom, two blocks each. */
    static final int MUSH_TAU_N = 48;
    private static final Frame EMPTY = new Frame();
    private static final Frame WARMUP = new Frame();

    // Exercise the optional draws with a blank mushroom row (mushOn is false) and an empty wall.
    // Both composites use the live frame format and blend state and contribute zero opacity.
    static {
        WARMUP.mushroomCount = 1;
        WARMUP.ballsLit = true;
    }
    private static Detail DETAIL = new Detail();
    /** Noise failed (background error): no pall until restart. */
    private static boolean failed;
    /**
     * Pall frame GPU time watchdog (#656): one per client session, shared by every view and never part of a view's swapped
     * state ({@link ViewState}): a view's own timer queries must not reset it ({@link #watch}). OFF — no volume until restart;
     * FLOOR — every view's detail at the last rung ({@link #latch}).
     */
    @Nullable
    private static GpuWatch watch;

    private static int fullW, fullH, lowW, lowH, factor, interleave = 1, cellsW, cellsH;
    /** Ray frame, two history frames (alternating previous/current) and the whole pall in front of the world for layer quads. */
    /**
     * Ray frame, two history frames, the whole pall in front of the world for layer quads (3), and the dust's read at the ray
     * frame ({@link #HALF}: a three-layer array, light, the medium in front of its entry, the share behind the media;
     * fx_pall_composite DwHalfRead). Framebuffer {@link #HALF} draws 3 and the array's layers at once (the layer-frame composite).
     */
    private static int[] TEXTURES = {-1, -1, -1, -1, -1, -1, -1, -1}, FBOS = {-1, -1, -1, -1, -1};
    /** The ray frame's 2D targets (TEXTURES[0..3]) and the index of the dust's ray-frame read and its framebuffer. */
    private static final int RAY_TARGETS = 4, HALF = 4;
    /**
     * The ray pass's second output (fx_pall heroColor: the conventional volumes alone on each ray, their light and transmittance),
     * its target beside TEXTURES[0]; the history (TEXTURES[1], [2]) holds it resolved in its right half, so the composite reads
     * the volumes' own transmittance with no sampler more (fx_pall_composite PallHeroHalf) and splits each matter at a surface
     * by its own share. A share on the whole ray, then a volume transmittance guessed from it, drew the nuclear field in front
     * of the dust wave for a volume's box (Review852CompositeSplitTest).
     */
    private static final int HERO_RAYS = 5;
    /**
     * Each history's length (TEXTURES[1], [2] → [AGES], [AGES + 1]): R8, the rays averaged at each history pixel, the
     * resolve's second output (fx_pall_resolve fragAge): a pixel new in view (a turn back to the cloud) averages its first
     * rays and its neighbours' instead of keeping one jittered ray at the fixed weight for seconds.
     */
    private static final int AGES = 6;
    /** The history's right half holds the volumes of the previous frame (else the volumes' resolve starts fresh). */
    private static boolean heroHistory;
    /** Unit of the dust's ray-frame read in the display composite (after the glass's 16): one unit, the composite's sixteenth sampler. */
    static final int HALF_UNIT = 17;
    /** A 1 × 1 three-layer array bound in place of the read when the display does not take it (never object 0, never attached). */
    private static int halfEmpty = -1;
    /** The composite's program and whether its fragColor sits at location 0 (the display's one attachment): else no DwHalf. */
    private static int halfProgram = -1;
    private static boolean halfOutputs;
    /**
     * Near volume atlases: two medium volumes (previous/current), the pall seen to each slice, and the sums' blocks
     * (fx_pall_froxel_sum: one row of tiles, VOLUME_SLICES / 8 blocks = VOLUME_COLUMNS).
     */
    private static int[] VOLUME = {-1, -1, -1, -1, -1, -1}, VOLUME_FBOS = {-1, -1, -1, -1};
    /**
     * The two medium volumes' history lengths (VOLUME[0], [1] → VOLUME[VOLUME_AGES], [VOLUME_AGES + 1]): R8, the points each
     * screen-grid cell's value holds ({@code fx_pall.glsl} PALL_HERO_GRID {@code fragAge}), a second attachment of the same
     * framebuffer at the atlas's size. A young cell blends as a running mean and takes more points a frame, so a cell that
     * comes into view after a camera turn starts from several points, not one.
     */
    private static final int VOLUME_AGES = 4;

    private static int volumeW, volumeH, volumeLatest, volumeFrameW, volumeFrameH;
    /**
     * Cell width each atlas was made for: a rung's new cell width ({@link Step#volumeTile}) remakes the atlases it writes, the
     * previous medium volume keeps its own and is read in it ({@code fx_pall_froxel}: PallReproject.w), so its history goes on
     * across the change (remade with the next frame's write)
     */
    private static int[] VOLUME_TILES = {0, 0, 0, 0};
    /** The previous frame's medium volume exists at this size (reprojected by {@code fx_pall_froxel}). */
    private static boolean volumeHistory;
    private static int latest;
    private static int table = -1, mushrooms = -1;
    private static int noise = -1, blue = -1;
    /** Mushroom sun shadow map ({@link MushroomField#SHADOW}² tile per mushroom) and framebuffer; −1 — failed, no shadow. */
    private static int shadowMap = -1, shadowFbo = -1;
    private static int footMap = -1, footFbo = -1;
    /** Mushroom mean depth grid this frame and its framebuffer; −1 — failed, ray steps compute the depths themselves. */
    private static int tauMap = -1, tauFbo = -1;
    /** Frame copy for fireball world light ({@link #copyFrame}) and size; −1 — not needed yet. */
    private static int frameCopy = -1, copyW, copyH;
    /** Slot fire maps (texture, side, owner and fill generation) and this frame's maps (−1 — absent). */
    private static int[] FIRE = {-1, -1}, FIRE_SIDE = new int[2], FIRE_VERSION = new int[2], FIRE_NOW = {-1, -1};
    private static Object[] FIRE_SOURCE = new Object[2];
    /** Slot pall terrain maps (texture, side, owner and fill generation) and this frame's maps (−1 — absent). */
    private static int[] GROUND = {-1, -1}, GROUND_SIDE = new int[2], GROUND_VERSION = new int[2], GROUND_NOW = {-1, -1};
    private static Object[] GROUND_SOURCE = new Object[2];
    @Nullable
    private static FloatBuffer groundBuffer;
    private static final Vector4f NO_GROUND = new Vector4f();
    @Nullable
    private static FloatBuffer fireBuffer;
    private static final Matrix4f NO_FIRE = new Matrix4f().zero();
    @Nullable
    private static CompletableFuture<byte[][]> textures;
    private static FloatBuffer tableBuffer, mushroomBuffer;
    private static boolean history;
    private static Matrix4f VIEW_PROJECTION = new Matrix4f(), INVERSE = new Matrix4f(), PREVIOUS = new Matrix4f();
    private static Vector3f FORWARD = new Vector3f();
    @Nullable
    private static Vec3 previousEye;
    private static long frame;
    private static int[] VIEWPORT = new int[4];

    // GPU time: timestamps (glQueryCounter) before and after passes in a ring of RING pairs — read after
    // a few frames once ready, without waiting. Not GL_TIME_ELAPSED: OpenGL has one shared query, and Minecraft holds it for
    // the entire frame while F3 GPU load is displayed (TimerQuery) — a nested query would not start
    private static final int RING = 4;
    /**
     * Timestamps per frame: start, after preparation (shadow map, foot light), after the near volume's medium,
     * after its sums, rays, accumulation, wall march, atlas pack, wall resolve and shared composites.
     */
    private static final int STAMPS = 10;
    /** Part of the measured frame between stamps that is the ray march ({@link #describe}: preparation, near volume, sums, rays…). */
    private static final int RAYS_PART = 3;
    private static int[] QUERIES = new int[STAMPS * RING];
    /** Rung generation ({@link Detail#generation}) at pair recording; −1 — pair free. */
    private static int[] ISSUED = new int[RING];
    /**
     * Render-thread time from the first to the last timestamp of each pair, ns: while the driver compiles a program at its
     * first draw (seconds on a cold NVIDIA cache) the GPU idles between the stamps; {@link GpuWatch} takes only the excess.
     */
    private static long[] SUBMIT = new long[RING];
    private static int ring;
    /** Per timestamp pair: the stamps' indices in the order they were issued this frame ({@link #stamp}). */
    private static int[][] ISSUED_ORDER = new int[RING][STAMPS];
    private static int[] ORDER_N = new int[RING];
    /**
     * Per timestamp pair: the render thread's CPU time between the stamps and what the frame did (dust targets, uploads), for the
     * line a frame that trips the {@link GpuWatch} writes: the GPU's time against the thread's, to tell GPU work from a starved
     * submission.
     */
    private static final long[] CPU = new long[RING];
    private static final String[] EVENTS = new String[RING];
    private static StringBuilder note = new StringBuilder();
    private static final java.lang.management.ThreadMXBean THREADS = java.lang.management.ManagementFactory.getThreadMXBean();

    /** Something this pall frame did, for the watch's line ({@link #CPU}). */
    static void note(String what) {
        if (note.length() < 400) note.append(what).append("; ");
    }
    /** Timestamps: 0 — unchecked, 1 — supported, −1 — unsupported (detail follows setting then). */
    private static int timer;
    /**
     * Client scenario ({@code tools/client_scenario.sh}): frames are not real-time; detail follows setting. A scenario that
     * measures frame time as the game has it ({@code -Dincoming.pall.adaptive=true}) keeps the GPU-budget ladder: pinned, a
     * frame-time run reports the setting rung's cost the game never holds past a second.
     */
    private static final boolean SCENARIO = System.getProperty("incoming.scenario") != null && !Boolean.getBoolean("incoming.pall.adaptive");
    private static double gpuSum, gpuMax, lastGpuMean, lastGpuMax;
    /** The last measured pall frame's GPU time, ms, and the frames drawn so far (diagnostics: {@link #trace}). */
    private static double lastFrameMs;
    private static long drawnTotal;
    /** GPU time per part (preparation, near volume medium and sums, rays, accumulation, composite) over the last second, ms per frame. */
    private static double[] PART_SUM = new double[STAMPS - 1], LAST_PART = new double[STAMPS - 1];
    private static int gpuFrames, drawn, lastDrawn;

    private PallPass() {}

    /** Pall without detonations: layer quads ignore it. */
    public static Frame empty() {
        return EMPTY;
    }

    /**
     * Pall can be drawn with prepared programs and textures. Until preparation completes,
     * the pall volume is not drawn.
     */
    public static boolean available() {
        return supported() && prepared.ready(!FxViews.secondary() && wallEnabled);
    }

    private static boolean supported() {
        return !failed && !gpuOff() && march != null && resolve != null && composite != null
                && froxel != null && froxelSum != null && mix != null;
    }

    /** Noise prepared in background on world entry ({@code IncomingClient}; and first detonation): no pall or mushroom until ready. */
    public static void prepare() {
        if (textures == null) {
            textures = CompletableFuture.supplyAsync(() -> new byte[][]{
                    VolumeNoise.generate(VolumeNoise.SIZE, 0x9A11L), BlueNoise.generate(BlueNoise.SIZE, 0xB1E5L)});
        }
    }

    static boolean noiseReady() {
        return textures != null && textures.isDone();
    }

    /** Field table for layer quads ({@code Sampler5} in {@code fx}); −1 — no pall in frame. */
    static int table() {
        return table;
    }

    /** Mushroom table ({@code Sampler11} in {@code fx}): mushrooms of the frame where pall was drawn. */
    static int mushroomMap() {
        return mushrooms;
    }

    /** Frame slot {@code k} fire map ({@code Sampler7}/{@code Sampler8} in {@code fx}); −1 — absent. */
    static int fireMap(int k) {
        return FIRE_NOW[k];
    }

    /** Frame slot {@code k} terrain/water map (the slots' shared texture, {@code Sampler9} in {@code fx}); −1 — absent. */
    static int groundMap(int k) {
        return GROUND_NOW[k];
    }

    /** Terrain map parameters for slot {@code k} in frame {@code f} ({@code pall.glsl}); zeroes if absent. */
    static Vector4f groundParams(Frame f, int k) {
        return GROUND_NOW[k] < 0 ? NO_GROUND : k == 0 ? f.ground0.params : f.ground1.params;
    }

    /**
     * Frame pall, dust wall and mushrooms in front of a point ({@code pall_front.glsl}) to shader {@code s}: maps on units 5, 9, 10,
     * 11 and frame {@code f} parameters. Pall undrawn ({@code drawn} false) — empty frame (shader skips it), maps use
     * {@code fallback}. Same parameters for layer quads and source probes ({@link SourceProbes}).
     */
    static void bindFront(ShaderInstance s, Frame f, boolean drawn, int fallback) {
        Frame front = drawn ? f : empty();
        int ground = drawn && (GROUND_NOW[0] >= 0 || GROUND_NOW[1] >= 0) ? GROUND[0] : -1;
        RenderSystem.setShaderTexture(5, drawn ? table : fallback);
        RenderSystem.setShaderTexture(9, ground >= 0 ? ground : fallback);
        RenderSystem.setShaderTexture(10, front.dustWall.active ? DustWallPass.atlas() : fallback);
        RenderSystem.setShaderTexture(11, drawn ? mushrooms : fallback);
        // 0 — no dust pass atlas this frame (pall_front.glsl: dustWallThrough)
        s.safeGetUniform("DwDiv").set(front.dustWall.active && DustWallDiag.frontDust ? (float) DustWallPass.divisor() : 0f);
        s.safeGetUniform("DwViewProj").set(VIEW_PROJECTION);
        s.safeGetUniform("PallAir").set(front.air.x, front.air.y, front.air.z, front.air.w);
        s.safeGetUniform("PallSlot0").set(front.slot0);
        s.safeGetUniform("PallSlot1").set(front.slot1);
        s.safeGetUniform("PallMin").set(front.min.x, front.min.y, front.min.z);
        s.safeGetUniform("PallMax").set(front.max.x, front.max.y, front.max.z);
        s.safeGetUniform("PallAmbient").set(front.ambient.x, front.ambient.y, front.ambient.z, front.ambient.w);
        Vector4f g0 = groundParams(front, 0), g1 = groundParams(front, 1);
        s.safeGetUniform("PallGround0").set(g0.x, g0.y, g0.z, g0.w);
        s.safeGetUniform("PallGround1").set(g1.x, g1.y, g1.z, g1.w);
        s.safeGetUniform("PallWilson0").set(front.wilson0.x, front.wilson0.y, front.wilson0.z, front.wilson0.w);
        s.safeGetUniform("PallWilson1").set(front.wilson1.x, front.wilson1.y, front.wilson1.z, front.wilson1.w);
        OpenAir.bind(s, drawn);
        // the strike smoke's screen grid (pall_front.glsl heroFrontThrough): bound past the cached units, as OpenAir's
        boolean heroes = drawn && frontGrid >= 0;
        if (heroes) s.safeGetUniform("HeroFrontF").set(FRONT_GRID.x, FRONT_GRID.y, FRONT_GRID.z, heroFrontMode());
        else s.safeGetUniform("HeroFrontF").set(0f, 0f, 0f, 0f);
        s.safeGetUniform("HeroFrontFrame").set((float) Math.max(frontGridW, 1), (float) Math.max(frontGridH, 1));
        // the strike volumes in the table on unit 11 (fx.fsh heroFront: their boxes in front of a layer quad); 0 without a grid
        s.safeGetUniform("HeroFrontN").set(heroes ? (float) front.heroCount : 0f);
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + HERO_FRONT_UNIT);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, heroes ? frontGrid : fallback);
        GlStateManager._activeTexture(unit);
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        ProgramManager.glUseProgram(s.getId());
        Uniform.uploadInteger(Uniform.glGetUniformLocation(s.getId(), "HeroFront"), HERO_FRONT_UNIT);
        ProgramManager.glUseProgram(program);
    }

    /** HeroFrontF.w (pall_front.glsl): 1 layer quads by fx.fsh heroFront, 2 by the grid cells' mean (diagnostic). */
    private static float heroFrontMode() {
        int mode = DustWallDiag.heroFront;
        if (mode == 2) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            mode = level != null && (level.getGameTime() & 1) == 0 ? 1 : 0;
        }
        return mode == 0 ? 2f : 1f;
    }

    /**
     * This frame's pall ({@code Sampler6} in {@code fx}: light and transmission to the world behind each reduced-frame pixel,
     * near volume and rays — supplies pall light in front of a layer quad).
     */
    static int frame() {
        return TEXTURES[3];
    }

    /** The player's game mode at the last primary frame (a switch: {@link Detail#viewChanged}). */
    private static Object gameMode;

    /**
     * World exit (IncomingClient.resetSession): the ladder starts the next world at its setting's rung, measured afresh. A
     * rung kept from the last world (Artem's Newisle, 28.11: started at the floor Zearth's scene had needed) measures a scene
     * that is not there.
     */
    public static void leaveWorld() {
        DETAIL = new Detail();
        gameMode = null;
        reset();
    }

    /** Why the detail was last pinned (the log's words when it is released). */
    private static String pinReason = "pin";

    /** Select this view's rung before collecting the frame, so the handoff and all draws use the same resources. */
    static void beginFrame(Quality setting) {
        if (!supported()) return;
        Quality quality = FxViews.secondary() || setting == Quality.OFF ? Quality.LOW : setting;
        DETAIL.setting(quality);
        int diagRung = DustWallDiag.rung;
        if (DETAIL.pin(SCENARIO && diagRung != -2 || diagRung >= 0 || FxViews.secondary() || FlashbackReplay.exporting())) {
            Step at = LADDER[Math.max(0, DETAIL.level)];
            if (DETAIL.pinned) {
                pinReason = SCENARIO ? "client scenario" : diagRung >= 0 ? "diagnostics" : FxViews.secondary() ? "secondary view" : "Flashback video export";
                Incoming.LOG.info("Nuclear dust pall: {}, detail pinned at the setting {}", pinReason, at.describe());
            } else {
                Incoming.LOG.info("Nuclear dust pall: {} over, detail follows the GPU budget again from {}", pinReason, at.describe());
            }
        }
        if (diagRung >= 0 && DETAIL.pinned && DETAIL.level != Math.max(diagRung, DETAIL.ceiling)) DETAIL.force(diagRung);
        // a game-mode switch rebuilds the world's view (primary view only: secondary views keep their own pin)
        Minecraft mc = Minecraft.getInstance();
        Object mode = mc.gameMode != null ? mc.gameMode.getPlayerMode() : null;
        if (!FxViews.secondary()) {
            if (gameMode != null && mode != gameMode) DETAIL.viewChanged(System.nanoTime());
            gameMode = mode;
        }
        if (timer()) poll(System.nanoTime());
        latch();
        if (gpuOff()) return;
        if (!FxViews.secondary()) {
            wallEnabled = setting != Quality.OFF;
            WARMUP.quality = quality;
        }
        // Resizes and setting/rung changes belong to the view, even with no detonation in sight.
        if (wallEnabled && !cold()) DustWallPass.prepare(DETAIL);
    }

    static Frame warmupFrame() {
        return WARMUP;
    }

    /**
     * Draw frame pall into the current frame (after world, before layer quads); false — failed (no shaders, noise not
     * ready). {@code view} — frame view from {@code eye}, {@code scene} — world distances ({@link SceneDepth}),
     * {@code haze} — air haze and Minecraft fog ({@link FxFrame.Fog#haze}): world shadow fades through them.
     */
    static boolean draw(Frame f, int scene, Matrix4f view, Matrix4f projection, Vec3 eye, Vector4f haze) {
        // the watchdog turned the volume off for the session: no pass at all, also no warm-up for a new view
        if (gpuOff()) return false;
        boolean warming = f == WARMUP;
        if (!warming) frontGrid = -1;
        if (warming && !cold()) return false;
        ShaderInstance m = march, r = resolve, c = composite, sh = shadow, fl = footLighting, mt = mushTaus, fv = froxel, fs = froxelSum,
                mx = mix;
        if (m == null || r == null || c == null || fv == null || fs == null || mx == null || f.quality == Quality.OFF || !upload()) return false;
        Minecraft mc = Minecraft.getInstance();
        int w = FxViews.width(mc.getMainRenderTarget().width), h = FxViews.height(mc.getMainRenderTarget().height);
        if (FxViews.secondary()) f.quality = Quality.LOW;
        // the conventional volumes alone keep their own GPU budget (Quality.heroBudget)
        if (!warming) DETAIL.heroes(f.heroesOnly());
        Step step = LADDER[DETAIL.level];
        int tile = step.volumeTile(f.quality.tile);
        if (!ensure(w, h, step.factor, step.interleave) || !volume(w, h, tile)) return false;
        if (warming) {
            prepared.start(w, h, step);
            WARMUP.dustWall.active = wallEnabled && DustWallPass.prepare(DETAIL) && prepared.wallStage();
            // Each stage writes the input of a later stage. Keep both ping-pong pairs on the same sides across loading frames.
            latest = volumeLatest = 0;
            history = volumeHistory = false;
        }
        boolean open = mc.level != null && OpenAir.update(mc.level, eye);
        // torches, lamps and light carried by entities in the window (OpenAir, MovingLight): dust glows around them, the shadow
        // leaves their light (pall.glsl: pallLampLight, pallKeepLamps) by Minecraft's own lightmap
        boolean lamps = open && OpenAir.lamps();
        int lightmap = mc.gameRenderer.lightTexture().lightTexture.getId();
        tableBuffer.clear();
        tableBuffer.put(f.table).flip();
        GlStateManager._bindTexture(table);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, WIDTH, ROWS, GL11.GL_RGBA, GL11.GL_FLOAT, tableBuffer);
        // mushroom shadow while the sun lights some height, if map exists; otherwise no tiles (zero texels): composite skips the map
        boolean shade = sh != null && shadowMap >= 0 && (warming || f.sunUp()) && f.mushroomCount > 0;
        if (!shade) {
            for (int k = 0; k < MushroomField.MUSHROOMS; k++) {
                int at = (k * MushroomField.WIDTH + MushroomField.SHADOW_RECT) * 4;
                Arrays.fill(f.mushrooms, at, at + 4, 0f);
            }
        }
        // mushroom rows (black-body light below them already present)
        mushroomBuffer.clear();
        mushroomBuffer.put(f.mushrooms, 0, MushroomField.WIDTH * MushroomField.MUSHROOMS * 4).flip();
        GlStateManager._bindTexture(mushrooms);
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, MushroomField.WIDTH, MushroomField.MUSHROOMS, GL11.GL_RGBA, GL11.GL_FLOAT, mushroomBuffer);
        if (lamps) lightmapRow();
        FIRE_NOW[0] = fire(0, f.fire0);
        FIRE_NOW[1] = fire(1, f.fire1);
        int fire0 = FIRE_NOW[0] >= 0 ? FIRE_NOW[0] : table, fire1 = FIRE_NOW[1] >= 0 ? FIRE_NOW[1] : table;
        Matrix4f fireSlot0 = FIRE_NOW[0] >= 0 ? f.fire0.params : NO_FIRE, fireSlot1 = FIRE_NOW[1] >= 0 ? f.fire1.params : NO_FIRE;
        GROUND_NOW[0] = ground(0, f.ground0);
        GROUND_NOW[1] = ground(1, f.ground1);
        int ground0 = GROUND_NOW[0], ground1 = GROUND_NOW[1];
        Vector4f groundSlot0 = groundParams(f, 0), groundSlot1 = groundParams(f, 1);
        if (ground0 < 0) ground0 = table;
        if (ground1 < 0) ground1 = table;

        VIEW_PROJECTION.set(projection).mul(view);
        VIEW_PROJECTION.invert(INVERSE);
        // hero volumes' rows and their screen tile lists (HeroTiles): only while some are drawn, rows read only up to PallHeroes. In
        // a frame of them alone every one goes to the screen grid's (gridOn); diagnostics put them all in the ray (the reference)
        boolean gridOn = false;
        if (f.heroCount > 0) {
            boolean gridAllowed = !warming && heroFroxel != null && heroMarch != null && gridSumFbo != -2 && f.heroesOnly();
            HeroTiles.bin(f.mushrooms, f.heroCount, VIEW_PROJECTION, gridAllowed && DustWallDiag.heroNear <= 0);
            gridOn = HeroTiles.gridFar() > 0;
            int rows = (f.heroCount + 15) / 16, from = MushroomField.HERO_ROW * MushroomField.WIDTH * 4;
            GlStateManager._bindTexture(mushrooms);
            mushroomBuffer.clear();
            mushroomBuffer.put(f.mushrooms, from, MushroomField.WIDTH * rows * 4).flip();
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, MushroomField.HERO_ROW, MushroomField.WIDTH, rows, GL11.GL_RGBA, GL11.GL_FLOAT, mushroomBuffer);
            // the ground under the clouds' low dust (LowGround)
            if (f.groundRows > 0) {
                mushroomBuffer.clear();
                mushroomBuffer.put(f.mushrooms, MushroomField.GROUND_ROW * MushroomField.WIDTH * 4, MushroomField.WIDTH * f.groundRows * 4).flip();
                GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, MushroomField.GROUND_ROW, MushroomField.WIDTH, f.groundRows, GL11.GL_RGBA,
                        GL11.GL_FLOAT, mushroomBuffer);
            }
            // the tile headers and the pool's filled rows (HeroTiles: a raid's peak fills 55 of 96, a lone strike 4)
            int lists = MushroomField.HERO_ROW + MushroomField.HERO_ROWS, listRows = HeroTiles.rowsUsed();
            mushroomBuffer.clear();
            mushroomBuffer.put(f.mushrooms, lists * MushroomField.WIDTH * 4, MushroomField.WIDTH * listRows * 4).flip();
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, lists, MushroomField.WIDTH, listRows, GL11.GL_RGBA, GL11.GL_FLOAT, mushroomBuffer);
            {
                // the grid's cluster headers (empty without a grid: the composite reads them) and its pool's filled rows
                int gridRows = HeroTiles.gridRowsUsed();
                mushroomBuffer.clear();
                mushroomBuffer.put(f.mushrooms, MushroomField.GRID_ROW * MushroomField.WIDTH * 4, MushroomField.WIDTH * gridRows * 4).flip();
                GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, MushroomField.GRID_ROW, MushroomField.WIDTH, gridRows, GL11.GL_RGBA, GL11.GL_FLOAT,
                        mushroomBuffer);
            }
        }
        view.positiveZ(FORWARD).negate();
        if (!warming) DETAIL.look(FORWARD, System.nanoTime());
        if (previousEye == null || previousEye.distanceToSqr(eye) > JUMP * JUMP) history = false;
        float dx = (float) (previousEye == null ? 0 : eye.x - previousEye.x), dy = (float) (previousEye == null ? 0 : eye.y - previousEye.y),
                dz = (float) (previousEye == null ? 0 : eye.z - previousEye.z);
        // A staged warm-up has one sampling phase across its passes, like a single volume frame.
        if (!warming || prepared.stage == 0) frame++;
        int n = interleave, phase = ORDER[n - 1][(int) (frame % (n * n))];
        float ox = phase % n, oy = phase / n;
        int timing = warming ? -1 : begin();

        int previous = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, VIEWPORT);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.colorMask(true, true, true, true);

        // the dust wave before the rays: they end where its dust has become opaque (DustWallPass.limit); its own stamps come
        // first in the frame (the parts are summed in the order they were issued)
        int rayScene = scene;
        if (f.dustWall.active) {
            DustWallPass.draw(f, scene, view, projection, step, warming, timing);
            rayScene = DustWallPass.limit(scene, factor, n, ox, oy, warming);
            // (the dust pass leaves the depth test on and the default blend)
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
        }

        ShaderInstance ray = march;
        if (singleMarch != null && (warming ? submits(singleMarch, true) : f.singleRay())) ray = singleMarch;
        if (heroMarch != null && (warming ? submits(heroMarch, true) : f.heroesOnly())) ray = heroMarch;
        // the ray draws the conventional volumes (the general ray or the volumes' own)
        boolean heroRay = ray == march || ray == heroMarch;

        // 0. mushroom sun shadow map — frame mushroom tiles stacked vertically
        if (shade) {
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, shadowFbo);
            RenderSystem.viewport(0, 0, MushroomField.SHADOW, MushroomField.SHADOW * f.mushroomCount);
            RenderSystem.setShaderTexture(0, mushrooms);
            sh.safeGetUniform("PallSun").set(f.sun.x, f.sun.y, f.sun.z, f.sun.w);
            quad(sh, false, warming);
        }

        // 0b. the volumes' light cache: every volume's envelope depths at its nodes, once, for every ray sample (fx_hero_light)
        boolean heroLit = heroLight != null && heroLightMap() && (warming || f.heroCount > 0 && heroRay);
        if (heroLit) {
            ShaderInstance hl = heroLight;
            int count = Math.max(1, f.heroCount), perRow = MushroomField.WIDTH / 16;
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, heroLightFbo);
            RenderSystem.viewport(0, 0, Math.min(count, perRow) * HERO_LIGHT_N * HERO_LIGHT_N,
                    (count + perRow - 1) / perRow * HERO_LIGHT_GROUPS * HERO_LIGHT_N);
            RenderSystem.setShaderTexture(7, mushrooms);
            hl.safeGetUniform("PallHeroes").set((float) f.heroCount);
            hl.safeGetUniform("PallSun").set(f.sun.x, f.sun.y, f.sun.z, f.sun.w);
            hl.safeGetUniform("SmokeBalls").set(f.smokeBalls);
            // the program declares PallOpen through fx_pall.glsl though its light depths do not read it: a 3D sampler left on unit 0
            // beside the 2D ones is an invalid draw wherever a driver keeps it (Mesa: GL_INVALID_OPERATION while it was read)
            if (submits(hl, warming)) OpenAir.bind(hl, open, warming);
            quad(hl, false, warming);
        }
        boolean heroCache = heroLit && !warming;

        boolean litFoot = fl != null && footMap >= 0 && (warming || f.hasLitFoot());
        // base light in a separate small table; main pass only samples it
        // shared source textures and parameters: same pallSource, without a second inlined ray call
        // mushroom mean depths: one grid per frame, read by every mushroom ray step (fx_mush_taus)
        boolean grid = mt != null && tauMap >= 0 && f.mushroomCount > 0;
        // near volume: the medium of every cell (pass 2), then the pall seen to each slice (fx_pall_froxel_sum); rays last
        int volumeNext = 1 - volumeLatest;
        // the near volume's medium: the pall's (fx_pall_froxel) or, in a frame of the conventional volumes alone, the screen grid's
        // (fx_hero_froxel; the warm-up compiles both in their own stages); each starts fresh after a frame of the other
        ShaderInstance volumeProgram = gridOn ? heroFroxel : fv;
        if (warming && heroFroxel != null && submits(heroFroxel, true)) volumeProgram = heroFroxel;
        boolean gridVolume = volumeProgram == heroFroxel;
        boolean volumePast = history && volumeHistory && volumeGrid == gridVolume;
        // the volume's slicing: the pall's to VOLUME_FAR, the grid's to the farthest grid volume (HeroTiles.gridFar)
        float volumeFar = gridVolume ? Math.max(HeroTiles.gridFar(), HeroTiles.GRID_FAR_MIN) : VOLUME_FAR;
        // hero volumes alone with none in the grid: the near volume's sums are clear air (light 0, transmittance 1) and its history
        // is dropped, so the first frame with pall or grid matter again starts its volume fresh
        boolean nearEmpty = !warming && f.heroesOnly() && !gridOn;
        if (nearEmpty) {
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, VOLUME_FBOS[2]);
            RenderSystem.viewport(0, 0, volumeW, volumeH);
            GL11.glClearColor(0f, 0f, 0f, 1f);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            GL11.glClearColor(0f, 0f, 0f, 0f);
            volumeHistory = false;
            sumsGrid = false;
            stamp(timing, 1);
            stamp(timing, 2);
            stamp(timing, 3);
        }
        for (int pass = 0; pass < 4; pass++) {
            if (pass == 0 && !litFoot || pass == 1 && !grid || pass == 2 && nearEmpty) continue;
            m = pass == 0 ? fl : pass == 1 ? mt : pass == 2 ? volumeProgram : ray;
            if (pass == 0) {
                GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, footFbo);
                RenderSystem.viewport(0, 0, FOOT_LIGHT_AZ + 1, FOOT_LIGHT_H * FOOT_LIGHT_R * f.mushroomCount);
            } else if (pass == 1) {
                GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, tauFbo);
                RenderSystem.viewport(0, 0, MUSH_TAU_N * MUSH_TAU_N, 2 * MUSH_TAU_N * Math.max(1, f.mushroomCount));
            } else if (pass == 2) {
                GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, VOLUME_FBOS[volumeNext]);
                // the screen grid also writes each cell's history length; the pall's medium the volume alone
                if (gridVolume) drawBuffers(m, "fragColor", "fragAge");
                else drawBuffers(m, "fragColor");
                RenderSystem.viewport(0, 0, volumeW, volumeH);
            } else {
                GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, FBOS[0]);
                rayBuffers(m);
                RenderSystem.viewport(0, 0, cellsW, cellsH);
            }
            RenderSystem.setShaderTexture(9, pass >= 2 && litFoot ? footMap : table);
            m.safeGetUniform("PallFootReady").set(litFoot ? 1 : 0);
            RenderSystem.setShaderTexture(10, pass >= 2 && grid ? tauMap : table);
            // the volumes' ray reads the screen grid's sums on Sampler10 (it has no mushroom depth grid: fx_pall_hero HeroGrid)
            if (pass == 3 && m == heroMarch && gridOn && gridSum >= 0) RenderSystem.setShaderTexture(10, gridSum);
            m.safeGetUniform("PallTauReady").set(pass >= 2 && grid ? 1 : 0);
            RenderSystem.setShaderTexture(0, pass == 3 ? rayScene : scene);
            RenderSystem.setShaderTexture(1, table);
            RenderSystem.setShaderTexture(2, blue);
            RenderSystem.setShaderTexture(3, fire0);
            RenderSystem.setShaderTexture(4, fire1);
            RenderSystem.setShaderTexture(5, ground0);
            RenderSystem.setShaderTexture(6, ground1);
            RenderSystem.setShaderTexture(7, mushrooms);
            // mushroom sun shadow on pall uses the same map as on the world (without it — table: it contains no tiles)
            RenderSystem.setShaderTexture(8, shade ? shadowMap : table);
            RenderSystem.setShaderTexture(11, lightmap);
            m.safeGetUniform("PallLamps").set(lamps ? 1f : 0f);
            m.safeGetUniform("InvViewProj").set(INVERSE);
            m.safeGetUniform("PallForward").set(FORWARD.x, FORWARD.y, FORWARD.z);
            m.safeGetUniform("PallAir").set(f.air.x, f.air.y, f.air.z, f.air.w);
            m.safeGetUniform("PallAirSky").set(f.airSky.x, f.airSky.y, f.airSky.z);
            m.safeGetUniform("PallAirFog").set(f.airFog.x, f.airFog.y, f.airFog.z, f.airFog.w);
            m.safeGetUniform("PallSlot0").set(f.slot0);
            m.safeGetUniform("PallSlot1").set(f.slot1);
            m.safeGetUniform("PallMin").set(f.min.x, f.min.y, f.min.z);
            m.safeGetUniform("PallMax").set(f.max.x, f.max.y, f.max.z);
            m.safeGetUniform("PallSun").set(f.sun.x, f.sun.y, f.sun.z, f.sun.w);
            m.safeGetUniform("PallSunLight").set(f.sunLight.x, f.sunLight.y, f.sunLight.z);
            m.safeGetUniform("PallSunTop").set(f.sunTop.x, f.sunTop.y, f.sunTop.z, f.sunTop.w);
            m.safeGetUniform("PallSkyLight").set(f.skyLight.x, f.skyLight.y, f.skyLight.z);
            m.safeGetUniform("PallFireLight").set(f.fireLight.x, f.fireLight.y, f.fireLight.z);
            m.safeGetUniform("PallBase").set(f.base);
            m.safeGetUniform("PallGlow0").set(f.glow0.x, f.glow0.y, f.glow0.z, f.glow0.w);
            m.safeGetUniform("PallGlow1").set(f.glow1.x, f.glow1.y, f.glow1.z, f.glow1.w);
            m.safeGetUniform("PallHot0").set(f.hot0.x, f.hot0.y, f.hot0.z, f.hot0.w);
            m.safeGetUniform("PallHot1").set(f.hot1.x, f.hot1.y, f.hot1.z, f.hot1.w);
            m.safeGetUniform("PallGlowOnSmoke").set(f.glowOnSmoke);
            // step jitter advances once per interleave cycle: each ray pixel takes the next value of the sequence
            m.safeGetUniform("PallFrame").set((float) ((frame / (n * n)) % 4096),
                    DustWallDiag.raySteps > 0 ? DustWallDiag.raySteps : step.steps, factor, f.eyeDust.x);
            m.safeGetUniform("PallInterleave").set(n, ox, oy, 0f);
            m.safeGetUniform("PallEyeTau").set(f.eyeDust.y, f.eyeDust.z);
            m.safeGetUniform("PallFire0").set(fireSlot0);
            m.safeGetUniform("PallFire1").set(fireSlot1);
            m.safeGetUniform("PallFireMin").set(f.fireMin.x, f.fireMin.y, f.fireMin.z);
            m.safeGetUniform("PallFireMax").set(f.fireMax.x, f.fireMax.y, f.fireMax.z);
            m.safeGetUniform("PallWhirlPos").set(f.whirlPos);
            m.safeGetUniform("PallWhirlShape").set(f.whirlShape);
            m.safeGetUniform("PallWhirlLean").set(f.whirlLean);
            m.safeGetUniform("PallGround0").set(groundSlot0.x, groundSlot0.y, groundSlot0.z, groundSlot0.w);
            m.safeGetUniform("PallGround1").set(groundSlot1.x, groundSlot1.y, groundSlot1.z, groundSlot1.w);
            m.safeGetUniform("PallWilson0").set(f.wilson0.x, f.wilson0.y, f.wilson0.z, f.wilson0.w);
            m.safeGetUniform("PallWilson1").set(f.wilson1.x, f.wilson1.y, f.wilson1.z, f.wilson1.w);
            m.safeGetUniform("PallFloorFrom").set(f.floorFrom);
            m.safeGetUniform("PallExposure").set(f.exposure);
            m.safeGetUniform("PallBodyExposure").set(f.bodyExposure);
            m.safeGetUniform("SmokeBalls").set(f.smokeBalls);
            m.safeGetUniform("SmokeBallLight").set(f.smokeBallLight);
            m.safeGetUniform("PallFroxel").set(tile, VOLUME_NEAR, VOLUME_FAR, 0f);
            m.safeGetUniform("PallRayDiag").set((float) DustWallDiag.rays);
            m.safeGetUniform("PallHeroes").set((float) f.heroCount);
            // below LOW (the rungs a raid takes when the budget does not hold) half of them: four a step there cost a
            // 100-strike raid 25.8 / 40.2 / 51.2 ms of GPU against 17.7 / 16.3 / 26.8 at two (scene bench)
            double perStep = f.quality.heroSamples * (DETAIL.level > Quality.LOW.step() ? 0.5 : 1);
            m.safeGetUniform("PallHeroBudget").set((float) Math.max(1, Math.round(perStep * (DustWallDiag.raySteps > 0 ? DustWallDiag.raySteps : step.steps))));
            m.safeGetUniform("HeroSky").set(f.heroSky.x, f.heroSky.y, f.heroSky.z);
            m.safeGetUniform("HeroLightReady").set(heroCache ? 1f : 0f);
            // the screen grid's sums for the volumes' ray (bound in quad), its slicing as the volume's
            // (none when its target failed this frame: Sampler10 would still hold the mushroom table)
            m.safeGetUniform("HeroGridOn").set(gridOn && gridSum >= 0 ? 1f : 0f);
            m.safeGetUniform("HeroGridF").set(tile, VOLUME_NEAR, volumeFar, 0f);
            // the rays end behind the dust's DUST_SEEN_T depth too (fx_pall.glsl), on the dust wave's ray end only
            m.safeGetUniform("PallDustSeen").set(pass == 3 && rayScene != scene && DustWallDiag.dustSeen ? 1f : 0f);
            if (submits(m, warming)) OpenAir.bind(m, open, warming);
            if (pass == 2) {
                // the previous medium volume in place of world distances (the volume knows no world); the point in each cell
                // moves every frame
                RenderSystem.setShaderTexture(0, VOLUME[volumeLatest]);
                m.safeGetUniform("PallFrame").set((float) (frame % 4096), step.steps, factor, f.eyeDust.x);
                m.safeGetUniform("PallFroxel").set(tile, VOLUME_NEAR, volumeFar, warming ? 1f : (float) step.volume());
                // the previous frame's sums for the cells they hid (Sampler3: the grid reads no fire map)
                boolean sumsPast = gridVolume && volumePast && sumsGrid && gridSum >= 0;
                if (sumsPast) RenderSystem.setShaderTexture(3, gridSum);
                // the previous cells' history lengths (Sampler4: the grid reads no fire map; the sums after it in a grid frame
                // read unit 4 too and find no fire slot, as a grid frame has none)
                int ages = gridVolume ? VOLUME[VOLUME_AGES + volumeLatest] : -1;
                if (ages >= 0) RenderSystem.setShaderTexture(4, ages);
                m.safeGetUniform("HeroGridPrev").set(volumeGridFar, sumsPast ? 1f : 0f, ages >= 0 ? 1f : 0f, 0f);
                m.safeGetUniform("PallFroxelFrame").set(w, h, warming ? VOLUME_CURRENT : volumeShare(step.volume()), volumePast ? 1f : 0f);
                m.safeGetUniform("PrevViewProj").set(PREVIOUS);
                // (w: the previous volume's cell width, its own across a floor rung's wider cells)
                m.safeGetUniform("PallReproject").set(dx, dy, dz, (float) VOLUME_TILES[volumeLatest]);
                stamp(timing, 1);
            }
            quad(m, true, warming);
            if (pass == 2) {
                volumeLatest = volumeNext;
                volumeHistory = true;
                volumeGrid = gridVolume;
                volumeGridFar = volumeFar;
                stamp(timing, 2);
                RenderSystem.setShaderTexture(0, VOLUME[volumeLatest]);
                fs.safeGetUniform("InvViewProj").set(INVERSE);
                fs.safeGetUniform("PallForward").set(FORWARD.x, FORWARD.y, FORWARD.z);
                fs.safeGetUniform("PallAir").set(f.air.x, f.air.y, f.air.z, f.air.w);
                fs.safeGetUniform("PallAirSky").set(f.airSky.x, f.airSky.y, f.airSky.z);
                fs.safeGetUniform("PallAirFog").set(f.airFog.x, f.airFog.y, f.airFog.z, f.airFog.w);
                fs.safeGetUniform("PallFroxel").set(tile, VOLUME_NEAR, volumeFar, 0f);
                fs.safeGetUniform("PallFroxelFrame").set(w, h, VOLUME_CURRENT, 0f);
                // the blocks' sums, then each cell from the blocks in front of it and its own block's slices (one draw while
                // warming: the staged warm-up compiles the program once on the sums' target)
                if (!warming) {
                    GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, VOLUME_FBOS[3]);
                    RenderSystem.viewport(0, 0, volumeW, volumeH / (VOLUME_SLICES / VOLUME_COLUMNS));
                    fs.safeGetUniform("PallSumBlocks").set(1f);
                    quad(fs, false, false);
                    RenderSystem.viewport(0, 0, volumeW, volumeH);
                    RenderSystem.setShaderTexture(1, VOLUME[3]);
                }
                // the grid's sums in their own target (the near volume stays clear air for the composite; they stay for the next
                // frame's hidden cells)
                GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, gridVolume && !warming && gridSum() ? gridSumFbo : VOLUME_FBOS[2]);
                fs.safeGetUniform("PallSumBlocks").set(warming ? 0f : 2f);
                quad(fs, false, warming);
                sumsGrid = gridVolume && !warming && gridSum >= 0;
                stamp(timing, 3);
            }
        }
        stamp(timing, 4);
        if (gridOn && sumsGrid) {
            // the layer's quads and probes behind the strike smoke read the same sums (bindFront)
            frontGrid = gridSum;
            FRONT_GRID.set(tile, VOLUME_NEAR, volumeFar, 1f);
            frontGridW = w;
            frontGridH = h;
        }
        if (gridOn) {
            // the volumes' ray holds the screen grid (heroGridTo, its sums in GRID_SUM): the composite and the layer's mix find the
            // near volume clear air
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, VOLUME_FBOS[2]);
            RenderSystem.viewport(0, 0, volumeW, volumeH);
            GL11.glClearColor(0f, 0f, 0f, 1f);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            GL11.glClearColor(0f, 0f, 0f, 0f);
        }

        // 2. accumulation: from previous history into the other frame
        int next = 1 + (1 - latest);
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, FBOS[next]);
        drawBuffers(r, "fragColor", "fragAge");
        // every pixel of the reduced frame, not only the ray cells the march drew
        RenderSystem.viewport(0, 0, lowW, lowH);
        RenderSystem.setShaderTexture(0, TEXTURES[0]);
        RenderSystem.setShaderTexture(1, TEXTURES[1 + latest]);
        RenderSystem.setShaderTexture(5, TEXTURES[AGES + latest]);
        RenderSystem.setShaderTexture(2, scene);
        RenderSystem.setShaderTexture(3, mushrooms);
        // the previous frame's world distances: history taken only where it came from the same place
        int before = SceneDepth.previous();
        RenderSystem.setShaderTexture(4, before >= 0 ? before : scene);
        r.safeGetUniform("PallPrevScene").set(before >= 0 ? 1f : 0f);
        r.safeGetUniform("InvViewProj").set(INVERSE);
        r.safeGetUniform("PrevViewProj").set(PREVIOUS);
        r.safeGetUniform("PallForward").set(FORWARD.x, FORWARD.y, FORWARD.z);
        r.safeGetUniform("PallReproject").set(dx, dy, dz, history && DustWallDiag.pallHistory ? 1f : 0f);
        r.safeGetUniform("PallFrame").set(0f, 0f, factor, REPROJECT_MAX);
        r.safeGetUniform("PallInterleave").set(n, ox, oy, (float) HISTORY);
        // history moves 1/n of the way to the neighbour-ray bounds each frame: outright without interleaving
        r.safeGetUniform("PallClamp").set(1f / n);
        r.safeGetUniform("PallHalf").set(0f, 2f);
        quad(r, false, warming);
        // the volumes alone, by the same rules into the history's right half (their own history only if it holds last frame's)
        // (the volumes' own ray holds nothing else: its whole ray is the volumes, no second half to resolve)
        boolean volumes = f.heroCount > 0 && ray == march;
        boolean volumesAlone = f.heroCount > 0 && ray == heroMarch;
        if (volumes) {
            RenderSystem.viewport(lowW, 0, lowW, lowH);
            RenderSystem.setShaderTexture(0, TEXTURES[HERO_RAYS]);
            r.safeGetUniform("PallHalf").set(1f, 2f);
            r.safeGetUniform("PallReproject").set(dx, dy, dz, history && heroHistory && DustWallDiag.pallHistory ? 1f : 0f);
            quad(r, false, warming);
            RenderSystem.viewport(0, 0, lowW, lowH);
        }
        heroHistory = volumes;
        latest = next - 1;
        // the whole pall in front of the world at each reduced-frame pixel, for layer quads (frame())
        if (!f.dustWall.active) {
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, FBOS[3]);
            RenderSystem.setShaderTexture(0, TEXTURES[1 + latest]);
            RenderSystem.setShaderTexture(1, scene);
            RenderSystem.setShaderTexture(2, VOLUME[2]);
            mx.safeGetUniform("PallFrame").set(0f, 0f, factor, 0f);
            mx.safeGetUniform("PallFroxel").set(tile, VOLUME_NEAR, VOLUME_FAR, 0f);
            quad(mx, false, warming);
        }
        stamp(timing, 5);

        if (!f.dustWall.active) {
            DustWallPass.idle();
            stamp(timing, 6);
            stamp(timing, 7);
            stamp(timing, 8);
        }

        // 3. composite
        RenderSystem.disableDepthTest();
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, previous);
        RenderSystem.viewport(VIEWPORT[0], VIEWPORT[1], VIEWPORT[2], VIEWPORT[3]);
        // fireball light brightens the world, but blending only attenuates: copy frame, composite writes the entire world pixel
        boolean balls = f.ballsLit && submits(c, warming) && copyFrame();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.SRC_ALPHA,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        RenderSystem.setShaderTexture(0, TEXTURES[1 + latest]);
        RenderSystem.setShaderTexture(1, scene);
        RenderSystem.setShaderTexture(2, table);
        RenderSystem.setShaderTexture(3, fire0);
        RenderSystem.setShaderTexture(4, fire1);
        RenderSystem.setShaderTexture(5, GROUND[0] >= 0 && (GROUND_NOW[0] >= 0 || GROUND_NOW[1] >= 0) ? GROUND[0] : table);
        RenderSystem.setShaderTexture(6, f.dustWall.active ? DustWallPass.atlas() : table);
        RenderSystem.setShaderTexture(7, mushrooms);
        RenderSystem.setShaderTexture(8, shade ? shadowMap : table);
        RenderSystem.setShaderTexture(9, balls ? frameCopy : table);
        // (no Sampler10: Minecraft's lightmap is the mushroom table's row MushroomField.LIGHTMAP_ROW)
        RenderSystem.setShaderTexture(11, VOLUME[2]);
        // 0 — no dust pass this frame (fx_pall_composite: Sampler6 is the dust pass's atlas)
        c.safeGetUniform("DwDiv").set(f.dustWall.active ? (float) DustWallPass.divisor() : 0f);
        c.safeGetUniform("DwHazeOnly").set(f.dustWall.active && DustWallPass.hazeOnly ? 1f : 0f);
        c.safeGetUniform("PallDiag").set((float) DustWallDiag.composite);
        c.safeGetUniform("PallFroxel").set(tile, VOLUME_NEAR, VOLUME_FAR, 0f);
        c.safeGetUniform("PallLamps").set(lamps ? 1f : 0f);
        c.safeGetUniform("PallHeroes").set(heroesSeen ? (float) f.heroCount : 0f);
        // the history's right half holds the volumes alone (only when this frame resolved them)
        c.safeGetUniform("PallHeroHalf").set(heroHistory ? 1f : volumesAlone ? 2f : 0f);
        c.safeGetUniform("PallHistoryHalves").set(2f);
        c.safeGetUniform("InvViewProj").set(INVERSE);
        c.safeGetUniform("PallForward").set(FORWARD.x, FORWARD.y, FORWARD.z);
        c.safeGetUniform("PallSlot0").set(f.slot0);
        c.safeGetUniform("PallSlot1").set(f.slot1);
        c.safeGetUniform("PallSun").set(f.sun.x, f.sun.y, f.sun.z, f.sun.w);
        c.safeGetUniform("PallSunLight").set(f.sunLight.x, f.sunLight.y, f.sunLight.z);
        c.safeGetUniform("PallSkyLight").set(f.skyLight.x, f.skyLight.y, f.skyLight.z);
        c.safeGetUniform("PallFrame").set(0f, 0f, factor, 0f);
        c.safeGetUniform("PallFire0").set(fireSlot0);
        c.safeGetUniform("PallFire1").set(fireSlot1);
        c.safeGetUniform("PallGround0").set(groundSlot0.x, groundSlot0.y, groundSlot0.z, groundSlot0.w);
        c.safeGetUniform("PallGround1").set(groundSlot1.x, groundSlot1.y, groundSlot1.z, groundSlot1.w);
        c.safeGetUniform("PallFloorFrom").set(f.floorFrom);
        c.safeGetUniform("Haze").set(haze.x, haze.y, haze.z, haze.w);
        c.safeGetUniform("PallBalls").set(balls ? f.balls : NO_FIRE);
        c.safeGetUniform("PallBallLight").set(f.ballLight);
        c.safeGetUniform("PallOpenSky").set(f.openSky.x, f.openSky.y, f.openSky.z);
        c.safeGetUniform("PallFlash").set(f.flash.x, f.flash.y, f.flash.z, f.flash.w);
        c.safeGetUniform("PallAmber").set(f.amber.x, f.amber.y, f.amber.z, f.amber.w);
        c.safeGetUniform("PallFaceShade").set(f.faceShade.x, f.faceShade.y, f.faceShade.z, f.faceShade.w);
        if (submits(c, warming)) {
            OpenAir.bind(c, open, warming);
            SceneDepth.bindSee(c);
        }
        if (f.dustWall.active && (!warming || prepared.layerStage())) {
            // Layer quads need the same ordered medium as the display, without glass or world lighting; beside it, the dust's
            // read the display takes (DwHalf)
            bindHalf(c);
            RenderSystem.viewport(0, 0, lowW, lowH);
            RenderSystem.disableBlend();
            c.safeGetUniform("PallLayerFrame").set(1);
            quad(c, true, warming);
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, previous);
            RenderSystem.viewport(VIEWPORT[0], VIEWPORT[1], VIEWPORT[2], VIEWPORT[3]);
            RenderSystem.enableBlend();
        }
        c.safeGetUniform("PallLayerFrame").set(0);
        // (warming: the display's loading frame reads the array its layer frame wrote on the previous one)
        boolean half = f.dustWall.active && DustWallDiag.halfWall && halfOutputs(c);
        c.safeGetUniform("DwHalf").set(half ? 1f : 0f);
        halfBind = half;
        // surface flame flickers by 3D noise
        if (!warming || !prepared.layerStage()) quad(c, true, warming);
        halfBind = false;
        RenderSystem.enableDepthTest();
        end(timing);

        PREVIOUS.set(VIEW_PROJECTION);
        previousEye = eye;
        history = true;
        if (!warming) {
            drawn++;
            drawnTotal++;
        }
        if (warming) {
            if (prepared.finishStage()) {
                // Only the primary prepares programs. A new camera's private history never drains the shared context.
                GL11.glFinish();
                Incoming.LOG.info("Nuclear volume shaders prepared (shadow {}, foot {}, tau {}, wall {})",
                        shade, litFoot, grid, f.dustWall.active);
            }
            reset();
        }
        return true;
    }

    /** Programs belong to the GL context. Targets and temporal histories belong to the view. */
    private static final Prepared prepared = new Prepared();
    private static boolean wallEnabled = true;

    private static final class Prepared {
        private static final List<Supplier<ShaderInstance>> PROGRAMS = List.of(
                () -> shadow, () -> footLighting, () -> mushTaus, () -> froxel, () -> froxelSum, () -> heroFroxel, () -> heroLight, () -> march,
                () -> heroMarch, () -> resolve, () -> mix, () -> composite, () -> singleMarch, () -> DustWallPass.march,
                () -> DustWallPass.pack, () -> DustWallPass.resolve, () -> DustWallPass.limit, () -> composite, () -> composite);
        private final ShaderInstance[] shaders = new ShaderInstance[PROGRAMS.size()];
        private final int[] ids = new int[shaders.length];
        private int stage, width, height;
        private Step step;

        // Base stages end with the no-wall display. The wall then supplies its atlas to the
        // unblended RGBA16F layer composite and the blended display composite on separate loading frames.
        private static final int BASE_STAGES = 12;

        boolean wallStage() {
            return stage >= BASE_STAGES;
        }

        boolean layerStage() {
            return stage == PROGRAMS.size() - 2;
        }

        private int count(boolean wall) {
            return wall ? shaders.length : BASE_STAGES;
        }

        boolean ready(boolean wall) {
            return stage >= count(wall) && matches(count(wall));
        }

        private boolean matches(int count) {
            for (int i = 0; i < count; i++) {
                ShaderInstance shader = PROGRAMS.get(i).get();
                if (shaders[i] != shader || shader != null && ids[i] != shader.getId()) return false;
            }
            return true;
        }

        void start(int w, int h, Step rung) {
            if (width == w && height == h && rung == step && matches(count(wallEnabled))) return;
            width = w;
            height = h;
            step = rung;
            stage = 0;
            for (int i = 0; i < shaders.length; i++) {
                shaders[i] = PROGRAMS.get(i).get();
                ids[i] = shaders[i] == null ? -1 : shaders[i].getId();
            }
        }

        boolean finishStage() {
            return ++stage == count(wallEnabled);
        }
    }

    static boolean submits(ShaderInstance shader, boolean warming) {
        return !warming || shader == prepared.shaders[prepared.stage];
    }

    static boolean cold() {
        return !FxViews.secondary() && supported() && !prepared.ready(wallEnabled);
    }

    /** Full-frame quad with custom shader; ray pass also binds 3D noise at its own texture unit. */
    private static void quad(ShaderInstance s, boolean withNoise, boolean warming) {
        if (!submits(s, warming)) return;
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
        if (s == singleMarch) {
            // The first texels of the same RGBA32F row that was uploaded for the other passes.
            int limit = mushroomBuffer.limit();
            mushroomBuffer.limit(4 * MushroomField.FOOT_COLUMNS);
            GL20.glUniform4fv(Uniform.glGetUniformLocation(s.getId(), "PallMushBody[0]"), mushroomBuffer);
            mushroomBuffer.limit(limit);
        }
        int unit = GlStateManager._getActiveTexture();
        if (s == composite) {
            // the dust's ray-frame read (DwHalf): its own unit, past the ShaderInstance binds (a stand-in when off or attached)
            if (halfEmpty < 0) {
                halfEmpty = GlStateManager._genTexture();
                array(halfEmpty, 1, 1);
            }
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + HALF_UNIT);
            GL11.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, halfBind ? TEXTURES[HALF] : halfEmpty);
            GlStateManager._activeTexture(unit);
            Uniform.uploadInteger(Uniform.glGetUniformLocation(s.getId(), "DwHalfRead"), HALF_UNIT);
        }
        if (withNoise) {
            // ShaderInstance cannot bind a 3D texture (all its textures are 2D): custom unit and binding
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + NOISE_UNIT);
            GL11.glBindTexture(GL12.GL_TEXTURE_3D, noise);
            GlStateManager._activeTexture(unit);
            Uniform.uploadInteger(Uniform.glGetUniformLocation(s.getId(), "PallNoise"), NOISE_UNIT);
            // fireball surface pattern is also 3D, on its own unit
            NukeBallSurface.bind(s);
            if ((s == march || s == heroMarch || s == heroFroxel) && heroLightMap >= 0) {
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + HERO_LIGHT_UNIT);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, heroLightMap);
                GlStateManager._activeTexture(unit);
                Uniform.uploadInteger(Uniform.glGetUniformLocation(s.getId(), "HeroLight"), HERO_LIGHT_UNIT);
            }
        }
        BufferUploader.draw(mesh);
        s.clear();
        if (withNoise) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + NOISE_UNIT);
            GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
            if (s == march || s == heroMarch || s == heroFroxel) {
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + HERO_LIGHT_UNIT);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
            }
            GlStateManager._activeTexture(unit);
            NukeBallSurface.unbind();
        }
    }

    private static FloatBuffer lightmapBuffer;

    /**
     * Minecraft's lightmap into the bound mushroom table's row {@link MushroomField#LIGHTMAP_ROW} (texel block + 16 · sky, the
     * bytes / 255 the lightmap's own fetch gives): the composite's copy ({@code pall.glsl} PALL_LIGHTMAP_ROW). The CPU pixels are
     * what {@code LightTexture} uploads: the same lightmap the world was drawn with this frame.
     */
    private static void lightmapRow() {
        com.mojang.blaze3d.platform.NativeImage lm = Minecraft.getInstance().gameRenderer.lightTexture().lightPixels;
        if (lightmapBuffer == null) lightmapBuffer = MemoryUtil.memAllocFloat(256 * 4);
        lightmapBuffer.clear();
        for (int sky = 0; sky < 16; sky++) {
            for (int block = 0; block < 16; block++) {
                int c = lm.getPixelRGBA(block, sky);
                lightmapBuffer.put((c & 0xFF) / 255f).put((c >> 8 & 0xFF) / 255f).put((c >> 16 & 0xFF) / 255f).put(1f);
            }
        }
        lightmapBuffer.flip();
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, MushroomField.LIGHTMAP_ROW, 256, 1, GL11.GL_RGBA, GL11.GL_FLOAT, lightmapBuffer);
    }

    /**
     * Upload slot {@code k} fire map if changed (new detonation or fill generation), with mip levels — source
     * clusters; zeroes outside the map (transparent border). −1 — no storm in this slot.
     */
    private static int fire(int k, Fire f) {
        if (!f.on()) return -1;
        float[] map = f.map;
        if (FIRE[k] < 0) {
            FIRE[k] = GlStateManager._genTexture();
            GlStateManager._bindTexture(FIRE[k]);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_BORDER);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_BORDER);
            FIRE_SIDE[k] = 0;
        }
        if (f.source == FIRE_SOURCE[k] && f.version == FIRE_VERSION[k] && f.side == FIRE_SIDE[k]) return FIRE[k];
        int n = f.side * f.side * 4;
        if (map == null || map.length < n) return -1;
        if (fireBuffer == null || fireBuffer.capacity() < n) {
            if (fireBuffer != null) MemoryUtil.memFree(fireBuffer);
            fireBuffer = MemoryUtil.memAllocFloat(n);
        }
        FloatBuffer buf = fireBuffer;
        buf.clear();
        buf.put(map, 0, n).flip();
        GlStateManager._bindTexture(FIRE[k]);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, f.side, f.side, 0, GL11.GL_RGBA, GL11.GL_FLOAT, buf);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        FIRE_SOURCE[k] = f.source;
        FIRE_VERSION[k] = f.version;
        FIRE_SIDE[k] = f.side;
        return FIRE[k];
    }

    /**
     * Upload slot {@code k} pall terrain/water map if changed (new detonation or fill generation) into its half of the slots'
     * shared terrain texture ({@code GROUND[0]}: slot k's map at x = k·side, read through {@code pallGroundUv} by the slot's
     * {@code S[2].z}); its id, −1 — no map. One texture for both slots keeps a sampler unit free in the composite and the
     * layer's front reads for the dust pass's atlas.
     */
    private static int ground(int k, Ground g) {
        if (!g.on()) return -1;
        float[] map = g.map;
        int side = DustWallPass.GROUND_SIDE, n = side * side * 4;
        if (map == null || map.length < n || g.side != side) return -1;
        if (GROUND[0] < 0) {
            GROUND[0] = GlStateManager._genTexture();
            GlStateManager._bindTexture(GROUND[0]);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, 2 * side, side, 0, GL11.GL_RGBA, GL11.GL_FLOAT, (FloatBuffer) null);
            GROUND_SIDE[0] = GROUND_SIDE[1] = 0;
        }
        if (g.source == GROUND_SOURCE[k] && g.version == GROUND_VERSION[k] && g.side == GROUND_SIDE[k]) return GROUND[0];
        if (groundBuffer == null || groundBuffer.capacity() < n) {
            if (groundBuffer != null) MemoryUtil.memFree(groundBuffer);
            groundBuffer = MemoryUtil.memAllocFloat(n);
        }
        FloatBuffer buf = groundBuffer;
        buf.clear();
        buf.put(map, 0, n).flip();
        GlStateManager._bindTexture(GROUND[0]);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, k * side, 0, side, side, GL11.GL_RGBA, GL11.GL_FLOAT, buf);
        GROUND_SOURCE[k] = g.source;
        GROUND_VERSION[k] = g.version;
        GROUND_SIDE[k] = g.side;
        return GROUND[0];
    }

    /** Background noise to VRAM (once); false — not ready yet. */
    private static boolean upload() {
        if (noise >= 0) return true;
        CompletableFuture<byte[][]> ready = textures;
        if (ready == null) {
            prepare();
            return false;
        }
        if (!ready.isDone()) return false;
        if (ready.isCompletedExceptionally()) {
            if (!failed) {
                failed = true;
                Throwable cause = null;
                try {
                    ready.join();
                } catch (CompletionException | CancellationException ex) {
                    cause = ex.getCause() != null ? ex.getCause() : ex;
                }
                Incoming.LOG.error("Nuclear dust pall: noise textures failed, no dust pall", cause);
            }
            return false;
        }
        byte[][] data = ready.getNow(null);
        if (data == null) return false;
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL11.glPixelStorei(GL12.GL_UNPACK_IMAGE_HEIGHT, 0);
        GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_IMAGES, 0);
        ByteBuffer buf = MemoryUtil.memAlloc(Math.max(data[0].length, data[1].length));
        try {
            int n = VolumeNoise.SIZE;
            noise = GlStateManager._genTexture();
            int unit = GlStateManager._getActiveTexture();
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + NOISE_UNIT);
            GL11.glBindTexture(GL12.GL_TEXTURE_3D, noise);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_WRAP_R, GL11.GL_REPEAT);
            buf.clear();
            buf.put(data[0]).flip();
            GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL11.GL_RGB8, n, n, n, 0, GL11.GL_RGB, GL11.GL_UNSIGNED_BYTE, buf);
            GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
            GlStateManager._activeTexture(unit);

            int b = BlueNoise.SIZE;
            blue = GlStateManager._genTexture();
            GlStateManager._bindTexture(blue);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_NEAREST);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_NEAREST);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
            buf.clear();
            buf.put(data[1]).flip();
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R8, b, b, 0, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, buf);

            table = GlStateManager._genTexture();
            GlStateManager._bindTexture(table);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, WIDTH, ROWS, 0, GL11.GL_RGBA, GL11.GL_FLOAT, (FloatBuffer) null);
            tableBuffer = MemoryUtil.memAllocFloat(ROWS * WIDTH * 4);

            // mushroom table: per-texel parameters without filtering (texelFetch), black-body light linear by temperature
            mushrooms = GlStateManager._genTexture();
            GlStateManager._bindTexture(mushrooms);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
            float[] start = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
            MushroomField.blackBodyRow(start);
            mushroomBuffer = MemoryUtil.memAllocFloat(start.length);
            mushroomBuffer.put(start).flip();
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, MushroomField.WIDTH, MushroomField.ROWS, 0, GL11.GL_RGBA, GL11.GL_FLOAT, mushroomBuffer);
            shadowMap();
            footMap();
            tauMap();
        } finally {
            MemoryUtil.memFree(buf);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        }
        return true;
    }

    /**
     * Mushroom shadow map: {@link MushroomField#SHADOW}² mushroom tiles stacked vertically, linear between texels (smooth ground
     * shadow), clamped edges; failure — no shadow.
     */
    private static void shadowMap() {
        int previous = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        shadowMap = GlStateManager._genTexture();
        GlStateManager._bindTexture(shadowMap);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_LINEAR);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
        GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, MushroomField.SHADOW, MushroomField.SHADOW * MushroomField.MUSHROOMS, 0,
                GL11.GL_RGBA, GL11.GL_FLOAT, null);
        shadowFbo = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, shadowFbo);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, shadowMap, 0);
        boolean ok = GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) == GlConst.GL_FRAMEBUFFER_COMPLETE;
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, previous);
        if (!ok) {
            Incoming.LOG.error("Mushroom shadow map not created: no mushroom shadow on the ground");
            GlStateManager._glDeleteFramebuffers(shadowFbo);
            GlStateManager._deleteTexture(shadowMap);
            shadowMap = shadowFbo = -1;
        }
    }

    /**
     * Mushroom mean depth grid: {@link #MUSH_TAU_N}³ cells, packed as (height layer, x) × (mushroom, block, z), linear within a
     * layer (the shader reads two layers and blends them).
     */
    private static void tauMap() {
        int previous = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        tauMap = GlStateManager._genTexture();
        GlStateManager._bindTexture(tauMap);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_LINEAR);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
        GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, MUSH_TAU_N * MUSH_TAU_N,
                2 * MUSH_TAU_N * MushroomField.MUSHROOMS, 0, GL11.GL_RGBA, GL11.GL_FLOAT, null);
        tauFbo = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, tauFbo);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, tauMap, 0);
        boolean ok = GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) == GlConst.GL_FRAMEBUFFER_COMPLETE;
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, previous);
        if (!ok) {
            Incoming.LOG.error("Mushroom depth grid not created: mushroom ray steps compute their depths themselves");
            GlStateManager._glDeleteFramebuffers(tauFbo);
            GlStateManager._deleteTexture(tauMap);
            tauMap = tauFbo = -1;
        }
    }

    /**
     * The volumes' light cache target ({@link #heroLight}), made at first use: all volume rows ({@code MushroomField.HERO_ROWS}),
     * half floats (depths beyond 6·10⁴ pass no light). false: not made, the volumes draw without their envelope's shade.
     */
    private static boolean heroLightMap() {
        if (heroLightMap >= 0) return true;
        if (heroLightFbo == -2) return false;
        int previous = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        heroLightMap = GlStateManager._genTexture();
        GlStateManager._bindTexture(heroLightMap);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_LINEAR);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
        int perRow = MushroomField.WIDTH / 16;
        GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, perRow * HERO_LIGHT_N * HERO_LIGHT_N,
                MushroomField.HERO_ROWS * HERO_LIGHT_GROUPS * HERO_LIGHT_N, 0, GL11.GL_RGBA, GL11.GL_FLOAT, null);
        heroLightFbo = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, heroLightFbo);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, heroLightMap, 0);
        boolean ok = GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) == GlConst.GL_FRAMEBUFFER_COMPLETE;
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, previous);
        if (!ok) {
            Incoming.LOG.error("Volume light cache not created: the volumes draw without their envelope's shade");
            GlStateManager._glDeleteFramebuffers(heroLightFbo);
            GlStateManager._deleteTexture(heroLightMap);
            heroLightMap = -1;
            heroLightFbo = -2;
            return false;
        }
        return true;
    }

    /** 3D lighting table packed as azimuth × (radius, height, mushroom); two bilinear reads interpolate height. */
    private static void footMap() {
        int previous = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        footMap = GlStateManager._genTexture();
        GlStateManager._bindTexture(footMap);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_LINEAR);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
        GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, FOOT_LIGHT_AZ + 1,
                FOOT_LIGHT_R * FOOT_LIGHT_H * MushroomField.MUSHROOMS, 0, GL11.GL_RGBA, GL11.GL_FLOAT, null);
        footFbo = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, footFbo);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, footMap, 0);
        boolean ok = GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) == GlConst.GL_FRAMEBUFFER_COMPLETE;
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, previous);
        if (!ok) {
            Incoming.LOG.error("Stem foot lighting table not created: using stem lighting at the foot");
            GlStateManager._glDeleteFramebuffers(footFbo);
            GlStateManager._deleteTexture(footMap);
            footMap = footFbo = -1;
        }
    }

    /**
     * Copy the composite target frame (currently bound) before compositing, as a custom full-frame texture from its corner
     * (storage resized with the frame): fireball world light ({@code fx_pall_composite}). false — no copy.
     */
    private static boolean copyFrame() {
        int w = VIEWPORT[0] + VIEWPORT[2], h = VIEWPORT[1] + VIEWPORT[3];
        if (w <= 0 || h <= 0) return false;
        if (frameCopy < 0) {
            frameCopy = GlStateManager._genTexture();
            GlStateManager._bindTexture(frameCopy);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_NEAREST);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_NEAREST);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
        }
        GlStateManager._bindTexture(frameCopy);
        if (w != copyW || h != copyH) {
            GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, null);
            copyW = w;
            copyH = h;
        }
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);
        return true;
    }

    /** Reduced-resolution frames matching game frame size and quality (recreated on change). */
    private static boolean ensure(int w, int h, int f, int n) {
        if (TEXTURES[0] >= 0 && w == fullW && h == fullH && f == factor) return n == interleave || rays(n);
        fullW = w;
        fullH = h;
        factor = f;
        lowW = Math.max(1, (w + f - 1) / f);
        lowH = Math.max(1, (h + f - 1) / f);
        history = false;
        heroHistory = false;
        // measurements at the previous frame size represent a different cost
        DETAIL.restart();
        int previous = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean ok = true;
        for (int i = 0; i < RAY_TARGETS; i++) {
            if (TEXTURES[i] < 0) TEXTURES[i] = GlStateManager._genTexture();
            if (FBOS[i] < 0) FBOS[i] = GlStateManager.glGenFramebuffers();
            GlStateManager._bindTexture(TEXTURES[i]);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
            // the history (1, 2) twice as wide: the whole ray, and the volumes alone in its right half (HERO_RAYS)
            int width = i == 1 || i == 2 ? 2 * lowW : lowW;
            GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, width, lowH, 0, GL11.GL_RGBA, GL11.GL_FLOAT, null);
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, FBOS[i]);
            GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, TEXTURES[i], 0);
            if (i == 1 || i == 2) {
                // the history's length beside it, the same size and filter (bilinear history, bilinear length)
                int age = AGES + i - 1;
                if (TEXTURES[age] < 0) TEXTURES[age] = GlStateManager._genTexture();
                GlStateManager._bindTexture(TEXTURES[age]);
                GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_LINEAR);
                GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
                GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
                GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
                GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL30.GL_R8, width, lowH, 0, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, null);
                GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT1, GlConst.GL_TEXTURE_2D, TEXTURES[age], 0);
            }
            ok &= GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) == GlConst.GL_FRAMEBUFFER_COMPLETE;
        }
        ok &= halfTargets();
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, previous);
        if (!ok) {
            Incoming.LOG.error("Nuclear dust pall: render targets {}×{} not created, no dust pall", lowW, lowH);
            fullW = fullH = 0;
            return false;
        }
        return rays(n);
    }

    /**
     * Framebuffer {@link #HALF}: the layer frame's pall (texture 3) and the dust's ray-frame read (the array's three layers), each
     * output to its attachment by the location the composite's link gave it (GLSL 150). The array reads its exact texels (nearest).
     */
    private static boolean halfTargets() {
        if (TEXTURES[HALF] < 0) TEXTURES[HALF] = GlStateManager._genTexture();
        if (FBOS[HALF] < 0) FBOS[HALF] = GlStateManager.glGenFramebuffers();
        array(TEXTURES[HALF], lowW, lowH);
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, FBOS[HALF]);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, TEXTURES[3], 0);
        for (int k = 0; k < 3; k++)
            GL30.glFramebufferTextureLayer(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT1 + k, TEXTURES[HALF], 0, k);
        return GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) == GlConst.GL_FRAMEBUFFER_COMPLETE;
    }

    /** Three-layer RGBA16F array {@code id} of {@code w} × {@code h}, nearest, clamped (left bound to GL_TEXTURE_2D_ARRAY). */
    private static void array(int id, int w, int h) {
        GL11.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, id);
        GL11.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL12.glTexImage3D(GL30.GL_TEXTURE_2D_ARRAY, 0, GL30.GL_RGBA16F, w, h, 3, 0, GL11.GL_RGBA, GL11.GL_FLOAT, (java.nio.FloatBuffer) null);
    }

    /**
     * Whether the display composite {@code c} may take the dust's ray-frame read: its fragColor at location 0, the display's one
     * attachment (with four outputs and no explicit locations GLSL 150 leaves the order to the linker); else the display reads
     * the dust itself, one log line per program.
     */
    private static boolean halfOutputs(ShaderInstance c) {
        if (c.getId() != halfProgram) {
            halfProgram = c.getId();
            halfOutputs = GL30.glGetFragDataLocation(halfProgram, "fragColor") == 0;
            if (!halfOutputs)
                Incoming.LOG.info("Nuclear dust pall: the composite's fragColor is not at location 0, the display reads the dust at full resolution");
        }
        return halfOutputs;
    }

    /** The display composite's draw binds the dust's ray-frame read (else stand-ins). */
    private static boolean halfBind;

    /** Bind framebuffer {@link #HALF} with its draw buffers in the composite's output order (every frame: each view has its own). */
    private static void bindHalf(ShaderInstance c) {
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, FBOS[HALF]);
        int[] buffers = {GL11.GL_NONE, GL11.GL_NONE, GL11.GL_NONE, GL11.GL_NONE};
        String[] outputs = {"fragColor", "wallHalfLight", "wallHalfEntry", "wallHalfShare"};
        for (int o = 0; o < 4; o++) {
            int location = GL30.glGetFragDataLocation(c.getId(), outputs[o]);
            if (location >= 0 && location < 4) buffers[location] = GL30.GL_COLOR_ATTACHMENT0 + o;
        }
        GL20.glDrawBuffers(buffers);
    }

    /**
     * The ray framebuffer's draw buffers in program {@code m}'s output order: fragColor to the ray target, heroColor (the general
     * ray only) to the volumes' (GLSL 150 leaves output locations to the linker).
     */
    private static void rayBuffers(ShaderInstance m) {
        drawBuffers(m, "fragColor", "heroColor");
    }

    /** The bound framebuffer's draw buffers: attachment o takes program {@code m}'s output {@code outputs[o]} wherever the link put it. */
    private static void drawBuffers(ShaderInstance m, String... outputs) {
        int[] buffers = new int[outputs.length];
        java.util.Arrays.fill(buffers, GL11.GL_NONE);
        boolean any = false;
        for (int o = 0; o < outputs.length; o++) {
            int location = GL30.glGetFragDataLocation(m.getId(), outputs[o]);
            if (location >= 0 && location < outputs.length) {
                buffers[location] = GL30.GL_COLOR_ATTACHMENT0 + o;
                any = true;
            }
        }
        if (!any) buffers[0] = GL30.GL_COLOR_ATTACHMENT0;
        GL20.glDrawBuffers(buffers);
    }

    /** Ray target for interleave n: one pixel per n × n block of the ray frame; history stays (same frame size). */
    private static boolean rays(int n) {
        interleave = n;
        cellsW = Math.max(1, (lowW + n - 1) / n);
        cellsH = Math.max(1, (lowH + n - 1) / n);
        int previous = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GlStateManager._bindTexture(TEXTURES[0]);
        GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, cellsW, cellsH, 0, GL11.GL_RGBA, GL11.GL_FLOAT, null);
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, FBOS[0]);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, TEXTURES[0], 0);
        // the volumes alone on each ray (fx_pall heroColor), beside it
        if (TEXTURES[HERO_RAYS] < 0) TEXTURES[HERO_RAYS] = GlStateManager._genTexture();
        GlStateManager._bindTexture(TEXTURES[HERO_RAYS]);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_NEAREST);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_NEAREST);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
        GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, cellsW, cellsH, 0, GL11.GL_RGBA, GL11.GL_FLOAT, null);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT1, GlConst.GL_TEXTURE_2D, TEXTURES[HERO_RAYS], 0);
        heroHistory = false;
        boolean ok = GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) == GlConst.GL_FRAMEBUFFER_COMPLETE;
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, previous);
        if (!ok) {
            Incoming.LOG.error("Nuclear dust pall: ray target {}×{} not created, no dust pall", cellsW, cellsH);
            fullW = fullH = 0;
        }
        return ok;
    }

    /**
     * Near volume atlases for a full frame w × h and cells {@code tile} pixels wide: {@link #VOLUME_SLICES} slice tiles,
     * {@link #VOLUME_COLUMNS} across (pall.glsl: {@code PALL_FROXEL_SLICES}, {@code PALL_FROXEL_COLUMNS}), RGBA16F with
     * bilinear sampling. A new frame size recreates them without history; a new cell width (a floor rung) recreates the ones
     * this frame writes and keeps the previous medium volume in its own cells ({@link #VOLUME_TILES}): recreating it too reset
     * every cell's history at each crossing, one jittered point a cell for a frame (a grain pop in the near pall) and every cell
     * evaluated on the frame after a step down.
     */
    private static boolean volume(int w, int h, int tile) {
        int vw = (w + tile - 1) / tile * VOLUME_COLUMNS, vh = (h + tile - 1) / tile * (VOLUME_SLICES / VOLUME_COLUMNS);
        boolean resized = VOLUME[0] < 0 || w != volumeFrameW || h != volumeFrameH;
        int remake = volumeRemade(resized, volumeLatest, VOLUME_TILES, tile);
        if (remake == 0) return true;
        volumeW = vw;
        volumeH = vh;
        volumeFrameW = w;
        volumeFrameH = h;
        if (resized) {
            volumeHistory = false;
            DETAIL.restart();
        }
        int previous = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean ok = true;
        for (int i = 0; i < VOLUME_FBOS.length; i++) {
            if ((remake & 1 << i) == 0) continue;
            VOLUME_TILES[i] = tile;
            if (VOLUME[i] < 0) VOLUME[i] = GlStateManager._genTexture();
            if (VOLUME_FBOS[i] < 0) VOLUME_FBOS[i] = GlStateManager.glGenFramebuffers();
            GlStateManager._bindTexture(VOLUME[i]);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
            GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, vw, i == 3 ? vh / (VOLUME_SLICES / VOLUME_COLUMNS) : vh, 0,
                    GL11.GL_RGBA, GL11.GL_FLOAT, null);
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, VOLUME_FBOS[i]);
            GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, VOLUME[i], 0);
            if (i < 2) {
                int age = VOLUME_AGES + i;
                if (VOLUME[age] < 0) VOLUME[age] = GlStateManager._genTexture();
                GlStateManager._bindTexture(VOLUME[age]);
                GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_LINEAR);
                GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
                GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
                GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
                GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL30.GL_R8, vw, vh, 0, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, null);
                GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT1, GlConst.GL_TEXTURE_2D, VOLUME[age], 0);
            }
            ok &= GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) == GlConst.GL_FRAMEBUFFER_COMPLETE;
        }
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, previous);
        if (!ok) {
            Incoming.LOG.error("Nuclear dust pall: near volume {}×{} not created, no dust pall", vw, vh);
            volumeW = volumeH = volumeFrameW = volumeFrameH = 0;
            Arrays.fill(VOLUME_TILES, 0);
        }
        return ok;
    }

    /** The screen grid's sums target at the near volume's size, made or resized at first use; false: it failed (no grid). */
    private static boolean gridSum() {
        if (gridSumFbo == -2) return false;
        if (gridSum >= 0 && gridSumW == volumeW && gridSumH == volumeH) return true;
        int previous = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (gridSum < 0) gridSum = GlStateManager._genTexture();
        if (gridSumFbo < 0) gridSumFbo = GlStateManager.glGenFramebuffers();
        GlStateManager._bindTexture(gridSum);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_LINEAR);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
        GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, volumeW, volumeH, 0, GL11.GL_RGBA, GL11.GL_FLOAT, null);
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, gridSumFbo);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, gridSum, 0);
        boolean ok = GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) == GlConst.GL_FRAMEBUFFER_COMPLETE;
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, previous);
        if (!ok) {
            Incoming.LOG.error("Volume screen grid: sums {}×{} not created, every volume is marched per pixel", volumeW, volumeH);
            GlStateManager._glDeleteFramebuffers(gridSumFbo);
            GlStateManager._deleteTexture(gridSum);
            gridSum = -1;
            gridSumFbo = -2;
            return false;
        }
        gridSumW = volumeW;
        gridSumH = volumeH;
        sumsGrid = false;
        return true;
    }

    /**
     * The near-volume atlases to make this frame (bit i: VOLUME[i]) for cells {@code tile} wide, each atlas made for
     * {@code tiles[i]}: all on a new frame size; else those made for another width except the previous medium volume
     * ({@code latest}), which this frame reads in its own cells and the next one writes. No GL: unit test.
     */
    static int volumeRemade(boolean resized, int latest, int[] tiles, int tile) {
        int remake = 0;
        for (int i = 0; i < tiles.length; i++) if (resized || i != latest && tiles[i] != tile) remake |= 1 << i;
        return remake;
    }

    /** OpenGL timestamps supported (GL 3.3 or ARB_timer_query, nonempty counter); pairs created on first check. */
    static boolean timer() {
        if (timer == 0) {
            GLCapabilities caps = GL.getCapabilities();
            boolean ok = (caps.OpenGL33 || caps.GL_ARB_timer_query) && GL15.glGetQueryi(GL33.GL_TIMESTAMP, GL15.GL_QUERY_COUNTER_BITS) > 0;
            if (ok) {
                for (int i = 0; i < QUERIES.length; i++) QUERIES[i] = GL15.glGenQueries();
                Arrays.fill(ISSUED, -1);
            } else {
                Incoming.LOG.info("Nuclear dust pall: no GPU timer queries, detail stays as set");
            }
            timer = ok ? 1 : -1;
        }
        return timer > 0;
    }

    /** Read ready timestamp pairs (oldest first, no waiting) into the summary and {@link Detail}. */
    private static void poll(long now) {
        for (int k = 0; k < RING; k++) {
            int i = (ring + k) % RING;
            if (ISSUED[i] < 0 || GL15.glGetQueryObjecti(QUERIES[STAMPS * i + STAMPS - 1], GL15.GL_QUERY_RESULT_AVAILABLE) == 0) continue;
            long start = GL33.glGetQueryObjecti64(QUERIES[STAMPS * i], GL15.GL_QUERY_RESULT);
            long stop = GL33.glGetQueryObjecti64(QUERIES[STAMPS * i + STAMPS - 1], GL15.GL_QUERY_RESULT);
            double ms = Math.max(0, stop - start) / 1e6;
            long before = start;
            double rays = 0, wallMarch = 0, wallResolve = 0, near = 0;
            StringBuilder parts = new StringBuilder();
            // parts in the order their stamps were issued (the dust pass runs before the rays): each part is the time from the
            // stamp issued before it; a stamp never issued this frame counts nothing
            for (int o = 0; o < ORDER_N[i]; o++) {
                int q = ISSUED_ORDER[i][o];
                long at = GL33.glGetQueryObjecti64(QUERIES[STAMPS * i + q], GL15.GL_QUERY_RESULT);
                double part = Math.max(0, at - before) / 1e6;
                PART_SUM[q - 1] += part;
                parts.append(String.format(Locale.ROOT, " %.1f", part));
                if (q - 1 == RAYS_PART) rays = part;
                if (q == 2) near = part;
                if (q == 6) wallMarch = part;
                if (q == 7 || q == 8) wallResolve += part; // Pack and resolve both scale with atlas pixels.
                before = Math.max(before, at);
            }
            gpuSum += ms;
            lastFrameMs = ms;
            gpuMax = Math.max(gpuMax, ms);
            gpuFrames++;
            if (ms - SUBMIT[i] / 1e6 >= GpuWatch.FLOOR_MS && watch().watched()) {
                // a frame the watch takes: its parts, the render thread's wall and CPU time between the stamps, what it did
                Incoming.LOG.warn(String.format(Locale.ROOT, "Nuclear dust pall: %.1f ms on the GPU (parts%s); render thread %.1f ms between "
                        + "the stamps, %.1f ms of it on CPU; %s", ms, parts, SUBMIT[i] / 1e6, CPU[i] / 1e6, EVENTS[i]));
            }
            measured(ms - SUBMIT[i] / 1e6);
            int was = DETAIL.level;
            if (DETAIL.sample(ms, rays, wallMarch, wallResolve, near, ISSUED[i], DETAIL.turned(i), now)) {
                Step to = LADDER[DETAIL.level];
                Incoming.LOG.info(String.format(Locale.ROOT,
                        "Nuclear volume rung %d → %d (setting %d, %.2f ms, budget %.1f ms), wall 1/%d × %d steps",
                        was, DETAIL.level, DETAIL.ceiling, DETAIL.lastMean, DETAIL.budget, to.wallDiv, to.wallSteps));
            }
            ISSUED[i] = -1;
        }
    }

    /** Volume turned off by {@link GpuWatch} for this session. */
    private static boolean gpuOff() {
        return watch != null && watch.state() == GpuWatch.State.OFF;
    }

    /** The session watchdog, created on first use (render thread: it names the renderer). */
    static GpuWatch watch() {
        if (watch == null) watch = new GpuWatch(GlUtil.getRenderer());
        return watch;
    }

    /**
     * One measured pall frame of the current view, {@code gpuMs} of GPU work: the session watchdog takes it, a change is
     * reported once, and the latch applies to this view at once.
     */
    static void measured(double gpuMs) {
        GpuWatch w = watch();
        GpuWatch.State changed = w.sample(gpuMs);
        latch();
        if (changed == GpuWatch.State.FLOOR) {
            Incoming.LOG.warn(String.format(Locale.ROOT, "Nuclear dust pall: one frame took %.0f ms on the GPU (%s); detail held at %s for this session",
                    w.cause(), w.renderer(), LADDER[DETAIL.level].describe()));
        } else if (changed == GpuWatch.State.OFF) {
            Incoming.LOG.warn(String.format(Locale.ROOT, "Nuclear dust pall: one frame took %.0f ms on the GPU (%s), near the driver's 2 s reset; "
                    + "nuclear volume (fireball, mushroom cloud, dust wall, pall) off for this session", w.cause(), w.renderer()));
            Minecraft.getInstance().gui.getChat().addMessage(Component.translatable("incoming.pall.gpu_off").withStyle(ChatFormatting.YELLOW));
        }
    }

    /**
     * The session watchdog's latch on the current view's detail: past WATCHING, the last rung. Each view takes it at its
     * own next sample or draw — the one that tripped it, the others already swapped out, and views created later: a
     * transition is reported once, so a per-view floor on the transition alone left the other views at their rung.
     */
    static void latch() {
        if (watch != null && watch.state() != GpuWatch.State.WATCHING && !DETAIL.floored) DETAIL.floor();
    }

    /** Timestamp before passes; −1 — unmeasured frame (unsupported or all pairs still pending). */
    private static int begin() {
        if (!timer() || ISSUED[ring] >= 0) return -1;
        GL33.glQueryCounter(QUERIES[STAMPS * ring], GL33.GL_TIMESTAMP);
        ORDER_N[ring] = 0;
        SUBMIT[ring] = System.nanoTime();
        CPU[ring] = THREADS.getCurrentThreadCpuTime();
        return ring;
    }

    /** Timestamp k between passes of the measured frame. */
    static void stamp(int pair, int k) {
        if (pair < 0) return;
        GL33.glQueryCounter(QUERIES[STAMPS * pair + k], GL33.GL_TIMESTAMP);
        if (ORDER_N[pair] < STAMPS) ISSUED_ORDER[pair][ORDER_N[pair]++] = k;
    }

    /** Timestamp after passes: pair pending, read after a few frames ({@link #poll}). */
    private static void end(int pair) {
        if (pair < 0) return;
        GL33.glQueryCounter(QUERIES[STAMPS * pair + STAMPS - 1], GL33.GL_TIMESTAMP);
        if (ORDER_N[pair] < STAMPS) ISSUED_ORDER[pair][ORDER_N[pair]++] = STAMPS - 1;
        SUBMIT[pair] = System.nanoTime() - SUBMIT[pair];
        CPU[pair] = THREADS.getCurrentThreadCpuTime() - CPU[pair];
        EVENTS[pair] = note.toString();
        note = new StringBuilder();
        ISSUED[pair] = DETAIL.generation;
        DETAIL.issued(pair);
        ring = (pair + 1) % RING;
    }

    /** Once per second (layer tick): timing summary. */
    static void second() {
        lastGpuMean = gpuFrames > 0 ? gpuSum / gpuFrames : 0;
        for (int k = 0; k < PART_SUM.length; k++) {
            LAST_PART[k] = gpuFrames > 0 ? PART_SUM[k] / gpuFrames : 0;
            PART_SUM[k] = 0;
        }
        lastGpuMax = gpuMax;
        lastDrawn = drawn;
        gpuSum = gpuMax = 0;
        gpuFrames = drawn = 0;
    }

    /**
     * Diagnostics (the sandbox's per-frame trace): frames drawn, the rung, its ray interleave and near-volume slice turn, the
     * histories kept (rays, the volumes' half, the near volume), the last measured GPU time and the ladder's state.
     */
    public static String trace() {
        Step step = LADDER[Math.max(0, DETAIL.level)];
        return String.format(Locale.ROOT, "drawn %d rung %d interleave %d slices 1/%d history %b/%b/%b gpu %.2f ms budget %.1f window %.2f changes %d",
                drawnTotal, DETAIL.level, step.interleave(), step.volume(), history, heroHistory, volumeHistory, lastFrameMs, DETAIL.budget,
                DETAIL.lastMean, DETAIL.changes);
    }

    /** Scenario line: pall frames per second, resolution, detail rung, GPU time. */
    public static String describe() {
        if (lastDrawn == 0) return failed ? "failed" : gpuOff() ? "off by the GPU watchdog" : "off";
        Step step = LADDER[Math.max(0, DETAIL.level)];
        Step top = LADDER[Math.max(0, DETAIL.ceiling)];
        String gpu = timer < 0 ? "gpu n/a" : String.format(Locale.ROOT,
                "gpu %.2f ms (longest %.2f, budget %.1f; preparation %.2f, near volume %.2f + sums %.2f, rays %.2f, accumulation %.2f, wall march %.2f, pack %.2f, wall resolve %.2f, composites %.2f)",
                lastGpuMean, lastGpuMax, DETAIL.budget, LAST_PART[0], LAST_PART[1], LAST_PART[2], LAST_PART[3], LAST_PART[4], LAST_PART[5], LAST_PART[6], LAST_PART[7], LAST_PART[8]);
        return String.format(Locale.ROOT, "%d frames, %d×%d, near volume %d×%d×%d to %.0f blocks, detail %s (step %d of %d, setting %s, %s, %d changes), %s; %s",
                lastDrawn, lowW, lowH, volumeW / VOLUME_COLUMNS, volumeH / (VOLUME_SLICES / VOLUME_COLUMNS), VOLUME_SLICES, VOLUME_FAR, step.describe(), DETAIL.level, LADDER.length - 1, top.describe(),
                DETAIL.pinned ? "pinned" : "by GPU budget", DETAIL.changes, gpu, OpenAir.describe());
    }

    /**
     * Replay seek, world change, frame without pall: history belongs to a different frame; detail ignores timestamps recorded
     * before this (pall may return elsewhere, minutes later).
     */
    public static void reset() {
        if (previousEye != null) DETAIL.restart();
        history = false;
        previousEye = null;
        // release maps of previous detonation fires (textures remain for the next one)
        FIRE_SOURCE[0] = FIRE_SOURCE[1] = null;
        FIRE_NOW[0] = FIRE_NOW[1] = -1;
        GROUND_SOURCE[0] = GROUND_SOURCE[1] = null;
        GROUND_NOW[0] = GROUND_NOW[1] = -1;
    }

    /** Saved only for secondary views; swapping leaves the primary draw path and operation order unchanged. */
    public static final class ViewState {
        private int noise = -1, blue = -1;
        private Detail DETAIL = new Detail();
        private int fullW;
        private int fullH;
        private int lowW;
        private int lowH;
        private int factor;
        private int interleave = 1;
        private int cellsW;
        private int cellsH;
        private int[] TEXTURES = {-1, -1, -1, -1, -1, -1, -1, -1};
        private int[] FBOS = {-1, -1, -1, -1, -1};
        private boolean heroHistory;
        private int[] VOLUME = {-1, -1, -1, -1, -1, -1};
        private int[] VOLUME_FBOS = {-1, -1, -1, -1};
        private int volumeW;
        private int volumeH;
        private int volumeFrameW;
        private int volumeFrameH;
        private int[] VOLUME_TILES = {0, 0, 0, 0};
        private int volumeLatest;
        private boolean volumeHistory;
        private boolean volumeGrid, sumsGrid;
        private float volumeGridFar = HeroTiles.GRID_FAR_MIN;
        private int gridSum = -1, gridSumFbo = -1, gridSumW, gridSumH;
        private int latest;
        private int table = -1;
        private int mushrooms = -1;
        private int shadowMap = -1;
        private int shadowFbo = -1;
        private int footMap = -1;
        private int footFbo = -1;
        private int tauMap = -1;
        private int tauFbo = -1;
        private int frameCopy = -1;
        private int copyW;
        private int copyH;
        private int[] FIRE = {-1, -1};
        private int[] FIRE_SIDE = new int[2];
        private int[] FIRE_VERSION = new int[2];
        private int[] FIRE_NOW = {-1, -1};
        private Object[] FIRE_SOURCE = new Object[2];
        private int[] GROUND = {-1, -1};
        private int[] GROUND_SIDE = new int[2];
        private int[] GROUND_VERSION = new int[2];
        private int[] GROUND_NOW = {-1, -1};
        private Object[] GROUND_SOURCE = new Object[2];
        private FloatBuffer groundBuffer;
        private FloatBuffer fireBuffer;
        private FloatBuffer tableBuffer;
        private FloatBuffer mushroomBuffer;
        private boolean history;
        private Matrix4f VIEW_PROJECTION = new Matrix4f();
        private Matrix4f INVERSE = new Matrix4f();
        private Matrix4f PREVIOUS = new Matrix4f();
        private Vector3f FORWARD = new Vector3f();
        private Vec3 previousEye;
        private long frame;
        private int[] VIEWPORT = new int[4];
        private int[] QUERIES = new int[STAMPS * RING];
        private int[] ISSUED = new int[RING];
        private int[][] ISSUED_ORDER = new int[RING][STAMPS];
        private int[] ORDER_N = new int[RING];
        private long[] SUBMIT = new long[RING];
        private int ring;
        private int timer;
        private double gpuSum;
        private double gpuMax;
        private double lastGpuMean;
        private double lastGpuMax;
        private double[] PART_SUM = new double[STAMPS - 1];
        private double[] LAST_PART = new double[STAMPS - 1];
        private int gpuFrames;
        private int drawn;
        private int lastDrawn;

        void close() {
            dust.close();
            FxViews.textures(TEXTURES); FxViews.textures(VOLUME); FxViews.textures(FIRE); FxViews.textures(GROUND);
            FxViews.textures(table, mushrooms, noise, blue, shadowMap, footMap, tauMap, frameCopy, gridSum);
            FxViews.framebuffers(FBOS); FxViews.framebuffers(VOLUME_FBOS); FxViews.framebuffers(shadowFbo, footFbo, tauFbo, gridSumFbo);
            for (int query : QUERIES) if (query > 0) org.lwjgl.opengl.GL15.glDeleteQueries(query);
            org.lwjgl.system.MemoryUtil.memFree(groundBuffer); org.lwjgl.system.MemoryUtil.memFree(fireBuffer);
            org.lwjgl.system.MemoryUtil.memFree(tableBuffer); org.lwjgl.system.MemoryUtil.memFree(mushroomBuffer);
        }

        /** The dust wave's own targets and history in this view. */
        private final DustWallPass.ViewState dust = new DustWallPass.ViewState();

        public void swap() {
            dust.swap();
            int oldNoise = PallPass.noise; PallPass.noise = noise; noise = oldNoise;
            int oldBlue = PallPass.blue; PallPass.blue = blue; blue = oldBlue;
            Detail oldDETAIL = PallPass.DETAIL;
            PallPass.DETAIL = DETAIL;
            DETAIL = oldDETAIL;
            int oldfullW = PallPass.fullW;
            PallPass.fullW = fullW;
            fullW = oldfullW;
            int oldfullH = PallPass.fullH;
            PallPass.fullH = fullH;
            fullH = oldfullH;
            int oldlowW = PallPass.lowW;
            PallPass.lowW = lowW;
            lowW = oldlowW;
            int oldlowH = PallPass.lowH;
            PallPass.lowH = lowH;
            lowH = oldlowH;
            int oldfactor = PallPass.factor;
            PallPass.factor = factor;
            factor = oldfactor;
            int oldinterleave = PallPass.interleave;
            PallPass.interleave = interleave;
            interleave = oldinterleave;
            int oldcellsW = PallPass.cellsW;
            PallPass.cellsW = cellsW;
            cellsW = oldcellsW;
            int oldcellsH = PallPass.cellsH;
            PallPass.cellsH = cellsH;
            cellsH = oldcellsH;
            int[] oldTEXTURES = PallPass.TEXTURES;
            PallPass.TEXTURES = TEXTURES;
            TEXTURES = oldTEXTURES;
            int[] oldFBOS = PallPass.FBOS;
            PallPass.FBOS = FBOS;
            FBOS = oldFBOS;
            int[] oldVOLUME = PallPass.VOLUME;
            PallPass.VOLUME = VOLUME;
            VOLUME = oldVOLUME;
            int[] oldVOLUME_FBOS = PallPass.VOLUME_FBOS;
            PallPass.VOLUME_FBOS = VOLUME_FBOS;
            VOLUME_FBOS = oldVOLUME_FBOS;
            int oldvolumeW = PallPass.volumeW;
            PallPass.volumeW = volumeW;
            volumeW = oldvolumeW;
            int oldvolumeH = PallPass.volumeH;
            PallPass.volumeH = volumeH;
            volumeH = oldvolumeH;
            int oldvolumeFrameW = PallPass.volumeFrameW;
            PallPass.volumeFrameW = volumeFrameW;
            volumeFrameW = oldvolumeFrameW;
            int oldvolumeFrameH = PallPass.volumeFrameH;
            PallPass.volumeFrameH = volumeFrameH;
            volumeFrameH = oldvolumeFrameH;
            int[] oldVOLUME_TILES = PallPass.VOLUME_TILES;
            PallPass.VOLUME_TILES = VOLUME_TILES;
            VOLUME_TILES = oldVOLUME_TILES;
            int oldvolumeLatest = PallPass.volumeLatest;
            PallPass.volumeLatest = volumeLatest;
            volumeLatest = oldvolumeLatest;
            boolean oldvolumeHistory = PallPass.volumeHistory;
            PallPass.volumeHistory = volumeHistory;
            volumeHistory = oldvolumeHistory;
            boolean oldvolumeGrid = PallPass.volumeGrid;
            PallPass.volumeGrid = volumeGrid;
            volumeGrid = oldvolumeGrid;
            boolean oldsumsGrid = PallPass.sumsGrid;
            PallPass.sumsGrid = sumsGrid;
            sumsGrid = oldsumsGrid;
            float oldvolumeGridFar = PallPass.volumeGridFar;
            PallPass.volumeGridFar = volumeGridFar;
            volumeGridFar = oldvolumeGridFar;
            int oldgridSum = PallPass.gridSum;
            PallPass.gridSum = gridSum;
            gridSum = oldgridSum;
            int oldgridSumFbo = PallPass.gridSumFbo;
            PallPass.gridSumFbo = gridSumFbo;
            gridSumFbo = oldgridSumFbo;
            int oldgridSumW = PallPass.gridSumW;
            PallPass.gridSumW = gridSumW;
            gridSumW = oldgridSumW;
            int oldgridSumH = PallPass.gridSumH;
            PallPass.gridSumH = gridSumH;
            gridSumH = oldgridSumH;
            boolean oldheroHistory = PallPass.heroHistory;
            PallPass.heroHistory = heroHistory;
            heroHistory = oldheroHistory;
            int oldlatest = PallPass.latest;
            PallPass.latest = latest;
            latest = oldlatest;
            int oldtable = PallPass.table;
            PallPass.table = table;
            table = oldtable;
            int oldmushrooms = PallPass.mushrooms;
            PallPass.mushrooms = mushrooms;
            mushrooms = oldmushrooms;
            int oldshadowMap = PallPass.shadowMap;
            PallPass.shadowMap = shadowMap;
            shadowMap = oldshadowMap;
            int oldshadowFbo = PallPass.shadowFbo;
            PallPass.shadowFbo = shadowFbo;
            shadowFbo = oldshadowFbo;
            int oldfootMap = PallPass.footMap;
            PallPass.footMap = footMap;
            footMap = oldfootMap;
            int oldfootFbo = PallPass.footFbo;
            PallPass.footFbo = footFbo;
            footFbo = oldfootFbo;
            int oldtauMap = PallPass.tauMap;
            PallPass.tauMap = tauMap;
            tauMap = oldtauMap;
            int oldtauFbo = PallPass.tauFbo;
            PallPass.tauFbo = tauFbo;
            tauFbo = oldtauFbo;
            int oldframeCopy = PallPass.frameCopy;
            PallPass.frameCopy = frameCopy;
            frameCopy = oldframeCopy;
            int oldcopyW = PallPass.copyW;
            PallPass.copyW = copyW;
            copyW = oldcopyW;
            int oldcopyH = PallPass.copyH;
            PallPass.copyH = copyH;
            copyH = oldcopyH;
            int[] oldFIRE = PallPass.FIRE;
            PallPass.FIRE = FIRE;
            FIRE = oldFIRE;
            int[] oldFIRE_SIDE = PallPass.FIRE_SIDE;
            PallPass.FIRE_SIDE = FIRE_SIDE;
            FIRE_SIDE = oldFIRE_SIDE;
            int[] oldFIRE_VERSION = PallPass.FIRE_VERSION;
            PallPass.FIRE_VERSION = FIRE_VERSION;
            FIRE_VERSION = oldFIRE_VERSION;
            int[] oldFIRE_NOW = PallPass.FIRE_NOW;
            PallPass.FIRE_NOW = FIRE_NOW;
            FIRE_NOW = oldFIRE_NOW;
            Object[] oldFIRE_SOURCE = PallPass.FIRE_SOURCE;
            PallPass.FIRE_SOURCE = FIRE_SOURCE;
            FIRE_SOURCE = oldFIRE_SOURCE;
            int[] oldGROUND = PallPass.GROUND;
            PallPass.GROUND = GROUND;
            GROUND = oldGROUND;
            int[] oldGROUND_SIDE = PallPass.GROUND_SIDE;
            PallPass.GROUND_SIDE = GROUND_SIDE;
            GROUND_SIDE = oldGROUND_SIDE;
            int[] oldGROUND_VERSION = PallPass.GROUND_VERSION;
            PallPass.GROUND_VERSION = GROUND_VERSION;
            GROUND_VERSION = oldGROUND_VERSION;
            int[] oldGROUND_NOW = PallPass.GROUND_NOW;
            PallPass.GROUND_NOW = GROUND_NOW;
            GROUND_NOW = oldGROUND_NOW;
            Object[] oldGROUND_SOURCE = PallPass.GROUND_SOURCE;
            PallPass.GROUND_SOURCE = GROUND_SOURCE;
            GROUND_SOURCE = oldGROUND_SOURCE;
            FloatBuffer oldgroundBuffer = PallPass.groundBuffer;
            PallPass.groundBuffer = groundBuffer;
            groundBuffer = oldgroundBuffer;
            FloatBuffer oldfireBuffer = PallPass.fireBuffer;
            PallPass.fireBuffer = fireBuffer;
            fireBuffer = oldfireBuffer;
            FloatBuffer oldtableBuffer = PallPass.tableBuffer;
            PallPass.tableBuffer = tableBuffer;
            tableBuffer = oldtableBuffer;
            FloatBuffer oldmushroomBuffer = PallPass.mushroomBuffer;
            PallPass.mushroomBuffer = mushroomBuffer;
            mushroomBuffer = oldmushroomBuffer;
            boolean oldhistory = PallPass.history;
            PallPass.history = history;
            history = oldhistory;
            Matrix4f oldVIEW_PROJECTION = PallPass.VIEW_PROJECTION;
            PallPass.VIEW_PROJECTION = VIEW_PROJECTION;
            VIEW_PROJECTION = oldVIEW_PROJECTION;
            Matrix4f oldINVERSE = PallPass.INVERSE;
            PallPass.INVERSE = INVERSE;
            INVERSE = oldINVERSE;
            Matrix4f oldPREVIOUS = PallPass.PREVIOUS;
            PallPass.PREVIOUS = PREVIOUS;
            PREVIOUS = oldPREVIOUS;
            Vector3f oldFORWARD = PallPass.FORWARD;
            PallPass.FORWARD = FORWARD;
            FORWARD = oldFORWARD;
            Vec3 oldpreviousEye = PallPass.previousEye;
            PallPass.previousEye = previousEye;
            previousEye = oldpreviousEye;
            long oldframe = PallPass.frame;
            PallPass.frame = frame;
            frame = oldframe;
            int[] oldVIEWPORT = PallPass.VIEWPORT;
            PallPass.VIEWPORT = VIEWPORT;
            VIEWPORT = oldVIEWPORT;
            int[] oldQUERIES = PallPass.QUERIES;
            PallPass.QUERIES = QUERIES;
            QUERIES = oldQUERIES;
            int[] oldISSUED = PallPass.ISSUED;
            PallPass.ISSUED = ISSUED;
            ISSUED = oldISSUED;
            int[][] oldOrder = PallPass.ISSUED_ORDER;
            PallPass.ISSUED_ORDER = ISSUED_ORDER;
            ISSUED_ORDER = oldOrder;
            int[] oldOrderN = PallPass.ORDER_N;
            PallPass.ORDER_N = ORDER_N;
            ORDER_N = oldOrderN;
            long[] oldSUBMIT = PallPass.SUBMIT;
            PallPass.SUBMIT = SUBMIT;
            SUBMIT = oldSUBMIT;
            int oldring = PallPass.ring;
            PallPass.ring = ring;
            ring = oldring;
            int oldtimer = PallPass.timer;
            PallPass.timer = timer;
            timer = oldtimer;
            double oldgpuSum = PallPass.gpuSum;
            PallPass.gpuSum = gpuSum;
            gpuSum = oldgpuSum;
            double oldgpuMax = PallPass.gpuMax;
            PallPass.gpuMax = gpuMax;
            gpuMax = oldgpuMax;
            double oldlastGpuMean = PallPass.lastGpuMean;
            PallPass.lastGpuMean = lastGpuMean;
            lastGpuMean = oldlastGpuMean;
            double oldlastGpuMax = PallPass.lastGpuMax;
            PallPass.lastGpuMax = lastGpuMax;
            lastGpuMax = oldlastGpuMax;
            double[] oldPART_SUM = PallPass.PART_SUM;
            PallPass.PART_SUM = PART_SUM;
            PART_SUM = oldPART_SUM;
            double[] oldLAST_PART = PallPass.LAST_PART;
            PallPass.LAST_PART = LAST_PART;
            LAST_PART = oldLAST_PART;
            int oldgpuFrames = PallPass.gpuFrames;
            PallPass.gpuFrames = gpuFrames;
            gpuFrames = oldgpuFrames;
            int olddrawn = PallPass.drawn;
            PallPass.drawn = drawn;
            drawn = olddrawn;
            int oldlastDrawn = PallPass.lastDrawn;
            PallPass.lastDrawn = lastDrawn;
            lastDrawn = oldlastDrawn;
        }
    }
}
