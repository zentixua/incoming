package ua.zentix.incoming.client.fx.smoke;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Prototype switch and source side of the closed-form smooth haze ({@link HazeFrame}, evaluator (b) of the conventional-smoke
 * design review): a blast cloud whose thermal has stopped rising ({@link SmokeGrid.Source#settled} = 1, the passive drifting
 * smoke {@code SmokePuffs} already draws soft) leaves the puffs and is drawn by the pall ray as Gaussians. Off unless
 * {@code -Dincoming.haze=true} (or {@link #enable}); main's picture is unchanged without it.
 * <p>
 * Snapshots refresh within {@link #REFRESH_NANOS} a frame, oldest first (a source enters only once it has one: no frame
 * without its smoke). The hand-over is a step at settled = 1 (no crossfade: prototype limit, experiment E6).
 */
public final class HazeSources {
    /** CPU budget for snapshot refreshes per frame, ns. */
    static final long REFRESH_NANOS = 1_000_000;
    private static boolean on = Boolean.getBoolean("incoming.haze");
    private static final Map<SmokeGrid.Source, HazeFrame.Snapshot> SNAPSHOTS = new IdentityHashMap<>();
    private static final Set<SmokeGrid.Source> TAKEN = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final HazeFrame FRAME = new HazeFrame();
    private static final HazeFrame.Collect COLLECT = new HazeFrame.Collect();
    private static HazeFrame.Snapshot[] list = new HazeFrame.Snapshot[64];
    private static double sunX = 0, sunY = 1, sunZ = 0;
    private static long nanosRefresh;
    private static int refreshed;

    private HazeSources() {}

    public static boolean on() {
        return on;
    }

    private static boolean suspended;

    /** A/B: snapshots stay current, but nothing is taken (the puffs draw every cloud) while suspended. */
    public static void suspend(boolean yes) {
        suspended = yes;
    }

    public static void enable(boolean yes) {
        on = yes;
        if (!yes) reset();
    }

    /** The frame's sun (unit, toward it): light depths of the next refreshes. */
    public static void sun(double x, double y, double z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        if (l > 0) {
            sunX = x / l;
            sunY = y / l;
            sunZ = z / l;
        }
    }

    public static void reset() {
        SNAPSHOTS.clear();
        TAKEN.clear();
        FRAME.count = 0;
    }

    /** Sources the haze draws this frame (the puffs skip them). */
    public static Set<SmokeGrid.Source> taken() {
        return TAKEN;
    }

    /** This frame's clump table (eye-relative); tiles are binned by {@code HazePass} with the frame's matrices. */
    public static HazeFrame frame() {
        return FRAME;
    }

    /** Frame update at the eye: which sources the haze takes, budgeted refreshes, merged table. */
    static void update(List<SmokeGrid.Source> sources, double seconds, double ex, double ey, double ez) {
        if (!on) return;
        long t0 = System.nanoTime();
        Set<SmokeGrid.Source> live = Collections.newSetFromMap(new IdentityHashMap<>());
        live.addAll(sources);
        SNAPSHOTS.keySet().retainAll(live);
        List<SmokeGrid.Source> due = new ArrayList<>();
        for (SmokeGrid.Source s : sources) {
            if (s.ended() || !s.drawsGlow() || s.settled(seconds) < 1) {
                SNAPSHOTS.remove(s);
                continue;
            }
            due.add(s);
        }
        due.sort((a, b) -> Double.compare(at(a), at(b)));
        refreshed = 0;
        for (SmokeGrid.Source s : due) {
            if (System.nanoTime() - t0 > REFRESH_NANOS) break;
            COLLECT.clear();
            if (!s.emit(seconds, COLLECT)) {
                SNAPSHOTS.remove(s);
                continue;
            }
            HazeFrame.Snapshot snap = SNAPSHOTS.computeIfAbsent(s, k -> new HazeFrame.Snapshot());
            HazeFrame.source(COLLECT, sunX, sunY, sunZ, seconds, snap);
            refreshed++;
        }
        nanosRefresh = System.nanoTime() - t0;
        TAKEN.clear();
        if (suspended) {
            FRAME.count = 0;
            return;
        }
        int n = 0;
        if (list.length < SNAPSHOTS.size()) list = new HazeFrame.Snapshot[SNAPSHOTS.size() * 2];
        for (Map.Entry<SmokeGrid.Source, HazeFrame.Snapshot> e : SNAPSHOTS.entrySet()) {
            TAKEN.add(e.getKey());
            list[n++] = e.getValue();
        }
        FRAME.frame(list, n, ex, ey, ez);
    }

    private static double at(SmokeGrid.Source s) {
        HazeFrame.Snapshot snap = SNAPSHOTS.get(s);
        return snap == null ? Double.NEGATIVE_INFINITY : snap.at;
    }

    /** World mass centre of the taken clouds' snapshots (x, y, z), or null without one (scenario framing). */
    public static double[] centre() {
        double x = 0, y = 0, z = 0, m = 0;
        for (HazeFrame.Snapshot s : SNAPSHOTS.values()) {
            for (int i = 0; i < s.n; i++) {
                int at = i * HazeFrame.F;
                double w = s.c[at + 5];
                x += w * s.c[at];
                y += w * s.c[at + 1];
                z += w * s.c[at + 2];
                m += w;
            }
        }
        return m > 0 ? new double[] {x / m, y / m, z / m} : null;
    }

    /** Log line: sources, clumps, refreshes and CPU times, binned depth dropped by full tiles. */
    public static String describe() {
        HazeFrame f = FRAME;
        return String.format(java.util.Locale.ROOT,
                "haze %s: %d sources, %d clumps (table %d), refresh %d in %.2f ms, merge %.2f ms, bin %.2f ms, tiles %dx%d max %d, overfull %d, dropped %.4f of %.1f, faint %d, off screen %d, max tau %.3g, %s",
                on ? "on" : "off", SNAPSHOTS.size(), f.clumps(), f.count, refreshed, nanosRefresh / 1e6, f.nanosMerge / 1e6, f.nanosBin / 1e6,
                f.tilesX, f.tilesY, f.maxList, f.overfull, f.binned > 0 ? f.dropped / f.binned : 0, f.binned, f.faint, f.outside, f.maxTau, f.first);
    }
}
