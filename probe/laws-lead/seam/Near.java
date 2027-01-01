import java.util.*;
import java.util.stream.*;

/**
 * A wall near a charge: who brings how much push, the front or the gas. Push (Pa s) on the middle of a wall r m from the charge by the full equations, with what those lose of a front on their grid given back
 * (the same charge before one wall in the open, by the curve less by the grid), against ways to join the two. Args: cell of the equations, m; then cases by number, or none for all.
 */
public final class Near {
    static final double[] UNTIL = {.005, .01, .02, .05, .1};
    record Room(String name, int w, int h, int d, double r, double kg, boolean door) {}
    static final Room[] ALL = {
        new Room("the third judge's: 12 x 6 x 12", 12, 6, 12, 3, 1, false), new Room("12 x 6 x 12", 12, 6, 12, 1.5, 1, false), new Room("12 x 6 x 12", 12, 6, 12, 6, 1, false), new Room("12 x 6 x 12", 12, 6, 12, 3, 5, false), new Room("12 x 6 x 12", 12, 6, 12, 3, 19, false),
        new Room("small room 6 x 4 x 6", 6, 4, 6, 3, 1, false), new Room("small room, door", 6, 4, 6, 3, 1, true), new Room("small room, door", 6, 4, 6, 2, 5, true), new Room("long room 20 x 5 x 8", 20, 5, 8, 4, 1, false), new Room("long room, far wall 16 m", 20, 5, 8, 16, 1, false), new Room("hall 20 x 8 x 16, door", 20, 8, 16, 3, 5, true), new Room("hall 20 x 8 x 16, door", 20, 8, 16, 4, 19, true), new Room("a free wall in the open", -1, 0, 0, 2, 1, false), new Room("a free wall in the open", -1, 0, 0, 3, 5, false)};

    static double[] equations(World w, double dx, int[] box, double[] c, Room o, double until) {
        Euler e = new Euler(w, dx, box[0], box[1], box[2], box[3], box[4], box[5]);
        e.give(c[0], c[1], c[2], .6, o.kg * Parts.DETONATION, o.kg, o.kg);
        double push = 0;
        double[] row = new double[UNTIL.length];
        for (int k = 0; k < UNTIL.length; k++) {
            while (e.time < Math.min(until, UNTIL[k]) - 1e-9) {
                double dt = Math.min(UNTIL[k] - e.time, e.longest(.45)), p = 0;
                int n = 0;
                for (double y = c[1] - 1 + dx / 2; y < c[1] + 1; y += dx) for (double z = c[2] - 1 + dx / 2; z < c[2] + 1; z += dx) { p += e.p(e.at((int) Math.round(-box[0] / dx), (int) Math.floor((y - box[1]) / dx), (int) Math.floor((z - box[2]) / dx))) - Flow.P0; n++; }
                push += p / n * dt;
                e.step(dt);
            }
            row[k] = push;
        }
        return row;
    }

    /** The front at the wall: peak with its throwing back, push of its pressing part, when it comes. */
    static double[] front(double r, double kg) {
        double pk = Parts.peak(r, kg), up = 2 * pk * (7 * Flow.P0 + 4 * pk) / (7 * Flow.P0 + pk), i = Parts.impulse(r, kg) * up / pk, comes = 0;
        for (double x = .05; x < r; x += .1) comes += .1 / (343 * Math.sqrt(1 + 6 * Parts.peak(x, kg) / (7 * Flow.P0)));
        return new double[]{up, i, comes};
    }

    /** Pressing and sucking: p = P (1 - s/T) exp(-s/T); its pressing part has P T / e, and with the suction it gives no push in the end. */
    static double wave(double[] f, double t) {
        double s = t - f[2], l = Math.E * f[1] / f[0];
        return s < 0 ? 0 : Math.max(-.9 * Flow.P0, f[0] * (1 - s / l) * Math.exp(-s / l));
    }

