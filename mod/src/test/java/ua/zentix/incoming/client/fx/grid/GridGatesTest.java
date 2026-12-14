package ua.zentix.incoming.client.fx.grid;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.probe.Guide;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.ProbeSeeds;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.strike.WeaponType;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The P1 kill gates on density-field metrics ({@code docs/design/smoke-options.md} section 9): column optical depth
 * along z (an orthographic tau integral, no renderer). Numbers are printed for the PR's gate table.
 */
@EnabledIfEnvironmentVariable(named = "INCOMING_GRID_GATES", matches = "1", disabledReason = "minutes of CPU: run with INCOMING_GRID_GATES=1")
class GridGatesTest {
    static final float A = SmokeGrid.dustAlbedo(0.6f);
    static final ProbeSeeds.Look LOOK = new ProbeSeeds.Look(A, A, A, A, A, A);
    static final double X = 100, Y = 64, Z = -40;

    static CloudModel model(WeaponType w) {
        return new CloudModel(BlastSource.of(w, false), CloudModel.Air.STANDARD);
    }

    static GridStrike strike(CloudModel m, int young) {
        return new GridStrike(m, LOOK, X, Y, Z, -m.hob, StrikeFlow.Wind.CALM, MatterGrid.Blocks.floor(Y - m.hob), young, GridStrike.FINEST);
    }

    /** Column map of a grid with bilinear reads between cell centres. */
    static final class Columns {
        final MatterGrid g;
        final int x0, y0;
        final double[][] map;

        Columns(MatterGrid g, double xMin, double xMax, double yMin, double yMax) {
            this.g = g;
            x0 = (int) Math.floor(xMin / g.cell) - 1;
            y0 = (int) Math.floor(yMin / g.cell) - 1;
            int w = (int) Math.ceil(xMax / g.cell) + 2 - x0, h = (int) Math.ceil(yMax / g.cell) + 2 - y0;
            map = g.tauAlongZ(x0, y0, w, h);
        }

        double at(double x, double y) {
            double u = x / g.cell - 0.5 - x0, v = y / g.cell - 0.5 - y0;
            int i = (int) Math.floor(u), j = (int) Math.floor(v);
            double fu = u - i, fv = v - j;
            return lerp(lerp(get(i, j), get(i + 1, j), fu), lerp(get(i, j + 1), get(i + 1, j + 1), fu), fv);
        }

        private double get(int i, int j) {
            return j < 0 || i < 0 || j >= map.length || i >= map[0].length ? 0 : map[j][i];
        }

        private static double lerp(double a, double b, double f) {
            return a + (b - a) * f;
        }
    }

    /** Column optical depth along z of the model's clumps (the ledger's puffs in its guided phase) at world (x, y). */
    static double ledger(float[] rows, double x, double y) {
        double t = 0;
        for (int o = 0; o < rows.length; o += Guide.FIELDS) {
            double e = rows[o + Guide.GSOOT] + rows[o + Guide.GFINE] + rows[o + Guide.GCOARSE];
            double sh = rows[o + Guide.GSH], sv = rows[o + Guide.GSV];
            double dx = x - X - rows[o + Guide.GX], dy = y - Y - rows[o + Guide.GY];
            t += e / (2 * Math.PI * sh * sv) * Math.exp(-0.5 * (dx * dx / (sh * sh) + dy * dy / (sv * sv)));
        }
        return t;
    }

    /** Outer 10-90 % edge width and the half-maximum distance of a profile from its index 0 outward. */
    static double[] edge(double[] p, double d) {
        double peak = 0;
        for (double v : p) peak = Math.max(peak, v);
        double r90 = 0, r50 = 0, r10 = 0;
        for (int i = 0; i < p.length; i++) {
            if (p[i] >= 0.9 * peak) r90 = cross(p, i, 0.9 * peak) * d;
            if (p[i] >= 0.5 * peak) r50 = cross(p, i, 0.5 * peak) * d;
            if (p[i] >= 0.1 * peak) r10 = cross(p, i, 0.1 * peak) * d;
        }
        return new double[] {r10 - r90, r50, peak};
    }

    /** Fractional index where the profile falls below {@code level} just after index i. */
    private static double cross(double[] p, int i, double level) {
        if (i + 1 >= p.length || p[i + 1] >= level) return i;
        return i + (p[i] - level) / (p[i] - p[i + 1]);
    }

