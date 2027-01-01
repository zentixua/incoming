package ua.zentix.destruction.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.IntFunction;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.zentix.destruction.run.Boxes;
import ua.zentix.destruction.run.Shown;
import ua.zentix.scene.Scene;

/** A big piece as smoke and dust meet it, or a part of one: a few boxes that move with it. A piece of a house keeps its rooms open: floors and walls are boxes of their own. */
final class InTheWay implements Scene.Body {
    /** Smaller pieces are no wall to a cloud, blocks. */
    static final int LEAST = 16;
    /** Boxes a body may have, and a piece with its rooms: a storey or five of flats, ten metres across, take some fifty. */
    static final int MOST = 8, ROOMS = 64;
    /** Bodies of all falls at once (the engine takes 64): past this many a new piece is one body, coarse, its rooms shut. */
    private static final int MANY = 40;
    /** Further than this smoke's own cells are too wide for a room, blocks. */
    static final double FAR = 96;

    private final Shown event;
    private final Shown.Part part;
    private final List<Scene.Box> boxes;

    private InTheWay(Shown event, Shown.Part part, List<Scene.Box> boxes) {
        this.event = event;
        this.part = part;
        this.boxes = boxes;
    }

    /** The piece in as many bodies as it takes, the largest boxes first; {@code others}: bodies there are already, {@code away}: blocks from the eye. */
    static List<InTheWay> of(Shown event, Shown.Part part, int others, double away) {
        return of(event, part, others, away, most -> boxes(part, most));
    }

    /** @param boxes of the piece, {@link #MOST} at most or {@link #ROOMS}: they may be there already */
    static List<InTheWay> of(Shown event, Shown.Part part, int others, double away, IntFunction<List<Scene.Box>> boxes) {
        List<Scene.Box> all = boxes.apply(others < MANY && away < FAR ? ROOMS : MOST);
        List<InTheWay> out = new ArrayList<>();
        for (int i = 0; i < all.size(); i += MOST) out.add(new InTheWay(event, part, List.copyOf(all.subList(i, Math.min(all.size(), i + MOST)))));
        return out;
    }

    /** The piece's own cells if few boxes hold them; else cells twice as wide, full where half of them is, and so on. */
    static List<Scene.Box> boxes(Shown.Part p, int most) {
        int n = p.block.length, x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0, x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1;
        for (int i = 0; i < n; i++) {
            x0 = Math.min(x0, p.lx[i]);
            y0 = Math.min(y0, p.ly[i]);
            z0 = Math.min(z0, p.lz[i]);
            x1 = Math.max(x1, p.lx[i]);
            y1 = Math.max(y1, p.ly[i]);
            z1 = Math.max(z1, p.lz[i]);
        }
        Boxes b = new Boxes();
        List<Scene.Box> all = new ArrayList<>();
        for (int side = 1; ; side *= 2) {
            int w = (x1 - x0) / side + 1, h = (y1 - y0) / side + 1, d = (z1 - z0) / side + 1;
            int[] in = new int[w * h * d];
            for (int i = 0; i < n; i++) in[(p.lx[i] - x0) / side + w * ((p.lz[i] - z0) / side + d * ((p.ly[i] - y0) / side))]++;
            // a wall is one block thick: a wide cell with a wall through it is full
            int full = side * side / 2;
            b.open(w, h, d);
            for (int y = 0; y < h; y++) for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) if (in[x + w * (z + d * y)] > full) b.put(x, y, z);
            b.cover(side < 16 ? most : Integer.MAX_VALUE);
            // none: a thin slope is in no cell by half
            if ((b.size > most || b.size == 0) && side < 16) continue;
            all.clear();
            for (int i = 0; i < b.size; i++) {
                int o = 6 * i;
                // never beyond the piece itself
                double ax = b.at[o] * side + x0, ay = b.at[o + 1] * side + y0, az = b.at[o + 2] * side + z0;
                double bx = Math.min(x1 + 1, ax + b.at[o + 3] * side), by = Math.min(y1 + 1, ay + b.at[o + 4] * side), bz = Math.min(z1 + 1, az + b.at[o + 5] * side);
                all.add(new Scene.Box((ax + bx - 1) / 2 - p.cx, (ay + by - 1) / 2 - p.cy, (az + bz - 1) / 2 - p.cz, (bx - ax) / 2, (by - ay) / 2, (bz - az) / 2));
            }
            all.sort(Comparator.comparingDouble(q -> -q.halfX() * q.halfY() * q.halfZ()));
            return List.copyOf(all.subList(0, Math.min(most, all.size())));
        }
    }

    /** Numbers of the piece's blocks. */
    int[] blocks() {
        return part.block;
    }

    @Override
    public List<Scene.Box> boxes() {
        return boxes;
    }

    @Override
    public void pose(Scene.Pose out) {
        Vector3f v = part.at(new Vector3f());
        out.x = event.x0 + v.x;
        out.y = event.y0 + v.y;
        out.z = event.z0 + v.z;
        out.turn.set(part.turn(new Quaternionf()));
        part.speed(v);
        out.vx = v.x;
        out.vy = v.y;
        out.vz = v.z;
        part.spin(v);
        out.wx = v.x;
        out.wy = v.y;
        out.wz = v.z;
    }
}
