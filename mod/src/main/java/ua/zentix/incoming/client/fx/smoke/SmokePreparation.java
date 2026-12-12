package ua.zentix.incoming.client.fx.smoke;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/** A bounded preparation stage of the smoke sources' emission (their snapshots for the matter rows and ribbons). Render-thread only. */
public final class SmokePreparation {
    /** Presentation limits: retain a full hundred-strike scene, but do not scale preparation with an endless raid. */
    static final int SOURCES = 128, UPDATES = 16;
    static final long NANOS = 2_000_000;
    static final long SOURCE_NANOS = NANOS / 4;
    static final long MAINTENANCE_NANOS = NANOS / 4, MAINTENANCE_SLICE = MAINTENANCE_NANOS / 4;
    private static final long MIN_RESERVE = 50_000;
    /** Presentation: never draw an obsolete position when the camera returns. */
    static final double MAX_SAMPLE_AGE = 0.25;
    /**
     * Selection hysteresis (engineering choice, not physical): a selected cloud's rank counts 20 % higher, so at the
     * {@link #SOURCES} boundary two clouds of near-equal rank do not swap every frame as the camera moves; 20 % of
     * {@code size²/distance²} is a 10 % distance change, so a replaced cloud has really moved down the order.
     */
    static final double RETAIN = 1.2;
    /**
     * Longest time between two draws, s, over which the drawn picture still holds (est.: below 2 frames/s play no
     * longer reads as motion). The frame after a longer one (a hidden game window: the clock ran, nothing drew) starts
     * every cloud afresh at the present: it refreshes every selected source, past {@link #UPDATES} and the frame budget
     * (each still within its {@link #SOURCE_NANOS}), with no rate over the gap; the volume shapes' tracks ({@code
     * ShapeTrack}) rebuild alike. Refreshed a round at a time, the clouds past the first {@link #UPDATES} drew where
     * they stood when the window was hidden.
     */
    public static final double GAP = 0.5;
    private static long deadline = Long.MAX_VALUE;
    private static LongSupplier clock = System::nanoTime;
    private static final Pause PAUSE = new Pause();

    private static final class Pause extends RuntimeException {
        private static final long serialVersionUID = 1L;
        Pause() { super(null, null, false, false); }
    }

    /** Cooperative boundary between complete terrain-path steps, never inside a partially modified step. */
    static void checkpoint() {
        if (deadline != Long.MAX_VALUE && clock.getAsLong() >= deadline) throw PAUSE;
    }

    @FunctionalInterface
    public interface Draw {
        SmokeGrid.Sink sink(SmokeGrid.Source source, double sampledAt);
    }

    private static final class Entry {
        final SmokeGrid.Source source;
        final SmokeBounds bounds = new SmokeBounds();
        Snapshot ready, staging;
        double priority, sampledAt, age;
        long frame, maintained, estimate = SOURCE_NANOS;
        boolean hasSample, dead, legacy, selected, wasSelected, bounded, returning;
        Entry(SmokeGrid.Source source) { this.source = source; }
    }

    private final IdentityHashMap<SmokeGrid.Source, Entry> entries = new IdentityHashMap<>();
    private final ArrayList<Entry> selected = new ArrayList<>(SOURCES), unbounded = new ArrayList<>();
    private final ArrayList<Entry> maintenance = new ArrayList<>();
    private final java.util.PriorityQueue<Entry> nearest = new java.util.PriorityQueue<>(Comparator.comparingDouble(e -> e.priority));
    private long frame;
    /** Grid time of the last draw, s (NaN: none yet, the first draw finds nothing to start afresh). */
    private double drawnAt = Double.NaN;

    public void reset() {
        entries.clear(); selected.clear(); nearest.clear(); maintenance.clear();
        drawnAt = Double.NaN;
    }

    public void draw(List<SmokeGrid.Source> sources, double seconds,
                     double x, double y, double z, Predicate<SmokeBounds> visible, Draw draw) {
        draw(sources, seconds, x, y, z, visible, draw, System::nanoTime);
    }

