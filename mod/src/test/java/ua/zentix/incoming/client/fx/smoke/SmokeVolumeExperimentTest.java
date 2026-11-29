package ua.zentix.incoming.client.fx.smoke;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;

/**
 * Experiments for the conventional strike smoke review (not a regression test: runs only with INCOMING_EXPERIMENTS=1).
 * Q1: CPU cost a frame of the probe volume path (VolumeSnapshots refresh + replay, SmokeGrid.build: stage, place, layers) for
 * 1/16/100/400 live strikes at mixed ages. Q2: how the grid's cells hold each weapon's clumps by age and eye distance.
 * The source mirrors {@code FarBlasts.Event.Haze} (same model calls, same snapshot path).
 */
class SmokeVolumeExperimentTest {
    private static final float DR = SmokeGrid.dustAlbedo(0.55f), DG = SmokeGrid.dustAlbedo(0.48f), DB = SmokeGrid.dustAlbedo(0.40f);

    /** As FarBlasts.Event.Haze: the model's blobs, ground and crushed dust and stem tubes into the grid through VolumeSnapshots. */
    static final class Haze implements SmokeGrid.Source {
        final CloudModel model;
        final double x, y, z, born;
        final VolumeSnapshots samples = new VolumeSnapshots();
        long sampleNanos;
        int sampled, raw;
        boolean placed;

        @Override
        public void placed(boolean inGrid) { placed = inGrid; }

        Haze(CloudModel model, double x, double y, double z, double born) {
            this.model = model;
            this.x = x;
            this.y = y;
            this.z = z;
            this.born = born;
        }

        @Override
        public boolean volume() { return true; }

        @Override
        public boolean blurs() { return true; }

        @Override
        public boolean emit(double seconds, SmokeGrid.Sink out) {
            double t = seconds - born;
            if (t >= model.life) return false;
            return samples.emit(seconds, t, SmokeGrid.eyeX(), SmokeGrid.eyeY(), SmokeGrid.eyeZ(), this::sample, out);
        }

        boolean sample(double seconds, SmokeGrid.Sink out) {
            long t0 = System.nanoTime();
            double t = seconds - born;
            if (t >= model.life) return false;
            int[] n = {0};
            model.blobs(t, new CloudModel.Blobs() {
                @Override
                public void blob(double bx, double by, double bz, double sh, double sv, double soot, double dustKg, double water, double kelvin,
                                 double rise) {
                    n[0]++;
                    out.blob(x + bx, y + by, z + bz, sh, sv, soot, dustKg, water, DR, DG, DB, kelvin, rise);
                }

                @Override
                public void ground(double bx, double by, double bz, double sh, double sv, double dustKg, double kelvin) {
                    n[0]++;
                    out.blob(x + bx, y + by, z + bz, sh, sv, 0, dustKg, 0, DR, DG, DB, kelvin, 0);
                }

                @Override
                public void crushed(double bx, double by, double bz, double sh, double sv, double dustKg, double kelvin) {
                    n[0]++;
                    out.blob(x + bx, y + by, z + bz, sh, sv, 0, dustKg, 0, DR, DG, DB, kelvin, 0);
                }

                @Override
                public void tube(double ax, double ay, double az, double sa, double massA, double bx, double by, double bz, double sb,
                                 double massB, double kelvin, double rise) {
                    n[0]++;
                    out.tube(x + ax, y + ay, z + az, sa, sa, 0, massA, x + bx, y + by, z + bz, sb, sb, 0, massB, DR, DG, DB, kelvin, rise, sa);
                }
            });
            raw = n[0];
            sampled++;
            sampleNanos += System.nanoTime() - t0;
            return true;
        }
    }

    static final WeaponType[] WEAPONS = {WeaponType.LOITER, WeaponType.ROCKET, WeaponType.DRONE, WeaponType.MISSILE, WeaponType.BUNKER};
    static final String[] NAMES = {"Lancet", "Grad", "Shahed-136", "cruise missile", "B-2 bomb"};

