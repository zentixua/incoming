package ua.zentix.destruction.law;

import java.util.HashMap;
import java.util.Map;

/**
 * A stand-in for the blast, for the gallery alone: contact, then straight rays of an open wave that go on with the share each block lets
 * through. No gases in rooms and no wave round corners, so what it breaks is the least a real blast would.
 */
final class Strike {
    private Strike() {}

    static double pressure(double r, double kg) {
        double z = r / Math.cbrt(kg), a = z / 4.5, b = z / .048, c = z / .32, d = z / 1.35;
        return 101325 * 808 * (1 + a * a) / Math.sqrt((1 + b * b) * (1 + c * c) * (1 + d * d));
    }

    static double impulse(double r, double kg) {
        double w = Math.cbrt(kg), z = Math.max(.05, r / w), a = z / .23, b = z / 1.55;
        return 100 * w * .067 * Math.sqrt(1 + a * a * a * a) / (z * z * Math.cbrt(1 + b * b * b));
    }

    static Removals at(Cells cells, double x, double y, double z, double ax, double ay, double az, double kg) {
        Removals r = Opening.contact(cells, x, y, z, ax, ay, az, 0, kg, 1, new Removals());
        Map<Long, Boolean> asked = new HashMap<>();
        for (int i = 0; i < r.size; i++) asked.put(Town.key(r.x[i], r.y[i], r.z[i]), true);
        double ox = x - ax * .2, oy = y - ay * .2, oz = z - az * .2, reach = 9 * Math.cbrt(kg);
        int n = 4000;
        for (int k = 0; k < n; k++) {
            double dy = 1 - 2 * (k + .5) / n, s = Math.sqrt(1 - dy * dy), f = k * Math.PI * (3 - Math.sqrt(5)), dx = Math.cos(f) * s, dz = Math.sin(f) * s, p = 1, im = 1;
            int lx = 1 << 30, ly = 0, lz = 0;
            for (double t = 0; t < reach && im > .01; t += .1) {
                int bx = (int) Math.floor(ox + dx * t), by = (int) Math.floor(oy + dy * t), bz = (int) Math.floor(oz + dz * t);
                if (bx == lx && by == ly && bz == lz) continue;
                lx = bx;
                ly = by;
                lz = bz;
                Boolean gone = asked.get(Town.key(bx, by, bz));
                if (cells.at(bx, by, bz).form() == Stuff.Form.VOID || gone != null && gone && t < 4) continue;
                long a = Break.ask(cells, bx, by, bz, pressure(t, kg) * p, impulse(t, kg) * im, dx, dy, dz);
                if (Break.breaks(a) && (gone == null || !gone)) {
                    double v = Break.speed(a);
                    r.add(bx, by, bz, Break.wayX(a) * v, Break.wayY(a) * v, Break.wayZ(a) * v, false, false);
                    asked.put(Town.key(bx, by, bz), true);
                }
                p *= Break.peakShare(a);
                im *= Break.impulseShare(a);
            }
        }
        return r;
    }
}
