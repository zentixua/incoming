package ua.zentix.incoming.client.far;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.slf4j.Logger;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

/**
 * Per-frame log of the smoke frame's discrete steps (diagnostics, {@code alt/jitter2-rig-plan.md}): with
 * {@code -Dincoming.smoke.flicklog=<path>} the client writes one CSV line per drawn frame to that path and the 50
 * largest smoke quads on screen to {@code <path>.quads.csv}, so a pop frame in a video can be matched to its cause.
 * Unset, nothing is recorded and nothing is allocated.
 * <p>
 * Frame columns: frame number, wall time (ms since the log opened), frame interval (ms), the frame's smoke clock (s:
 * a Flashback export steps it evenly while wall time does not), whether a newly completed plan
 * was drawn, its planner time (ms), switches, smoke quads drawn, merge level, cluster share, fill, floor and raw floor
 * (screens), the plan's merge counts (joining, fading out, snapped, completed), fit counts (fading in, waiting, fading
 * out, cut at once), quads the drawn recording's trim left out, conceal counts (hidden whole, changed), adjacent
 * order swaps among smoke quads drawn in both frames (far-to-near order), quads of the top 50 not in the last frame's
 * top 50, and a hash of the top 50 (identity, opacity and shade in 1/64).
 */
final class SmokeFlickLog {
    private static final Logger LOG = LogUtils.getLogger();
    static final String PROPERTY = "incoming.smoke.flicklog";
    static final int TOP = 50;
    @Nullable
    private static SmokeFlickLog log;
    private static boolean opened;

    private final BufferedWriter frames, quads;
    private final long start = System.nanoTime();
    private long frame, lastNanos;
    // this frame's smoke quads: identity, depth (m), half-size on screen (px), opacity, shade, sun
    private long[] ids = new long[1024];
    private double[] depth = new double[1024], half = new double[1024];
    private float[] alpha = new float[1024], shade = new float[1024], sun = new float[1024];
    private int n;
    private Integer[] byDepth = new Integer[0];
    private final Long2IntOpenHashMap rankWas = new Long2IntOpenHashMap(), rankNow = new Long2IntOpenHashMap();
    private long[] topWas = new long[0];
    private double pixel = 1, seconds;
    private Vector3f forward = new Vector3f(0, 0, 1);

    private SmokeFlickLog(Path path) throws IOException {
        frames = Files.newBufferedWriter(path, StandardCharsets.UTF_8);
        quads = Files.newBufferedWriter(Path.of(path + ".quads.csv"), StandardCharsets.UTF_8);
        frames.write("frame,ms,dt_ms,smoke_s,new_plan,plan_ms,off,quads,level,share,fill,floor,raw,joining,leaving,snapped,completed,fit_in,fit_waiting,"
                + "fit_out,fit_cut,trimmed,conceal_hidden,conceal_changed,order_swaps,top_changed,top_hash\n");
        quads.write("frame,rank,id,half_px,depth_m,alpha,shade,sun\n");
        rankWas.defaultReturnValue(-1);
        rankNow.defaultReturnValue(-1);
        Runtime.getRuntime().addShutdownHook(new Thread(this::close, "Incoming smoke flicker log"));
    }

    /** The log, when the property is set (opened once per session). */
    @Nullable
    static SmokeFlickLog active() {
        if (opened) return log;
        opened = true;
        String path = System.getProperty(PROPERTY);
        if (path == null || path.isBlank()) return null;
        try {
            log = new SmokeFlickLog(Path.of(path));
            LOG.info("Smoke flicker log: {}", path);
        } catch (IOException e) {
            LOG.warn("Smoke flicker log {} could not be opened", path, e);
        }
        return log;
    }

    /** A replay begins: the frame's view. */
    void begin(FarView view) {
        n = 0;
        pixel = view.pixel();
        seconds = ua.zentix.incoming.client.fx.smoke.SmokeGrid.seconds(view.partial());
        forward = new Vector3f(view.forward());
    }