    interface Field {
        double at(double x, double y);
    }

    /** Edge widths and sizes of a cap in a column field: [horizontal edge, top edge, half width, half height above centre]. */
    static double[] cap(Field f, double cx, double cy, double reach) {
        int n = 800;
        double d = reach / n;
        double[] right = new double[n], left = new double[n], up = new double[n];
        for (int i = 0; i < n; i++) {
            right[i] = f.at(cx + i * d, cy);
            left[i] = f.at(cx - i * d, cy);
            up[i] = f.at(cx, cy + i * d);
        }
        double[] r = edge(right, d), l = edge(left, d), u = edge(up, d);
        return new double[] {0.5 * (r[0] + l[0]), u[0], 0.5 * (r[1] + l[1]), u[1]};
    }

    @Test
    void gate1YoungCapKeepsItsEdge() {
        CloudModel m = model(WeaponType.MISSILE);
        GridStrike s = strike(m, 0);
        StringBuilder out = new StringBuilder("GATE1 missile, calm\n");
        double worst = 0;
        long t0 = System.nanoTime();
        for (double t : new double[] {2, 5, 10, 20}) {
            s.live(t);
            float[] rows = ProbeSeeds.sample(m, t, LOOK, -m.hob);
            double[] c = ProbeSeeds.capCentre(rows);
            double cx = X + c[0], cy = Y + c[1];
            double reach = 4 * flowScale(s, t) + 8 * s.grid.cell;
            Columns col = new Columns(s.grid, cx - reach, cx + reach, cy - reach, cy + reach);
            double[] g = cap(col::at, cx, cy, reach), l = cap((x, y) -> ledger(rows, x, y), cx, cy, reach);
            double rh = g[0] / l[0], rt = g[1] / l[1];
            worst = Math.max(worst, Math.max(rh, rt));
            out.append(String.format(java.util.Locale.ROOT,
                    " t=%4.1f cell=%.1f m  edge side grid %.1f ledger %.1f (x%.2f)  top grid %.1f ledger %.1f (x%.2f)  half-width %.1f/%.1f (x%.2f)  top half %.1f/%.1f (x%.2f)  mass grid %.0f model %.0f  cells %d  cellSteps %d  subSteps %d%n",
                    t, s.grid.cell, g[0], l[0], rh, g[1], l[1], rt, g[2], l[2], g[2] / l[2], g[3], l[3], g[3] / l[3],
                    s.grid.total(0) + s.grid.total(1) + s.grid.total(2), sum(StrikeSource.modelTotal(m, LOOK, t, -m.hob)), s.grid.cells(),
                    s.grid.cellSteps, s.grid.subSteps));
        }
        out.append(String.format(java.util.Locale.ROOT, " worst edge ratio %.2f (gate <= 1.5), %.1f s CPU wall%n", worst, (System.nanoTime() - t0) * 1e-9));
        System.out.print(out);
        assertTrue(worst <= 1.5, out.toString());
    }

    static double flowScale(GridStrike s, double t) {
        return s.flow.scale(t);
    }

    static double sum(double[] a) {
        double s = 0;
        for (double v : a) s += v;
        return s;
    }

    @Test
    void gate3FastForwardMatchesLive() {
        CloudModel m = model(WeaponType.MISSILE);
        // the fast-forward at the live level (the coarser young minute's 15 % / 25 % error is the level, #963): long steps only
        GridStrike live = strike(m, 0), ff = strike(m, 0);
        StringBuilder out = new StringBuilder("GATE3 missile, calm: fast-forward (live level, steps as long as one sub-step allows, then 1 s) vs live\n");
        double worst = 0;
        for (double t : new double[] {20, 120}) {
            long a = System.nanoTime();
            live.live(t);
            long b = System.nanoTime();
            ff.fastForward(t);
            long c = System.nanoTime();
            double[] cmp = compare(live.grid, ff.grid);
            worst = Math.max(worst, cmp[0]);
            out.append(String.format(java.util.Locale.ROOT,
                    " t=%5.1f live cell %.1f ff cell %.1f  column tau RMS %.1f %%  mean |dT| %.2f/255  live cellSteps %d subSteps %d (%.1f s)  ff cellSteps %d subSteps %d (%.1f s)%n",
                    t, live.grid.cell, ff.grid.cell, 100 * cmp[0], 255 * cmp[1], live.grid.cellSteps, live.grid.subSteps, (b - a) * 1e-9, ff.grid.cellSteps,
                    ff.grid.subSteps, (c - b) * 1e-9));
        }
        System.out.print(out);
        assertTrue(worst <= 0.05, out.toString());
    }