    /** Bomb depth below the surface for the B-2 row, m (INCOMING_BOMB_DEPTH, default 3: a breaching burst). */
    static final double BOMB_DEPTH = Double.parseDouble(System.getenv().getOrDefault("INCOMING_BOMB_DEPTH", "3"));

    static CloudModel model(WeaponType w) {
        if (w == WeaponType.BUNKER) {
            var law = BlastSource.law(64 - BOMB_DEPTH, 64);
            return CloudModel.buried(BlastSource.buried(64 - BOMB_DEPTH, 64), CloudModel.Air.STANDARD, law, false);
        }
        return new CloudModel(BlastSource.of(w, false), CloudModel.Air.STANDARD);
    }

    @Test
    void q1CpuPerFrame() {
        assumeTrue("1".equals(System.getenv("INCOMING_EXPERIMENTS")));
        StringBuilder r = new StringBuilder("\nQ1 CPU per frame, SmokeGrid.build with Haze sources (ms): strikes | frame p50 p95 p99 max | refresh "
                + "share | staged clumps | table clumps | sources in grid | fill cell-writes/frame\n");
        // one model per weapon, shared like FarBlasts would build per strike (construction cost is outside the frame)
        CloudModel[] models = new CloudModel[WEAPONS.length];
        for (int i = 0; i < WEAPONS.length; i++) {
            models[i] = model(WEAPONS[i]);
            r.append(String.format(Locale.ROOT, "  life %s %.0f s%n", NAMES[i], models[i].life));
        }
        for (int strikes : new int[]{1, 16, 100, 400}) {
            for (double radius : new double[]{300, 1500}) {
                Random rnd = new Random(7);
                List<SmokeGrid.Source> sources = new ArrayList<>();
                double now = 1000;
                List<Haze> hazes = new ArrayList<>();
                for (int k = 0; k < strikes; k++) {
                    // raid mix: Shahed 50 %, Grad 20 %, missile 20 %, Lancet 10 %
                    double u = rnd.nextDouble();
                    int w = u < 0.5 ? 2 : u < 0.7 ? 1 : u < 0.9 ? 3 : 0;
                    // own model per strike, as FarBlasts builds one per explosion (ages then move forward only)
                    CloudModel m = model(WEAPONS[w]);
                    double a = rnd.nextDouble() * 2 * Math.PI, d = 50 + Math.sqrt(rnd.nextDouble()) * (radius - 50);
                    // mixed ages: uniform over the cloud's life (a steady raid); one strike: 5 s old
                    double age = strikes == 1 ? 5 : rnd.nextDouble() * m.life * 0.98;
                    Haze h = new Haze(m, d * Math.cos(a), 64, d * Math.sin(a), now - age);
                    hazes.add(h);
                    sources.add(h);
                }
                SmokeGrid.Frame f = new SmokeGrid.Frame();
                double ex = 0, ey = 90, ez = 0;
                int frames = 900, warm = 120;
                long[] t = new long[frames];
                long flips = 0, refreshes = 0, maxRefreshNs = 0, staged = 0, table = 0, cellWrites = 0, inGrid = 0, sampleNs = 0;
                for (int i = 0; i < frames; i++) {
                    double s = now + i / 60.0;
                    boolean[] was = new boolean[hazes.size()];
                    for (int k = 0; k < was.length; k++) was[k] = hazes.get(k).placed;
                    long before = 0, cb = 0;
                    for (Haze h : hazes) { before += h.sampleNanos; cb += h.sampled; }
                    long t0 = System.nanoTime();
                    SmokeGrid.build(new ArrayList<>(sources), f, ex, ey, ez, s);
                    t[i] = System.nanoTime() - t0;
                    long after = 0, ca = 0;
                    for (Haze h : hazes) { after += h.sampleNanos; ca += h.sampled; }
                    if (i >= warm) {
                        refreshes += ca - cb;
                        // a live source switching in or out of the table: its whole cloud appears or vanishes this frame
                        for (int k = 0; k < was.length; k++) if (was[k] != hazes.get(k).placed && hazes.get(k).born + hazes.get(k).model.life > s) flips++;
                        maxRefreshNs = Math.max(maxRefreshNs, after - before);
                        sampleNs += after - before;
                        table += f.count;
                        cellWrites += cellWrites(f);
                        int g = 0;
                        for (Haze h : hazes) if (h.placed) g++;
                        inGrid += g;
                    }
                }
                long[] m = Arrays.copyOfRange(t, warm, frames);
                Arrays.sort(m);
                int n = m.length;
                long total = 0;
                for (long v : m) total += v;
                r.append(String.format(Locale.ROOT, "  mean frame %.3f ms, flips (whole cloud in/out of table) per s %.1f, refreshes/frame %.1f, refresh ms/frame mean %.3f max %.3f%n", total / 1e6 / n,
                        60.0 * flips / n, (double) refreshes / n, sampleNs / 1e6 / n, maxRefreshNs / 1e6));
                r.append(String.format(Locale.ROOT, "  %4d strikes r %4.0f m | %6.3f %6.3f %6.3f %6.3f | %4.0f %% | %6d | %5d | %4d | %8d%n", strikes,
                        radius, m[n / 2] / 1e6, m[n * 95 / 100] / 1e6, m[n * 99 / 100] / 1e6, m[n - 1] / 1e6, 100.0 * sampleNs / total,
                        staged / n, table / n, inGrid / n, cellWrites / n));
            }
        }
        System.out.println(r);
    }

