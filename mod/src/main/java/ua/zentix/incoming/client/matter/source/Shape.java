package ua.zentix.incoming.client.matter.source;

/**
 * Where an emitter's matter is born at one instant: metres from the event's point, y up. It says where the cause acts, never what the
 * cloud looks like: the engine moves the matter from there.
 *
 * @param kind   geometry
 * @param x      centre (ball, disc, ring) or foot (column, jet), east
 * @param y      its height
 * @param z      its south
 * @param ax     column: vector from its foot to its end, m; jet: unit direction; others 0
 * @param ay     its vertical part
 * @param az     its south part
 * @param radius outer radius, m
 * @param inner  ring: inner radius, m; others 0
 * @param height disc and ring: layer thickness above y, m; ball: vertical half-axis, m (0: a sphere); others 0
 */
public record Shape(Kind kind, double x, double y, double z, double ax, double ay, double az, double radius, double inner, double height) {
    public enum Kind {
        /** Ball, or an ellipsoid upright. */
        BALL,
        /** Flat layer on the ground. */
        DISC,
        /** Layer between two radii, running along the ground. */
        RING,
        /** Cylinder along a segment (a flame, a piece of a motor's path). */
        COLUMN,
        /** Matter leaving a small mouth in one direction: a ball at the mouth, its push along the axis. */
        JET
    }

    public static Shape ball(double x, double y, double z, double radius) {
        return new Shape(Kind.BALL, x, y, z, 0, 0, 0, radius, 0, 0);
    }

    public static Shape disc(double x, double y, double z, double radius, double height) {
        return new Shape(Kind.DISC, x, y, z, 0, 0, 0, radius, 0, height);
    }

    public static Shape ring(double y, double inner, double outer, double height) {
        return new Shape(Kind.RING, 0, y, 0, 0, 0, 0, outer, inner, height);
    }

    public static Shape column(double x, double y, double z, double ax, double ay, double az, double radius) {
        return new Shape(Kind.COLUMN, x, y, z, ax, ay, az, radius, 0, 0);
    }

    public static Shape jet(double x, double y, double z, double dx, double dy, double dz, double radius) {
        return new Shape(Kind.JET, x, y, z, dx, dy, dz, radius, 0, 0);
    }

    /** Between this shape (f 0) and {@code o} (f 1) of the same kind. */
    Shape mix(Shape o, double f) {
        if (f <= 0) return this;
        if (f >= 1) return o;
        return new Shape(kind, x + (o.x - x) * f, y + (o.y - y) * f, z + (o.z - z) * f, ax + (o.ax - ax) * f, ay + (o.ay - ay) * f,
                az + (o.az - az) * f, radius + (o.radius - radius) * f, inner + (o.inner - inner) * f, height + (o.height - height) * f);
    }
}