    /**
     * Relative RMS of column tau (over pixels where either is at least 0.05) and mean transmittance difference (over
     * pixels with matter) between two grids, on pixels of the coarser cell.
     */
    static double[] compare(MatterGrid a, MatterGrid b) {
        double p = Math.max(a.cell, b.cell);
        double[] box = bounds(a);
        Columns ca = new Columns(a, box[0], box[1], box[2], box[3]), cb = new Columns(b, box[0], box[1], box[2], box[3]);
        double se = 0, sr = 0, dt = 0;
        int n = 0, m = 0;
        for (double y = box[2] + 0.5 * p; y < box[3]; y += p)
            for (double x = box[0] + 0.5 * p; x < box[1]; x += p) {
                double ta = mean(ca, x, y, p), tb = mean(cb, x, y, p);
                if (ta > 1e-4 || tb > 1e-4) {
                    dt += Math.abs(Math.exp(-ta) - Math.exp(-tb));
                    m++;
                }
                if (ta < 0.05 && tb < 0.05) continue;
                se += (ta - tb) * (ta - tb);
                sr += ta * ta;
                n++;
            }
        return new double[] {Math.sqrt(se / Math.max(sr, 1e-12)), dt / Math.max(m, 1)};
    }

    /** Pixel mean of a column field over a p x p pixel (4 x 4 bilinear reads). */
    static double mean(Columns c, double x, double y, double p) {
        double s = 0;
        for (int j = 0; j < 4; j++) for (int i = 0; i < 4; i++) s += c.at(x + ((i + 0.5) / 4 - 0.5) * p, y + ((j + 0.5) / 4 - 0.5) * p);
        return s / 16;
    }

    /** World x and y range of a grid's allocated bricks. */
    static double[] bounds(MatterGrid g) {
        double x0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y0 = Double.MAX_VALUE, y1 = -Double.MAX_VALUE, s = MatterGrid.B * g.cell;
        for (MatterGrid.Brick b : g.sorted()) {
            if (!b.any) continue;
            x0 = Math.min(x0, b.bx * s);
            x1 = Math.max(x1, (b.bx + 1) * s);
            y0 = Math.min(y0, b.by * s);
            y1 = Math.max(y1, (b.by + 1) * s);
        }
        return new double[] {x0, x1, y0, y1};
    }

    /** A closed house of blocks: x 115..122, z -45..-36, floor Y to Y+5 (walls, roof and its inside solid: no openings). */
    static final int HX0 = 115, HX1 = 122, HZ0 = -45, HZ1 = -36, HTOP = (int) Y + 5;

    static MatterGrid.Blocks house(boolean with) {
        return (x, y, z) -> y < Y || with && x >= HX0 && x <= HX1 && z >= HZ0 && z <= HZ1 && y <= HTOP;
    }