    void draw(List<SmokeGrid.Source> sources, double seconds,
              double x, double y, double z, Predicate<SmokeBounds> visible, Draw draw, LongSupplier timer) {
        frame++;
        boolean gap = seconds - drawnAt > GAP;
        drawnAt = seconds;
        long frameDeadline = timer.getAsLong() + NANOS;
        selected.clear();
        unbounded.clear();
        nearest.clear();
        maintenance.clear();
        for (var it = sources.iterator(); it.hasNext();) {
            SmokeGrid.Source s = it.next();
            Entry e = entries.computeIfAbsent(s, Entry::new);
            e.frame = frame;
            boolean retained = e.selected;
            e.wasSelected = e.selected;
            e.legacy = e.selected = e.bounded = false;
            if (s.ended() || e.dead) { entries.remove(s); it.remove(); continue; }
            e.bounds.clear();
            boolean bounded = s.bounds(seconds, e.bounds);
            e.bounded = bounded;
            if (bounded && (e.bounds.empty() || !visible.test(e.bounds))) continue;
            if (!bounded && !s.budgeted()) {
                // Nuclear sources keep their established path and limits.
                e.legacy = true;
                continue;
            }
            e.age = s.age(seconds);
            if (!bounded) {
                // Fire plumes and launch clouds have no bounds to rank by distance: always drawn, as before, without
                // taking any of the nearest-cloud places; their refreshes share the frame budget.
                e.priority = Double.MAX_VALUE;
                unbounded.add(e);
                continue;
            }
            e.priority = e.bounds.priority(x, y, z);
            // Keep selected clouds across small camera movements at the capacity boundary.
            if (retained) e.priority *= RETAIN;
            if (nearest.size() < SOURCES) nearest.add(e);
            else if (e.priority > nearest.element().priority) { nearest.poll(); nearest.add(e); }
        }
        entries.values().removeIf(e -> e.frame != frame);
        selected.addAll(nearest);
        selected.addAll(unbounded);
        for (Entry e : selected) {
            e.selected = true;
            // Only a return from exclusion invalidates an old snapshot. Continuously visible clouds must remain
            // present even when low FPS makes the refresh round longer than this threshold.
            if (!e.wasSelected) e.returning = true;
            if (seconds < e.sampledAt || e.returning && seconds - e.sampledAt > MAX_SAMPLE_AGE) e.hasSample = false;
        }
        for (Entry e : entries.values()) if (e.bounded && !e.selected && !e.dead && e.source.age(seconds) >= 1)
            maintenance.add(e);
        maintenance.sort(Comparator.comparingLong(e -> e.maintained));
        // Real sample age includes time off screen. Young rapidly changing clouds get the first slots;
        // otherwise refresh the oldest sample first, with contribution breaking ties.
        selected.sort(Comparator.<Entry>comparingInt(e -> e.age < 1 ? 1 : 0).reversed()
                .thenComparing(Comparator.comparingDouble((Entry e) -> e.hasSample ? seconds - e.sampledAt : Double.POSITIVE_INFINITY).reversed())
                .thenComparing(Comparator.comparingDouble((Entry e) -> e.priority).reversed()));
        clock = timer;
        long visibleDeadline = frameDeadline - (maintenance.isEmpty() ? 0 : MAINTENANCE_NANOS);
        try {
            int updates = 0;
            for (Entry e : selected) {
                // The refresh count limits blast clouds; plumes and launch clouds are limited by the time alone.
                if (e.bounded && updates >= UPDATES && !gap) continue;
                long now = timer.getAsLong();
                if (!gap && now + MIN_RESERVE > visibleDeadline) break;
                // Reserve the measured source cost (with margin), not just the instant of starting emit.
                if (!gap && now + e.estimate > visibleDeadline) continue;
                deadline = gap ? now + SOURCE_NANOS : Math.min(visibleDeadline, now + SOURCE_NANOS);
                if (e.bounded) updates++;
                if (e.staging == null) e.staging = new Snapshot();
                e.staging.clear();
                try {
                    if (!e.source.emit(seconds, e.staging)) { e.dead = true; continue; }
                    Snapshot swap = e.ready; e.ready = e.staging; e.staging = swap;
                    // the sample before (now in staging) gives each entry its rate of change until the next refresh
                    if (e.hasSample && swap != null && seconds > e.sampledAt && !gap)
                        e.ready.rates(swap, seconds - e.sampledAt);
                    else e.ready.still();
                    e.sampledAt = seconds;
                    e.hasSample = true;
                    e.returning = false;
                    e.estimate = Math.clamp((timer.getAsLong() - now) * 5 / 4, MIN_RESERVE, SOURCE_NANOS);
                } catch (Pause ignored) {
                    // Completed path nodes remain cached. A partial cloud is never published.
                    // Its own slice is exhausted; other clouds may still finish within the frame budget.
                    e.estimate = SOURCE_NANOS;
                }
            }
            long maintenanceDeadline = Math.min(frameDeadline, timer.getAsLong() + MAINTENANCE_NANOS);
            int advanced = 0;
            for (Entry e : maintenance) {
                long now = timer.getAsLong();
                if (advanced >= UPDATES || now + MAINTENANCE_SLICE > maintenanceDeadline) break;
                deadline = now + MAINTENANCE_SLICE;
                e.maintained = frame;
                advanced++;
                try { e.source.maintain(seconds); }
                catch (Pause ignored) { /* Fine path nodes are resumable; rotate fairly through hidden sources. */ }
            }
        } finally {
            deadline = Long.MAX_VALUE;
            clock = System::nanoTime;
        }
        // Matter rows bin clumps in emission order. Scheduling refreshes must not reshuffle the cloud every frame.
        for (var it = sources.iterator(); it.hasNext();) {
            SmokeGrid.Source s = it.next();
            Entry e = entries.get(s);
            if (e.legacy) {
                if (!s.emit(seconds, draw.sink(s, seconds))) { entries.remove(s); it.remove(); }
            } else if (e.selected && e.hasSample && !e.dead && seconds >= e.sampledAt) {
                // Between refreshes the sample moves on at its last rate, no farther ahead than the interval it was measured
                // over: a cloud refreshed every few frames (16 refreshes a frame, a round of 100 clouds is ~6 frames, 0.1 s at
                // 60 frames/s) otherwise stood still and stepped once a round (SmokeJitterTest).
                double ahead = Math.min(seconds - e.sampledAt, e.ready.interval);
                e.ready.replay(draw.sink(s, e.sampledAt + ahead), ahead);
            }
        }
    }

