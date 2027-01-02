package ua.zentix.destruction.law;

import front.OneFront;
import java.util.*;
import ua.zentix.base.api.Material;
import ua.zentix.base.api.Shock;
import ua.zentix.blast.law.Mod;

/** Trial T15 (docs/design/laws/trial-t15.md). Two columns: "mod", the laws of today's mod; "core", front and air of the foundation joined as its House joins them. */
final class T15 {
    static final Stuff FIRM = Stuff.of(Material.FIRM, 1);
    /** C-4 as TNT: by the heats of detonation of UFC 3-340-02, table 2-1, 2.22 / 1.97. */
    static final double PSI = 6.8948, C4 = Double.parseDouble(System.getProperty("c4", "1.127"));
    interface Solid { boolean at(int x, int y, int z); }

    /** Front and air of the foundation: the greater of the two at every moment, as probe/laws-one/house/House.press has it. */
    static final class Core {
        final Solid w; final double cx, cy, cz, kg; final OneFront front; final OneFront.Wave wave; final air.Room air; final double burns;
        final List<double[]> at = new ArrayList<>();
        final List<double[]> sum = new ArrayList<>();
        Core(Solid w, double cx, double cy, double cz, double kg, int... box) {
            this.w = w; this.cx = cx; this.cy = cy; this.cz = cz; this.kg = kg;
            int ox = (int) Math.floor(cx), oy = (int) Math.floor(cy), oz = (int) Math.floor(cz);
            wave = OneFront.Wave.tnt(kg);
            front = new OneFront(new OneFront.Land() {
                public Stuff at(int x, int y, int z) { return w.at(x, y, z) ? FIRM : Stuff.AIR; }
                public int top(int x, int z) { return box[4]; }
                public int low() { return box[1]; }
                public int high() { return box[4]; }
            }, ox, oy, oz, wave, 60);
            front.field((x, y, z, r) -> { throw new IllegalStateException("nothing may break here"); });
            air = new air.Room(w::at, new int[]{ox, oy, oz}, box);
            air.give(cx, cy, cz, .6, kg * 4.6e6, kg);
            int wide = 1;
            int[][] d = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
            for (int k = 0; k < 6; k += 2) { int l = 1; for (int q = k; q < k + 2; q++) for (int m = 1; m < 24 && !w.at(ox + m * d[q][0], oy + m * d[q][1], oz + m * d[q][2]); m++) l++; wide = Math.max(wide, l); }
            burns = 4.5 * Integer.getInteger("wide", wide) / 450;
        }
        void ask(double x, double y, double z) { at.add(new double[]{x, y, z}); }
        /** For each place: peak kPa, push kPa ms until the pressure is gone, arrival ms (a tenth of the peak), peak of the front alone, peak of the air alone, push of the front alone. Then the mean of the covered air: peak and push. */
        double[] mean = new double[2];
        List<double[]> run(double most, List<int[]> inside) {
            int n = at.size();
            double[][] hist = new double[n][];
            double[] fp = new double[n], fl = new double[n], fc = new double[n], fi = new double[n];
            for (int i = 0; i < n; i++) {
                double[] a = at.get(i);
                double r = Math.max(.5, Math.sqrt(Math.pow(a[0] - cx, 2) + Math.pow(a[1] - cy, 2) + Math.pow(a[2] - cz, 2)));
                int x = (int) Math.floor(a[0]), y = (int) Math.floor(a[1]), z = (int) Math.floor(a[2]);
                fp[i] = wave.peak(r) * front.share(x, y, z, false);
                fi[i] = wave.impulse(r) * front.share(x, y, z, true);
                fl[i] = fp[i] > 0 ? fi[i] / fp[i] : 1;
                fc[i] = front.seconds(x, y, z);
                if (fc[i] < 0) { fc[i] = 0; for (double q = .005; q < r; q += .01) fc[i] += .01 / Shock.front(wave.peak(q)); }
            }
            List<double[]> out = new ArrayList<>();
            List<double[]> rows = new ArrayList<>();
            List<Double> times = new ArrayList<>();
            double t = 0, h, meanPush = 0, meanTop = 0;
            while (t < most) {
                h = t < .03 ? 5e-5 : t < .3 ? 2.5e-4 : 1e-3;
                double[] row = new double[n];
                for (int i = 0; i < n; i++) { double[] a = at.get(i); row[i] = air.over(air.at((int) Math.floor(a[0]), (int) Math.floor(a[1]), (int) Math.floor(a[2]))); }
                rows.add(row); times.add(t);
                if (inside != null) { double s = 0; for (int[] c : inside) s += air.over(air.at(c[0], c[1], c[2])); s /= inside.size(); meanTop = Math.max(meanTop, s); meanPush += Math.max(0, s) * h; }
                if (t < burns) air.burn(kg * 10.4e6 * Math.min(h, burns - t) / burns);
                air.on(h); t += h;
            }
            mean = new double[]{meanTop / 1e3, meanPush};
            for (int i = 0; i < n; i++) {
                double top = 0, gas = 0;
                double[] p = new double[rows.size()];
                for (int k = 0; k < p.length; k++) { double g = rows.get(k)[i], s = times.get(k); gas = Math.max(gas, g); p[k] = s < fc[i] ? g : Math.max(g, fp[i] * Math.exp(-(s - fc[i]) / fl[i])); top = Math.max(top, p[k]); }
                top = Math.max(top, fp[i]);
                // the front is the gas's first instant and no push beside it (foundation, section 6): what has been pressed is the greater of the two. -Djoin=old: the greater at each moment, as the first T15 had it
                double push = 0, when = -1;
                boolean over = false, old = "old".equals(System.getProperty("join"));
                double first = 0;
                for (int k = 0; k < p.length; k++) {
                    if (when < 0 && p[k] > .1 * top) when = times.get(k);
                    double one = old ? p[k] : rows.get(k)[i], most1 = old ? top : gas;
                    first = Math.max(first, one);
                    if (first > .1 * most1 && one <= .01 * most1) over = true;
                    if (!over && one > 0) push += one * ((k + 1 < p.length ? times.get(k + 1) : most) - times.get(k));
                }
                if (!old) push = Math.max(push, fi[i]);
                out.add(new double[]{top / 1e3, push, when * 1e3, fp[i] / 1e3, gas / 1e3, fi[i]});
            }
            return out;
        }
    }

