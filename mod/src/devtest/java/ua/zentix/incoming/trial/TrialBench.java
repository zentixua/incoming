package ua.zentix.incoming.trial;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import ua.zentix.base.api.Shock;
import ua.zentix.blast.law.Blast;

/** The trial's measures without the game (docs/design/laws/trial-blast.md): {@code java … TrialBench scale|house|today|gap|seam|half|many}. */
public final class TrialBench {
    private TrialBench() {}

    private static final double[] TONNES = {.001, .02, 1, 100, 1e4, 1e6};

    private static void say(String f, Object... a) {
        System.out.println(String.format(Locale.ROOT, f, a));
    }

    private static final class Count implements OneFront.Out {
        long n, h;
        final int[] ticks = new int[4000];
        final float[] arrival;

        Count(float[] arrival) {
            this.arrival = arrival;
        }

        @Override
        public void gone(int x, int y, int z, float d) {
            n++;
            h += (x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L) * 0xD6E8FEB86659FD93L >>> 7;
            ticks[(int) Math.min(3999, 20 * arrival[(int) Math.min(d, arrival.length - 1)])]++;
        }
    }

    public static void main(String[] args) {
        for (String a : args) switch (a) {
            case "scale" -> {
                scale(new TrialTown(0, 1), true, "warm-up");
                scale(new TrialTown(0, 1), false, "town, flat");
                scale(new TrialTown(20, 2), false, "half a town on hills of 40 m");
            }
            case "chunk" -> {
                // for a profiler: chunks of one far burst on one thread
                TrialTown town = new TrialTown(0, 1);
                OneFront f = new OneFront(town, 0, 0, 0, 1.8e7, 3000);
                f.field((x, y, z, d) -> {});
                for (int pass = 0; pass < 6; pass++) {
                    long t0 = System.nanoTime(), n = 0;
                    for (int cx = 60; cx < 80; cx++) for (int cz = -20; cz < 20; cz++) n += f.chunk(cx, cz, (x, y, z, d) -> {});
                    say("CHUNK %.2f ms each, %.0f cells and blocks asked about, %.0f ns each", (System.nanoTime() - t0) / 1e6 / 800, n / 800., (System.nanoTime() - t0) / (double) n);
                }
            }
            case "small" -> {
                small(true);
                small(false);
            }
            case "house" -> house();
            case "gap" -> gap();
            case "up" -> up();
            case "bearing" -> bearing();
            case "steady" -> steady();
            case "jarrett" -> jarrett();
            case "seam" -> seam();
            case "half" -> half();
            case "many" -> many();
            default -> throw new IllegalArgumentException(a);
        }
    }