    /** Clumps the sources hand the grid this frame (replay of their snapshots, both crossfade samples), without refreshing them. */
    private static long stagedCount(List<SmokeGrid.Source> sources, double s) {
        return 0; // filled from the frame table below (staged ≥ table); kept 0 to avoid a second emit that would advance snapshots
    }

    /** Cell writes of the fill draw: Σ over the layer quads of their cells (one page; the other page writes the same count). */
    static long cellWrites(SmokeGrid.Frame f) {
        int layers = SmokeGrid.CASCADES * SmokeGrid.N;
        int total = f.layerStart[layers];
        long cells = 0;
        for (int q = 0; q < total; q += 6) {
            float ax = f.vertices[3 * q], ay = f.vertices[3 * q + 1], bx = f.vertices[3 * (q + 2)], by = f.vertices[3 * (q + 2) + 1];
            cells += Math.round((bx - ax) * SmokeGrid.N) * Math.round((by - ay) * SmokeGrid.N / 2);
        }
        return cells / 2;
    }

    /** Q2: one strike per weapon, ages, eye distances: what the grid receives and at which cell. */
    @Test
    void q2Resolution() {
        assumeTrue("1".equals(System.getenv("INCOMING_EXPERIMENTS")));
        StringBuilder r = new StringBuilder("\nQ2 grid resolution of one strike (mass-weighted shares of the matter):\n"
                + "  weapon | age s | eye m | raw clumps | after merge | table | outside grid | cell m (mass-median) | σmin/cell p10 p50 | "
                + "σ<cell | σ<cell/2 | σmin m p10 p50\n");
        double[] corner = new double[SmokeGrid.CASCADES * 3];
        for (int w = 0; w < WEAPONS.length; w++) {
            CloudModel m = model(WEAPONS[w]);
            double[] ages = {1, 10, 60, 0.9 * m.life};
            for (double age : ages) {
                if (age >= m.life) continue;
                for (double d : new double[]{50, 300, 1000, 3000}) {
                    double now = 500;
                    // eye at 1.7 m over ground 64, the strike d m away on the same ground, eye looks at the cloud
                    double ex = -d, ey = 65.7, ez = 0;
                    Haze h = new Haze(m, 0, 64, 0, now - age);
                    List<double[]> got = new ArrayList<>();
                    VolumeSnapshots.beginFrame();
                    h.samples.emit(now, age, ex, ey, ez, h::sample, (x, y, z, ax, ay, az, sh, sv, soot, dust, water, dr, dg, db, kelvin, rise) -> {
                        if (soot + dust + water > 0) got.add(new double[]{x, y, z, ax, ay, az, sh, sv, soot + dust + water});
                    });
                    SmokeGrid.Frame f = new SmokeGrid.Frame();
                    Haze h2 = new Haze(m, 0, 64, 0, now - age);
                    SmokeGrid.build(new ArrayList<>(List.of(h2)), f, ex, ey, ez, now);
                    SmokeGrid.corners(ex, ey, ez, corner);
                    double mass = 0, outside = 0, under = 0, under2 = 0;
                    List<double[]> ratio = new ArrayList<>(), sig = new ArrayList<>(), cells = new ArrayList<>();
                    for (double[] c : got) {
                        double mm = c[8];
                        mass += mm;
                        float cell = SmokeGrid.cellFor(corner, c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7]);
                        if (cell == 0) {
                            outside += mm;
                            continue;
                        }
                        double s = Math.min(c[6], c[7]);
                        if (s < cell) under += mm;
                        if (s < cell / 2) under2 += mm;
                        ratio.add(new double[]{s / cell, mm});
                        sig.add(new double[]{s, mm});
                        cells.add(new double[]{cell, mm});
                    }
                    r.append(String.format(Locale.ROOT, "  %-14s | %5.0f | %4.0f | %4d | %4d | %4d | %5.1f %% | %4.0f | %5.2f %5.2f | %5.1f %% | %5.1f %% | %5.1f %5.1f%n",
                            NAMES[w], age, d, h.raw, got.size(), f.count, 100 * outside / mass, wq(cells, 0.5), wq(ratio, 0.1), wq(ratio, 0.5),
                            100 * under / mass, 100 * under2 / mass, wq(sig, 0.1), wq(sig, 0.5)));
                }
            }
        }
        System.out.println(r);
    }

    /** Single-refresh cost (one model.blobs + merge) per weapon and age, µs: the unit the 1.5 ms budget admits whole. */
    @Test
    void q1RefreshCost() {
        assumeTrue("1".equals(System.getenv("INCOMING_EXPERIMENTS")));
        StringBuilder r = new StringBuilder("\nQ1b one refresh, µs (first call cold / median of 200 warm calls at nearby ages):\n");
        for (int w = 0; w < WEAPONS.length; w++) {
            for (double age : new double[]{0.5, 5, 20, 60}) {
                CloudModel m = model(WEAPONS[w]);
                if (age >= m.life) continue;
                Haze h = new Haze(m, 0, 64, 0, -age);
                long t0 = System.nanoTime();
                h.sample(0, (x, y, z, ax, ay, az, sh, sv, soot, dust, water, dr, dg, db, kelvin, rise) -> {});
                long cold = System.nanoTime() - t0;
                long[] warm = new long[200];
                for (int i = 0; i < warm.length; i++) {
                    long a = System.nanoTime();
                    h.sample(i * 0.016, (x, y, z, ax, ay, az, sh, sv, soot, dust, water, dr, dg, db, kelvin, rise) -> {});
                    warm[i] = System.nanoTime() - a;
                }
                Arrays.sort(warm);
                r.append(String.format(Locale.ROOT, "  %-14s age %4.1f s: cold %8.0f  warm p50 %6.0f p99 %6.0f  (%d clumps)%n", NAMES[w], age, cold / 1e3,
                        warm[100] / 1e3, warm[198] / 1e3, h.raw));
            }
        }
        System.out.println(r);
    }

    /** Mass-weighted quantile of {value, mass} pairs. */
    static double wq(List<double[]> v, double q) {
        if (v.isEmpty()) return Double.NaN;
        v.sort((a, b) -> Double.compare(a[0], b[0]));
        double total = 0;
        for (double[] p : v) total += p[1];
        double acc = 0;
        for (double[] p : v) {
            acc += p[1];
            if (acc >= q * total) return p[0];
        }
        return v.get(v.size() - 1)[0];
    }
}