    static void row(String where, double pub, double mod, double core) {
        if (pub <= 0) return;
        System.out.printf("| %s | %.4g | %.4g | %s | %.4g | %s |%n", where, pub, mod, times(mod / pub, 0), core, times(core / pub, 1));
    }
    static final int[][] tally = new int[2][2];
    static final double[][] far = {{9e9, 0}, {9e9, 0}};
    static String times(double r, int who) {
        tally[who][0]++;
        if (r >= 1 / 1.5 && r <= 1.5) tally[who][1]++;
        far[who][0] = Math.min(far[who][0], r); far[who][1] = Math.max(far[who][1], r);
        return String.format(r < .01 ? "%.4f" : "%.2f", r) + (r >= 1 / 1.5 && r <= 1.5 ? "" : " ✗");
    }
    static void head(String s) { System.out.printf("%n### %s%n| Point | Published | Mod | Mod / published | Core | Core / published |%n|---|---:|---:|---:|---:|---:|%n", s); for (int i = 0; i < 2; i++) { tally[i] = new int[2]; far[i] = new double[]{9e9, 0}; } }
    static void foot() { System.out.printf("%nWithin 1.5: mod %d of %d (%.2f to %.2f times), core %d of %d (%.2f to %.2f times).%n", tally[0][1], tally[0][0], far[0][0], far[0][1], tally[1][1], tally[1][0], far[1][0], far[1][1]); }

