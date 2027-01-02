package ua.zentix.destruction.law;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import ua.zentix.destruction.law.Stuff.Form;

/**
 * A charge on a face or below it: the hole through to a free rear face ({@link Cut}), else the crater. One law for ground, wall, roof
 * and floor: what decides is how much of which material lies between the charge and open space.
 * <p>
 * Crater: diameter 0.65·∛W m, depth a quarter of it, a paraboloid (Ambrosini, Luccioni, Danesi 2003, charges on soil), wider for a
 * buried charge, R₀·(1+2λ)·(1-λ²) with λ = depth/∛W, nothing thrown out beyond λ = 1 (est. after burst-depth curves), other
 * materials by {@link Cut#crater}. Layers of a mixed mass add as shares of what the charge can cut or dig of each (est.).
 */
public final class Opening {
    /** Cast TNT, kg/m³: how far the charge's own body reaches. */
    private static final double TNT = 1650;
    /** Least turn into the face at which a way out counts as the rear face. */
    private static final double INTO = .1;
    /** In ground, for a way out that nothing covers: less turned, it is the next hump, or a slope where the ground comes out sooner. */
    private static final double INTO_GROUND = .75;
    /** Blocks looked over a way out for what covers it. */
    private static final int COVER = 24;
    /**
     * Longest hole of a charge that touches, blocks (est.). A block of a wall is some 0.2 m of it, so the material alone ends the hole of
     * every charge sooner; only sheets piled solid (boards, plates of metal) would let it go on.
     */
    private static final int LONGEST = 16;
    /** Half of the charge drives the wall at the speed of its products, m/s: what the broken-out mass shares (Gurney energy of TNT 2.4 km/s). */
    private static final double DRIVE = 1200;
    /** Radius of the hollow a buried charge leaves in soil, m for the cube root of its kilograms; how much more room broken ground takes (est.). */
    private static final double HOLLOW = .35, BULKING = .26;
    /** Round the hollow rock is ground to rubble out to this many radii of it (est.; reviews: "several"). */
    private static final double GROUND = 3;
    /** The jolt brings down roofs of caves and tunnels this far, m for the cube root of its kilograms (est.; reviews: "tens of metres"), and how fast the nearest leave, m/s. */
    private static final double SHAKEN = 2, SPALL = 3;
    /** What is not natural this high, blocks, ends the ground: a cave, a house. */
    private static final int POCKET = 4;

    private Opening() {}

    /** Radius of a ball of {@code kg} TNT, m: further from the face it is not a contact charge. */
    public static double ball(double kg) {
        return Math.cbrt(3 * Math.max(0, kg) / (4 * Math.PI * TNT));
    }

    /** Crater radius in dry soil, m, for a charge {@code deep} m under the surface. */
    public static double crater(double kg, double deep) {
        double w = Math.cbrt(Math.max(0, kg));
        double l = w > 0 ? Math.max(0, deep) / w : 1;
        return l >= 1 ? 0 : .325 * w * (1 + 2 * l) * (1 - l * l);
    }

