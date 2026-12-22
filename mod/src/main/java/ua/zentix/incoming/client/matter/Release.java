package ua.zentix.incoming.client.matter;

import ua.zentix.incoming.client.matter.source.Amounts;
import ua.zentix.incoming.client.matter.source.Emitter;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.Shape;

import java.nio.ByteBuffer;

/**
 * What one cause gives to the air during one step: whole amounts and the place they are born in, engine space. The GPU shares the
 * amounts over the open air of the shape in sight of its middle, so a step adds exactly them at any cell size.
 */
public record Release(float x, float y, float z, Shape shape, Amounts amounts, float uneven, int seed, Ground dust) {
    static final int BYTES = 112;

    /** What {@code e}, whose event stands at ({@code x}, {@code y}, {@code z}), releases from age {@code from} to {@code until}; null: nothing. */
    public static Release of(Emitter e, double x, double y, double z, double from, double until) {
        Amounts a = e.released(from, until);
        if (a.isNone()) return null;
        Shape s = e.shape(.5 * (Math.max(from, e.start()) + Math.min(until, e.end())));
        return new Release((float) (x + s.x()), (float) (y + s.y()), (float) (z + s.z()), s, a, (float) e.uneven(), (int) e.seed(), e.dust());
    }

    /**
     * The same where a ball moves away from its burst at ({@code ax}, {@code ay}, {@code az}): a full block on the way holds it on the burst's
     * side, or a room's smoke would be born beyond its roof. Once the block is gone, the ball goes on.
     */
    Release held(MatterBlocks blocks, double ax, double ay, double az) {
        if (shape.kind() != Shape.Kind.BALL) return this;
        // a middle just inside the ground is seen from above it
        int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
        double top = blocks.full(bx, by, bz) && !blocks.full(bx, by + 1, bz) ? by + 1.01 : y;
        double dx = x - ax, dy = top - ay, dz = z - az, len = Math.sqrt(dx * dx + dy * dy + dz * dz), way = blocks.way(ax, ay, az, x, top, z);
        if (way == Double.POSITIVE_INFINITY) return this;
        double k = Math.max(way - .5, .5 * way) / len;
        return new Release((float) (ax + k * dx), (float) (ay + k * dy), (float) (az + k * dz), shape, amounts, uneven, seed, dust);
    }

    /** The same without new gas: a closed room has no place for it, and a flow that cannot leave would multiply the matter. */
    Release airless() {
        Amounts a = amounts;
        return a.gas() == 0 ? this : new Release(x, y, z, shape, new Amounts(a.soot(), a.fine(), a.coarse(), a.mist(), a.grains(), a.heat(), 0, a.pushX(), a.pushY(), a.pushZ(), a.outward()), uneven, seed, dust);
    }

    /**
     * What {@code e} gives in {@code real} s of the air's time while its own clock goes from age {@code from} to {@code until}: its rate then,
     * for the real time. A clock running faster burns the source out sooner and makes it no stronger. Null: nothing.
     */
    public static Release of(Emitter e, double x, double y, double z, double from, double until, double real) {
        Release r = until > from ? of(e, x, y, z, from, until) : null;
        return r == null ? null : r.times(real / (until - from));
    }

    Release times(double k) { return new Release(x, y, z, shape, amounts.times(k), uneven, seed, dust); }

    /** Farthest the shape reaches from its place: x0 y0 z0 x1 y1 z1. */
    void box(float[] b) {
        float r = (float) shape.radius() * (shape.kind() == Shape.Kind.BALL ? 1.35f : 1), up = shape.kind() == Shape.Kind.DISC || shape.kind() == Shape.Kind.RING ? (float) shape.height() : shape.height() > 0 ? (float) shape.height() : r;
        float down = shape.kind() == Shape.Kind.DISC || shape.kind() == Shape.Kind.RING ? 0 : up;
        boolean column = shape.kind() == Shape.Kind.COLUMN;
        float ax = column ? (float) shape.ax() : 0, ay = column ? (float) shape.ay() : 0, az = column ? (float) shape.az() : 0;
        b[0] = x - r + Math.min(ax, 0); b[1] = y - down + Math.min(ay, 0); b[2] = z - r + Math.min(az, 0);
        b[3] = x + r + Math.max(ax, 0); b[4] = y + up + Math.max(ay, 0); b[5] = z + r + Math.max(az, 0);
    }

    /** Volume of the shape, m³. */
    float volume() { return volume(.1); }

    /** Volume of cells {@code h} m wide the shape covers at least: it is never born narrower than a cell. */
    private float volume(double h) {
        double r = Math.max(shape.radius(), h);
        return (float) switch (shape.kind()) {
            case BALL, JET -> 4.19 * r * r * r;
            case DISC, RING -> Math.PI * (r * r - shape.inner() * shape.inner()) * Math.max(shape.height(), h);
            case COLUMN -> Math.PI * r * r * (Math.sqrt(shape.ax() * shape.ax() + shape.ay() * shape.ay() + shape.az() * shape.az()) + r);
        };
    }

    /** @param cell volume of the cells it is born in, m³ */
    void write(ByteBuffer b, float cell) {
        b.putFloat(x).putFloat(y).putFloat(z).putFloat((float) shape.radius());
        b.putFloat((float) shape.ax()).putFloat((float) shape.ay()).putFloat((float) shape.az()).putInt(shape.kind().ordinal());
        b.putFloat((float) amounts.soot()).putFloat((float) amounts.fine()).putFloat((float) amounts.coarse()).putFloat((float) amounts.heat());
        // presentation: thrown soil is damp, darker than its dry dust
        double d = amounts.fine() + amounts.coarse() + amounts.grains() * (dust == Ground.WATER ? 1 : 0.6);
        b.putFloat((float) amounts.mist()).putFloat((float) amounts.grains()).putFloat((float) (d * dust.matter.r)).putFloat((float) (d * dust.matter.b));
        b.putFloat((float) amounts.pushX()).putFloat((float) amounts.pushY()).putFloat((float) amounts.pushZ()).putFloat((float) amounts.outward());
        b.putFloat((float) shape.inner()).putFloat((float) shape.height()).putFloat(uneven).putInt(seed);
        b.putFloat((float) amounts.gas()).putFloat(1e8f / Math.max(volume(Math.cbrt(cell)), 8 * cell)).putFloat(0).putFloat(0);
    }
}
