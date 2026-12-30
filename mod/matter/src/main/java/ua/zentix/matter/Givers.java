package ua.zentix.matter;

import java.util.ArrayList;
import java.util.List;

/**
 * Where matter came from, to tell whose cells give way ({@link Release#aside}): those nearer to the cloud of a source that gives way than to any other. By the bricks themselves it could not be told:
 * a brick beside another's took its right, and a launch's few passed theirs on along the whole trail.
 */
final class Givers {
    /** Sources nearer than this to one of their kind are one, m; and how many of each kind are remembered at most ({@link #crowd}): trails never crowd a blast out. */
    private static final float ONE = 8; private static final int MOST = 256;
    /** A cloud grows to about so many radii of its source (est.). */
    private static final float GROWS = 4;
    /** The matter of one that does not give way rises: so fast, m/s, up to so many radii of its source (est., a blast of 50 kg is 64 m high at 6 s and 96 m at 9 s). */
    private static final float RISES = 11, HIGH = 24;
    /** So long after a source last gave its cloud is told by it, s: a trail's is thin by then; another's stands for minutes. */
    private static final float TRAIL = 60, CLOUD = 600;

    /** The ground's height over a front's reach differs from that under its middle by so much of the reach, and by so much at most, m (est.). */
    private static final float SLOPE = .25f, HILLS = 100;

    private static final class Giver { float x, y, z, r, begun, given, tall, until; Object front; }

    /** A cloud is fresh so long after its event began, s ({@link Release#age}: a cloud that rises or drifts is a new giver every few seconds, and by its own beginning a minute's fire stayed fresh for two). */
    static final float FRESH = 60;
    /**
     * A fresh cloud counts by how much of the view it will fill: it is near if the radius known of it is so much of its distance (est.). Grown it is some eight such radii high ({@link #HIGH}, {@link #GROWS}), so a sixth of a radian: the
     * smallest blast's within 600 m, a burst of 15 kt within 50 km. By that distance for all alike a great burst two kilometres off was not near: it stood in the cells an evening's smoke had left, and had no cap.
     */
    private static final float SEEN = .02f;
    /** With a fresh cloud near, what is so many times farther off than it, and no nearer than so many m, gives way unless it is fresh too (est.). What a front lifted
     * gives way beside the eye as well: it lies over the whole land, and a blast in the dust of a burst had cells fifteen times wider than its own. */
    private static final float AFAR = 4, LEAST = 300;

    /** What is farther than so many m from every cloud that keeps its cells is old for sure, wherever it came from: a blast half a km off had the haze about it in cells of its own. */
    private static final float AROUND = 64;

    /** Some cloud is known no more, but its matter may still hang there, old for sure: without this nothing gave way ten minutes after the last source, and a blast had the cells the haze had left it. Till the air is clean. */
    boolean forgot;
    private final List<Giver> asides = new ArrayList<>(), others = new ArrayList<>();
    private float time;

    void add(Release s) {
        float r = GROWS * (float) Math.cbrt(s.volume()) * .6f, x = s.x() + mid(s.shape().ax(), s), y = s.y() + mid(s.shape().ay(), s), z = s.z() + mid(s.shape().az(), s);
        List<Giver> of = s.aside() ? asides : others;
        for (Giver g : of) { float off = square(g.x - x, g.y - y, g.z - z); if (off < ONE * ONE) {
            // it covers all it gave: a blast seven metres from an old fire was no fresh matter by its own place, was born in the cells of the old dust, sixteen times its own, and lost its throw
            g.r = Math.max(g.r, (float) Math.sqrt(off) + r); g.given = time; float until = time + FRESH - s.age(); if (until > time && !fresh(g)) g.begun = time; g.until = Math.max(g.until, until); return;
        } }
        Giver g = new Giver(); g.x = x; g.y = y; g.z = z; g.r = r; g.begun = g.given = time; g.until = time + FRESH - s.age(); of.add(g); crowd(of);
    }

    private static float mid(double along, Release s) { return s.shape().kind() == ua.zentix.matter.source.Shape.Kind.COLUMN ? (float) along / 2 : 0; }