    /**
     * {@code kg} of TNT at the point (px, py, pz) of a face, {@code (ax, ay, az)} the unit way into it, {@code deep} m in.
     * The point may lie up to a block inside the struck block: it is brought back to the face. {@code scale} enlarges the crater
     * alone (1: the law).
     */
    public static Removals contact(Cells cells, double px, double py, double pz, double ax, double ay, double az, double deep, double kg, double scale, Removals out) {
        out.clear();
        if (!(kg > 0)) return out;
        double[] at = {px, py, pz};
        if (!toFace(cells, at, ax, ay, az, ball(kg) + .1)) return out;
        double fx = at[0], fy = at[1], fz = at[2], cx = fx + ax * deep, cy = fy + ay * deep, cz = fz + az * deep;
        out.struck = cells.at(floor(fx + ax * .02), floor(fy + ay * .02), floor(fz + az * .02));
        if (out.struck.form() == Form.FIRM) return out;

        double c = deep > 0 ? Cut.INSIDE : Cut.ON_FACE;
        double[] cut = new double[Cut.values().length], lying = new double[cut.length];
        for (Cut m : Cut.values()) {
            cut[m.ordinal()] = m.depth(kg, c);
            lying[m.ordinal()] = m.depth(kg, Cut.ON_FACE);
        }
        double law = crater(kg, deep), soil = law * scale, built = Math.min(1, scale);
        double reach = Math.max(cut[Cut.EARTH.ordinal()] + 1, soil > 0 ? soil + deep + 1 : 0);
        int[] end = new int[3];
        // how far the hole goes is counted in material: where its blocks are thin, the way out lies further than the same charge digs in soil
        double straight = through(cells, cx, cy, cz, ax, ay, az, 1, cut, Math.max(reach, LONGEST), 0, end);
        if (straight >= 0) {
            out.through = 1 - straight * straight * straight;
            double ex = end[0] + .5 - cx, ey = end[1] + .5 - cy, ez = end[2] + .5 - cz;
            reach = Math.max(reach, Math.sqrt(ex * ex + ey * ey + ez * ez));
        }
        double ahead = out.through;

        // one that has gone on through a room has left the plate it went in at
        boolean within = deep > 0;
        for (double k = .02; within && k < deep + .2; k += .2) {
            double l = Math.max(.02, Math.min(k, deep));
            within = cells.at(floor(fx + ax * l), floor(fy + ay * l), floor(fz + az * l)).solid();
        }
        int r = (int) Math.ceil(reach), bx = floor(cx), by = floor(cy), bz = floor(cz);
        double mass = 0;
        for (int y = by - r; y <= by + r; y++) for (int z = bz - r; z <= bz + r; z++) for (int x = bx - r; x <= bx + r; x++) {
            Stuff s = cells.at(x, y, z);
            if (!s.solid() || s.form() == Form.FIRM) continue;
            double dx = x + .5 - cx, dy = y + .5 - cy, dz = z + .5 - cz, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d > reach + .5) continue;
            // the struck block itself is entered straight on
            boolean first = d < .87;
            double in = d < 1e-6 ? 1 : (dx * ax + dy * ay + dz * az) / d;
            double t = first ? straight : way(cells, s, cx, cy, cz, dx / d, dy / d, dz / d, in, ax, ay, az, deep > 0, cut, reach, d, end), share = deep > 0 ? t : t / in;
            // gone in, it drives out all that it would lying on the face, as far as it cuts itself: seen from inside a plate the way out is a long slant
            boolean plate = t < 0 && !first && within && d <= cut[s.cut().ordinal()];
            if (plate) {
                double ex = x + .5 - fx, ey = y + .5 - fy, ez = z + .5 - fz, e = Math.sqrt(ex * ex + ey * ey + ez * ez), down = (ex * ax + ey * ay + ez * az) / e;
                t = way(cells, s, fx, fy, fz, ex / e, ey / e, ez / e, down, ax, ay, az, false, lying, reach, e, end);
                share = t / down;
            }
            if (t >= 0) {
                // what is broken small lies near the charge, not only near its line
                share = first ? 0 : Math.min(1, share);
                double v = 2.2 - 2 * share;
                double sx = first ? ax : dx / d, sy = first ? ay : dy / d, sz = first ? az : dz / d;
                out.add(x, y, z, sx * v, sy * v, sz * v, share < .25, false);
                // a wall under the charge and a room on either side of it: the hole is beside the straight way
                double lets = deep > 0 && !plate ? ahead : 1 - t * t * t;
                out.lets[out.size - 1] = (float) lets;
                out.through = Math.max(out.through, lets);
                mass += s.mass();
                continue;
            }
            if (soil <= 0) continue;
            // crater, measured from the face: s into it, in metres of this material, q along it
            double ex = x + .5 - fx, ey = y + .5 - fy, ez = z + .5 - fz, into = ex * ax + ey * ay + ez * az;
            double qx = ex - ax * into, qy = ey - ay * into, qz = ez - az * into, q = Math.sqrt(qx * qx + qy * qy + qz * qz);
            double rc = law * (deep > 0 || out.struck.natural() && enlarged(cells, s, x, y, z, ax, ay, az, into) ? scale : built) * s.cut().crater, k = s.thickness(), u = q / rc;
            if (u >= 1) continue;
            double bowl = rc / 2 * (1 - u * u), left = bowl - (into - .5) * k;
            if (into < -rc - .5 || left <= (.2 + .6 * Break.hash(x, y, z)) * k) continue;
            double v = Math.min(25, Math.sqrt(9.81 * rc) * Math.pow(Math.max(.3, u), -1.5)), n = q > 1e-6 ? .6 / q : 0;
            out.add(x, y, z, (qx * n - ax * .8) * v, (qy * n - ay * .8) * v, (qz * n - az * .8) * v, u < .3 && into < rc / 4, true);
        }
        // a bowl of about half a block always takes the struck one, or a field stays whole by chance
        if (out.size == 0 && straight < 0 && soil > 0) {
            int x = floor(fx + ax * .02), y = floor(fy + ay * .02), z = floor(fz + az * .02);
            double rc = law * (deep > 0 || enlarged(cells, out.struck, x, y, z, ax, ay, az, .5) ? scale : built) * out.struck.cut().crater;
            if (Math.PI / 4 * rc * rc * rc >= .4) {
                double v = 1.5 * Math.sqrt(9.81 * rc);
                out.add(x, y, z, -ax * v, -ay * v, -az * v, false, true);
            }
        }
        if (deep > 0) cavity(cells, cx, cy, cz, deep, kg, out);
        double each = mass > 0 ? kg * DRIVE / mass : 0;
        for (int i = 0; i < out.size; i++) if (!out.crater[i]) {
            double l = Math.sqrt(out.vx[i] * out.vx[i] + out.vy[i] * out.vy[i] + out.vz[i] * out.vz[i]), k = Math.min(40, l * each) / l;
            out.vx[i] = (float) (out.vx[i] * k);
            out.vy[i] = (float) (out.vy[i] * k);
            out.vz[i] = (float) (out.vz[i] * k);
        }
        if (deep > 0) jolt(cells, cx, cy, cz, deep, kg, out);
        out.radius = law * (out.struck.natural() ? scale : built) * out.struck.cut().crater;
        out.depth = out.radius / 2;
        out.volume = straight >= 0 ? 0 : Math.PI / 2 * out.radius * out.radius * out.depth;
        return out;
    }

    /**
     * What a charge that touches has under it, straight in from the face.
     *
     * @param struck the block it lies on
     * @param blocks how thick that is to the open space behind, blocks; 0: the charge does not get through
     * @param share  of what the charge cuts of it, so much lies in the way
     */
    public record Plate(Stuff struck, int blocks, double share) {}

    /** The plate under {@code kg} on a face, by the same way the hole is cut ({@link #contact}), {@code (ax, ay, az)} along an axis; null: nothing is there, or it never breaks. */
    public static Plate plate(Cells cells, double px, double py, double pz, double ax, double ay, double az, double kg) {
        double[] at = {px, py, pz};
        if (!(kg > 0) || !toFace(cells, at, ax, ay, az, ball(kg) + .1)) return null;
        int x = floor(at[0] + ax * .02), y = floor(at[1] + ay * .02), z = floor(at[2] + az * .02);
        Stuff struck = cells.at(x, y, z);
        if (struck.form() == Form.FIRM) return null;
        double[] cut = new double[Cut.values().length];
        for (Cut m : Cut.values()) cut[m.ordinal()] = m.depth(kg, Cut.ON_FACE);
        // from the face itself: the point has been brought a part of a step into the block
        if (Math.abs(ax) > .5) at[0] = ax > 0 ? x : x + 1;
        if (Math.abs(ay) > .5) at[1] = ay > 0 ? y : y + 1;
        if (Math.abs(az) > .5) at[2] = az > 0 ? z : z + 1;
        int[] end = new int[3];
        double share = through(cells, at[0], at[1], at[2], ax, ay, az, 1, cut, Math.max(cut[Cut.EARTH.ordinal()] + 1, LONGEST), 0, end);
        return share > 0 ? new Plate(struck, (int) Math.round((end[0] - x) * ax + (end[1] - y) * ay + (end[2] - z) * az), share) : new Plate(struck, 0, 0);
    }

    /**
     * Whether the enlarging of a charge on the face counts for a block: it is of the ground alone. What people build goes by the law, or a house beside the charge would lose its
     * wall to the bowl and be spared the wave, which a bowl keeps out; so does rock that stands over the face, and the last block before a free rear face,
     * which no cut goes through. Under paving the ground goes by the law too: no hollow is left beneath it.
     */
    private static boolean enlarged(Cells cells, Stuff s, int x, int y, int z, double ax, double ay, double az, double into) {
        return s.natural() && (into > 0 || s.cut() == Cut.EARTH) && cells.at(x + (int) Math.round(ax), y + (int) Math.round(ay), z + (int) Math.round(az)).solid();
    }

    /**
     * A charge inside a mass presses a ball round itself hollow, {@link #HOLLOW}·∛W m in soil (camouflet, about 0.2 m³ for a kilogram; est.
     * between sand and clay), less in harder material. The roof of the hollow caves in, and the caving climbs until the broken ground,
     * which takes more room than the whole one, fills it. What is left of the hollow by the time it reaches the surface is how far the
     * ground sinks, with all that stands on it; if nothing is left, nothing is seen from above.
     */
    private static void cavity(Cells cells, double cx, double cy, double cz, double deep, double kg, Removals out) {
        int ox = floor(cx), oy = floor(cy), oz = floor(cz);
        double r = Math.min(hollow(kg, cells.at(ox, oy, oz).cut()), deep);
        if (r < 1) return;
        Set<Long> taken = new HashSet<>();
        for (int i = 0; i < out.size; i++) taken.add(key(out.x[i], out.y[i], out.z[i]));
        int n = (int) Math.ceil(r);
        // from below: broken ground fills the bottom of it first
        List<int[]> hollow = new ArrayList<>();
        Map<Long, Integer> top = new HashMap<>();
        for (int y = -n; y <= n; y++) for (int x = -n; x <= n; x++) for (int z = -n; z <= n; z++) {
            double dx = ox + x + .5 - cx, dy = oy + y + .5 - cy, dz = oz + z + .5 - cz;
            if (dx * dx + dy * dy + dz * dz > r * r) continue;
            Stuff s = cells.at(ox + x, oy + y, oz + z);
            if (!s.solid() || s.form() == Form.FIRM) continue;
            hollow.add(new int[]{ox + x, oy + y, oz + z});
            top.put(key(ox + x, 0, oz + z), oy + y);
        }
        if (hollow.isEmpty()) return;
        // where most of the ground over it ends: a narrow shaft or a pocket does not stop what goes on round it
        List<int[]> columns = new ArrayList<>();
        for (int[] b : hollow) if (top.get(key(b[0], 0, b[2])) == b[1]) columns.add(new int[]{b[0], b[1], b[2], surface(cells, b[0], b[1], b[2])});
        int[] ends = columns.stream().mapToInt(c -> c[3]).sorted().toArray();
        int middle = ends[ends.length / 2];
        double cover = 0;
        for (int[] c : columns) for (int y = c[1] + 1; y <= Math.max(c[3], middle); y++) if (cells.at(c[0], y, c[2]).solid()) cover += 1.0 / columns.size();
        int filled = (int) (hollow.size() * BULKING * cover / (4 * r / 3));
        boolean sinks = filled < hollow.size();
        Set<Long> open = new HashSet<>();
        for (int i = sinks ? filled : 0; i < hollow.size(); i++) {
            int[] b = hollow.get(i);
            if (!taken.contains(key(b[0], b[1], b[2]))) out.add(b[0], b[1], b[2], 0, 0, 0, true, true);
            open.add(key(b[0], 0, b[2]));
        }
        if (sinks) for (int[] c : columns) if (open.contains(key(c[0], 0, c[2])))
            for (int y = c[1] + 1; y <= Math.max(c[3], middle); y++) if (cells.at(c[0], y, c[2]).natural() && !taken.contains(key(c[0], y, c[2]))) out.loosen(c[0], y, c[2]);
    }

    /** Radius of the hollow {@code kg} deep in this material presses, m. */
    public static double hollow(double kg, Cut in) {
        return HOLLOW * Math.cbrt(Math.max(0, kg)) * in.crater;
    }

    /** Down to this depth, m, the ground over the hollow sinks: deeper, the broken ground fills it. The ground as one mass, without pockets. */
    public static double sinks(double kg, Cut in) {
        // a column over a ball stands on average two thirds of its radius over the middle, and is 4/3 of it high inside
        return hollow(kg, in) * (4 / (3 * BULKING) + 2 / 3.);
    }

    /** How far the jolt of a buried charge brings down roofs, m. */
    public static double shaken(double kg) {
        return SHAKEN * Math.cbrt(Math.max(0, kg));
    }

    /**
     * Round a hollow the pressure grinds rock and masonry to rubble in its place; further on the jolt throws off what hangs free: the lowest course
     * of the roof of a cave or a tunnel, nearly all of it close by, single blocks at the edge. What people laid holds by its own laws.
     */
    private static void jolt(Cells cells, double cx, double cy, double cz, double deep, double kg, Removals out) {
        int ox = floor(cx), oy = floor(cy), oz = floor(cz);
        if (Math.min(hollow(kg, cells.at(ox, oy, oz).cut()), deep) < 1) return;
        Set<Long> taken = new HashSet<>();
        for (int i = 0; i < out.size; i++) taken.add(key(out.x[i], out.y[i], out.z[i]));
        double far = shaken(kg);
        int n = (int) Math.ceil(far);
        for (int y = oy - n; y <= oy + n; y++) for (int z = oz - n; z <= oz + n; z++) for (int x = ox - n; x <= ox + n; x++) {
            double dx = x + .5 - cx, dy = y + .5 - cy, dz = z + .5 - cz, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d > far) continue;
            Stuff s = cells.at(x, y, z);
            if (s.form() != Form.PLATE || taken.contains(key(x, y, z))) continue;
            Stuff under = s.natural() ? cells.at(x, y - 1, z) : s;
            // water under a roof bears it
            if (under.form() == Form.VOID && under.density() == 0 && !taken.contains(key(x, y - 1, z))) {
                if (Break.hash(x, y, z) < 1 - d / far) out.add(x, y, z, 0, -SPALL * (1 - d / far), 0, false, false);
            } else if (s.cut().ordinal() >= Cut.ROCK.ordinal() && s.rubble() > 0 && d <= GROUND * hollow(kg, s.cut())) out.grind(x, y, z);
        }
    }

    /** The last natural block up from here, over small pockets and a wall or a floor in the ground. */
    private static int surface(Cells cells, int x, int y, int z) {
        int last = y;
        for (int k = y + 1; k - last <= POCKET && k < y + 256; k++) if (cells.at(x, k, z).natural()) last = k;
        return last;
    }

    private static long key(int x, int y, int z) {
        return (long) (x & 0x3FFFFFF) << 38 | (long) (z & 0x3FFFFFF) << 12 | y & 0xFFF;
    }

    /** Brings the point onto the face: back out of the block it lies in, or on to the block it nearly touches. */
    private static boolean toFace(Cells cells, double[] p, double ax, double ay, double az, double gap) {
        if (cells.at(floor(p[0]), floor(p[1]), floor(p[2])).solid()) {
            for (double k = 0; k <= 1.75; k += .05) {
                double x = p[0] - ax * k, y = p[1] - ay * k, z = p[2] - az * k;
                if (cells.at(floor(x), floor(y), floor(z)).solid()) continue;
                p[0] = x + ax * .049;
                p[1] = y + ay * .049;
                p[2] = z + az * .049;
                return true;
            }
            return true;
        }
        for (double k = 0; k <= gap; k += .05) {
            double x = p[0] + ax * k, y = p[1] + ay * k, z = p[2] + az * k;
            if (!cells.at(floor(x), floor(y), floor(z)).solid()) continue;
            p[0] = x;
            p[1] = y;
            p[2] = z;
            return true;
        }
        return false;
    }

    /**
     * Whether the block {@code d} m off along a unit way, {@code in} of it into the face, lies on a way out of the hole: {@link #through} there; -1: it does not.
     *
     * @param inside the way begins at a charge in the mass, not at the face
     */
    private static double way(Cells cells, Stuff s, double ox, double oy, double oz, double dx, double dy, double dz, double in, double ax, double ay, double az, boolean inside, double[] cut, double reach, double d, int[] end) {
        double cuts = cut[s.cut().ordinal()];
        // a hole is no wider than it could be deep, however thin the wall; how deep it goes is counted in material, not in blocks
        boolean cone = in >= (s.natural() ? INTO_GROUND : INTO) && (s.natural() || d * Math.sqrt(Math.max(0, 1 - in * in)) <= cuts);
        // a charge in the ground opens a cellar on whichever side of it, one on a floor of stone a hole as wide as in any other floor
        if (!cone && !(s.natural() && (inside || in >= INTO) && d <= cuts)) return -1;
        double t = through(cells, ox, oy, oz, dx, dy, dz, inside ? 1 : in, cut, reach, d, end);
        return t >= 0 && (cone || covered(cells, end, ax, ay, az)) ? t : -1;
    }

    /**
     * From the charge along a unit way: material passed as a share of what the charge cuts, when the way ends in open space before the
     * share is used up ({@code end}: that cell; {@code depth}: of a metre of the way what counts, on a face only what goes into it: a charge
     * breaches as wide as deep, FM 5-250); -1 if it does not, or if it comes out before {@code to}: what stands across a room is not cut by contact.
     */
    private static double through(Cells cells, double ox, double oy, double oz, double dx, double dy, double dz, double depth, double[] cut, double reach, double to, int[] end) {
        double t = 1e-4, used = 0, entered = -1;
        while (t < reach + 1) {
            double x = ox + dx * t, y = oy + dy * t, z = oz + dz * t;
            int cx = floor(x), cy = floor(y), cz = floor(z);
            double step = Math.min(exit(x, dx, cx), Math.min(exit(y, dy, cy), exit(z, dz, cz))) + 1e-6;
            Stuff s = cells.at(cx, cy, cz);
            if (s.form() == Form.FIRM) return -1;
            if (s.solid()) {
                if (entered < 0) entered = t;
                used += step * depth * s.thickness() / cut[s.cut().ordinal()];
                if (used > 1) return -1;
            } else if (entered >= 0) {
                end[0] = cx;
                end[1] = cy;
                end[2] = cz;
                return t < to ? -1 : used;
            } else if (t > 1.2) {
                return -1;
            }
            t += step;
        }
        return -1;
    }

    /** Whether something solid stands over the cell on the side the charge came from: a cellar, a room, not the open. */
    private static boolean covered(Cells cells, int[] end, double ax, double ay, double az) {
        double x = end[0] + .5, y = end[1] + .5, z = end[2] + .5;
        for (int k = 1; k <= COVER; k++) if (cells.at(floor(x - ax * k), floor(y - ay * k), floor(z - az * k)).solid()) return true;
        return false;
    }

    private static double exit(double p, double d, int lo) {
        return d > 1e-9 ? (lo + 1 - p) / d : d < -1e-9 ? (lo - p) / d : 1e9;
    }

    private static int floor(double v) {
        return (int) Math.floor(v);
    }
}
