package ua.zentix.destruction.run;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntSet;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/**
 * A body the pieces meet and this fall does not own: a craft. Whoever moves it tells where it is before every tick ({@link #place}); in between it
 * gives way here to what hits it, and that change of speed is handed back to its owner, with the blocks the blows broke. Places are from
 * {@link Collapse#x0}, {@code y0}, {@code z0}.
 */
public final class Hull {
    /** Least cell of its box in its own frame, and the size of a block of it in the world. */
    public final int x0, y0, z0;
    private final float scale;
    final int w, h, d;
    private final Cells source;
    /** Solid blocks of the box, null for none; made on the thread of the laws. */
    private Stuff[] cells;
    /** Centre of mass from the least corner, in blocks; weight as pieces have it; the furthest block, m. */
    private final Vector3f mid = new Vector3f();
    private float mass, radius;

    /** The least corner; how it is turned and how fast it goes, m/s. */
    private final Vector3f corner = new Vector3f();
    private final Vector3f at = new Vector3f(), speed = new Vector3f(), speedWas = new Vector3f();
    private final Quaternionf turn = new Quaternionf();
    /** Number of its body in the {@link Motion}, -1 for none; the shape it had is no longer right. */
    public int body = -1;
    public boolean changed;

    /** Since {@link #place}, or since it was asked for: how often a piece touched it, the sum of the places, in its frame; cells broken, three numbers each. */
    private int touches;
    /** What the pieces lost to it, weight times m/s. */
    private final Vector3f blows = new Vector3f();
    private final Vector3f touched = new Vector3f();
    public final IntArrayList broken = new IntArrayList();

    /** {@code source}: its blocks in its own frame, read later by another thread; the box is {@code w} by {@code h} by {@code d}. */
    public Hull(Cells source, int x0, int y0, int z0, int w, int h, int d, float scale) {
        this.source = source;
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        this.w = w;
        this.h = h;
        this.d = d;
        this.scale = scale;
    }

    /** Where its least corner is now, how it is turned, how fast it goes; no tick runs. */
    public void place(float x, float y, float z, Quaternionf turned, float vx, float vy, float vz) {
        corner.set(x, y, z);
        turn.set(turned);
        speedWas.set(speed.set(vx, vy, vz));
        touches = 0;
        touched.zero();
        blows.zero();
        broken.clear();
    }

    /**
     * What the pieces gave it since it was placed, m/s; {@code where}: the middle of the blows in its frame. False: nothing touched it. The ground and walls
     * stop it here too, but that is its owner's business: only so much of the change counts as the pieces themselves lost, along each axis.
     */
    public boolean given(Vector3f change, Vector3f where) {
        if (touches == 0) return false;
        speed.sub(speedWas, change);
        change.set(less(change.x, blows.x / mass), less(change.y, blows.y / mass), less(change.z, blows.z / mass));
        blows.zero();
        touched.div(touches, where).add(x0, y0, z0);
        touches = 0;
        return true;
    }

    private static float less(float a, float b) {
        return a * b <= 0 ? 0 : Math.copySign(Math.min(Math.abs(a), Math.abs(b)), a);
    }

    /** Reads its blocks if that is still to be done and sets the body where its owner has it; false: nothing solid in it. */
    boolean ready() {
        if (cells == null) read();
        else if (changed) weigh();
        turn.transform(at.set(mid).mul(scale)).add(corner);
        return mass > 0;
    }

    private void read() {
        cells = new Stuff[w * h * d];
        for (int y = 0; y < h; y++) for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            Stuff s = source.at(x + x0, y + y0, z + z0);
            if (s.solid()) cells[x + w * (z + d * y)] = s;
        }
        weigh();
        changed = true;
    }

    private void weigh() {
        mass = radius = 0;
        mid.zero();
        for (int i = 0; i < cells.length; i++) if (cells[i] != null) {
            float m = (float) Math.max(.05, cells[i].hold().weight());
            mass += m;
            mid.add(m * (i % w + .5f), m * (i / w / d + .5f), m * (i / w % d + .5f));
        }
        if (mass == 0) return;
        mid.div(mass);
        for (int i = 0; i < cells.length; i++) if (cells[i] != null) radius = Math.max(radius, mid.distance(i % w + .5f, i / w / d + .5f, i / w % d + .5f));
        radius = (radius + 1) * scale;
    }

    /** Boxes that cover it, from its least corner. */
    public Boxes boxes(Boxes b) {
        b.open(w, h, d);
        for (int i = 0; i < cells.length; i++) if (cells[i] != null) b.put(i % w, i / w / d, i / w % d);
        b.cover();
        return b;
    }

    /** Into its frame, from its least corner; the vector is changed. */
    private Vector3f in(Vector3f p) {
        return turn.transformInverse(p.sub(at)).div(scale).add(mid);
    }

    private int cell(float x, float y, float z) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y), k = (int) Math.floor(z);
        if (i < 0 || j < 0 || k < 0 || i >= w || j >= h || k >= d) return -1;
        int n = i + w * (k + d * j);
        return cells[n] == null ? -1 : n;
    }

    /** Whether a block of it is in this place. */
    boolean full(float x, float y, float z) {
        if (mass == 0 || at.distanceSquared(x, y, z) > radius * radius) return false;
        Vector3f p = in(new Vector3f(x, y, z));
        return cell(p.x, p.y, p.z) >= 0;
    }

    /** Adds the blocks of it that touch a block of a piece with its middle at {@code p}, which is changed. */
    void near(Vector3f p, IntSet out) {
        if (at.distanceSquared(p) > (radius + 1.5f) * (radius + 1.5f)) return;
        in(p);
        float r = .75f / scale;
        for (int k = 0; k < 7; k++) {
            int c = cell(p.x + r * SX[k], p.y + r * SY[k], p.z + r * SZ[k]);
            if (c >= 0) out.add(c);
        }
    }

    private static final int[] SX = {0, 1, -1, 0, 0, 0, 0}, SY = {0, 0, 0, 1, -1, 0, 0}, SZ = {0, 0, 0, 0, 0, 1, -1};

    /** The load on one of its blocks, in weights as the support law counts: what bears less is broken. Its body and weight are made anew before the next tick. */
    boolean press(int cell, double load) {
        touches++;
        int x = cell % w, y = cell / w / d, z = cell / w % d;
        touched.add(x + .5f, y + .5f, z + .5f);
        Stuff s = cells[cell];
        if (s.form() == Stuff.Form.FIRM || load <= s.hold().crush()) return false;
        cells[cell] = null;
        broken.add(x + x0);
        broken.add(y + y0);
        broken.add(z + z0);
        changed = true;
        return true;
    }

    /** A piece of this weight changed its speed by {@code (x, y, z)} on it. */
    void struck(float weight, float x, float y, float z) {
        blows.sub(weight * x, weight * y, weight * z);
    }

    // read and written by the physics, which lives in a class loader and so in a package of its own

    public Vector3f at() {
        return at;
    }

    public Quaternionf turn() {
        return turn;
    }

    public Vector3f speed() {
        return speed;
    }

    public Vector3f mid() {
        return mid;
    }

    public float scale() {
        return scale;
    }

    public float mass() {
        return mass;
    }

    float radius() {
        return radius;
    }
}
