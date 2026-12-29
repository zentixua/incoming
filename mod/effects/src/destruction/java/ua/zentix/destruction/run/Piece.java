package ua.zentix.destruction.run;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A rigid piece of whole blocks. Its blocks keep the lattice they were cut from: a split piece uses its parent's, so nobody has to be
 * told again which block lies where. Positions are from {@link Collapse#x0}, {@code y0}, {@code z0}.
 */
public final class Piece {
    public final int id;
    /** The piece it broke off, 0 if it came out of standing blocks. */
    public final int parent;
    /** Its blocks: numbers in {@link Collapse}'s table, and their place in the lattice. */
    public final int[] block, lx, ly, lz;
    /** Centre of mass in the lattice (block centres at whole numbers). */
    public final float cx, cy, cz;
    /** kg in block weights; distance of the furthest block from the centre. */
    public final float mass, radius;
    public final Vector3f at = new Vector3f(), speed = new Vector3f(), spin = new Vector3f();
    public final Quaternionf turn = new Quaternionf();

    final float born;
    final Vector3f bornAt = new Vector3f(), bornSpeed = new Vector3f(), bornSpin = new Vector3f();
    final Quaternionf bornTurn = new Quaternionf();
    final Vector3f speedWas = new Vector3f(), spinWas = new Vector3f();
    /** Number of its body in the {@link Motion}. */
    public int body;
    /** Real mass, for the energy of its blows. */
    float kg;
    /** Of the energy it had before the step, what the blow of the piece as a whole has told already, J/kg. */
    float told;
    /** Share of its speed the air takes per metre of way at any speed, 1/m; 0 where nobody would see it. */
    float drag;
    int still;

    Piece(int id, int parent, int[] block, int[] lx, int[] ly, int[] lz, float cx, float cy, float cz, float mass, float radius, float born) {
        this.id = id;
        this.parent = parent;
        this.block = block;
        this.lx = lx;
        this.ly = ly;
        this.lz = lz;
        this.cx = cx;
        this.cy = cy;
        this.cz = cz;
        this.mass = mass;
        this.radius = radius;
        this.born = born;
    }

    public int size() {
        return block.length;
    }

    /** Where the centre of block {@code k} is now. */
    public Vector3f centre(int k, Vector3f out) {
        return turn.transform(out.set(lx[k] - cx, ly[k] - cy, lz[k] - cz)).add(at);
    }

    /** Speed of a point of it before the last contact. */
    float speedWas(Vector3f p, Vector3f tmp) {
        return tmp.set(spinWas).cross(p.x - at.x, p.y - at.y, p.z - at.z).add(speedWas).length();
    }
}
