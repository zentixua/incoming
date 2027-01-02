package ua.zentix.destruction.law;

import java.util.*;

/** F7: a piece of the world flies into a hull. It meets whoever owns the place it comes to, with its speed against that; a block is asked as rubble asks a floor ({@link Stand}), in the axes of its own land. Once the piece flies, once the hull. */
final class Flies {
    record End(Set<Long> broken, double[] sum, double[] hull, int hits) {}

    static End run(double kg, double[] piece, double[] hull, double tilt, double[] from) {
        Stance p = new Stance(new double[]{4.5, 2.5, 2.5}, new double[]{0, 0, 0}).turn(tilt, .3, .5, 1).moves(hull[0], hull[1], hull[2]);
        Land a = new Land("hull", Gas2.hull(), Gas2.HULL, p, true);
        double m = 0;
        for (int c = 0; c < a.holds.length; c++) if (a.wall(c)) m += a.cells.at(a.x(c), a.y(c), a.z(c)).mass();
        double[] v = piece.clone(), x = from.clone(), o = new double[3], was = new double[3];
        double thrown = kg;
        double[] gone = new double[3];
        Set<Long> broken = new TreeSet<>();
        int hits = 0;
        a.pose.own(x[0], x[1], x[2], was);
        for (int i = 0; i < 200000; i++) {
            double rel = 0;
            for (int k = 0; k < 3; k++) rel += (v[k] - a.pose.speed[k]) * (v[k] - a.pose.speed[k]);
            rel = Math.sqrt(rel);
            if (rel < .5) break;
            double dt = .01 / rel;
            for (int k = 0; k < 3; k++) x[k] += v[k] * dt;
            a.pose = a.pose.later(dt);
            a.pose.own(x[0], x[1], x[2], o);
            int c = a.cell((int) Math.floor(o[0]), (int) Math.floor(o[1]), (int) Math.floor(o[2]));
            if (c >= 0 && a.wall(c)) {
                hits++;
                // the face it came in by
                int d = -1;
                for (int k = 0; k < 3; k++) if (Math.floor(o[k]) != Math.floor(was[k])) d = 2 * k + (o[k] > was[k] ? 0 : 1);
                if (d < 0) d = 0;
                double[] u = a.pose.in(v[0] - a.pose.speed[0], v[1] - a.pose.speed[1], v[2] - a.pose.speed[2]);
                double own = a.cells.at(a.x(c), a.y(c), a.z(c)).mass(), push = Math.rint(1e6 * thrown * Math.abs(u[d / 2]) * Math.sqrt(own / (own + thrown))) / 1e6;
                if (Boolean.getBoolean("say")) System.out.println(d + " " + push + " " + Long.toBinaryString(Break.press(a::now, a.x(c), a.y(c), a.z(c), 1e9, push, d)) + " " + a.x(c) + " " + a.y(c) + " " + a.z(c) + " " + Arrays.toString(u));
                boolean gives = Break.breaks(Break.press(a::now, a.x(c), a.y(c), a.z(c), 1e9, push, d));
                // what it breaks goes on with it, or it stays in the hull and the hull with it
                double with = gives ? own : m, all = thrown + with;
                for (int k = 0; k < 3; k++) { v[k] = (thrown * v[k] + with * a.pose.speed[k]) / all; if (!gives) a.pose.speed[k] = v[k]; }
                if (!gives) { thrown = all; m = 0; break; }
                a.gone[c] = true; broken.add(Town.key(a.x(c), a.y(c), a.z(c)));
                thrown = all; m -= own;
            }
            System.arraycopy(o, 0, was, 0, 3);
        }
        double[] sum = new double[3];
        for (int k = 0; k < 3; k++) sum[k] = thrown * v[k] + m * a.pose.speed[k];
        return new End(broken, sum, a.pose.speed.clone(), hits);
    }
    public static void main(String[] args) {
        int off = 0, many = 0, hit = 0, broke = 0, blocks = 0;
        double worst = 0;
        Random r = new Random(1);
        for (int i = 0; i < 400; i++) {
            double kg = 50 * Math.pow(100, r.nextDouble()), fast = 5 + 75 * r.nextDouble(), tilt = 360 * r.nextDouble();
            double[] way = {r.nextGaussian(), r.nextGaussian(), r.nextGaussian()}, aim = {4 * r.nextDouble() - 2, r.nextDouble() - .5, r.nextDouble() - .5};
            double l = Math.sqrt(way[0] * way[0] + way[1] * way[1] + way[2] * way[2]);
            double[] v = new double[3], from = new double[3], back = new double[3], go = {7, -3, 11};
            for (int k = 0; k < 3; k++) { v[k] = fast * way[k] / l; from[k] = aim[k] - 9 * way[k] / l; back[k] = -v[k]; }
            End a = run(kg, v, new double[3], tilt, from), b = run(kg, new double[3], back, tilt, from), c = run(kg, new double[]{v[0] + go[0], v[1] + go[1], v[2] + go[2]}, go, tilt, from);
            many++;
            if (a.hits > 0) hit++;
            if (!a.broken.isEmpty()) { broke++; blocks += a.broken.size(); }
            if (!a.broken.equals(b.broken) || !a.broken.equals(c.broken)) off++;
            double all = 0; Town t = Gas2.hull(); for (int x = 0; x < 9; x++) for (int y = 0; y < 5; y++) for (int z = 0; z < 5; z++) all += t.at(x, y, z).mass();
            for (int k = 0; k < 3; k++) { worst = Math.max(worst, Math.abs(a.sum[k] - kg * v[k]) / (kg * fast)); worst = Math.max(worst, Math.abs(b.sum[k] - all * back[k]) / (all * fast)); }
        }
        System.out.printf(Locale.ROOT, "%d pieces of 50 to 5000 kg at 5 to 80 m/s, hull turned anyhow: %d hit, %d of them break %d blocks; the hull flying at the piece, or both going on together, loses other blocks in %d; kg m/s missing at most %.1e%n", many, hit, broke, blocks, off, worst);
        for (double kg : new double[]{100, 600, 3000}) { StringBuilder s = new StringBuilder(); for (double v : new double[]{5, 10, 20, 40, 80}) { End e = run(kg, new double[]{0, 0, v}, new double[3], 0, new double[]{.3, .2, -9}); s.append(String.format(Locale.ROOT, " %d (hull then %.2f m/s)", e.broken.size(), e.hull[0])); } System.out.printf("%.0f kg at 5, 10, 20, 40, 80 m/s breaks%s%n", kg, s); }
    }
}
