package ua.zentix.destruction.law;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import java.util.PriorityQueue;

/**
 * Whether a building can lose anything with one block, asked of what stands round it alone, before the whole {@link Frame} is worked out for it. Fire takes a shelf, a chair, a chest in every
 * second of a burning town, and none of them carries anything. Where this is not plain at a glance the answer is that it bears: then the frame decides.
 * <p>
 * It bears nothing if nothing lies on it, it stands on something itself, so it is no part of a span, and all that touches it stands on its own foot and has a way to the land without it, no
 * longer than one course of its material reaches ({@link Frame#course}): what is under it is then no beam that needs its depth. Or if it is joined to one block alone that has such a way: nothing goes over it.
 */
public final class Bearing {
    /** Blocks one question goes over; what is not known by then is left to the frame. */
    private static final int MOST = 3000;

    private Bearing() {}

    /** Whether something may come down with the block, as {@code c} stands with it. */
    public static boolean bears(Cells c, int x, int y, int z) {
        int joined = 0;
        for (int k = 0; k < 18; k++) if (joins(c, x, y, z, side(k))) joined++;
        // at the end of what holds it, it is no part of a span; what hangs on it is found below
        if (joined > 1 && (part(c.at(x, y + 1, z)) || !foot(c, x, y, z))) return true;
        // those beside it, and those a step higher that touch it along an edge
        for (int k = 0; k < 18; k++) {
            int[] o = side(k);
            if (joined < 2 || o[1] < 0 || !joins(c, x, y, z, o)) continue;
            if (!foot(c, x + o[0], y + o[1], z + o[2])) return true;
        }
        Frame.Ground ground = new Frame.Ground(c).in(Scratch.own()).landAlone();
        boolean bears = false;
        for (int k = 0; k < 18 && !bears; k++) {
            int[] o = side(k);
            bears = joins(c, x, y, z, o) && !stands(c, ground, x + o[0], y + o[1], z + o[2], x, y, z);
        }
        ground.done();
        return bears;
    }

    /** Whether it touches nothing but edges: what has burnt so far that it holds by none ({@link Frame#EATEN}) falls from there itself. */
    public static boolean byEdgesAlone(Cells c, int x, int y, int z) {
        for (int[] o : Frame.SIDE) if (part(c.at(x + o[0], y + o[1], z + o[2]))) return false;
        return true;
    }

    private static int[] side(int k) {
        return k < 6 ? Frame.SIDE[k] : Frame.EDGE[k - 6];
    }

    /** What the frame would let go; a torch, a carpet, a sign is the game's own to drop. */
    private static boolean part(Stuff s) {
        return s.form() != Stuff.Form.VOID && s.hold().stiffUp() > 0 && !(s.form() == Stuff.Form.LOOSE && s.hold().weight() == 0);
    }

    /** A bond as the frame makes them: over a face, or over an edge that no block fills. */
    private static boolean joins(Cells c, int x, int y, int z, int[] o) {
        if (!part(c.at(x + o[0], y + o[1], z + o[2]))) return false;
        boolean edge = Math.abs(o[0]) + Math.abs(o[1]) + Math.abs(o[2]) > 1;
        return !edge || !(o[0] != 0 && part(c.at(x + o[0], y, z)) || o[1] != 0 && part(c.at(x, y + o[1], z)) || o[2] != 0 && part(c.at(x, y, z + o[2])));
    }

    private static boolean holds(Stuff s) {
        return s.form() == Stuff.Form.PLATE || s.form() == Stuff.Form.FIRM;
    }

    private static boolean foot(Cells c, int x, int y, int z) {
        return holds(c.at(x, y - 1, z));
    }

    private record Step(int x, int y, int z, double way) {}

    /** Whether there is a way from the first place to the land without the second: down free, sideways as far as a single course reaches, never up. */
    private static boolean stands(Cells c, Frame.Ground ground, int x, int y, int z, int nx, int ny, int nz) {
        Long2DoubleOpenHashMap best = new Long2DoubleOpenHashMap();
        best.defaultReturnValue(Double.MAX_VALUE);
        PriorityQueue<Step> open = new PriorityQueue<>((a, b) -> a.way != b.way ? Double.compare(a.way, b.way) : Integer.compare(a.y, b.y));
        open.add(new Step(x, y, z, 0));
        for (int n = 0; !open.isEmpty() && n < MOST; n++) {
            Step s = open.poll();
            Stuff of = c.at(s.x, s.y, s.z);
            if (of.form() == Stuff.Form.FIRM || ground.lies(s.x, s.y, s.z)) return true;
            // over a floor that stands on the land there is no need to spread out
            for (int k = 5; k >= 0; k--) {
                int[] o = Frame.SIDE[k];
                int tx = s.x + o[0], ty = s.y + o[1], tz = s.z + o[2];
                if (o[1] > 0 || tx == nx && ty == ny && tz == nz) continue;
                Stuff to = c.at(tx, ty, tz);
                if (!holds(to)) continue;
                // what is sideways of a thing that is no part of a plate does not hold it
                if (o[1] == 0 && !holds(of)) continue;
                double way = s.way + (o[1] < 0 ? 0 : 1 / Math.min(Frame.course(of), Frame.course(to)));
                long at = Frame.Ground.key(tx, ty, tz);
                if (way > 1 || way >= best.get(at)) continue;
                best.put(at, way);
                open.add(new Step(tx, ty, tz, way));
            }
        }
        return false;
    }
}
