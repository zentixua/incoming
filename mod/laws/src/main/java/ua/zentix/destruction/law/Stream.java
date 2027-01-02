package ua.zentix.destruction.law;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;

/**
 * What the gas of bursts in a shut place, a cave, a house, a hull, does where somebody stands: how it presses, how fast it blows, how hot it is. The air is {@link Air}, as beside a building; what goes of the walls, and when, is told by whoever
 * has worked the walls, so it says nothing of them itself. Pure; any thread.
 */
public final class Stream {
    /** In an open block of the land, kg of TNT, s after the first. */
    public record Charge(int x, int y, int z, double kg, double at) {}

    /** A block that lets the air through from that moment on, s. */
    public record Opens(int x, int y, int z, double at) {}

    /** Somebody: the block of air he is in, and how the wind takes him, half his drag area over his mass, m²/kg. */
    public record Who(int x, int y, int z, double drag) {}

    /**
     * What came to one of them.
     *
     * @param seconds  moments, s after the first charge, and {@code over}: the pressure over the open air's at each, Pa
     * @param v        m/s, the most speed the wind gives him
     * @param heat     J a square metre of his skin
     */
    public record Felt(double[] seconds, double[] over, double[] v, double heat) {}

    /** Past so many cubic metres a kilogram the gas, all its burning in, lifts the pressure by less than a kilopascal: there it is let out as into the open. */
    private static final double WIDE = .4 * (Blown.HEAT + Blown.AFTER) / 1000;
    /** Blocks of a box at most: 12 ns a block and step were measured, some 1500 steps, so five seconds of one worker. */
    private static final int MOST = 300_000;
    /** s: nobody is thrown by what comes later; and how long nothing new has to have come to anybody for it to be over. */
    private static final double END = .6, QUIET = .1;
    /** J/m² that a skin does not tell. */
    private static final double WARMS = 3000;
    /** K of skin; W/(m² K) in still air and by the wind's speed (Hilpert, a man across the wind; est.); how black hot sooty gas is (est.). */
    private static final double SKIN = 306, STILL = 10, BLOWN = 6.2, BLACK = .8, STEFAN = 5.67e-8;

    /** Of all ways up and aside from a charge fewer than these lead out of doors where its gas is shut in (est.): a hall with a tunnel through it, a barn with its gate open; not a yard, a street or the land under a bridge. */
    private static final double SHUT = .35;
    private static final int WAYS = 96;
    /** Blocks over a place in which a roof is looked for, and how far before a door or a mouth the stream is followed: there it has the open round it. */
    private static final int HIGH = 32, BEFORE = 6;

    /** Of the last one: for measurements. */
    static volatile int worked, cells;

    private Stream() {}

    /** Null: none of the charges is shut in, or nobody is in the same air; the front alone comes to them. */
    public static Felt[] of(Gas.Land land, List<Charge> charges, List<Opens> opens, List<Who> who) {
        // the air that will be one when all has gone that goes
        java.util.HashSet<Long> gone = new java.util.HashSet<>();
        for (Opens o : opens) gone.add(key(o.x, o.y, o.z));
        int[] box = box(gone.isEmpty() ? land : (x, y, z) -> land.solid(x, y, z) && !gone.contains(key(x, y, z)), charges, who);
        if (box == null) return null;
        int[] b = {box[0] - 2, box[1] - 1, box[2] - 2, box[3] + 2, box[4] + 2, box[5] + 2};
        if (charges.stream().noneMatch(c -> out(land, c, b) < SHUT)) return null;
        Air air = new Air(land, b[0], b[1], b[2], b[3], b[4], b[5]);
        Charge first = charges.getFirst();
        air.from(first.x + .5, first.y + .5, first.z + .5);
        air.carries = true;
        List<Opens> doors = opens.stream().sorted(java.util.Comparator.comparingDouble(Opens::at)).toList();
        List<Charge> todo = charges.stream().sorted(java.util.Comparator.comparingDouble(Charge::at)).toList();
        int n = who.size(), steps = 0, door = 0, went = 0;
        int[] at = new int[n];
        double[] seconds = new double[1024], heat = new double[n], press = new double[n], quick = new double[n], hot = new double[n], top = new double[n];
        double[][] over = new double[n][1024], v = new double[n][3], thrown = new double[n][3];
        for (int i = 0; i < n; i++) at[i] = air.at(who.get(i).x, who.get(i).y, who.get(i).z);
        double now = 0, last = 0, since = 0, kg = 0, way = 0;
        // till the sound of it is there
        for (Who w : who) for (Charge c : charges) if (air.at(w.x, w.y, w.z) >= 0) way = Math.max(way, Math.sqrt((w.x - c.x) * (w.x - c.x) + (w.y - c.y) * (w.y - c.y) + (w.z - c.z) * (w.z - c.z)) / Air.SOUND);
        while (now < since + END && (went < todo.size() || now < last + QUIET || now < since + way + QUIET || door < doors.size() || now < since + Blown.BURNS)) {
            for (; went < todo.size() && todo.get(went).at <= now; went++) {
                Charge c = todo.get(went);
                air.give(air.at(c.x, c.y, c.z), c.kg * Blown.HEAT, c.kg);
                kg = since == now ? kg + c.kg : c.kg;
                since = last = now;
            }
            for (; door < doors.size() && doors.get(door).at <= now; door++) {
                Opens o = doors.get(door);
                if (air.at(o.x, o.y, o.z) < 0) continue;
                air.opens(o.x, o.y, o.z);
                last = now;
            }
            double h = Blown.step(now - since, 1);
            if (now - since < Blown.BURNS) air.burn(kg * Blown.AFTER * Math.min(h, Blown.BURNS - now + since) / Blown.BURNS);
            air.tau = Blown.SWING * h;
            air.on(h);
            now += h;
            if (steps == seconds.length) {
                seconds = Arrays.copyOf(seconds, 2 * steps);
                for (int i = 0; i < n; i++) over[i] = Arrays.copyOf(over[i], 2 * steps);
            }
            seconds[steps] = now;
            for (int i = 0; i < n; i++) {
                int c = at[i];
                if (c < 0 || air.there[c] == 0) continue;
                double p = air.over(c), rho = air.mass[c], wind = 0, pulls = 0;
                over[i][steps] = p;
                double[] u = new double[3];
                for (int k = 0; k < 3; k++) {
                    u[k] = .5 * (air.u[k][c] + air.u[k][c - air.by[k]]);
                    wind += u[k] * u[k];
                    pulls += (u[k] - v[i][k]) * (u[k] - v[i][k]);
                }
                // closed form of a step: it cannot pass the wind
                double f = who.get(i).drag * rho * Math.sqrt(pulls) * h, speed = 0;
                for (int k = 0; k < 3; k++) {
                    v[i][k] += f / (1 + f) * (u[k] - v[i][k]);
                    speed += v[i][k] * v[i][k];
                }
                double kelvin = (Air.P0 + p) / (287 * rho);
                heat[i] += Math.max(0, (STILL + BLOWN * Math.pow(wind, .4)) * (kelvin - SKIN) + BLACK * STEFAN * (kelvin * kelvin * kelvin * kelvin - SKIN * SKIN * SKIN * SKIN)) * h;
                // the quickest he was is how he is thrown: what sucks the air back in finds him gone
                speed = Math.sqrt(speed);
                if (speed > top[i]) {
                    top[i] = speed;
                    System.arraycopy(v[i], 0, thrown[i], 0, 3);
                }
                // something he would tell has come since
                if (p <= 1.01 * press[i] + 100 && speed <= quick[i] + .2 && heat[i] <= hot[i] + WARMS) continue;
                press[i] = Math.max(press[i], p);
                quick[i] = Math.max(quick[i], speed);
                hot[i] = heat[i];
                last = now;
            }
            steps++;
        }
        Felt[] out = new Felt[n];
        for (int i = 0; i < n; i++) out[i] = new Felt(Arrays.copyOf(seconds, steps), Arrays.copyOf(over[i], steps), thrown[i], heat[i]);
        worked = steps;
        cells = air.all;
        return out;
    }

