package ua.zentix.matter;

import java.util.ArrayList;
import java.util.List;

/**
 * Where matter came from, to tell whose cells give way ({@link Release#aside}): those nearer to the cloud of a source that gives way than to any other. By the bricks themselves it could not be told:
 * a brick beside another's took its right, and a launch's few passed theirs on along the whole trail.
 */
final class Givers {
    /** Sources nearer than this to one of their kind are one, m; and how many are remembered at most, the oldest go first. */
    private static final float ONE = 8; private static final int MOST = 512;
    /** A cloud grows to about so many radii of its source (est.). */
    private static final float GROWS = 4;

    private static final class Giver { float x, y, z, r; boolean aside; }

    private final List<Giver> all = new ArrayList<>();
    private int asides;

    void add(Release s) {
        float r = GROWS * (float) Math.cbrt(s.volume()) * .6f, x = s.x() + mid(s.shape().ax(), s), y = s.y() + mid(s.shape().ay(), s), z = s.z() + mid(s.shape().az(), s);
        for (Giver g : all) if (g.aside == s.aside() && square(g.x - x, g.y - y, g.z - z) < ONE * ONE) { g.r = Math.max(g.r, r); return; }
        Giver g = new Giver(); g.x = x; g.y = y; g.z = z; g.r = r; g.aside = s.aside(); all.add(g); if (g.aside) asides++;
        if (all.size() > MOST && all.removeFirst().aside) asides--;
    }

    private static float mid(double along, Release s) { return s.shape().kind() == ua.zentix.matter.source.Shape.Kind.COLUMN ? (float) along / 2 : 0; }

    /** The wind carries what they gave. */
    void pass(float dt, float windX, float windZ) { for (Giver g : all) { g.x += windX * dt; g.z += windZ * dt; } }

    @Override public String toString() { return asides + " of " + all.size(); }

    void clear() { all.clear(); asides = 0; }

    /** Whether matter in the box gives way. */
    boolean aside(float x, float y, float z, float s, float t) {
        if (asides == 0) return false;
        if (asides == all.size()) return true;
        float own = Float.MAX_VALUE, other = Float.MAX_VALUE;
        for (Giver g : all) {
            float d = (float) Math.sqrt(square(out(x, g.x, s), out(y, g.y, t), out(z, g.z, s)));
            d = Math.max(d - g.r, 0); if (g.aside) own = Math.min(own, d); else other = Math.min(other, d);
        }
        return own < other;
    }

    private static float out(float from, float at, float wide) { return Math.max(Math.max(at - from - wide, from - at), 0); }
    private static float square(float x, float y, float z) { return x * x + y * y + z * z; }
}
