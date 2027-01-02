package ua.zentix.destruction.law;

import java.util.HashSet;
import java.util.Set;

/** Where the blast of a charge in the ground or in water goes: out by the face it went in at, into a hollow it has broken through to, or nowhere. Server and engine ask it alike. */
public final class Under {
    private Under() {}

    /** Ways looked along for a hollow, and the step, m. */
    private static final int LOOKS = 400;
    private static final double STEP = .2;
    /** Blocks over a place within which something has to cover it, or it is the open. */
    public static final int HIGH = 64;
    /** Kilograms less than which nobody asks about. */
    public static final double LEAST = .1;

    /**
     * Share of a charge {@code deep} m under a face that comes out of it as a wave and fire: whole on the face, none from the depth on at which
     * nothing is thrown out either, 1 m for the cube root of its kilograms (est.).
     */
    public static double vents(double kg, double deep) {
        double left = Math.max(0, 1 - Math.max(0, deep) / Math.cbrt(kg));
        return left * left * left;
    }

    /** Deepest looked for a surface of water, m: from more, nothing of any charge there is comes out. */
    public static final int DEEP = 24;

    /** A liquid fills the place. */
    public static boolean water(Stuff s) {
        return s.form() == Stuff.Form.VOID && s.density() > 0;
    }

    /** Metres of water over a place; {@link #DEEP} at most, and so under a roof, which sends no echo of a surface. */
    public static double water(Cells cells, double x, double y, double z) {
        int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
        for (int k = 0; k < DEEP; k++) {
            Stuff s = cells.at(bx, by + k, bz);
            if (!water(s)) return s.solid() ? DEEP : Math.max(.1, by + k - y);
        }
        return DEEP;
    }

    /** The part of a charge {@code deep} m under water that still works in the air above (est.): none from a third of a scaled metre on. */
    public static double surfaces(double kg, double deep) {
        return Math.max(0, 1 - deep / (.35 * Math.cbrt(kg)));
    }

    /** A charge of so many kilograms goes off in that cell. {@code cut}: what it has broken through to get there and what the first one has dug, by {@link #key}. */
    public record Hollow(int x, int y, int z, double kg, Set<Long> cut) {}

    /**
     * What does not come out of the ground stays in it, unless the charge has cut its way to a cave or a bunker: then it goes there, by the
     * thinnest way, less what cutting it took ({@link Removals#through} has the same measure for a wall). Null: it does not.
     *
     * @param dug what {@link Opening#contact} has found for this charge: {@code kg} at the point (x, y, z) before the face, {@code deep} m in along the unit way (ax, ay, az)
     */
    public static Hollow into(Cells cells, Removals dug, double x, double y, double z, double kg, double ax, double ay, double az, double deep) {
        if (dug.size == 0) return null;
        Set<Long> cut = new HashSet<>();
        for (int i = 0; i < dug.size; i++) cut.add(key(dug.x[i], dug.y[i], dug.z[i]));
        double[] cuts = new double[Cut.values().length];
        for (Cut c : Cut.values()) cuts[c.ordinal()] = c.depth(kg, Cut.INSIDE);
        double cx = x + ax * deep, cy = y + ay * deep, cz = z + az * deep, far = cuts[Cut.EARTH.ordinal()] + 1, least = 1;
        int ex = 0, ey = 0, ez = 0;
        // the hole itself goes as far as its material lets it
        for (int i = 0; i < dug.size; i++) if (!dug.crater[i]) {
            double dx = dug.x[i] + .5 - cx, dy = dug.y[i] + .5 - cy, dz = dug.z[i] + .5 - cz;
            far = Math.max(far, Math.sqrt(dx * dx + dy * dy + dz * dz) + 1.5);
        }
        for (int i = 0; i < LOOKS; i++) {
            double up = 1 - 2 * (i + .5) / LOOKS, flat = Math.sqrt(1 - up * up), turn = i * Math.PI * (3 - Math.sqrt(5)), wx = flat * Math.cos(turn), wz = flat * Math.sin(turn), used = 0;
            for (double d = 0; d < far && used < least; d += STEP) {
                double px = cx + wx * d, py = cy + up * d, pz = cz + wz * d;
                // back out by the face it went in at
                if ((px - x) * ax + (py - y) * ay + (pz - z) * az < .5) break;
                int bx = (int) Math.floor(px), by = (int) Math.floor(py), bz = (int) Math.floor(pz);
                Stuff s = cells.at(bx, by, bz);
                if (s.solid()) {
                    if (!cut.contains(key(bx, by, bz))) break;
                    used += STEP * s.thickness() / cuts[s.cut().ordinal()];
                } else if (used > 0) {
                    // a slope beside it is no hollow
                    if (!roofed(cells, bx, by, bz)) break;
                    least = used;
                    ex = bx;
                    ey = by;
                    ez = bz;
                    break;
                }
            }
        }
        double in = kg * (1 - vents(kg, deep)) * (1 - least * least * least);
        return least >= 1 || in < LEAST ? null : new Hollow(ex, ey, ez, in, cut);
    }

    /** Whether something covers that cell. */
    public static boolean roofed(Cells cells, int x, int y, int z) {
        for (int k = 1; k <= HIGH; k++) { Stuff s = cells.at(x, y + k, z); if (s.solid() && s != Stuff.UNKNOWN) return true; }
        return false;
    }

    public static long key(int x, int y, int z) {
        return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFFL;
    }
}