    /** Read off the curve of UFC 3-340-02, fig. 2-152 at 0.00139, 0.00296, 0.00506 and 0.00666 lb/ft3: 18.9, 34.2, 52.7 and 66.4 psi, in kPa. */
    static final double[] FIG_2_152 = {130.3, 235.8, 363.4, 457.8};
    static final double P = 1.6764, ARM = 2.5908, SIDE = .28575;
    /** WES: gauge pairs by metres along their own arm; the third number 0: before the corner, 1: in the arm that turns, 2: straight on. */
    static void wes(int n, boolean side, int shot, double off, double[][] g) {
        double s = n / SIDE, kg = .3402 * C4 * s * s * s;
        int h = n / 2, p = (int) Math.floor(P * s), armEnd = (int) Math.round(ARM * s), face = (int) Math.round(.9144 * s);
        double mid = .5, px = p + .5;
        Solid w = (x, y, z) -> {
            if (x == 0) { if (Math.abs(y) <= h && Math.abs(z) <= h) return false; return Math.abs(y) <= face && Math.abs(z) <= face; }
            boolean one = x > 0 && x <= (side ? p + armEnd : p + h) && Math.abs(y) <= h && Math.abs(z) <= h;
            boolean two = x >= p - h && x <= p + h && Math.abs(y) <= h && z <= 0 && z >= -armEnd;
            if (one || two) return false;
            boolean oneW = x > 0 && x <= (side ? p + armEnd : p + h + 1) && Math.abs(y) <= h + 1 && Math.abs(z) <= h + 1;
            boolean twoW = x >= p - h - 1 && x <= p + h + 1 && Math.abs(y) <= h + 1 && z <= 0 && z >= -armEnd;
            return oneW || twoW;
        };
        double cx = -off * s;
        Mod mod = new Mod((x, y, z) -> w.at(x, y, z) ? FIRM : Stuff.AIR, cx, mid, mid, kg);
        int m = Math.max(4 * n, 4);
        Core core = new Core(w, cx, mid, mid, kg, (int) Math.floor(cx) - m, -m, -armEnd - m, (side ? p + armEnd : p) + m, m + 1, m + 1);
        List<double[]> at = new ArrayList<>();
        for (double[] r : g) { double d = r[0] * s; at.add(r[1] == 0 ? new double[]{d, mid, mid} : r[1] == 1 ? new double[]{px, mid, mid - d} : new double[]{px + d - P * s, mid, mid}); }
        for (double[] a : at) core.ask(a[0], a[1], a[2]);
        List<double[]> c = core.run(.012 * s, null);
        System.out.printf("%n## WES shot %d, %s, tunnel %d block%s wide: %.1f kg TNT, charge %.2f blocks before the mouth%n", shot, side ? "side tunnel (two ways out)" : "corner of 90 degrees", n, n > 1 ? "s" : "", kg, off * s);
        for (int q = 0; q < 3; q++) {
            head(new String[]{"Peak, kPa", "Impulse of the first pulse, kPa ms, at the scale of the test", "Arrival, ms, at the scale of the test"}[q]);
            for (int i = 0; i < g.length; i++) for (int e = 0; e < 2; e++) {
                double[] a = at.get(i), v = mod.at(a[0], a[1], a[2], cx, mid, mid), k = c.get(i);
                double pub = g[i][(q == 0 ? 3 : q == 1 ? 5 : 7) + e];
                String name = String.format("%d, %s %.2f m", (int) g[i][2] + e, new String[]{"before the corner,", "round the corner,", "straight on,"}[(int) g[i][1]], g[i][0]);
                if (q == 0) row(name, 1e3 * pub, Math.max(v[0], v[2]), k[0]);
                else if (q == 1) row(name, 1e3 * pub, Math.max(v[1], v[3]) / s, k[1] / s);
                else row(name, pub, v[4] / s, k[2] / s);
            }
            foot();
        }
        System.out.println("\nParts, kPa and kPa ms (mod: wave peak, wave impulse, gas peak, gas impulse; core: front peak, front impulse, air peak):");
        for (int i = 0; i < g.length; i++) { double[] a = at.get(i), v = mod.at(a[0], a[1], a[2], cx, mid, mid), k = c.get(i); System.out.printf("  gauge %d: mod %.1f %.1f %.1f %.1f; core %.1f %.1f %.1f%n", (int) g[i][2], v[0], v[1] / s, v[2], v[3] / s, k[3], k[5] / s, k[4]); }
    }