    /**
     * Of too many trails the oldest makes room; of all else what is no longer fresh and farthest from the eye, for matter no known cloud is near gives way anyway. By age alone a burning city, whose
     * fires are new clouds every few metres of wind, crowded a blast beside the eye out within seconds. A front that still runs stays: it tells of itself anew each step, and would be fresh again.
     */
    private void crowd(List<Giver> of) {
        if (of.size() <= MOST) return; if (of == asides) { of.removeFirst(); return; }
        Giver out = null; float most = 0; boolean stale = false;
        for (Giver g : of) {
            if (g.front != null && time - g.given < RUNS) continue;
            boolean old = !fresh(g); if (stale && !old) continue;
            float d = far(g); if (out == null || old && !stale || d > most) { out = g; most = d; stale = old; }
        }
        of.remove(out); forgot = true;
    }
    /** A front that has not told of itself for so long is over, s. */
    private static final float RUNS = 1;

    /** The dust a front has lifted so far: a disc round ({@code x}, {@code z}) as wide as its {@code reach}, {@code top} high over the ground at {@code y}. */
    void front(Object front, float x, float y, float z, float reach, float top) {
        if (!(reach > 0)) return;
        Giver g = null; for (Giver o : others) if (o.front == front) g = o; if (g == null) for (Giver o : others) if (o.front == KEPT && Math.abs(o.r - reach - flat(o.x - x, o.z - z)) < .25f * o.r) { g = o; g.front = front; break; }
        if (g == null) { g = new Giver(); g.front = front; g.x = x; g.z = z; g.begun = g.given = time; g.until = time + FRESH; others.add(g); crowd(others); }
        float hills = Math.min(SLOPE * reach, HILLS); g.y = y - hills; g.tall = top + 2 * hills; g.given = time;
        g.r = reach + flat(g.x - x, g.z - z);       // what it lifted first has gone with the wind since
    }

    /** The wind carries what they gave. */
    void pass(float dt, float windX, float windZ) {
        time += dt; asides.removeIf(g -> time - g.given > TRAIL); forgot |= others.removeIf(g -> time - g.given > CLOUD);
        for (Giver g : asides) { g.x += windX * dt; g.z += windZ * dt; } for (Giver g : others) { g.x += windX * dt; g.z += windZ * dt; }
    }

    /** Whether nothing but what gives way is in the air. */
    boolean alone() { return others.isEmpty(); }

    @Override public String toString() { return asides.size() + " of " + (asides.size() + others.size()); }

    /** All that is known, for a kept state ({@code LabState}); a front is known again by how far it has come. */
    void write(java.io.DataOutput o) throws java.io.IOException {
        o.writeFloat(time); o.writeFloat(reach); o.writeInt(asides.size()); o.writeInt(others.size());
        for (List<Giver> of : List.of(asides, others)) for (Giver g : of) { for (float v : new float[]{g.x, g.y, g.z, g.r, g.begun, g.given, g.tall, g.until}) o.writeFloat(v); o.writeBoolean(g.front != null); }
    }
    void read(java.io.DataInput i) throws java.io.IOException {
        clear(); time = i.readFloat(); reach = i.readFloat(); int[] n = {i.readInt(), i.readInt()};
        for (int k = 0; k < 2; k++) for (int j = 0; j < n[k]; j++) {
            Giver g = new Giver(); g.x = i.readFloat(); g.y = i.readFloat(); g.z = i.readFloat(); g.r = i.readFloat(); g.begun = i.readFloat(); g.given = i.readFloat(); g.tall = i.readFloat(); g.until = i.readFloat(); g.front = i.readBoolean() ? KEPT : null; (k == 0 ? asides : others).add(g);
        }
    }
    private static final Object KEPT = new Object();

    void clear() { asides.clear(); others.clear(); fresh.clear(); beside.clear(); rest.clear(); forgot = false; time = 0; reach = 0; near = due = false; }

    /** From here on old matter of any source gives way, m from the eye; 0: none does. */
    private float reach, eyeX, eyeY, eyeZ; private boolean near;
    boolean yields() { return reach > 0; }
    /** A fresh cloud is near the eye. */
    boolean near() { return near; }
    void yielded() { reach = 0; }
    /** The old is still to take the wider cells on itself; and it has. */
    private boolean due; void handed() { due = false; }