    /** Share of the ways from a charge, evenly over the half of the sky over it, that meet nothing in the box. */
    private static double out(Gas.Land land, Charge c, int[] b) {
        int free = 0;
        for (int i = 0; i < WAYS; i++) {
            double up = (i + .5) / WAYS, flat = Math.sqrt(1 - up * up), turn = i * 2.399963229728653, dx = flat * StrictMath.cos(turn), dz = flat * StrictMath.sin(turn);
            double x = c.x + .5, y = c.y + .5, z = c.z + .5;
            for (; ; x += .5 * dx, y += .5 * up, z += .5 * dz) {
                int p = (int) Math.floor(x), q = (int) Math.floor(y), r = (int) Math.floor(z);
                if (p < b[0] || q < b[1] || r < b[2] || p > b[3] || q > b[4] || r > b[5]) {
                    free++;
                    break;
                }
                if (land.solid(p, q, r)) break;
            }
        }
        return free / (double) WAYS;
    }

    /** Round the air that hangs together with the charges, as far as their gas can press it. */
    private static int[] box(Gas.Land land, List<Charge> charges, List<Who> who) {
        double kg = 0;
        for (Charge c : charges) kg += c.kg;
        int air = (int) Math.min(MOST, Math.max(64, WIDE * kg));
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        ArrayDeque<int[]> way = new ArrayDeque<>();
        java.util.HashSet<Long> seen = new java.util.HashSet<>();
        for (Charge c : charges) if (!land.solid(c.x, c.y, c.z) && seen.add(key(c.x, c.y, c.z))) way.add(new int[]{c.x, c.y, c.z, 0});
        for (int n = 0; n < air && !way.isEmpty(); n++) {
            int[] p = way.poll();
            long size = 1;
            int[] to = b.clone();
            for (int k = 0; k < 3; k++) {
                to[k] = Math.min(b[k], p[k]);
                to[k + 3] = Math.max(b[k + 3], p[k]);
                size *= to[k + 3] - to[k] + 5;
            }
            if (size > MOST) break;
            b = to;
            if (p[3] >= BEFORE) continue;
            for (int k = 0; k < 6; k++) {
                int x = p[0] + (k == 0 ? 1 : k == 1 ? -1 : 0), y = p[1] + (k == 2 ? 1 : k == 3 ? -1 : 0), z = p[2] + (k == 4 ? 1 : k == 5 ? -1 : 0);
                if (!land.solid(x, y, z) && seen.add(key(x, y, z))) way.add(new int[]{x, y, z, roof(land, x, y, z) ? 0 : p[3] + 1});
            }
        }
        if (b[0] > b[3]) return null;
        for (Who w : who) if (w.x >= b[0] && w.x <= b[3] && w.y >= b[1] && w.y <= b[4] && w.z >= b[2] && w.z <= b[5]) return b;
        return null;
    }

    private static boolean roof(Gas.Land land, int x, int y, int z) {
        for (int k = 1; k <= HIGH; k++) if (land.solid(x, y + k, z)) return true;
        return false;
    }

    private static long key(int x, int y, int z) {
        return (long) (x & 0x3FFFFFF) << 38 | (long) (z & 0x3FFFFFF) << 12 | y & 0xFFF;
    }
}
