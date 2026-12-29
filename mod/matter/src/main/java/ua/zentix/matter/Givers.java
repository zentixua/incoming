package ua.zentix.matter;

import java.util.ArrayList;
import java.util.List;

/**
 * Where matter came from, to tell whose cells give way ({@link Release#aside}): those nearer to the cloud of a source that gives way than to any other. By the bricks themselves it could not be told:
 * a brick beside another's took its right, and a launch's few passed theirs on along the whole trail.
 */
final class Givers {
    /** Sources nearer than this to one of their kind are one, m; and how many of each kind are remembered at most, the oldest go first: trails never crowd a strike out. */
    private static final float ONE = 8; private static final int MOST = 256;
    /** A cloud grows to about so many radii of its source (est.). */
    private static final float GROWS = 4;
    /** The matter of one that does not give way rises: so fast, m/s, up to so many radii of its source (est., a Shahed's strike is 64 m high at 6 s and 96 m at 9 s). */
    private static final float RISES = 11, HIGH = 24;
    /** So long after a source last gave its cloud is told by it, s: a trail's is thin by then; another's stands for minutes. */
    private static final float TRAIL = 60, CLOUD = 600;

    /** The ground's height over a front's reach differs from that under its middle by so much of the reach, and by so much at most, m (est.). */
    private static final float SLOPE = .25f, HILLS = 100;

    private static final class Giver { float x, y, z, r, begun, given, tall; Object front; }

    private final List<Giver> asides = new ArrayList<>(), others = new ArrayList<>();
    private float time;

    void add(Release s) {
        float r = GROWS * (float) Math.cbrt(s.volume()) * .6f, x = s.x() + mid(s.shape().ax(), s), y = s.y() + mid(s.shape().ay(), s), z = s.z() + mid(s.shape().az(), s);
        List<Giver> of = s.aside() ? asides : others;
        for (Giver g : of) if (square(g.x - x, g.y - y, g.z - z) < ONE * ONE) { g.r = Math.max(g.r, r); g.given = time; return; }
        Giver g = new Giver(); g.x = x; g.y = y; g.z = z; g.r = r; g.begun = g.given = time; of.add(g);
        if (of.size() > MOST) of.removeFirst();
    }

    private static float mid(double along, Release s) { return s.shape().kind() == ua.zentix.matter.source.Shape.Kind.COLUMN ? (float) along / 2 : 0; }

    /** The wind carries what they gave. */
    /** The dust a front has lifted so far: a disc round ({@code x}, {@code z}) as wide as its {@code reach}, {@code top} high over the ground at {@code y}. */
    void front(Object front, float x, float y, float z, float reach, float top) {
        if (!(reach > 0)) return;
        Giver g = null; for (Giver o : others) if (o.front == front) g = o;
        if (g == null) { g = new Giver(); g.front = front; g.x = x; g.z = z; g.begun = time; others.add(g); if (others.size() > MOST) others.removeFirst(); }
        float hills = Math.min(SLOPE * reach, HILLS); g.y = y - hills; g.tall = top + 2 * hills; g.given = time;
        g.r = reach + (float) Math.hypot(g.x - x, g.z - z);       // what it lifted first has gone with the wind since
    }

    void pass(float dt, float windX, float windZ) {
        time += dt; asides.removeIf(g -> time - g.given > TRAIL); others.removeIf(g -> time - g.given > CLOUD);
        for (Giver g : asides) { g.x += windX * dt; g.z += windZ * dt; } for (Giver g : others) { g.x += windX * dt; g.z += windZ * dt; }
    }

    /** Whether nothing but what gives way is in the air. */
    boolean alone() { return others.isEmpty(); }

    @Override public String toString() { return asides.size() + " of " + (asides.size() + others.size()); }

    void clear() { asides.clear(); others.clear(); time = 0; }

    /** Whether matter in the box gives way. */
    boolean aside(float x, float y, float z, float s, float t) {
        if (asides.isEmpty()) return false;
        if (others.isEmpty()) return true;
        float other = Float.MAX_VALUE;
        for (Giver g : others) {
            other = Math.min(other, g.front != null ? flat(g, x, y, z, s, t) : off(g, x, y, z, s, t, Math.min(RISES * (time - g.begun), HIGH / GROWS * g.r)));
            if (other == 0) return false;
        }
        for (Giver g : asides) if (off(g, x, y, z, s, t, 0) < other) return true;
        return false;
    }

    /** How far the box is off the cloud of {@code g}, which reaches {@code high} over it. */
    private static float off(Giver g, float x, float y, float z, float s, float t, float high) {
        return Math.max((float) Math.sqrt(square(out(x, g.x, s), Math.max(Math.max(g.y - y - t, y - g.y - high), 0), out(z, g.z, s))) - g.r, 0);
    }

    /** The same for a front's disc. */
    private static float flat(Giver g, float x, float y, float z, float s, float t) {
        float wide = Math.max((float) Math.hypot(out(x, g.x, s), out(z, g.z, s)) - g.r, 0); return (float) Math.hypot(wide, Math.max(Math.max(g.y - y - t, y - g.y - g.tall), 0));
    }

    private static float out(float from, float at, float wide) { return Math.max(Math.max(at - from - wide, from - at), 0); }
    private static float square(float x, float y, float z) { return x * x + y * y + z * z; }
}