    /**
     * Every source's state at grid time {@code seconds}, one line each (dev diagnostics): kind, age, bounds (empty, size),
     * culled, selected, sample age, clumps and their summed drop, dust and soot masses in the drawn sample (blobs in kg,
     * strips in kg per metre at their two ends: a mixed sum, for a pop's onset, not a balance).
     */
    public String describe(double seconds) {
        StringBuilder b = new StringBuilder();
        for (Entry e : entries.values()) {
            SmokeBounds o = e.bounds;
            double water = 0, dust = 0, soot = 0;
            int n = e.ready == null ? 0 : e.ready.count, slots = 0;
            for (int k = 0; k < n; k++) if (e.ready.data[k * Snapshot.WIDTH] >= 2) slots++;
            for (int k = 0; k < n; k++) {
                int i = k * Snapshot.WIDTH + 3;
                if (e.ready.data[k * Snapshot.WIDTH] >= 2) continue;
                if (e.ready.data[k * Snapshot.WIDTH] == 0) { soot += e.ready.data[i + 8]; dust += e.ready.data[i + 9]; water += e.ready.data[i + 10]; }
                else { soot += e.ready.data[i + 5] + e.ready.data[i + 12]; dust += e.ready.data[i + 6] + e.ready.data[i + 13]; }
            }
            b.append(String.format(java.util.Locale.ROOT, "%n  %s@%x age %.2f bounds %s y %.0f..%.0f w %.0f sel %b sample %s clumps %d water %.3g dust %.3g soot %.3g dead %b",
                    e.source.getClass().getSimpleName(), System.identityHashCode(e.source), e.source.age(seconds), o.empty() ? "empty" : "box",
                    o.minY, o.maxY, Math.max(o.maxX - o.minX, o.maxZ - o.minZ), e.selected,
                    e.hasSample ? String.format(java.util.Locale.ROOT, "%.2f", seconds - e.sampledAt) : "none", n - slots, water, dust, soot, e.dead));
        }
        return b.toString();
    }