    /** One smoke quad drawn: centre from the eye, half-size (m), opacity, shade, sun share. */
    void quad(long id, double dx, double dy, double dz, double halfSize, float a, float sh, float sn) {
        if (a < 0.002f) return;
        double d = dx * forward.x + dy * forward.y + dz * forward.z;
        if (d <= 0.05) return;
        if (n == ids.length) {
            ids = Arrays.copyOf(ids, 2 * n);
            depth = Arrays.copyOf(depth, 2 * n);
            half = Arrays.copyOf(half, 2 * n);
            alpha = Arrays.copyOf(alpha, 2 * n);
            shade = Arrays.copyOf(shade, 2 * n);
            sun = Arrays.copyOf(sun, 2 * n);
        }
        ids[n] = id;
        depth[n] = Math.sqrt(dx * dx + dy * dy + dz * dz);
        half[n] = pixel > 0 ? halfSize / d / pixel : 0;
        alpha[n] = a;
        shade[n] = sh;
        sun[n] = sn;
        n++;
    }

    /** The frame was drawn: write its line and its top quads. */
    void frame(boolean newPlan, int trimmed, long planNanos) {
        long now = System.nanoTime();
        double dt = lastNanos == 0 ? 0 : (now - lastNanos) / 1e6;
        lastNanos = now;
        if (byDepth.length < n) byDepth = new Integer[2 * n];
        for (int i = 0; i < n; i++) byDepth[i] = i;
        // far to near, as the layer sorts them
        Arrays.sort(byDepth, 0, n, (a, b) -> Double.compare(depth[b], depth[a]));
        rankNow.clear();
        int swaps = 0, lastRank = -1;
        for (int k = 0; k < n; k++) {
            long id = ids[byDepth[k]];
            if (id == 0) continue;
            rankNow.put(id, k);
            int was = rankWas.get(id);
            if (was < 0) continue;
            if (lastRank >= 0 && was < lastRank) swaps++;
            lastRank = was;
        }
        rankWas.clear();
        rankWas.putAll(rankNow);
        Integer[] bySize = Arrays.copyOf(byDepth, n);
        Arrays.sort(bySize, (a, b) -> Double.compare(half[b] * half[b] * alpha[b], half[a] * half[a] * alpha[a]));
        int top = Math.min(TOP, n), changed = 0;
        long hash = 1469598103934665603L;
        long[] topNow = new long[top];
        StringBuilder q = new StringBuilder();
        for (int k = 0; k < top; k++) {
            int i = bySize[k];
            topNow[k] = ids[i];
            boolean seen = false;
            for (long w : topWas) if (w == ids[i]) {
                seen = true;
                break;
            }
            if (!seen) changed++;
            hash = (hash ^ ids[i]) * 1099511628211L;
            hash = (hash ^ Math.round(alpha[i] * 64)) * 1099511628211L;
            hash = (hash ^ Math.round(shade[i] * 64)) * 1099511628211L;
            q.append(String.format(Locale.ROOT, "%d,%d,%016x,%.1f,%.1f,%.4f,%.3f,%.3f%n", frame, k, ids[i], half[i], depth[i], alpha[i], shade[i], sun[i]));
        }
        topWas = topNow;
        SmokePuffs.PlanCounts c = SmokePuffs.LAST_COUNTS;
        try {
            frames.write(String.format(Locale.ROOT, "%d,%.2f,%.2f,%.4f,%d,%.2f,%s,%d,%d,%.4f,%.3f,%.3f,%.3f,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%016x%n", frame,
                    (now - start) / 1e6, dt, seconds, newPlan ? 1 : 0, planNanos / 1e6, SmokeSwitches.current().label(), n, SmokePuffs.lastLevel(),
                    SmokePuffs.lastShare(), SmokePuffs.lastFill(), SmokePuffs.lastFloor(), SmokePuffs.lastRaw(), c.made, c.leaving, c.snapped, c.completed,
                    c.fitIn, c.fitWaiting, c.fitOut, c.fitForced, trimmed, c.concealHidden, c.concealChanged, swaps, changed, hash));
            quads.write(q.toString());
            if (frame % 120 == 0) {
                frames.flush();
                quads.flush();
            }
        } catch (IOException e) {
            LOG.warn("Smoke flicker log stopped", e);
            log = null;
        }
        frame++;
    }

    private void close() {
        try {
            frames.close();
            quads.close();
        } catch (IOException ignored) {
            // the session ends
        }
    }
}
