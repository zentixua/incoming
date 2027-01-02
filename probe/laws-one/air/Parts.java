import java.util.*;
import java.util.concurrent.*;

/** The other tables of the trial: wave, jet, a fire's door, growth, many at once, open ground, unloaded land, blocks that change, a body in the jet. */
final class Parts {
    /** Joules of the wave alone: what burns on later does not drive it. */
    static final double DETONATION = 4.6e6;
    /** Into how many parts a tick may be cut. */
    static final int PARTS = 10;
    /** A round jet's speed falls as B d / x (Hussein, Capp and George 1994, by their later readings 5.8 to 5.9), its front goes at half the speed of its middle. */
    static final double B = 5.86;

    private Parts() {}

    /** Shock.peak and Shock.impulse of the base library (Kinney and Graham 1985), copied so that this runs alone. */
    static double peak(double r, double kg) {
        double z = r / Math.cbrt(kg), a = z / 4.5, b = z / .048, c = z / .32, d = z / 1.35;
        return Flow.P0 * 808 * (1 + a * a) / Math.sqrt((1 + b * b) * (1 + c * c) * (1 + d * d));
    }

    static double impulse(double r, double kg) {
        double w = Math.cbrt(kg), z = r / w, a = z / .23, b = z / 1.55;
        return 100 * w * .067 * Math.sqrt(1 + a * a * a * a) / (z * z * Math.cbrt(1 + b * b * b));
    }

    /** 200 kg on open ground: the most and the push of the front by distance. */
    static void wave(String which) {
        double kg = 200;
        int[] at = {6, 10, 14, 18, 22};
        double reach = 2;
        if (which.equals("law")) {
            row("law", "peak kPa", Arrays.stream(at).mapToDouble(r -> peak(r, 1.8 * kg) / 1000).toArray());
            row("", "push Pa s", Arrays.stream(at).mapToDouble(r -> impulse(r, 1.8 * kg)).toArray());
            return;
        }
        double[] top = new double[at.length], push = new double[at.length];
        long t0 = System.nanoTime();
        if (which.startsWith("euler")) {
            double dx = Double.parseDouble(which.substring(5));
            Euler e = new Euler(World.OPEN, dx, -26, -1, -26, 26, 25, 26);
            e.give(0, .5, 0, reach, kg * DETONATION, kg, kg);
            while (e.time < .06) {
                double dt = e.longest(.45);
                e.step(dt);
                for (int i = 0; i < at.length; i++) {
                    double p = e.p(e.at((int) ((at[i] + 26) / dx), (int) (2.5 / dx), (int) (26 / dx))) - Flow.P0;
                    top[i] = Math.max(top[i], p);
                    if (p > 0) push[i] += p * dt;
                }
            }
        } else {
            String[] s = which.split("/");
            int c = Integer.parseInt(s[0]);
            double cfl = Double.parseDouble(s[1]);
            Mesh m = Mesh.of(World.OPEN, -28, -4, -28, 28, 28, 28, Mesh.even(c), true);
            Flow f = new Flow(m);
            f.give(0, .5, 0, reach, kg * DETONATION, kg, kg);
            double t = 0;
            while (t < .06) {
                double dt = f.sound(cfl);
                f.step(dt);
                t += dt;
                for (int i = 0; i < at.length; i++) {
                    double p = f.p[m.at(at[i], 1, 0)] - Flow.P0;
                    top[i] = Math.max(top[i], p);
                    if (p > 0) push[i] += p * dt;
                }
            }
        }
        row(which, "peak kPa", Arrays.stream(top).map(v -> v / 1000).toArray());
        row("", "push Pa s", push);
        System.out.printf("  %.1f s for .06 s of the world%n", (System.nanoTime() - t0) / 1e9);
    }

    static void row(String a, String b, double[] v) {
        Trial.line(a, b, v);
    }

