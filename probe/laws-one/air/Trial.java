import java.util.*;
import java.util.function.IntPredicate;

/** Runs a part of the trial by its name; run.sh lists them. */
public final class Trial {
    static final double HEAT = 15e6;
    static final double CX = 15.5, CY = 3.5, CZ = 12.5;
    static final double[] AT = {.05, .1, .25, .5, 1, 2, 4, 8, 16};

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.ROOT);
        String[] rest = Arrays.copyOfRange(args, 1, args.length);
        switch (args[0]) {
            case "cave" -> cave(rest);
            case "wave" -> {
                line("off m", "", new double[]{6, 10, 14, 18, 22});
                for (String s : rest) Parts.wave(s);
            }
            case "paces" -> {
                line("t s", "", AT);
                for (String s : rest) Parts.paces(s);
            }
            case "jet" -> {
                line("off m", "", Arrays.stream(Parts.ALONG).asDoubleStream().toArray());
                for (String s : rest) Parts.jet(s);
            }
            case "door" -> {
                for (String s : rest) Parts.door(s);
            }
            case "growth" -> {
                for (String s : rest) Parts.growth(s);
            }
            case "many" -> {
                for (String s : rest) Parts.many(s);
            }
            case "open" -> {
                for (String s : rest) Parts.open(s);
            }
            case "unloaded" -> {
                for (String s : rest) Parts.unloaded(s);
            }
            case "places" -> Places.run(rest[0], Integer.parseInt(rest[1]));
            case "chance" -> Parts.chance(Integer.parseInt(rest[0]));
            case "body" -> {
                for (int i = 1; i < rest.length; i++) Parts.body(rest[i], Double.parseDouble(rest[0]));
            }
            default -> throw new IllegalArgumentException(args[0]);
        }
    }

    /** The cave's boxes: with what lies before its mouths, or without. */
    static Mesh mesh(String way) {
        World w = World.CAVE;
        int ox = 64, x0 = -16, z0 = -16, z1 = 48, y1 = 32;
        return switch (way) {
            case "fine" -> Mesh.of(w, x0, -4, z0, ox, y1, z1, Mesh.even(1), true);
            case "fine-in" -> Mesh.of(w, x0, -4, z0, 32, y1, z1, Mesh.even(1), true);
            case "coarse4" -> Mesh.of(w, x0, -4, z0, 32, y1, z1, Mesh.even(4), true);
            case "coarse8" -> Mesh.of(w, x0, -4, z0, 32, y1, z1, Mesh.even(8), true);
            case "section16" -> Mesh.of(w, x0, -4, z0, 32, y1, z1, Mesh.even(16), true);
            case "near" -> Mesh.of(w, x0, -4, z0, 32, y1, z1, Mesh.openings(w, x0, -4, z0, 32, 12, z1, 4, 3), true);
            case "rooms" -> Mesh.rooms(w, x0, 0, z0, 34, 12, z1, 2, (x, y, z) -> x >= 31 ? -1 : x < -1 ? 1 : 0);
            default -> throw new IllegalArgumentException(way);
        };
    }

    static void cave(String[] a) {
        double kg = Double.parseDouble(a[0]);
        double reach = Math.max(1, .5 * Math.cbrt(kg));
        System.out.printf("%.0f kg: at rest %.1f kPa over the world's%n", kg, .4 * kg * HEAT / 9360 / 1000);
        System.out.println("way                 t s :" + String.join("", Arrays.stream(AT).mapToObj(t -> String.format("%9.2f", t)).toList()));
        for (double cd : new double[]{.61, .8, 1}) formula(kg, cd);
        for (int i = 1; i < a.length; i++) if (a[i].startsWith("euler")) euler(kg, reach, Double.parseDouble(a[i].substring(5)), a[i].equals("euler1") ? 4 : 1);
        else flow(a[i], kg, reach);
    }

    /** Gas out of one vessel by isentropic flow through 10 m² (Oswald 2018, eq. 11; {@code cd}: his .61 for a covered hole, .72 to 1 for a free one). */
    static void formula(double kg, double cd) {
        double v = 9360, mass = Flow.RHO0 * v + kg, energy = Flow.P0 * v / .4 + kg * HEAT, dt = 1e-3, t = 0;
        double[] pm = new double[AT.length];
        for (int c = 0; c < AT.length; c++) {
            for (; t < AT[c] - 1e-9; t += dt) {
                double p = .4 * energy / v, f = mdot(p, mass / v, 10 * cd) * dt;
                energy -= f * 1.4 * energy / mass;
                mass -= f;
            }
            pm[c] = (.4 * energy / v - Flow.P0) / 1000;
        }
        line("formula " + cd, "cave kPa", pm);
    }

    static double mdot(double p, double rho, double area) {
        double r = Math.max(.528, Flow.P0 / p);
        return r >= 1 ? 0 : area * Math.sqrt(2 * rho * p * 3.5 * (Math.pow(r, 2 / 1.4) - Math.pow(r, 2.4 / 1.4)));
    }

    static void line(String name, String what, double[] v) {
        System.out.printf("%-14s %8s :%s%n", name, what, String.join("", Arrays.stream(v).mapToObj(t -> Double.isNaN(t) ? "        -" : String.format("%9.2f", t)).toList()));
    }

    static void flow(String spec, double kg, double reach) {
        String[] s = spec.split("/");
        double turns = s.length > 1 ? Double.parseDouble(s[1]) : 1;
        int most = s.length > 2 ? Integer.parseInt(s[2]) : 50;
        for (int warm = 0; warm < 2; warm++) {
            Mesh m = mesh(s[0]);
            Flow f = new Flow(m);
            double e0 = f.total(f.energy), m0 = f.total(f.mass);
            f.give(CX, CY, CZ, reach, kg * HEAT, kg, kg);
            IntPredicate main = i -> World.inside(m.cx[i]) && !World.side(m.cx[i]), side = i -> World.side(m.cx[i]);
            double[] pm = new double[AT.length], ps = pm.clone(), gone = pm.clone(), one = pm.clone();
            double most1 = 0, all = 0, hot = 0;
            int ticks = 0, steps = 0;
            for (int c = 0; c < AT.length; c++) {
                while (ticks * .05 < AT[c] - 1e-9) {
                    long t = System.nanoTime();
                    steps += f.tick(.05, turns, most);
                    double ms = (System.nanoTime() - t) / 1e6;
                    all += ms;
                    most1 = Math.max(most1, ms);
                    ticks++;
                    if (ticks > 2) for (int i = 0; i < f.n; i++) hot = Math.max(hot, f.p[i] / (Flow.R * f.rho(i)));
                }
                pm[c] = f.over(main) / 1000;
                ps[c] = f.over(side) / 1000;
                gone[c] = kg - f.sum(f.smoke, i -> World.inside(m.cx[i]));
                one[c] = through(f, 5);
            }
            if (warm == 0) continue;
            line(spec, "cave kPa", pm);
            line("", "side kPa", ps);
            line("", "gone kg", gone);
            line("", "1x1 kg", one);
            System.out.printf("  nodes %d links %d mesh %.2f ms, %.0f KB; ticks: worst %.2f ms, mean %.2f, steps %d, pressure rounds %d; clipped %d; hottest after .1 s %.0f K; kept: mass %.1e energy %.1e smoke %.1e%n", m.nodes, m.links, m.buildNs / 1e6,
                    (m.bytes() + f.bytes()) / 1024., most1, all / ticks, steps, f.iterations, f.floors, hot, rel(f.total(f.mass) + f.outMass, m0 + kg), rel(f.total(f.energy) + f.motion() + f.outEnergy, e0 + kg * HEAT), rel(f.total(f.smoke) + f.outSmoke, kg));
        }
    }

    /** Air that went out by the hole of one block, kg: net, over links that cross x = 31 beside its z. */
    static double through(Flow f, int z) {
        double s = 0;
        for (int l = 0; l < f.k; l++) {
            int i = f.m.a[l], j = f.m.b[l];
            if (f.m.axis[l] != 0 || i < 0 || !World.inside(f.m.cx[i]) || j >= 0 && World.inside(f.m.cx[j]) || f.m.area[l] > 1 && f.m.nodes > 2) continue;
            if (f.m.nodes == 2 ? f.m.area[l] == 1 : Math.abs(f.m.cz[i] - z - .5) <= f.m.side[i]) s += f.went[l];
        }
        return s;
    }

    static double rel(double a, double b) {
        return a / b - 1;
    }

    static void euler(double kg, double reach, double dx, double until) {
        Euler e = new Euler(World.CAVE, dx, -10, -1, -16, 64, 31, 48);
        double m0 = e.sum(0, (x, y, z) -> true);
        e.give(CX, CY, CZ, reach, kg * HEAT, kg, kg);
        Euler.In main = (x, y, z) -> x < 32 && x > -1, side = (x, y, z) -> x < -1;
        double[] pm = new double[AT.length], ps = pm.clone(), gone = pm.clone();
        Arrays.fill(pm, Double.NaN);
        Arrays.fill(ps, Double.NaN);
        Arrays.fill(gone, Double.NaN);
        long t = System.nanoTime();
        for (int c = 0; c < AT.length && AT[c] <= until; c++) {
            while (e.time < AT[c] - 1e-9) e.step(Math.min(AT[c] - e.time, e.longest(.45)));
            pm[c] = e.over(main) / 1000;
            ps[c] = e.over(side) / 1000;
            gone[c] = kg - e.sum(5, (x, y, z) -> x < 32);
        }
        line("euler " + dx, "cave kPa", pm);
        line("", "side kPa", ps);
        line("", "gone kg", gone);
        System.out.printf("  cells %d steps %d, %.0f s on all threads%n", e.solid.length, e.steps, (System.nanoTime() - t) / 1e9);
    }
}