    /**
     * Looks from the eye: from now on old matter gives way if a fresh cloud is near and there is such matter far behind it, or a front's anywhere. It goes on so till {@link #yielded}.
     * True: from here on the old is to take the wider cells on itself, for that began or a fresh cloud came near where there was none. A great burst's own smoke, as it grew old, gave way to what was still young of it and
     * did so for minutes, with nothing fresh near: by that beginning alone a strike two minutes after it was born in the old smoke's cells, and lay as a low heap. It is said until it is {@link #handed}.
     */
    boolean look(float x, float y, float z) {
        boolean gave = yields(), was = near; eyeX = x; eyeY = y; eyeZ = z; float d = Float.MAX_VALUE;
        for (Giver g : others) if (fresh(g) && g.front == null) { float o = (float) Math.sqrt(square(g.x - x, g.y - y, g.z - z)); if (g.r > SEEN * o) d = Math.min(d, Math.max(o - g.r, 0)); }
        near = d < Float.MAX_VALUE; if (near) begin(d); if (!yields()) return due = false;
        fresh.clear(); beside.clear(); rest.clear();
        for (Giver g : others) (fresh(g) ? fresh : g.front == null && far(g) < reach + AROUND ? beside : rest).add(g);
        return due = !gave || near && (due || !was);
    }

    /** The nearest fresh cloud's edge is {@code d} m from the eye. */
    private void begin(float d) {
        float to = Math.max(AFAR * d, LEAST); boolean any = forgot;
        for (Giver g : others) any |= !fresh(g) && (g.front != null || far(g) + 2 * g.r > to);
        if (any) reach = to;
    }

    /** Those {@link #far} asks, sorted at each look: hundreds of a city's fires for hundreds of bricks took milliseconds of a step. */
    private final List<Giver> fresh = new ArrayList<>(), beside = new ArrayList<>(), rest = new ArrayList<>();
    /** From the eye to the edge of a cloud, m. */
    private float far(Giver g) { return (float) Math.sqrt(square(g.x - eyeX, g.y - eyeY, g.z - eyeZ)) - g.r; }

    private boolean fresh(Giver g) { return time < g.until; }

    /** Whether matter in the box gives way for being old and far off, or a front's, while something fresh stands near. */
    boolean far(float x, float y, float z, float s, float t) {
        if (reach <= 0) return false;
        boolean close = square(out(x, eyeX, s), Math.max(Math.max(eyeY - y - t, y - eyeY), 0), out(z, eyeZ, s)) < reach * reach; float keeps = nearest(fresh, x, y, z, s, t, 0); if (close) keeps = Math.min(keeps, nearest(beside, x, y, z, s, t, 0));
        return keeps > AROUND || keeps > 0 && (nearest(rest, x, y, z, s, t, keeps) < keeps || !close && nearest(beside, x, y, z, s, t, keeps) < keeps);
    }

    /** How far the box is off the nearest of them, or off the first nearer than {@code enough}. */
    private float nearest(List<Giver> of, float x, float y, float z, float s, float t, float enough) {
        float least = Float.MAX_VALUE; for (Giver g : of) { least = Math.min(least, off(g, x, y, z, s, t)); if (least <= 0 || least < enough) break; } return least;
    }

    /** Whether matter in the box gives way. */
    boolean aside(float x, float y, float z, float s, float t) {
        if (asides.isEmpty()) return false;
        if (others.isEmpty()) return true;
        float other = Float.MAX_VALUE;
        for (Giver g : others) {
            other = Math.min(other, off(g, x, y, z, s, t));
            if (other == 0) return false;
        }
        for (Giver g : asides) if (off(g, x, y, z, s, t, 0) < other) return true;
        return false;
    }

    /** How far the box is off the cloud of one that does not give way. */
    private float off(Giver g, float x, float y, float z, float s, float t) { return g.front != null ? flat(g, x, y, z, s, t) : off(g, x, y, z, s, t, Math.min(RISES * (time - g.begun), HIGH / GROWS * g.r)); }

    /** How far the box is off the cloud of {@code g}, which reaches {@code high} over it. */
    private static float off(Giver g, float x, float y, float z, float s, float t, float high) {
        return Math.max((float) Math.sqrt(square(out(x, g.x, s), Math.max(Math.max(g.y - y - t, y - g.y - high), 0), out(z, g.z, s))) - g.r, 0);
    }

    /** The same for a front's disc. */
    private static float flat(Giver g, float x, float y, float z, float s, float t) {
        float wide = Math.max(flat(out(x, g.x, s), out(z, g.z, s)) - g.r, 0); return flat(wide, Math.max(Math.max(g.y - y - t, y - g.y - g.tall), 0));
    }

    private static float out(float from, float at, float wide) { return Math.max(Math.max(at - from - wide, from - at), 0); }
    private static float flat(float x, float y) { return (float) Math.sqrt(x * x + y * y); }
    private static float square(float x, float y, float z) { return x * x + y * y + z * z; }
}