    /** One state, two paces: the wave followed for the first tenth of a second and then steps of a tick, against steps of a tick from the start. */
    static void paces(String way) {
        for (boolean follow : new boolean[]{true, false}) {
            Mesh m = Trial.mesh(way);
            Flow f = new Flow(m);
            f.give(Trial.CX, Trial.CY, Trial.CZ, 3, 200 * Trial.HEAT, 200, 200);
            double t = 0;
            int steps = 0;
            if (follow) while (t < .1) {
                double dt = Math.min(.1 - t + 1e-9, f.sound(.5));
                f.step(dt);
                t += dt;
                steps++;
            }
            double[] pm = new double[Trial.AT.length], gone = pm.clone();
            for (int c = 0; c < pm.length; c++) {
                if (Trial.AT[c] < t - 1e-6) {
                    pm[c] = gone[c] = Double.NaN;
                    continue;
                }
                while (t < Trial.AT[c] - 1e-6) {
                    steps += f.tick(.05, 1, PARTS);
                    t += .05;
                }
                pm[c] = f.over(i -> World.inside(m.cx[i]) && !World.side(m.cx[i])) / 1000;
                gone[c] = f.outMass;
            }
            row(way + (follow ? " wave" : " slow"), "cave kPa", pm);
            row("", "out kg", gone);
            System.out.printf("  %d steps%n", steps);
        }
    }

    // ---- the jet ----

    static final World NOZZLE = (x, y, z) -> x < 0 && !(World.in(x, -13, -2) && World.in(y, -6, 5) && World.in(z, -6, 5)) && !(x == -1 && World.in(y, -1, 1) && World.in(z, -1, 1));
    static final int[] ALONG = {4, 8, 12, 16, 24, 32};

    /** Air blown steadily out of a 3 x 3 hole at 100 m/s: speed along its middle, and when its smoke comes there. */
    static void jet(String which) {
        double u0 = 100, area = 9, feed = Flow.RHO0 * area * u0, d = Math.sqrt(4 * area / Math.PI), until = 3, from = 1.5;
        if (which.equals("law")) {
            row("law", "m/s", Arrays.stream(ALONG).mapToDouble(x -> Math.min(u0, B * d * u0 / x)).toArray());
            row("", "comes s", Arrays.stream(ALONG).mapToDouble(x -> x < B * d ? x / (.5 * u0) : 2 * B * d / u0 + (x * x - B * d * B * d) / (B * d * u0)).toArray());
            return;
        }
        double[] u = new double[ALONG.length], comes = new double[ALONG.length];
        Arrays.fill(comes, Double.NaN);
        double seen = 0, through = 0;
        long t0 = System.nanoTime();
        if (which.startsWith("euler")) {
            boolean stirred = which.endsWith("s");
            Random chance = new Random(1);
            double dx = Double.parseDouble(which.substring(5).replace("s", ""));
            Euler e = new Euler(NOZZLE, dx, -14, -16, -16, 44, 16, 16);
            double cells = 12 * 12 * 12 / (dx * dx * dx), cv = Flow.R / Flow.G1, vol = dx * dx * dx;
            while (e.time < until) {
                double dt = Math.min(2e-3, e.longest(.45));
                for (int z = 0; z < e.nz; z++) for (int y = 0; y < e.ny; y++) for (int x = 0; x < e.nx && e.cx(x) < -1; x++) {
                    int i = e.at(x, y, z);
                    if (e.solid[i]) continue;
                    double kg = feed * dt / cells / vol;
                    e.q[0][i] += kg;
                    e.q[4][i] += kg * cv * Flow.G * Flow.T0;
                    e.q[5][i] += kg;
                    // a hundredth of the jet's speed, by chance: a flow that is even to the last bit never breaks up
                    if (stirred) for (int v = 1; v < 4; v++) e.q[v][i] += chance.nextGaussian() * e.q[0][i] * Math.sqrt(dt / .05);
                }
                e.step(dt);
                for (int k = -1; k < ALONG.length; k++) {
                    int c = (int) (.5 / dx), at = e.at((int) (((k < 0 ? -.5 : ALONG[k]) + 14) / dx), (int) (16 / dx) + c, (int) (16 / dx) + c);
                    double v = e.q[1][at] / e.q[0][at];
                    if (k < 0) {
                        if (e.time > from) through += v * dt;
                        continue;
                    }
                    if (e.time > from) u[k] += v * dt;
                    if (Double.isNaN(comes[k]) && e.q[5][at] / e.q[0][at] > .02) comes[k] = e.time;
                }
                if (e.time > from) seen += dt;
            }
        } else {
            String[] s = which.split("/");
            Mesh m = Mesh.of(NOZZLE, -16, -16, -16, 48, 16, 16, Mesh.even(Integer.parseInt(s[0])), true);
            Flow f = new Flow(m);
            f.feed = new double[f.n];
            f.soot = new double[f.n];
            double v = f.sum(Arrays.copyOf(widen(m.vol), f.n), i -> m.cx[i] < -1);
            for (int i = 0; i < f.n; i++) if (m.cx[i] < -1) f.soot[i] = f.feed[i] = feed * m.vol[i] / v;
            for (int t = 1; t * .05 <= until + 1e-9; t++) {
                f.tick(.05, 1, Integer.parseInt(s[1]));
                for (int k = 0; k < ALONG.length; k++) {
                    int i = m.at(ALONG[k], 0, 0);
                    if (t * .05 > from) u[k] += .05 * along(f, i);
                    if (Double.isNaN(comes[k]) && f.smoke[i] / f.mass[i] > .02) comes[k] = t * .05;
                }
                if (t * .05 > from) {
                    seen += .05;
                    through += .05 * along(f, m.at(-1, 0, 0));
                }
            }
        }
        for (int k = 0; k < u.length; k++) u[k] /= seen;
        row(which, "m/s", u);
        row("", "comes s", comes);
        System.out.printf("  in the hole %.0f m/s; %.1f s for %.0f s of the world%n", through / seen, (System.nanoTime() - t0) / 1e9, until);
    }