    /** A room of a x b x c blocks, the charge in its middle, a door of so many blocks, off the charge's own line: the core measures its room along that line, and through a door it would see the open. @return peak kPa and push kPa ms of mod and core */
    static double[] room(int a, int b, int c, double kg, int door, double most) {
        Solid w = (x, y, z) -> {
            if (x >= 0 && x < a && y >= 0 && y < b && z >= 0 && z < c) return false;
            if (door > 0 && x == a && (door == 3 ? z == 1 && y < 3 : (z == 1 || z == 2) && y < door / 2) && y >= 0) return false;
            return x >= -1 && x <= a && y >= -1 && y <= b && z >= -1 && z <= c;
        };
        double cx = a / 2. + .01, cy = b / 2. + .01, cz = c / 2. + .01;
        Mod mod = new Mod((x, y, z) -> w.at(x, y, z) ? FIRM : Stuff.AIR, cx, cy, cz, kg);
        double[] g = mod.room.gasAt(0, 0, 0);
        Core core = new Core(w, cx, cy, cz, kg, -2, -2, -2, a + 5, b + 4, c + 4);
        List<int[]> in = new ArrayList<>();
        for (int x = 0; x < a; x++) for (int y = 0; y < b; y++) for (int z = 0; z < c; z++) in.add(new int[]{x, y, z});
        core.run(most, in);
        return new double[]{g[0] / 1e3, g[1], core.mean[0], core.mean[1]};
    }