    /**
     * A Shahed-136 15 m upwind of a house, wind 5 m/s (at 10 m, neutral profile) toward its wall, 1 m cells: the face
     * layer's mean density against the same cells without the house, while the free stream still carries matter there
     * (at least 0.1 of its own peak). Three laws at blocks: slip only; the wind projected; the whole flow (wind, thermal,
     * outflow) projected every {@link #PROJECT_EVERY} s.
     */
    @Test
    void gate2NoPilingAtAnUpwindWall() {
        CloudModel.Air air = new CloudModel.Air(CloudModel.N_STANDARD, 5, 0, 0.15, 4, 0.5);
        CloudModel m = new CloudModel(BlastSource.of(WeaponType.DRONE, false), air);
        StrikeFlow.Wind wind = (y, out) -> {
            out[0] = 5 * air.wind(Math.max(0, y - Y));
            out[1] = 0;
        };
        StringBuilder out = new StringBuilder("GATE2 Shahed-136 at x=100, house x 115-122 (upwind face x=115), wind 5 m/s +x\n");
        double worst = 0;
        double[] times = new double[80];
        for (int i = 0; i < times.length; i++) times[i] = (i + 1) * PROJECT_EVERY;
        int from = Integer.parseInt(System.getenv().getOrDefault("INCOMING_GATE2_FROM", "0"));
        for (int mode = from; mode < 4; mode++) {
            GridStrike free = window(new GridStrike(m, LOOK, X, Y, Z, 0, wind, house(false), 0, 1).atMost(1));
            GridStrike with = window(new GridStrike(m, LOOK, X, Y, Z, 0, wind, house(true), 0, 1).atMost(1));
            ProjectedWind pw = null;
            if (mode > 0) {
                pw = new ProjectedWind(1, X - 30, Y, Z - 35, X + 40, Y + 40, Z + 35, house(true), wind, mode == 3);
                if (mode == 1) with.flow.among(pw);
                else if (mode == 2) with.grid.drive(pw.of(with.flow, 0));
                else with.flow.among(pw).deflectAt(house(true));
            }
            String name = mode == 0 ? "slip      " : mode == 1 ? "wind proj " : mode == 2 ? "flow proj " : "local wind";
            double[] fa = new double[times.length], fb = new double[times.length], pk = new double[times.length];
            double freePeak = 0;
            for (int i = 0; i < times.length; i++) {
                double t = times[i];
                free.live(t);
                with.live(t);
                if (mode == 2) pw.update(t);
                for (int y = (int) Y; y <= HTOP; y++)
                    for (int z = HZ0; z <= HZ1; z++) {
                        double qa = dust(with.grid, HX0 - 1 + .5, y + .5, z + .5), qb = dust(free.grid, HX0 - 1 + .5, y + .5, z + .5);
                        fa[i] += qa;
                        fb[i] += qb;
                        if (qb > 1e-4) pk[i] = Math.max(pk[i], qa / qb);
                    }
                freePeak = Math.max(freePeak, fb[i]);
            }
            double modeWorst = 0;
            for (int i = 0; i < times.length; i++) {
                double r = fa[i] / Math.max(fb[i], 1e-12);
                boolean carried = fb[i] >= 0.1 * freePeak;
                if (carried) modeWorst = Math.max(modeWorst, r);
                if ((i + 1) % 8 == 0 || i == 3) out.append(String.format(java.util.Locale.ROOT, " %s t=%4.1f face mean x%.2f (max cell x%.2f)  face %.2e free %.2e /m %s%n",
                        name, times[i], r, pk[i], fa[i] / ((HTOP - Y + 1) * (HZ1 - HZ0 + 1)), fb[i] / ((HTOP - Y + 1) * (HZ1 - HZ0 + 1)), carried ? "" : "(free stream < 0.1 of its peak)"));
            }
            out.append(String.format(java.util.Locale.ROOT, " %s worst while the free stream carries matter: x%.2f  inside the house %.2e%s%n", name, modeWorst, inside(with.grid),
                    pw == null ? "" : String.format(java.util.Locale.ROOT, "  (projection |div| %.2f -> %.1e)", pw.divBefore, pw.divAfter)));
            if (mode == 3) worst = modeWorst;
        }
        out.append(String.format(java.util.Locale.ROOT, " gate (local wind solver: front eddy, projection, outflow turned up the face) x%.2f <= 1.5%n", worst));
        System.out.print(out);
        assertTrue(worst <= 1.5, out.toString());
    }

    static final double PROJECT_EVERY = 0.25;

    /** The wall scene's window: 70 m around the strike and the house, 40 m up; matter leaving it is gone (both runs alike). */
    static GridStrike window(GridStrike s) {
        s.grid.within(X - 30, Y - 1, Z - 35, X + 40, Y + 40, Z + 35);
        return s;
    }

    static double dust(MatterGrid g, double x, double y, double z) {
        return g.at(0, x, y, z) + g.at(1, x, y, z) + g.at(2, x, y, z);
    }

    static double inside(MatterGrid g) {
        double s = 0;
        for (int x = HX0; x <= HX1; x++) for (int y = (int) Y; y <= HTOP; y++) for (int z = HZ0; z <= HZ1; z++) s += dust(g, x + .5, y + .5, z + .5);
        return s;
    }

