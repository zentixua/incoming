package ua.zentix.destruction.run;

import java.util.List;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** All pieces as they were after a step, apart from the laws, which go on: for whoever writes down what is in the air. */
public final class Flying {
    private static final int EACH = 13;
    public final Piece[] pieces;
    private final float[] v;
    private final int x0, y0, z0;

    Flying(List<Piece> all, int x0, int y0, int z0) {
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        pieces = all.toArray(new Piece[0]);
        v = new float[pieces.length * EACH];
        int i = 0;
        for (Piece p : pieces) {
            for (Vector3f a : new Vector3f[]{p.at, p.speed, p.spin}) {
                v[i++] = a.x;
                v[i++] = a.y;
                v[i++] = a.z;
            }
            v[i++] = p.turn.x;
            v[i++] = p.turn.y;
            v[i++] = p.turn.z;
            v[i++] = p.turn.w;
        }
    }

    /**
     * How a body of whole blocks flies, told by one of its blocks: that left the cell {@code x, y, z}, its centre is {@code dx, dy, dz} from the middle of that cell by now, and has this
     * speed. The others keep their places round it, as their cells were, turned. {@code of}: whose it is; two with equal ways are parts of one body.
     */
    public record Way(long of, int x, int y, int z, float dx, float dy, float dz, Quaternionf turn, Vector3f speed, Vector3f spin) {
        /** Where the centre of the block that left this cell is now, from the corner of the cell {@code ox, oy, oz}. */
        public Vector3f centre(int cx, int cy, int cz, int ox, int oy, int oz) {
            return turn.transform(new Vector3f(cx - x, cy - y, cz - z)).add(x - ox + .5f + dx, y - oy + .5f + dy, z - oz + .5f + dz);
        }
    }

    /** By block {@code k} of piece {@code i}, which left the cell {@code x, y, z}. */
    public Way way(long of, int i, int k, int x, int y, int z) {
        Piece p = pieces[i];
        int a = i * EACH;
        Quaternionf turn = new Quaternionf(v[a + 9], v[a + 10], v[a + 11], v[a + 12]);
        Vector3f arm = turn.transform(new Vector3f(p.lx[k] - p.cx, p.ly[k] - p.cy, p.lz[k] - p.cz)), spin = new Vector3f(v[a + 6], v[a + 7], v[a + 8]);
        Vector3f speed = new Vector3f(spin).cross(arm).add(v[a + 3], v[a + 4], v[a + 5]);
        return new Way(of, x, y, z, v[a] + arm.x + (x0 - x) - .5f, v[a + 1] + arm.y + (y0 - y) - .5f, v[a + 2] + arm.z + (z0 - z) - .5f, turn, speed, spin);
    }
}