    private static void scale(TrialTown town, boolean warm, String name) {
        for (double t : warm ? new double[]{.02, 1, 100} : TONNES) for (boolean panes : new boolean[]{false, true}) {
            double kg = Shock.GROUND * 1000 * t;
            int reach = OneFront.reach(kg, panes);
            float[] arrival = Shock.arrival(reach + 40, kg);
            OneFront f = null;
            Count near = null;
            double ms = 0;
            for (int k = 0; k < (warm ? 8 : 3); k++) {
                long t0 = System.nanoTime();
                f = new OneFront(town, 0, town.top(0, 0) + 1, 0, kg, reach);
                near = new Count(arrival);
                f.field(near);
                ms = (System.nanoTime() - t0) / 1e6;
            }
            List<int[]> chunks = new ArrayList<>();
            int r = reach / 16 + 1, stride = Math.max(1, r / (warm ? 3 : 14));
            long all = 0;
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) if (f.far(x, z)) {
                all++;
                // of a wide land a sample, by blocks of three chunks so that whole houses are in it
                if (Math.floorMod(x, 3 * stride) < 3 && Math.floorMod(z, 3 * stride) < 3) chunks.add(new int[]{x, z});
            }
            OneFront of = f;
            AtomicLong broken = new AtomicLong(), cells = new AtomicLong(), one = new AtomicLong();
            long t0 = System.nanoTime();
            int[][] ticks = new int[4][];
            Count[] by = new Count[chunks.size()];
            IntStream.range(0, chunks.size()).parallel().forEach(i -> {
                long s0 = System.nanoTime();
                Count c = new Count(arrival);
                cells.addAndGet(of.chunk(chunks.get(i)[0], chunks.get(i)[1], c));
                broken.addAndGet(c.n);
                one.addAndGet(System.nanoTime() - s0);
                by[i] = c.n == 0 ? null : c;
            });
            double wall = (System.nanoTime() - t0) / 1e6, share = chunks.isEmpty() ? 1 : all / (double) chunks.size();
            if (warm) continue;
            // the busiest tick of a player's view of 12 chunks round every place on the axis
            long worst = 0;
            int[] sum = new int[4000];
            for (int i = 0; i < 4000; i++) {
                sum[i] = near.ticks[i];
                for (Count c : by) if (c != null) sum[i] += c.ticks[i];
                worst = Math.max(worst, sum[i]);
            }
            say("SCALE %s | %8.3f t | %s | reach %d m | fields %.1f ms, %.1f MB | chunks beyond them %d, looked at %d: %.2f ms each on one thread, all %.1f s of one thread, %.1f s here | broken %d in the fields, ~%d in all | busiest tick ~%d", name, t,
                    panes ? "to the last pane" : "to the last wall", reach, ms, f.bytes() / 1e6, all, chunks.size(), chunks.isEmpty() ? 0 : one.get() / 1e6 / chunks.size(), one.get() / 1e9 * share, wall / 1e3 * share, near.n,
                    near.n + (long) (broken.get() * share), (long) (worst * share));
        }
    }

    // ---------------------------------------------------------------- beside today's ordinary blast

    private interface Broken {
        void each(java.util.function.LongConsumer to);
    }

    private static it.unimi.dsi.fastutil.longs.LongOpenHashSet set(Broken b) {
        var s = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        b.each(s::add);
        return s;
    }

    private static long key(int x, int y, int z) {
        return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFFL;
    }

    /** All a charge breaks: fields, then every chunk beyond them. */
    private static it.unimi.dsi.fastutil.longs.LongOpenHashSet all(OneFront.Land land, int x, int y, int z, double kg, int reach, int within) {
        OneFront f = new OneFront(land, x, y, z, kg, reach);
        return set(to -> {
            OneFront.Out out = (a, b, c, d) -> {
                if (Math.hypot(a - x, c - z) <= within) to.accept(key(a, b, c));
            };
            f.field(out);
            int r = Math.min(reach, within) / 16 + 1;
            for (int cx = (x >> 4) - r; cx <= (x >> 4) + r; cx++) for (int cz = (z >> 4) - r; cz <= (z >> 4) + r; cz++) if (f.far(cx, cz)) f.chunk(cx, cz, out);
        });
    }

    /** Whether nothing stands on the straight way from the charge to a face of the block. */
    private static boolean seen(OneFront.Land land, int x, int y, int z, int bx, int by, int bz) {
        for (int f = 0; f < 6; f++) {
            double tx = bx + (f == 0 ? -.55 : f == 1 ? .55 : 0), ty = by + (f == 2 ? -.55 : f == 3 ? .55 : 0), tz = bz + (f == 4 ? -.55 : f == 5 ? .55 : 0);
            int n = (int) (4 * Math.sqrt((tx - x) * (tx - x) + (ty - y) * (ty - y) + (tz - z) * (tz - z))) + 1;
            boolean free = true;
            for (int k = 0; k <= n && free; k++) free = !land.at((int) Math.floor(x + (tx - x) * k / n + .5), (int) Math.floor(y + (ty - y) * k / n + .5), (int) Math.floor(z + (tz - z) * k / n + .5)).solid();
            if (free) return true;
        }
        return false;
    }

    /** The same charges at the same places by today's law of the ordinary explosion: the wave alone, no hole, no gas. */
    private static void small(boolean warm) {
        TrialTown town = new TrialTown(0, 1);
        for (double kg : warm ? new double[]{19, 500} : new double[]{19, 500, 2000, 100000}) {
            int n = warm ? 1 : 4;
            long broke = 0, ours = 0, both = 0;
            int[] lost = new int[3];
            double old = 0, now = 0, wide = 0;
            for (int k = 0; k < n; k++) {
                int x = 24 * k + 2, z = 24 * (k * k % 7) + 11, y = 0;
                double working = Shock.GROUND * kg;
                long t0 = System.nanoTime();
                ua.zentix.blast.law.Wave w = new ua.zentix.blast.law.Wave();
                var a = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
                w.run(town, x + .5, y + .5, z + .5, working, null, (bx, by, bz, t, vx, vy, vz) -> a.add(key(bx, by, bz)));
                long t1 = System.nanoTime();
                w.free();
                int reach = OneFront.reach(working, false);
                OneFront f = new OneFront(town, x, y, z, working, reach);
                f.field((bx, by, bz, d) -> {});
                long t2 = System.nanoTime();
                old += (t1 - t0) / 1e6 / n;
                now += (t2 - t1) / 1e6 / n;
                var b = all(town, x, y, z, working, reach, 64);
                broke += a.size();
                ours += b.size();
                for (long p : a) if (b.contains(p)) both++;
                else {
                    // which of them the one front spares: panes, what the charge sees straight, what stands behind something
                    int bx = (int) (p >> 38), by = (int) (p << 52 >> 52), bz = (int) (p << 26 >> 38);
                    lost[town.at(bx, by, bz) == ua.zentix.destruction.law.Stuff.of(ua.zentix.base.api.Material.GLASS, 1) || town.at(bx, by, bz).form() == ua.zentix.destruction.law.Stuff.Form.PANE ? 0 : seen(town, x, y, z, bx, by, bz) ? 1 : 2]++;
                }
                wide += all(town, x, y, z, working, reach, Math.min(reach, 160)).size() / (double) n;
            }
            if (!warm) say("SMALL %8.0f kg on the ground, %d places: today %.1f ms, %d blocks within 64 m; one front %.1f ms, %d; the same blocks %d (%.0f %% of either); spared by the one front: panes %d, in sight of the charge %d, behind something %d; it breaks %.0f a charge within 160 m, reach %d m", kg, n, old, broke, now, ours, both, 100.0 * both / Math.max(1, broke + ours - both), lost[0], lost[1], lost[2], wide,
                    OneFront.reach(Shock.GROUND * kg, false));
        }
    }

    // ---------------------------------------------------------------- one house at one pressure

    /** A house of its own on flat ground, x from 0, the charge towards -x. */
    private static final class Alone implements OneFront.Land {
        final java.util.function.Function<int[], ua.zentix.destruction.law.Stuff> of;
        final int high;

        Alone(int high, java.util.function.Function<int[], ua.zentix.destruction.law.Stuff> of) {
            this.of = of;
            this.high = high;
        }

        @Override
        public ua.zentix.destruction.law.Stuff at(int x, int y, int z) {
            if (y < 0) return SOIL;
            var s = of.apply(new int[]{x, y, z});
            return s == null ? ua.zentix.destruction.law.Stuff.AIR : s;
        }

        @Override
        public int top(int x, int z) {
            for (int y = high; y >= 0; y--) if (of.apply(new int[]{x, y, z}) != null) return y;
            return -1;
        }

        @Override
        public int low() {
            return -4;
        }

        @Override
        public int high() {
            return high + 1;
        }
    }

    private static ua.zentix.destruction.law.Stuff stuff(ua.zentix.base.api.Material m) {
        return ua.zentix.destruction.law.Stuff.of(m, 1);
    }

    private static final ua.zentix.destruction.law.Stuff SOIL = stuff(ua.zentix.base.api.Material.SOIL), BRICK = stuff(ua.zentix.base.api.Material.BRICK), CONCRETE = stuff(ua.zentix.base.api.Material.CONCRETE),
            BOARDS = stuff(ua.zentix.base.api.Material.BOARDS), GLASS = stuff(ua.zentix.base.api.Material.GLASS), FIRM = stuff(ua.zentix.base.api.Material.FIRM);

    private static Alone home(ua.zentix.destruction.law.Stuff wall) {
        return new Alone(8, p -> {
            int x = p[0], y = p[1], z = p[2] + 5;
            if (x < 0 || x > 10 || z < 0 || z > 10 || y > 7) return null;
            if (y % 4 == 3) return wall == BOARDS ? BOARDS : CONCRETE;
            boolean ex = x == 0 || x == 10, ez = z == 0 || z == 10;
            if (ex || ez) return y % 4 == 1 && !(ex && ez) && (ex ? z : x) % 3 == 2 ? GLASS : wall;
            return x == 5 && z != 5 ? wall : null;
        });
    }

    private static void house() {
        for (var wall : new ua.zentix.destruction.law.Stuff[]{BRICK, CONCRETE, BOARDS}) for (double kpa : new double[]{100, 70, 35, 20, 10, 5}) {
            StringBuilder b = new StringBuilder();
            for (double t : TONNES) {
                double kg = Shock.GROUND * 1000 * t, lo = .5, hi = 1e6;
                for (int k = 0; k < 100; k++) if (Shock.peak(Math.sqrt(lo * hi), kg) > kpa * 1000) lo = Math.sqrt(lo * hi);
                else hi = Math.sqrt(lo * hi);
                int d = (int) Math.round(lo);
                if (d < 2) {
                    b.append("      -          ");
                    continue;
                }
                Alone h = home(wall);
                int[] n = new int[4];
                OneFront f = new OneFront(h, -d, 0, 0, kg, d + 40);
                OneFront.Out out = (x, y, z, s) -> {
                    var c = h.at(x, y, z);
                    n[c == GLASS ? 0 : c == wall && x == 0 ? 1 : c == wall && x > 0 ? 2 : 3]++;
                };
                f.field(out);
                for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) if (f.far(cx, cz)) f.chunk(cx, cz, out);
                b.append(String.format(Locale.ROOT, " %5dm %2d/%2d/%3d/%3d", d, n[0], n[1], n[2], n[3]));
            }
            Alone h = home(wall);
            int[] of = new int[4];
            for (int x = 0; x <= 10; x++) for (int y = 0; y < 8; y++) for (int z = -5; z <= 5; z++) {
                var c = h.at(x, y, z);
                if (c != ua.zentix.destruction.law.Stuff.AIR) of[c == GLASS ? 0 : c == wall && x == 0 ? 1 : c == wall ? 2 : 3]++;
            }
            say("HOUSE %-8s %4.0f kPa of %d/%d/%d/%d (panes/front/other walls/floors) %s", wall.name(), kpa, of[0], of[1], of[2], of[3], b);
        }
    }

    /** Charges over the town: blocks within 48 m of the place below. */
    private static void up() {
        TrialTown town = new TrialTown(0, 1);
        for (double t : new double[]{1, 100, 1e4}) {
            StringBuilder b = new StringBuilder();
            for (int h : new int[]{1, 30, 60, 90, 120, 200, 400}) {
                double kg = 1000 * t;
                b.append(' ').append(h).append(": ").append(all(town, 2, h, 11, kg, OneFront.reach(kg, false), 48).size());
            }
            say("UP %.0f t in free air, metres up: blocks%s", t, b);
        }
    }

    /** The same boarded house 10 m behind the same rigid screen, an arc round the charge, on every bearing. */
    private static void bearing() {
        for (double t : new double[]{1, 10, 100}) for (int r : new int[]{30, 90}) {
            StringBuilder b = new StringBuilder();
            for (int g = 0; g <= 90; g += 15) {
                double way = Math.toRadians(g);
                Alone h = new Alone(12, p -> {
                    double d = Math.hypot(p[0], p[2]), e = Math.atan2(p[2], p[0]) - way;
                    return d >= r && d < r + 2 && p[1] < 12 && Math.abs(e) * r <= 10 ? FIRM : null;
                });
                OneFront f = new OneFront(h, 0, 0, 0, Shock.GROUND * 1000 * t, r + 40);
                f.field((x, y, z, d) -> {});
                int x = (int) Math.round((r + 10) * Math.cos(way)), z = (int) Math.round((r + 10) * Math.sin(way));
                b.append(String.format(Locale.ROOT, " %d: %.2f/%.2f", g, f.share(x, 0, z, false), f.share(x, 0, z, true)));
            }
            say("BEARING %.0f t, a screen 20 wide and 12 high at %d m, 8 m behind it, degrees: peak/impulse%s", t, r, b);
        }
    }

    /** One house at one pressure from charges that grow little by little: a jump would be a switch. */
    private static void steady() {
        for (double kpa : new double[]{70, 35}) for (var wall : new ua.zentix.destruction.law.Stuff[]{BRICK, BOARDS}) {
            StringBuilder b = new StringBuilder();
            int before = -1, jump = 0;
            double where = 0;
            for (double kg = 100; kg < 3e9; kg *= 1.35) {
                double lo = .5, hi = 1e6;
                for (int k = 0; k < 100; k++) if (Shock.peak(Math.sqrt(lo * hi), kg) > kpa * 1000) lo = Math.sqrt(lo * hi);
                else hi = Math.sqrt(lo * hi);
                int d = (int) Math.round(lo);
                // the charge that gives this very pressure at a whole block
                double w = kg * Math.pow(d / lo, 3);
                Alone h = home(wall);
                int[] n = {0};
                OneFront f = new OneFront(h, -d, 0, 0, w, d + 40);
                OneFront.Out out = (x, y, z, s) -> n[0]++;
                f.field(out);
                for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) if (f.far(cx, cz)) f.chunk(cx, cz, out);
                if (before >= 0 && Math.abs(n[0] - before) > jump) {
                    jump = Math.abs(n[0] - before);
                    where = w;
                }
                before = n[0];
                b.append(' ').append(d).append(':').append(n[0]);
            }
            say("STEADY %s at %.0f kPa, metres:blocks%s | greatest step %d, at %.0f kg", wall.name(), kpa, b, jump, where);
        }
    }

    /** Jarrett 1968, damage of brick houses by charges from 10 kg to kilotons: R = k·W^(1/3) / (1 + (3175/W)²)^(1/6), k 3.8 demolished, 5.6 half to three quarters of the outer walls gone or unsafe, 9.6 the walls stand. */
    private static void jarrett() {
        for (double kg : new double[]{50, 150, 450, 2000, 1e4, 1e5, 1e6, 1e7, 1e9}) {
            double unit = Math.cbrt(kg) / Math.pow(1 + Math.pow(3175 / kg, 2), 1 / 6.0);
            StringBuilder b = new StringBuilder();
            for (double k : new double[]{3.8, 5.6, 9.6}) {
                int d = (int) Math.round(k * unit);
                Alone h = new Alone(8, p -> {
                    int x = p[0], y = p[1], z = p[2] + 4;
                    if (x < 0 || x > 8 || z < 0 || z > 8 || y > 7) return null;
                    return y % 4 == 3 ? CONCRETE : x == 0 || x == 8 || z == 0 || z == 8 ? BRICK : null;
                });
                OneFront f = new OneFront(h, -d, 0, 0, kg * Shock.GROUND, d + 40);
                int[] n = new int[2];
                OneFront.Out out = (x, y, z, s) -> {
                    if (h.at(x, y, z) == BRICK) n[x == 0 ? 0 : 1]++;
                };
                f.field(out);
                for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) if (f.far(cx, cz)) f.chunk(cx, cz, out);
                b.append(String.format(Locale.ROOT, " | k %.1f, %d m: front %d of 54, other walls %d of 138", k, d, n[0], n[1]));
            }
            say("JARRETT %11.0f kg%s", kg, b);
        }
    }

    // ---------------------------------------------------------------- a wall behind a gap, and round a corner

    private static void gap() {
        for (double t : TONNES) {
            double kg = Shock.GROUND * 1000 * t, lo = .5, hi = 1e6;
            for (int k = 0; k < 100; k++) if (Shock.peak(Math.sqrt(lo * hi), kg) > 35_000) lo = Math.sqrt(lo * hi);
            else hi = Math.sqrt(lo * hi);
            int d = Math.max(6, (int) Math.round(lo));
            StringBuilder b = new StringBuilder();
            for (int gap : new int[]{0, 1, 3, 9}) {
                // a wall nothing breaks, 12 high and 60 wide, with a gap; five blocks behind it a boarded wall on ribs
                Alone h = new Alone(13, p -> p[0] == 0 && Math.abs(p[2]) <= 30 && p[1] < 12 && !(gap > 0 && Math.abs(p[2]) <= gap / 2) ? FIRM
                        : Math.abs(p[2]) <= 15 && p[1] < 4 && (p[0] == 6 || p[0] == 7 && Math.floorMod(p[2], 5) == 0) ? BOARDS : null);
                OneFront f = new OneFront(h, -d, 0, 0, kg, d + 40);
                int[] n = new int[2];
                OneFront.Out out = (x, y, z, s) -> n[Math.abs(z) <= 5 ? 0 : 1]++;
                f.field(out);
                for (int cx = -1; cx <= 1; cx++) for (int cz = -2; cz <= 2; cz++) if (f.far(cx, cz)) f.chunk(cx, cz, out);
                b.append(String.format(Locale.ROOT, " | gap %d: %d opposite, %d aside", gap, n[0], n[1]));
            }
            Alone h = new Alone(13, p -> p[0] == 0 && p[2] <= 0 && p[2] >= -40 && p[1] < 12 ? FIRM : null);
            OneFront f = new OneFront(h, -d, 0, 0, kg, d + 40);
            f.field((x, y, z, s) -> {});
            b.append(" | share round the corner, 6 m behind, 0/3/6/12 m into the shade:");
            for (int z : new int[]{0, -3, -6, -12}) b.append(String.format(Locale.ROOT, " %.2f", f.inside(6, 1, z)));
            say("GAP %8.3f t at %d m%s", t, d, b);
        }
    }

    // ---------------------------------------------------------------- the seam between cells and chunks

    /** The same place by two ways: blocks of the fields against the same chunks looked at from large cells. */
    private static void seam() {
        TrialTown town = new TrialTown(0, 1);
        for (double kg : new double[]{2000, 1e5, 1e7}) {
            long same = 0, only = 0, other = 0;
            for (int k = 0; k < 6; k++) {
                int x = 24 * k + 2, z = 24 * (k * k % 7) + 11, reach = Math.min(OneFront.reach(kg, false), 400);
                OneFront a = new OneFront(town, x, 0, z, kg, reach), b = new OneFront(town, x, 0, z, kg, reach);
                var in = set(to -> a.field((p, q, r, d) -> to.accept(key(p, q, r))));
                b.field((p, q, r, d) -> {});
                int cx = x + 40 >> 4, cz = z >> 4;
                var chunks = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
                for (int i = 0; i < 2; i++) for (int j = -1; j < 2; j++) {
                    int ax = cx + i, az = cz + j;
                    if (Math.max(Math.max(Math.abs(ax * 16 - x), Math.abs(ax * 16 + 15 - x)), Math.max(Math.abs(az * 16 - z), Math.abs(az * 16 + 15 - z))) > OneFront.N) continue;
                    b.chunkAgain(ax, az, (p, q, r, d) -> chunks.add(key(p, q, r)));
                    for (long l : in) if ((int) (l >> 42) == ax && (int) (l << 26 >> 42) == az) {
                        if (chunks.contains(l)) same++;
                        else only++;
                    }
                }
                other += chunks.size();
            }
            say("SEAM %8.0f kg: chunks 32..64 m away: in the fields %d blocks go, looked at again by chunks %d, the same %d", kg, same + only, other, same);
        }
    }

    // ---------------------------------------------------------------- half the land not in memory

    private static void half() {
        TrialTown town = new TrialTown(0, 1);
        OneFront.Land part = new OneFront.Land() {
            // stripes four chunks wide are not there
            boolean there(int x) {
                return Math.floorMod(x >> 4, 8) < 4;
            }

            @Override
            public ua.zentix.destruction.law.Stuff at(int x, int y, int z) {
                return there(x) ? town.at(x, y, z) : ua.zentix.destruction.law.Stuff.UNKNOWN;
            }

            @Override
            public int top(int x, int z) {
                return there(x) ? town.top(x, z) : low() - 1;
            }

            @Override
            public int low() {
                return town.low();
            }

            @Override
            public int high() {
                return town.high();
            }
        };
        for (double t : new double[]{1, 100, 1e4, 1e6}) {
            double kg = Shock.GROUND * 1000 * t;
            int reach = OneFront.reach(kg, false), way = Math.max(OneFront.N + 8, Math.min(reach / 3, 5000));
            OneFront a = new OneFront(town, 2, 0, 11, kg, reach), b = new OneFront(part, 2, 0, 11, kg, reach), c = new OneFront(town, 2, 0, 11, kg, reach);
            a.field((x, y, z, d) -> {});
            b.field((x, y, z, d) -> {});
            c.field((x, y, z, d) -> {});
            long full = 0, half = 0, same = 0, late = 0, sameLate = 0, n = 0, ruins = 0, sameRuins = 0;
            // the neighbours of a late chunk as the wave has left them
            var gone = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
            for (int cx = (way >> 4) - 2; cx < (way >> 4) + 24; cx++) for (int cz = -8; cz <= 8; cz++) if (a.far(cx, cz)) a.chunk(cx, cz, (p, q, r, d) -> gone.add(key(p, q, r)));
            for (int cx = way >> 4; cx < Math.min((way >> 4) + 20, (reach >> 4) + 1); cx++) if (Math.floorMod(cx, 8) < 4) for (int cz = -6; cz <= 6; cz++) if (a.far(cx, cz)) {
                n++;
                int x = cx, z = cz;
                var f = set(to -> a.chunk(x, z, (p, q, r, d) -> to.accept(key(p, q, r))));
                var h = set(to -> b.chunk(x, z, (p, q, r, d) -> to.accept(key(p, q, r))));
                full += f.size();
                half += h.size();
                for (long l : f) if (h.contains(l)) same++;
                // the chunk's neighbours have come into memory since, the fields are those of the burst
                var g = set(to -> b.with(town).chunk(x, z, (p, q, r, d) -> to.accept(key(p, q, r))));
                late += g.size();
                for (long l : f) if (g.contains(l)) sameLate++;
                OneFront.Land ruined = new OneFront.Land() {
                    @Override
                    public ua.zentix.destruction.law.Stuff at(int p, int q, int r) {
                        return (p >> 4 != x || r >> 4 != z) && gone.contains(key(p, q, r)) ? ua.zentix.destruction.law.Stuff.AIR : town.at(p, q, r);
                    }

                    @Override
                    public int top(int p, int r) {
                        return town.top(p, r);
                    }

                    @Override
                    public int low() {
                        return town.low();
                    }

                    @Override
                    public int high() {
                        return town.high();
                    }
                };
                var e = set(to -> b.with(ruined).chunk(x, z, (p, q, r, d) -> to.accept(key(p, q, r))));
                ruins += e.size();
                for (long l : f) if (e.contains(l)) sameRuins++;
            }
            say("HALF %9.0f t, %d chunks from %d m on: all in memory %d blocks; every other four chunks missing %d, the same %d; the missing ones come later, the fields stay %d, the same %d; worked late among neighbours the wave has already broken %d, the same %d", t, n, way, full, half, same, late, sameLate, ruins, sameRuins);
        }
    }

    // ---------------------------------------------------------------- a hundred at once

    private static void many() {
        // charges that overlap as a salvo's do
        TrialTown town = new TrialTown(0, 1);
        for (int pass = 0; pass < 2; pass++) for (double kg : new double[]{19, 500}) {
            double w = kg * Shock.GROUND;
            int reach = OneFront.reach(w, false);
            var chunks = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<List<OneFront>>();
            Runtime run = Runtime.getRuntime();
            run.gc();
            long before = run.totalMemory() - run.freeMemory(), t0 = System.nanoTime();
            var gone = java.util.concurrent.ConcurrentHashMap.<Long>newKeySet();
            OneFront[] all = new OneFront[100];
            AtomicLong busy = new AtomicLong();
            IntStream.range(0, 100).parallel().forEach(i -> {
                long s = System.nanoTime();
                all[i] = new OneFront(town, 24 * (i % 10) + 2, 0, 24 * (i / 10) + 11, w, reach);
                all[i].field((x, y, z, d) -> gone.add(key(x, y, z)));
                busy.addAndGet(System.nanoTime() - s);
            });
            double fields = (System.nanoTime() - t0) / 1e6;
            long bytes = 0;
            for (OneFront f : all) {
                bytes += f.bytes();
                int r = reach / 16 + 2;
                for (int cx = (f.ox >> 4) - r; cx <= (f.ox >> 4) + r; cx++) for (int cz = (f.oz >> 4) - r; cz <= (f.oz >> 4) + r; cz++) if (f.far(cx, cz)) chunks.computeIfAbsent((long) cx << 32 | cz & 0xFFFFFFFFL, k -> new ArrayList<>()).add(f);
            }
            int pairs = chunks.values().stream().mapToInt(List::size).sum();
            // of many chunks a part, for the time
            int skip = Math.max(1, pairs / 6000);
            var some = chunks.long2ObjectEntrySet().stream().filter(e -> Math.floorMod(e.getLongKey() * 31 + (e.getLongKey() >> 32), skip) == 0).toList();
            long t1 = System.nanoTime();
            AtomicLong one = new AtomicLong();
            some.parallelStream().forEach(e -> {
                long s = System.nanoTime();
                for (OneFront f : e.getValue()) f.chunk((int) (e.getLongKey() >> 32), (int) e.getLongKey(), (x, y, z, d) -> gone.add(key(x, y, z)));
                one.addAndGet(System.nanoTime() - s);
            });
            int did = some.stream().mapToInt(e -> e.getValue().size()).sum();
            if (pass > 0) say("MANY 100 charges of %.0f kg, 24 m apart: fields %.0f ms here (%.0f ms of threads), %.0f MB held; %d chunks, %d pairs of chunk and charge, %.2f ms a pair, so %.1f s of threads; blocks %s%d", kg, fields, busy.get() / 1e6, bytes / 1e6, chunks.size(), pairs,
                    did == 0 ? 0 : one.get() / 1e6 / did, did == 0 ? 0 : one.get() / 1e9 / did * pairs, skip > 1 ? "in the part looked at " : "", gone.size());
        }
    }
}