    /**
     * The harness's proportions (tools/smoke_probe metrics.py) on a column field seen from the side: visible where the
     * column's opacity is at least 0.05; each row's width is the full width at half the row's peak opacity within the
     * visible run through the blast's column. Returns top (m over the floor), widest (rows from 0.2 of the top), stem
     * ratio (width at 0.1 of the top over the widest) and skirt radius (half the width 2 m over the floor) over W^1/3.
     */
    static double[] proportions(Field f, double floor, double w3) {
        double d = 0.5, span = 400;
        int nx = (int) (2 * span / d), ny = (int) (500 / d);
        double[][] op = new double[ny][nx];
        for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) op[j][i] = 1 - Math.exp(-f.at(X - span + (i + 0.5) * d, floor + (j + 0.5) * d));
        int centre = nx / 2, top = -1;
        double[] width = new double[ny];
        for (int j = 0; j < ny; j++) {
            int l = centre, r = centre;
            if (op[j][centre] < 0.05) {
                // the run nearest the centre column
                int k = 1;
                while (k < nx / 20 && op[j][centre - k] < 0.05 && op[j][centre + k] < 0.05) k++;
                if (k >= nx / 20) continue;
                l = r = op[j][centre - k] >= 0.05 ? centre - k : centre + k;
            }
            while (l > 0 && op[j][l - 1] >= 0.05) l--;
            while (r < nx - 1 && op[j][r + 1] >= 0.05) r++;
            double pk = 0;
            for (int i = l; i <= r; i++) pk = Math.max(pk, op[j][i]);
            int a = r, b = l;
            for (int i = l; i <= r; i++) if (op[j][i] >= pk / 2) {
                a = Math.min(a, i);
                b = Math.max(b, i);
            }
            width[j] = (b - a + 1) * d;
            top = j;
        }
        if (top < 0) return new double[] {0, 0, 0, 0};
        double topM = (top + 1) * d, widest = 0;
        for (int j = 0; j <= top; j++) if ((j + 0.5) * d >= 0.2 * topM) widest = Math.max(widest, width[j]);
        double stem = width[(int) Math.floor(0.1 * topM / d)], skirt = width[(int) Math.floor(2 / d)];
        return new double[] {topM, widest, stem / widest, skirt / 2 / w3};
    }

    @Test
    void gate1FootageProportions() {
        CloudModel m = model(WeaponType.MISSILE);
        GridStrike s = strike(m, 0);
        double w3 = Math.cbrt(WeaponType.MISSILE.spec().warheadTnt()), floor = Y - m.hob;
        StringBuilder out = new StringBuilder("GATE1b missile, calm: footage proportions on the side view (grid | ledger)\n");
        for (double t : new double[] {2, 5, 10, 20}) {
            s.live(t);
            float[] rows = ProbeSeeds.sample(m, t, LOOK, -m.hob);
            double[] box = bounds(s.grid);
            Columns col = new Columns(s.grid, box[0], box[1], box[2], box[3]);
            double[] g = proportions(col::at, floor, w3), l = proportions((x, y) -> ledger(rows, x, y), floor, w3);
            out.append(String.format(java.util.Locale.ROOT, " t=%4.1f top %.0f | %.0f m  widest %.0f | %.0f m  stem ratio %.2f | %.2f  skirt radius/W^1/3 %.2f | %.2f%n",
                    t, g[0], l[0], g[1], l[1], g[2], l[2], g[3], l[3]));
        }
        out.append(" footage: stem ratio 0.50-0.70 at 2 s, 0.38-0.55 at 10 s; skirt radius 2.85-4.75 W^1/3 at 2 and 5 s\n");
        System.out.print(out);
    }

    /**
     * Burst raid counters (section 0: 300 strikes within 10 s over a 300 m town; Shahed-136, Grad and cruise missile as
     * the harness's smoke-raid): one shared grid at the young-load rule's 2 m cells, wind 6.6 m/s. Cells stored, cells
     * stepped x sub-steps and the GPU kernel's bytes, against section 3's burst raid column (~1.5 M cells, ~2.5 GB/s).
     */
    @Test
    void gate4BurstRaidCounters() {
        CloudModel.Air air = new CloudModel.Air(CloudModel.N_STANDARD, 6.6, 0, 0.15, 4, 0.5);
        StrikeFlow.Wind wind = (y, out) -> {
            out[0] = 6.6 * air.wind(Math.max(0, y - Y));
            out[1] = 0;
        };
        java.util.Random rnd = new java.util.Random(959);
        WeaponType[] kinds = {WeaponType.DRONE, WeaponType.ROCKET, WeaponType.MISSILE};
        java.util.List<RaidFlow.Member> members = new java.util.ArrayList<>();
        java.util.List<StrikeSource> sources = new java.util.ArrayList<>();
        java.util.Map<WeaponType, CloudModel> models = new java.util.EnumMap<>(WeaponType.class);
        for (int i = 0; i < 300; i++) {
            WeaponType w = kinds[i % 3];
            CloudModel m = new CloudModel(BlastSource.of(w, false), air);
            double r = 150 * Math.sqrt(rnd.nextDouble()), a = 2 * Math.PI * rnd.nextDouble();
            double x = X + r * Math.cos(a), z = Z + r * Math.sin(a), born = Math.floor(rnd.nextDouble() * 200) * GridStrike.STEP;
            members.add(new RaidFlow.Member(new StrikeFlow(m, LOOK, x, Y, z, 0, StrikeFlow.Wind.CALM), born));
            sources.add(new StrikeSource(m, LOOK, x, Y, z, 0));
        }
        RaidFlow raid = new RaidFlow(members, wind);
        double cellM = Double.parseDouble(System.getenv().getOrDefault("INCOMING_RAID_CELL", "2"));
        double until = Double.parseDouble(System.getenv().getOrDefault("INCOMING_RAID_UNTIL", "10"));
        MatterGrid g = new MatterGrid(cellM, MatterGrid.Blocks.floor(Y), raid);
        boolean[] started = new boolean[300];
        StringBuilder out = new StringBuilder(String.format(java.util.Locale.ROOT,
                "GATE4 burst raid: 300 strikes (Shahed-136, Grad, cruise missile) in 10 s over 300 m, %.0f m cells, wind 6.6 m/s%n", cellM));
        double t = 0, worstRate = 0;
        long lastSteps = 0, wall = System.nanoTime(), peakCells = 0;
        double lastT = 0;
        String log = System.getenv("INCOMING_GRID_LOG");
        while (t < until - 1e-9) {
            raid.prepare(t + GridStrike.STEP);
            g.step(t, GridStrike.STEP);
            t += GridStrike.STEP;
            for (int i = 0; i < 300; i++) {
                if (t < members.get(i).born() - 1e-9) continue;
                if (!started[i]) started[i] = true;
                sources.get(i).emit(g, t - members.get(i).born());
            }
            peakCells = Math.max(peakCells, g.cells());
            if (Math.abs(t - Math.rint(t)) < 1e-6 && true) {
                double rate = (g.cellSteps - lastSteps) / (t - lastT);
                worstRate = Math.max(worstRate, rate);
                out.append(String.format(java.util.Locale.ROOT, " t=%4.1f cells stored %.2f M  cells stepped %.1f M/s  sub-steps %d  traffic %.2f GB/s  wall %.0f s%n",
                        t, g.cells() / 1e6, rate / 1e6, g.subSteps, rate * MatterGrid.BYTES_PER_CELL_STEP / 1e9, (System.nanoTime() - wall) * 1e-9));
                lastSteps = g.cellSteps;
                lastT = t;
                if (log != null) try {
                    java.nio.file.Files.writeString(java.nio.file.Path.of(log), out.toString());
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }
        }
        double gb = worstRate * MatterGrid.BYTES_PER_CELL_STEP / 1e9;
        out.append(String.format(java.util.Locale.ROOT, " peak cells %.2f M (section 3: ~1.5 M, gate <= 3 M); peak traffic %.2f GB/s (section 3: ~2.5, gate <= 5); %.1f B per cell-step%n",
                peakCells / 1e6, gb, MatterGrid.BYTES_PER_CELL_STEP));
        System.out.print(out);
        assertTrue(peakCells <= 3e6 && gb <= 5, out.toString());
    }
}