    /** Reusable raw model output. Camera-dependent binning and lighting still run in the current frame. */
    private static final class Snapshot implements SmokeGrid.Sink {
        private static final int WIDTH = 26;
        /** Payload numbers of a clump and a strip piece that move with time; their widths and masses (clamped on the way). */
        private static final int[] SEGMENT_MOVES = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 14, 15},
                TUBE_MOVES = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 17, 18, 19, 20, 21, 22};
        private static final int[] SEGMENT_WIDTHS = {6, 7}, SEGMENT_MASSES = {8, 9, 10}, TUBE_WIDTHS = {3, 4, 10, 11}, TUBE_MASSES = {5, 6, 12, 13};
        private double[] data = new double[WIDTH * 128], rate = new double[WIDTH * 128];
        /** Each entry's identity ({@link SmokeGrid.Sink#slot}, then counting on), as the matter rows and ribbons number them. */
        private int[] ids = new int[128];
        private int count, nextId;
        /** The following entries are parts the source's hero volume draws ({@link SmokeGrid.Sink#hero}): kept in the flag field. */
        private boolean hero;
        /** Seconds between this sample and the one its rates came from (0: none, it stands still). */
        double interval;
        private int[] lookup = new int[0];

        void clear() { count = 0; nextId = 0; interval = 0; hero = false; }

        void still() {
            interval = 0;
            java.util.Arrays.fill(rate, 0, count * WIDTH, 0);
        }

        /** Rates from {@code past}, {@code dt} seconds before: per entry of the same identity, kind and hero flag. */
        void rates(Snapshot past, double dt) {
            if (rate.length < data.length) rate = new double[data.length];
            java.util.Arrays.fill(rate, 0, count * WIDTH, 0);
            int top = 0;
            for (int k = 0; k < past.count; k++) if (past.data[k * WIDTH] < 2) top = Math.max(top, past.ids[k] + 1);
            if (lookup.length < top) lookup = new int[Math.max(top, 2 * lookup.length)];
            java.util.Arrays.fill(lookup, 0, top, -1);
            for (int k = 0; k < past.count; k++) if (past.data[k * WIDTH] < 2 && past.ids[k] >= 0) lookup[past.ids[k]] = k;
            for (int k = 0; k < count; k++) {
                int b = k * WIDTH, id = ids[k];
                if (data[b] >= 2 || id < 0 || id >= top || lookup[id] < 0) continue;
                int c = lookup[id] * WIDTH;
                if (past.data[c] != data[b] || past.data[c + 1] != data[b + 1]) continue;
                for (int f : data[b] == 0 ? SEGMENT_MOVES : TUBE_MOVES) rate[b + 3 + f] = (data[b + 3 + f] - past.data[c + 3 + f]) / dt;
            }
            interval = dt;
        }

        /** Value of entry number {@code i} (absolute index) {@code ahead} seconds after the sample. */
        private double at(int i, double ahead) {
            return data[i] + rate[i] * ahead;
        }
        @Override public void hero(boolean part) { hero = part; }
        /** Part entries are kind 3 ({@link SmokeGrid.Sink#part}): no identity of their own. */
        @Override public void part() {
            next(false);
            data[(count - 1) * WIDTH] = 3;
            ids[count - 1] = -1;
            nextId--;
        }

        /** Slot entries are kind 2: their identity in the third field. */
        @Override public void slot(int id) {
            int i = next(false);
            data[i - 3] = 2;
            data[i - 1] = id;
            ids[count - 1] = -1;
            nextId = id;
        }

        private int next(boolean tube) {
            if ((count + 1) * WIDTH > data.length) { data = java.util.Arrays.copyOf(data, data.length * 2); rate = java.util.Arrays.copyOf(rate, data.length); }
            if (count == ids.length) ids = java.util.Arrays.copyOf(ids, 2 * count);
            ids[count] = nextId++;
            int i = count++ * WIDTH;
            data[i] = tube ? 1 : 0; data[i + 1] = hero ? 1 : 0; data[i + 2] = 0;
            return i + 3;
        }

        @Override
        public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                            double water, float dr, float dg, float db, double kelvin, double rise) {
            segment(x, y, z, ax, ay, az, sh, sv, 1, soot, dust, water, dr, dg, db, kelvin, rise);
        }

        @Override
        public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double taper, double soot,
                            double dust, double water, float dr, float dg, float db, double kelvin, double rise) {
            int i = next(false);
            data[i] = x; data[i+1] = y; data[i+2] = z; data[i+3] = ax; data[i+4] = ay; data[i+5] = az;
            data[i+6] = sh; data[i+7] = sv; data[i+8] = soot; data[i+9] = dust; data[i+10] = water;
            data[i+11] = dr; data[i+12] = dg; data[i+13] = db; data[i+14] = kelvin; data[i+15] = rise; data[i+16] = taper;
        }

        @Override
        public void strip(double ax, double ay, double az, double sha, double sva, double sootA, double dustA,
                          double bx, double by, double bz, double shb, double svb, double sootB, double dustB,
                          float dr, float dg, float db, double kelvin, double rise, double alongA, double alongB, double ageA, double ageB) {
            int i = next(true);
            data[i] = ax; data[i+1] = ay; data[i+2] = az; data[i+3] = sha; data[i+4] = sva; data[i+5] = sootA; data[i+6] = dustA;
            data[i+7] = bx; data[i+8] = by; data[i+9] = bz; data[i+10] = shb; data[i+11] = svb; data[i+12] = sootB; data[i+13] = dustB;
            data[i+14] = dr; data[i+15] = dg; data[i+16] = db; data[i+17] = kelvin; data[i+18] = rise;
            data[i+19] = alongA; data[i+20] = alongB; data[i+21] = ageA; data[i+22] = ageB;
        }

        private final double[] moved = new double[WIDTH];

        /** The sample {@code ahead} seconds on (0: as taken): moving numbers at their rates, widths and masses kept positive. */
        void replay(SmokeGrid.Sink out, double ahead) {
            for (int n = 0; n < count; n++) {
                int b = n * WIDTH, i = b + 3;
                if (data[b] == 2) { out.slot((int) data[b+2]); continue; }
                if (data[b] == 3) { out.part(); continue; }
                double[] d = data;
                if (ahead > 0 && interval > 0) {
                    System.arraycopy(data, b, moved, 0, WIDTH);
                    boolean segment = data[b] == 0;
                    for (int f : segment ? SEGMENT_MOVES : TUBE_MOVES) moved[3 + f] = at(i + f, ahead);
                    for (int f : segment ? SEGMENT_WIDTHS : TUBE_WIDTHS) moved[3 + f] = Math.max(moved[3 + f], 0.5 * data[i + f]);
                    for (int f : segment ? SEGMENT_MASSES : TUBE_MASSES) moved[3 + f] = Math.max(moved[3 + f], 0);
                    d = moved;
                    b = 0;
                    i = 3;
                }
                out.hero(d[b+1] > 0.5);
                if (d[b] == 0) out.segment(d[i], d[i+1], d[i+2], d[i+3], d[i+4], d[i+5], d[i+6], d[i+7], d[i+16],
                        d[i+8], d[i+9], d[i+10], (float) d[i+11], (float) d[i+12], (float) d[i+13], d[i+14], d[i+15]);
                else out.strip(d[i], d[i+1], d[i+2], d[i+3], d[i+4], d[i+5], d[i+6], d[i+7], d[i+8], d[i+9],
                        d[i+10], d[i+11], d[i+12], d[i+13], (float) d[i+14], (float) d[i+15], (float) d[i+16],
                        d[i+17], d[i+18], d[i+19], d[i+20], d[i+21], d[i+22]);
            }
        }
    }
}