    public static void main(String[] args) {
        Locale.setDefault(Locale.ROOT);
        // gauge pair: metres, arm, first gauge's number, peaks MPa, impulses MPa ms, arrivals ms (0: none published). WES SL-84-22, app. D
        double[][] s55 = {{.762, 0, 1, .32, .29, .19, .16, 1.53, 1.53}, {1.0668, 0, 3, .23, .24, .17, .16, 2.04, 2.00}, {.6096, 1, 5, .18, .17, .16, .19, 4.10, 3.95}, {.9144, 1, 7, .16, .14, .19, .17, 4.75, 4.64}, {1.6764, 1, 9, .12, .13, .18, .17, 6.44, 6.40}, {2.286, 1, 11, .09, .07, 0, 0, 7.70, 7.70}};
        double[][] s57 = {{.762, 0, 1, 1.40, 1.15, .55, .50, .63, .62}, {1.0668, 0, 3, .95, .95, .46, .48, .90, .87}, {.6096, 1, 5, .56, .82, .39, .47, 2.20, 2.25}, {.9144, 1, 7, .51, .42, .42, .42, 2.68, 2.75}, {1.6764, 1, 9, .32, .41, 0, 0, 3.88, 3.89}, {2.286, 1, 11, .28, .33, 0, 0, 4.82, 4.80}};
        double[][] s46 = {{.762, 0, 1, .85, .85, .28, .31, .72, .72}, {1.0668, 0, 3, .73, .51, .34, .27, 1.02, 1.00}, {2.286, 2, 5, .31, .44, .32, .35, 2.50, 2.50}, {2.5908, 2, 7, 0, .33, 0, .31, 0, 3.00}, {.6096, 1, 9, .29, .23, .17, .15, 2.55, 2.52}, {.9144, 1, 11, .24, .21, .16, .16, 3.18, 3.07}, {1.6764, 1, 13, .15, .15, .17, .17, 4.62, 4.62}};
        System.setOut(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, java.nio.charset.StandardCharsets.UTF_8));
        int n = args.length > 1 ? Integer.parseInt(args[1]) : 0;
        switch (args[0]) {
            case "55" -> wes(n, false, 55, .875, s55);
            case "57" -> wes(n, false, 57, .402, s57);
            case "46" -> wes(n, true, 46, .402, s46);
            case "closed" -> closed();
            case "open" -> open();
            case "cave" -> cave();
            default -> throw new IllegalArgumentException(args[0]);
        }
    }

    static void closed() {
        System.out.println("\n## Closed room, UFC 3-340-02 fig. 2-152");
        head("Peak pressure of the gases, kPa");
        Object[][] closed = {{"12 x 6 x 12, 19.2 kg (TNT)", 12, 6, 12, 19.2}, {"9 x 5 x 9, 19.2 kg (TNT)", 9, 5, 9, 19.2}, {"5 x 4 x 5, 8.1 kg (creeper)", 5, 4, 5, 8.1}, {"6 x 5 x 6, 19.2 kg (TNT)", 6, 5, 6, 19.2}};
        for (int i = 0; i < 4; i++) { Object[] r = closed[i]; double[] v = room((int) r[1], (int) r[2], (int) r[3], (double) r[4], 0, .3); row((String) r[0], FIG_2_152[i], v[0], v[2]); }
        foot();

    }

    static void open() {
        System.out.println("\n## Room with an opening, DDESB tests 66 to 68 (TNT)");
        double[][] t = {{66, .25, 161, 1.78, 17.7, 540, 9, 5, 9}, {67, .5, 161, 1.95, 30.4, 806, 9, 5, 9}, {68, .5, 360, 1.90, 15.1, 605, 10, 9, 10}};
        double[][] v = new double[3][];
        for (int i = 0; i < 3; i++) {
            double[] r = t[i];
            double real = r[2] * .0283168, vol = r[6] * r[7] * r[8], s = Math.cbrt(vol / real), area = r[3] * .092903 * s * s, kg = r[1] * .453592 * s * s * s;
            double[] three = room((int) r[6], (int) r[7], (int) r[8], kg, 3, 1.5), four = room((int) r[6], (int) r[7], (int) r[8], kg, 4, 1.5);
            // between a door of 3 and one of 4 blocks, by 1 / area
            double by = (1 / area - 1 / 4.) / (1 / 3. - 1 / 4.);
            v[i] = new double[4];
            for (int k = 0; k < 4; k++) v[i][k] = (four[k] + by * (three[k] - four[k])) / (k % 2 == 1 ? s : 1);
            System.out.printf("test %.0f: room %.0f blocks, %.1f kg, opening %.2f blocks, scale %.2f; with 3 and 4 blocks: %s %s%n", r[0], vol, kg, area, s, Arrays.toString(three), Arrays.toString(four));
        }
        head("Peak pressure of the gases, kPa");
        for (int i = 0; i < 3; i++) row("test " + (int) t[i][0], t[i][4] * PSI, v[i][0], v[i][2]);
        foot();
        head("Impulse of the gases, kPa ms, at the scale of the test");
        for (int i = 0; i < 3; i++) row("test " + (int) t[i][0], t[i][5] * PSI, v[i][1], v[i][3]);
        foot();
    }

    /**
     * S6, no published number: a hall of 9 x 5 x 9 with one TNT, a mouth of 3 x 3 through 6 blocks of rock and another through 6 blocks, a corner and 18 more.
     * When the pressure comes to each mouth, by the ways the air goes.
     */
    static void cave() {
        Solid w = (x, y, z) -> {
            if (x > 10 || z < -28) return false;
            if (x >= -4 && x <= 4 && y >= 0 && y <= 4 && z >= -4 && z <= 4) return false;
            if (y >= 0 && y <= 2 && z >= -1 && z <= 1 && x >= -12 && x <= 10) return false;
            return !(y >= 0 && y <= 2 && x >= -12 && x <= -10 && z <= 1);
        };
        double kg = 19.2, c = .5;
        Mod mod = new Mod((x, y, z) -> x < -14 || y < -1 || y > 6 || z > 8 || w.at(x, y, z) ? FIRM : Stuff.AIR, c, 2.5, c, kg);
        Core core = new Core((x, y, z) -> x < -14 || y < -1 || y > 6 || z > 8 || w.at(x, y, z), c, 2.5, c, kg, -14, -2, -33, 16, 8, 9);
        double[][] at = {{10.5, 1.5, .5}, {-10.5, 1.5, -27.5}};
        double[] way = {10, 11 + 28};
        for (double[] a : at) core.ask(a[0], a[1], a[2]);
        List<double[]> k = core.run(.25, null);
        System.out.printf("%n## S6: a cave with two mouths, one TNT (%.1f kg) in the hall%n| Mouth | Way of the air, blocks | Mod: wave, kPa | Mod: gases, kPa | Mod: wave comes, ms | Core: peak, kPa | Core: impulse, kPa ms | Core: comes, ms |%n|---|---:|---:|---:|---:|---:|---:|---:|%n", kg);
        double[][] v = new double[2][];
        for (int i = 0; i < 2; i++) { v[i] = mod.at(at[i][0], at[i][1], at[i][2], c, 2.5, c); System.out.printf("| %s | %.0f | %.2f | %.2f | %.1f | %.1f | %.0f | %.1f |%n", i == 0 ? "near" : "far", way[i], v[i][0], v[i][2], v[i][4], k.get(i)[0], k.get(i)[1], k.get(i)[2]); }
        double later = way[1] - way[0];
        System.out.printf("%nThe far mouth is %.0f blocks further: at most %.1f ms later, by sound. Mod %.1f ms, core %.1f ms (%.0f m/s on the way).%n", later, later / .343, v[1][4] - v[0][4], k.get(1)[2] - k.get(0)[2], later / (k.get(1)[2] - k.get(0)[2]) * 1e3);
    }
}