    static double[][] laws(World w, Room o, double[] c, int cube) {
        double[] f = front(o.r, o.kg);
        Mesh.middle = null;
        Mesh m = Mesh.of(w, -1, -1, -1, o.w + 1, o.h + 1, o.d + 1, Mesh.even(cube), o.door);
        Flow air = new Flow(m);
        air.give(c[0], c[1], c[2], .6, o.kg * Parts.DETONATION, o.kg, o.kg);
        // the same charge on the same grid with nothing round it but the ground: what of the front the grid carries by itself
        Mesh bare = Mesh.of((x, y, z) -> y < 0, -1, -1, -1, o.w + 1, o.h + 1, o.d + 1, Mesh.even(cube), true);
        Flow free = new Flow(bare);
        free.give(c[0], c[1], c[2], .6, o.kg * Parts.DETONATION, o.kg, o.kg);
        int there = bare.at(0, (int) Math.floor(c[1]), (int) Math.floor(c[2]));
        double owed2 = 0;
        int node = m.at(0, (int) Math.floor(c[1]), (int) Math.floor(c[2]));
        double[][] rows = new double[5][UNTIL.length];
        double[] sum = new double[5];
        double dt = 5e-5, t = 0, owed = 0, debt = 0;
        int k = 0;
        while (k < UNTIL.length) {
            air.tick(dt, 1, 10);
            free.tick(dt, 1, 10);
            // the front's while it lasts; what the open gas still presses when the front has gone by is not the front's any more
            double w0 = (free.p[there] - Flow.P0) * Math.min(1, Math.exp(1 - (t - f[2]) / (Math.E * f[1] / f[0])));
            double g = air.p[node] - Flow.P0, s = t < f[2] ? 0 : f[0] * Math.exp(-(t - f[2]) * f[0] / f[1]), n = wave(f, t);
            double top = Math.max(s, g), l = Math.E * f[1] / f[0], x = (t - f[2]) / l, adv = g;
            // the front is an advance: while it presses the wall has the greater; what that was over the gas is taken back by the suction that follows, in the same shape
            if (x >= 0 && x < 1) { adv = Math.max(n, g); owed += (adv - g) * dt; } else if (x >= 1) { owed += debt; double back = owed0(owed, x, l); debt = 0; adv = g - back; if (adv < -.9 * Flow.P0) { debt = (-.9 * Flow.P0 - adv) * dt; adv = -.9 * Flow.P0; } }
            sum[0] += g * dt;
            sum[1] += top * dt;
            sum[2] += (g + n) * dt;
            sum[3] += adv * dt;
w0 = w0 * g <= 0 ? 0 : Math.signum(g) * Math.min(Math.abs(w0), Math.abs(g));
            double more = g - w0, got = more, l2 = Math.E * f[1] / f[0], x2 = (t - f[2]) / l2;
            if (x2 >= 0 && x2 < 1) { got = Math.max(n, more); owed2 += (got - more) * dt; } else if (x2 >= 1) got = Math.max(-.9 * Flow.P0, more - owed0(owed2, x2, l2));
            sum[4] += got * dt;
            t += dt;
            if (t >= UNTIL[k] - 1e-9) { for (int j = 0; j < 5; j++) rows[j][k] = sum[j]; k++; }
        }
        return rows;
    }

    /** The sucking part of {@link #wave}, of push 1. */
    static double owed0(double owed, double x, double l) { return owed * Math.E * (x - 1) * Math.exp(-x) / l; }

    static String row(String n, double[] v) { return String.format(Locale.ROOT, "   %-46s%s%n", n, Arrays.stream(v).mapToObj(x -> String.format(Locale.ROOT, "%8.0f", x)).collect(Collectors.joining())); }

    public static void main(String[] a) {
        double dx = Double.parseDouble(a[0]);
        int[] which = a.length > 1 ? Arrays.stream(a, 1, a.length).mapToInt(Integer::parseInt).toArray() : IntStream.range(0, ALL.length).toArray();
        System.out.println("push on 2 x 2 m of the wall until .005 .01 .02 .05 .1 s, Pa s; equations at " + dx + " m");
        for (int q : which) {
            Room o = ALL[q];
            boolean wall = o.w < 0;
            if (wall) o = new Room(o.name, 12, 8, 16, o.r, o.kg, true);
            double[] c = {o.r, wall ? 1.5 : o.h / 2., o.d / 2.};
            Room room0 = o;
            World w = wall ? (x, y, z) -> x < 0 && y < 5 && z > 2 && z < 13 || y < 0 : (x, y, z) -> !(World.in(x, 0, room0.w - 1) && World.in(y, 0, room0.h - 1) && World.in(z, 0, room0.d - 1)) && !(room0.door && x >= room0.w && World.in(y, 0, 1) && World.in(z, room0.d / 2 - 1, room0.d / 2)) && !(room0.door && x > room0.w + 1);
            double[] room = equations(w, dx, new int[]{-1, -1, -1, o.door ? o.w + 8 : o.w + 1, o.h + 1, o.d + 1}, c, o, 1);
            // one wall in the open, as long as nothing from the box's rim can come back
            int far = (int) Math.ceil(o.r) + 6;
            double[] open = equations((x, y, z) -> x < 0, dx, new int[]{-1, (int) c[1] - far, (int) c[2] - far, 2 * far, (int) c[1] + far, (int) c[2] + far}, c, o, .02);
            double[] f = front(o.r, o.kg), curve = new double[UNTIL.length], ref = new double[UNTIL.length];
            double s = 0, t = 0;
            for (int k = 0; k < UNTIL.length; k++) { for (; t < Math.min(.02, UNTIL[k]); t += 1e-5) s += wave(f, t) * 1e-5; curve[k] = s; ref[k] = room[k] + curve[k] - open[k]; }
            System.out.printf(Locale.ROOT, "%d %s, wall %.1f m off, %.0f kg%s: front %.0f kPa, %.0f Pa s, after %.1f ms%n", q, o.name, o.r, o.kg, o.door ? ", door" : "", f[0] / 1e3, f[1], f[2] * 1e3);
            System.out.print(row("equations in the room", room) + row("one wall in the open: equations", open) + row("one wall in the open: the curve with suction", curve) + row("REFERENCE: room, its front by the curve", ref));
            for (int cube : new int[]{1, 8}) {
                double[][] l = laws(w, o, c, cube);
                String g = cube == 1 ? " (air in blocks)" : " (air in cubes)";
                System.out.print(row("gas alone" + g, l[0]) + row("greater of the two" + g, l[1]) + row("gas + front with its suction" + g, l[2]) + row("an advance, given back" + g, l[3]) + row("an advance on what the walls add" + g, l[4]));
            }
        }
    }
}