    static double[] widen(float[] v) {
        double[] d = new double[v.length];
        for (int i = 0; i < d.length; i++) d[i] = v[i];
        return d;
    }

    /** Speed of a node's air along x. */
    static double along(Flow f, int i) {
        double s = 0;
        for (int e = f.m.first[i]; e < f.m.first[i + 1]; e++) {
            int l = f.m.of[e];
            if (f.m.axis[l] == 0) s += .5 * f.u[l] * f.m.area[l];
        }
        return s / f.m.cross[0][i];
    }

    // ---- a fire's breath ----

    static final World HOUSE = (x, y, z) -> y < 0 || !(World.in(x, 0, 7) && World.in(y, 0, 3) && World.in(z, 0, 7)) && World.in(x, -1, 8) && World.in(y, 0, 4) && World.in(z, -1, 8) && !(x == 8 && World.in(y, 0, 2) && World.in(z, 3, 4));

    /** 1 MW in a room of 8 x 4 x 8 with a door of 2 x 3: air that comes in and goes out by it, against Bernoulli over its height for a room as warm as the model's. */
    static void door(String way) {
        Mesh m = switch (way) {
            case "rooms" -> Mesh.rooms(HOUSE, -4, -4, -4, 12, 12, 12, 1, (x, y, z) -> World.in(x, 0, 7) && World.in(z, 0, 7) && y < 4 ? 0 : -1);
            default -> Mesh.of(HOUSE, -8, -8, -8, 24, 16, 16, Mesh.even(Integer.parseInt(way)), true);
        };
        Flow f = new Flow(m);
        f.heat = new double[f.n];
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) f.heat[m.at(x, 0, z)] += 1e6 / 4;
        double in = 0, out = 0, warm = 0, high = 0, low = 0, ms = 0;
        int seen = 0;
        for (int t = 0; t < 3600; t++) {
            long t0 = System.nanoTime();
            f.tick(.05, 1, PARTS);
            ms += (System.nanoTime() - t0) / 1e6;
            if (t < 2800) continue;
            seen++;
            for (int l = 0; l < f.k; l++) {
                int i = m.a[l], j = m.b[l];
                if (m.axis[l] != 0 || i < 0 || !(m.cx[i] < 8) || !(m.cx[i] > 0) || !(m.cz[i] > 0 && m.cz[i] < 8) || m.cy[i] > 4 || j >= 0 && m.cx[j] < 8) continue;
                double v = f.u[l] * m.area[l];
                if (v > 0) out += v * f.rho(i);
                else in -= v * f.rho(j);
            }
            double mass = 0, vol = 0;
            for (int i = 0; i < f.n; i++) if (m.cx[i] < 8 && m.cx[i] > 0 && m.cz[i] > 0 && m.cz[i] < 8 && m.cy[i] < 4 && m.cy[i] > 0) {
                mass += f.mass[i];
                vol += m.vol[i];
            }
            warm += Flow.P0 / (Flow.R * mass / vol);
            high += temp(f, m.at(4, 3, 6));
            low += temp(f, m.at(4, 0, 6));
        }
        double tg = warm / seen, r = Flow.T0 / tg, law = 2 / 3. * .7 * 6 * Math.sqrt(3) * Flow.RHO0 * Math.sqrt(2 * Flow.GRAV * (1 - r) / Math.pow(1 + Math.cbrt(1 / r), 3));
        System.out.printf("%-8s in %5.2f kg/s, out %5.2f; room %3.0f C (under the roof %3.0f, at the floor %3.0f); by the law at that warmth %.2f kg/s; %.3f ms a tick, %d nodes%n", way, in / seen, out / seen, tg - 273, high / seen - 273,
                low / seen - 273, law, ms / 3600, f.n);
    }

    static double temp(Flow f, int i) {
        return f.p[i] / (Flow.R * f.rho(i));
    }

    // ---- growth and many at once ----

    static World wide(int k) {
        return (x, y, z) -> !(World.in(x, 0, 30 * k - 1) && World.in(y, 0, 9) && World.in(z, 0, 30 * k - 1) || World.in(x, 30 * k, 30 * k + 1) && World.in(y, 0, 2) && World.in(z, 20, 22));
    }

    static Mesh big(String way, int k) {
        World w = wide(k);
        int x1 = 30 * k + 2, z1 = 30 * k + 2;
        return switch (way) {
            case "rooms" -> Mesh.rooms(w, -2, -2, -2, x1 + 1, 12, z1, 1, (x, y, z) -> x > 30 * k ? -1 : 0);
            case "near" -> Mesh.of(w, 0, -4, 0, x1, 12, z1, Mesh.openings(w, 0, -4, 0, x1, 12, z1, 4, 3), true);
            default -> Mesh.of(w, 0, -4, 0, x1, 12, z1, Mesh.even(Integer.parseInt(way)), true);
        };
    }

    static void growth(String way) {
        for (int k : new int[]{1, 2, 4}) {
            if (way.equals("1") && k == 4) continue;
            double worst = 0, sum = 0, build = 0;
            Flow f = null;
            for (int warm = 0; warm < 3; warm++) {
                Mesh m = big(way, k);
                f = new Flow(m);
                f.give(15.5, 3.5, 15.5, 3, 200. * k * k * Trial.HEAT, 200 * k * k, 0);
                worst = sum = 0;
                for (int t = 0; t < 40; t++) {
                    long t0 = System.nanoTime();
                    f.tick(.05, 1, PARTS);
                    double ms = (System.nanoTime() - t0) / 1e6;
                    worst = Math.max(worst, ms);
                    sum += ms;
                }
                build = m.buildNs / 1e6;
            }
            System.out.printf("%-6s %7d m3: %6d nodes, %6.0f KB, mesh %6.2f ms, tick mean %7.3f ms, worst %7.3f%n", way, 9000 * k * k, f.n, (f.bytes() + f.m.bytes()) / 1024., build, sum / 40, worst);
        }
    }

    /** That many caves at once, each with its charge, on so many threads. */
    static void many(String way) throws Exception {
        // Java compiles the way first, else whoever is measured first pays for it
        for (int k = 0; k < 20; k++) {
            Flow f = new Flow(Trial.mesh(way.equals("1") ? "fine-in" : way));
            f.give(5, 3.5, 5, 3, 200 * Trial.HEAT, 200, 200);
            for (int t = 0; t < (way.equals("1") ? 2 : 40); t++) f.tick(.05, 1, PARTS);
        }
        for (int threads : new int[]{1, 2, 4}) for (int n : new int[]{1, 10, 100}) {
            if (n == 100 && (way.equals("1") || way.equals("near"))) continue;
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            List<Flow> all = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                Flow f = new Flow(Trial.mesh(way.equals("1") ? "fine-in" : way));
                f.give(5 + i % 20, 3.5, 5 + i / 5, 3, 200 * Trial.HEAT, 200, 200);
                all.add(f);
            }
            double worst = 0, sum = 0;
            int ticks = way.equals("1") ? 20 : 60;
            for (int t = 0; t < ticks; t++) {
                long t0 = System.nanoTime();
                List<Future<?>> done = new ArrayList<>();
                for (Flow f : all) done.add(pool.submit(() -> f.tick(.05, 1, PARTS)));
                for (Future<?> d : done) d.get();
                double ms = (System.nanoTime() - t0) / 1e6;
                if (t > 0) worst = Math.max(worst, ms);
                sum += ms;
            }
            pool.shutdown();
            System.out.printf("%-8s %3d at once on %d threads: tick mean %8.3f ms, worst %8.3f%n", way, n, threads, sum / ticks, worst);
        }
    }

    // ---- open ground ----

    /** 200 kg in the open: how long there is any pressure, and how the hot air rises, against a thermal's law (Scorer 1957: speed 1.2 sqrt(g' r), a quarter as wide as it has risen). */
    static void open(String which) {
        double q = 200 * Trial.HEAT, buoy = Flow.GRAV * q / (Flow.RHO0 * 1005 * Flow.T0);
        double[] when = {.05, .1, .5, 1, 2, 4, 6, 8};
        if (which.equals("law")) {
            row("time s", "", when);
            row("law", "rise m", Arrays.stream(when).map(t -> Math.sqrt(2 * 1.2 * 4 * Math.sqrt(buoy / 3) * t)).toArray());
            return;
        }
        int c = Integer.parseInt(which), half = 96, high = 224;
        Mesh m = Mesh.of(World.OPEN, -half, -16, -half, half, high - 16, half, Mesh.even(c), true);
        Flow f = new Flow(m);
        f.give(0, 2, 0, 5, q, 200, 200);
        double[] top = new double[when.length], rise = new double[when.length], wide = new double[when.length];
        int t = 0;
        long t0 = System.nanoTime();
        for (int k = 0; k < when.length; k++) {
            while (t * .05 < when[k] - 1e-9) {
                f.tick(.05, 1, PARTS);
                t++;
            }
            double s = 0, h = 0, w = 0;
            for (int i = 0; i < f.n; i++) {
                top[k] = Math.max(top[k], (f.p[i] - Flow.P0) / 1000);
                s += f.smoke[i];
                h += f.smoke[i] * m.cy[i];
                w += f.smoke[i] * (m.cx[i] * m.cx[i] + m.cz[i] * m.cz[i]);
            }
            rise[k] = h / s;
            wide[k] = Math.sqrt(w / s);
        }
        row(which + " m cells", "most kPa", top);
        row("", "rise m", rise);
        row("", "wide m", wide);
        System.out.printf("  %d nodes, %.1f MB, %.1f ms a tick%n", f.n, (f.bytes() + m.bytes()) / 1048576., (System.nanoTime() - t0) / 1e6 / t);
    }

    // ---- land that is not loaded ----

    /** A tunnel of 10 x 6 x 160 with a mouth of 3 x 3; the land past x = 64 is not in memory. */
    static void unloaded(String way) {
        World w = (x, y, z) -> !(x < -2 && y >= 0 || World.in(x, 0, 159) && World.in(y, 0, 5) && World.in(z, 0, 9) || World.in(x, -2, -1) && World.in(y, 0, 2) && World.in(z, 4, 6));
        int x1 = way.equals("whole") ? 164 : 64;
        World seen = way.equals("whole") || way.equals("wall") ? w : way.equals("sky") ? w : (x, y, z) -> x >= 64 ? !(x < 128 && World.in(y, 0, 5) && World.in(z, 0, 9)) : w.solid(x, y, z);
        // a store: what is not known is taken for as much air again as is known behind that face, in one node
        Mesh.Cut cut = Mesh.even(4);
        if (way.equals("store")) {
            x1 = 132;
            cut = (x, y, z) -> x >= 64 ? 64 : 4;
        }
        Mesh m = Mesh.of(way.equals("wall") ? (x, y, z) -> x >= 64 || w.solid(x, y, z) : seen, -4, -4, -4, way.equals("wall") ? 68 : x1, 12, 12, cut, true);
        // the low face of the box is at the mouth, the high one is the sky only where it is meant to be
        Flow f = new Flow(m);
        f.give(20.5, 2.5, 5, 2, 50 * Trial.HEAT, 50, 50);
        double[] at = {.25, .5, 1, 2, 4, 8}, p = new double[at.length], out = p.clone(), smoke = p.clone();
        int t = 0;
        for (int k = 0; k < at.length; k++) {
            while (t * .05 < at[k] - 1e-9) {
                f.tick(.05, 1, PARTS);
                t++;
            }
            p[k] = f.over(i -> m.cx[i] > 0 && m.cx[i] < 64) / 1000;
            for (int l = 0; l < f.k; l++) if (m.axis[l] == 0 && m.a[l] == -1 && m.cx[m.b[l]] < 0) out[k] -= f.went[l];
        }
        if (way.equals("whole")) row("", "at s", at);
        row(way, "near kPa", p);
        row("", "mouth kg", out);
    }

    // ---- blocks that change under it, and chance ----

    /** Caves by chance, charges of any size, blocks that go and come: nothing may run away, vanish or be made. */
    static void chance(int runs) {
        double worstMass = 0, worstEnergy = 0, fastest = 0, coldest = 1e9, hottest = 0, longest = 0;
        int bad = 0, remade = 0, tooHot = 0;
        for (int r = 0; r < runs; r++) {
            Random c = new Random(r);
            int seed = c.nextInt(), full = 30 + c.nextInt(40);
            Set<Long> gone = new HashSet<>(), come = new HashSet<>();
            World w = (x, y, z) -> {
                long k = Mesh.key(x, y, z);
                if (gone.contains(k)) return false;
                if (come.contains(k)) return true;
                return y < -8 || y > 20 || hash(seed, x >> 1, y >> 1, z >> 1) < full;
            };
            int s = new int[]{1, 2, 4, 4, 8, 16}[c.nextInt(6)];
            double kg = Math.pow(10, c.nextDouble() * 5);
            try {
                boolean sky = c.nextBoolean();
                Mesh m = Mesh.of(w, -16, -16, -16, 16, 32, 16, Mesh.even(s), sky);
                Flow f = new Flow(m);
                double mass = f.total(f.mass), energy = f.total(f.energy);
                f.give(0, 2, 0, 3, kg * Trial.HEAT, kg, kg);
                mass += kg;
                energy += kg * Trial.HEAT;
                for (int t = 0; t < 100; t++) {
                    if (t % 20 == 10) {
                        for (int i = 0; i < 40; i++) {
                            long k = Mesh.key(c.nextInt(32) - 16, c.nextInt(24) - 8, c.nextInt(32) - 16);
                            if (c.nextBoolean()) {
                                come.remove(k);
                                gone.add(k);
                            } else {
                                gone.remove(k);
                                come.add(k);
                            }
                        }
                        Mesh to = Mesh.of(w, -16, -16, -16, 16, 32, 16, Mesh.even(s), sky);
                        // only air that stands where rock was may be new
                        for (int x = -16; x < 16; x++) for (int y = -16; y < 32; y++) for (int z = -16; z < 16; z++) if (to.at(x, y, z) >= 0 && f.m.at(x, y, z) < 0) {
                            mass += Flow.RHO0;
                            energy += Flow.P0 / Flow.G1;
                        }
                        f = f.on(to);
                        remade++;
                    }
                    long t0 = System.nanoTime();
                    f.tick(.05, 1, PARTS);
                    longest = Math.max(longest, (System.nanoTime() - t0) / 1e6);
                    for (double u : f.u) fastest = Math.max(fastest, Math.abs(u));
                }
                for (int i = 0; i < f.n; i++) {
                    double temp = f.p[i] / (Flow.R * f.rho(i));
                    coldest = Math.min(coldest, temp);
                    hottest = Math.max(hottest, temp);
                }
                double most = Flow.T0 + kg * Trial.HEAT * Flow.G1 / (Flow.R * kg);
                for (int i = 0; i < f.n; i++) if (f.p[i] / (Flow.R * f.rho(i)) > most) {
                    tooHot++;
                    break;
                }
                worstMass = Math.max(worstMass, Math.abs(Trial.rel(f.total(f.mass) + f.outMass, mass)));
                worstEnergy = Math.max(worstEnergy, Math.abs(Trial.rel(f.total(f.energy) + f.motion() + f.outEnergy, energy)));
            } catch (IllegalStateException e) {
                bad++;
                System.out.println("  run " + r + " cells " + s + " kg " + (long) kg + ": " + e.getMessage());
            }
        }
        System.out.printf("%d caves by chance, 1 kg to 100 t, 5 s each, meshes remade %d times: failed %d; mass kept to %.1e, energy to %.1e; fastest air %.0f m/s, left at %.0f to %.0f K, in %d caves some piece hotter than the charge itself%n", runs, remade, bad, worstMass, worstEnergy, fastest, coldest, hottest, tooHot);
    }

    static int hash(int seed, int x, int y, int z) {
        int h = seed + x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        return Math.floorMod(h ^ h >>> 16, 100);
    }

    // ---- a body before the mouth ----

    /** Before the 3 x 3 mouth of the cave with a charge of so many kg: the wind of the jet, and how fast a standing player goes when it has carried them 5 m (70 kg, .6 m² of drag area). */
    static void body(String way, double kg) {
        int[] off = {3, 6, 10, 15, 25};
        double[] most = new double[off.length], v = new double[off.length], went = new double[off.length];
        double until = 1.5;
        if (way.startsWith("euler")) {
            double dx = Double.parseDouble(way.substring(5));
            Euler e = new Euler(World.CAVE, dx, -10, -1, -16, 64, 31, 48);
            e.give(Trial.CX, Trial.CY, Trial.CZ, 3, kg * Trial.HEAT, kg, kg);
            while (e.time < until) {
                double dt = e.longest(.45);
                e.step(dt);
                for (int k = 0; k < off.length; k++) {
                    int i = e.at((int) ((32 + off[k] + 10) / dx), (int) (2.5 / dx), (int) ((21.5 + 16) / dx));
                    double rho = e.q[0][i], u = e.q[1][i] / rho;
                    most[k] = Math.max(most[k], u);
                    if (went[k] < 5) v[k] += .5 * rho * (u - v[k]) * Math.abs(u - v[k]) * .6 / 70 * dt;
                    went[k] += v[k] * dt;
                }
            }
        } else {
            Mesh m = Trial.mesh(way);
            Flow f = new Flow(m);
            f.give(Trial.CX, Trial.CY, Trial.CZ, 3, kg * Trial.HEAT, kg, kg);
            for (int t = 1; t * .05 <= until; t++) {
                f.tick(.05, 1, PARTS);
                double air = 0, push = 0, dense = 0;
                for (int l = 0; l < f.k; l++) {
                    int i = m.a[l], j = m.b[l];
                    if (m.axis[l] != 0 || i < 0 || !World.inside(m.cx[i]) || j >= 0 || m.cz[i] < 14) continue;
                    if (f.u[l] <= 0 || f.p[i] <= Flow.P0) continue;
                    // let go of its pressure the air is faster, and thinner, than in the hole
                    double g = f.u[l] * m.area[l] * f.rho(i), r = Flow.P0 / f.p[i], v0 = Math.sqrt(7 * f.p[i] / f.rho(i) * (1 - Math.pow(r, 2 / 7.)));
                    air += g;
                    push += g * v0;
                    dense += g * f.rho(i) * Math.pow(r, 1 / 1.4);
                }
                if (air <= 0) continue;
                // the law of a round jet by its thrust; on the ground its other half is its mirror, so it is as one of twice the thrust
                dense /= air;
                double u0 = push / air, wide = Math.sqrt(4 * 2 * push / (Math.PI * Flow.RHO0)) * B;
                for (int k = 0; k < off.length; k++) {
                    double u = Math.min(u0, wide / off[k]);
                    if (t * .05 < off[k] * off[k] / (2 * wide)) u = 0;
                    most[k] = Math.max(most[k], u);
                    double rho = u < u0 ? Flow.RHO0 : dense;
                    for (int h = 0; h < 50 && went[k] < 5; h++, went[k] += v[k] * .001) v[k] += .5 * rho * (u - v[k]) * Math.abs(u - v[k]) * .6 / 70 * .001;
                }
            }
        }
        if (way.startsWith("euler")) row("", "off m", Arrays.stream(off).asDoubleStream().toArray());
        row(way, "wind m/s", most);
        row("", "body m/s", v);
    }
}
