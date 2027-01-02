package ua.zentix.matter;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Shape;

import java.nio.ByteBuffer;

/**
 * What one cause gives to the air during one step: whole amounts and the place they are born in, engine space. The GPU shares the
 * amounts over the open air of the shape in sight of its middle, so a step adds exactly them at any cell size.
 *
 * @param roofed born in a building: the ground is where the event stands, not the first floor under a cell, which may be the roof
 * @param aside  its matter's cells give way to all other matter's ({@link Matter.Event#aside})
 * @param age    how long ago its event began, s ({@link Givers#FRESH}); for ever: a burst's that goes on
 */
public record Release(float x, float y, float z, Shape shape, Amounts amounts, float uneven, int seed, Dust dust, boolean roofed, boolean aside, float age) {
    public Release(float x, float y, float z, Shape shape, Amounts amounts, float uneven, int seed, Dust dust, boolean roofed) { this(x, y, z, shape, amounts, uneven, seed, dust, roofed, false, 0); }

    static final int BYTES = 112;
    /** Place in it of the height over which nothing stands in its reach ({@link Touch#clear}): known when the bricks are. */
    static final int CLEAR = BYTES - 4;

    /** What {@code e}, whose event stands at ({@code x}, {@code y}, {@code z}), releases from age {@code from} to {@code until}; null: nothing. */
    public static Release of(Emitter e, double x, double y, double z, double from, double until) {
        Amounts a = e.released(from, until);
        if (a.isNone()) return null;
        Shape s = e.shape(.5 * (Math.max(from, e.start()) + Math.min(until, e.end())));
        return new Release((float) (x + s.x()), (float) (y + s.y()), (float) (z + s.z()), s, a, (float) e.uneven(), (int) e.seed(), e.dust(), false);
    }

    /**
     * The same where a ball rises from its burst at ({@code ax}, {@code ay}, {@code az}): a roof on the way holds it on the burst's side, or a
     * room's smoke would be born beyond it. Once the roof is gone, the ball goes on.
     */
    Release held(MatterBlocks blocks, double ax, double ay, double az) {
        if (shape.kind() != Shape.Kind.BALL) return this;
        // a middle just inside the ground is seen from above it
        int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
        double top = blocks.full(bx, by, bz) && !blocks.full(bx, by + 1, bz) ? by + 1.01 : y;
        if (blocks.rises(ax, ay, az, x, top, z)) return this;
        double dx = x - ax, dy = top - ay, dz = z - az, len = Math.sqrt(dx * dx + dy * dy + dz * dz), way = blocks.way(ax, ay, az, x, top, z);
        double k = Math.max(way - .5, .5 * way) / len;
        return new Release((float) (ax + k * dx), (float) (ay + k * dy), (float) (az + k * dz), shape, amounts, uneven, seed, dust, roofed, aside, age);
    }

    /** The same without its gas and its push: it waited until they were gone. */
    Release spent() { Amounts a = amounts; return new Release(x, y, z, shape, new Amounts(a.soot(), a.fine(), a.coarse(), a.mist(), a.grains(), a.heat(), 0, 0, 0, 0, 0), uneven, seed, dust, roofed, aside, age); }

    /** What {@code more} gives, given here too. */
    Release with(Release more) { return new Release(x, y, z, shape, amounts.plus(more.amounts), uneven, seed, dust, roofed, aside, age); }

    Release roof() { return new Release(x, y, z, shape, amounts, uneven, seed, dust, true, aside, age); }

    Release giving() { return aside ? this : new Release(x, y, z, shape, amounts, uneven, seed, dust, roofed, true, age); }
    /** The same of an event that began long ago. */
    Release aged() { return aged(Float.POSITIVE_INFINITY); }
    /** The same {@code age} s after its event began. */
    Release aged(float age) { return new Release(x, y, z, shape, amounts, uneven, seed, dust, roofed, aside, age); }

    /**
     * The same with {@code more} m³ of new gas; less than nothing takes it away. A closed room has no place for gas, and a flow that cannot
     * leave would multiply the matter: it waits for the walls to break.
     */
    Release vented(double more) {
        Amounts a = amounts;
        return new Release(x, y, z, shape, new Amounts(a.soot(), a.fine(), a.coarse(), a.mist(), a.grains(), a.heat(), a.gas() + more, a.pushX(), a.pushY(), a.pushZ(), a.outward()), uneven, seed, dust, roofed, aside, age);
    }

    /**
     * Speed of a burst's gas in the openings it leaves by, m/s (est.). A big burst's gas of a second through one door went at 1000 to 2900 m/s, and the solver made matter of it
     * (lab, scene door); the walls of a house break long before its rooms could empty through a door.
     */
    static final double VENT = 100;
    /**
     * The same for a fire, m/s (est.): what burns on and on holds no pressure, windows and doors give way at some hundred Pa. What finds no way out at that speed cools in the room and does not wait.
     */
    static final double BREATH = 30;
    /** Seconds over which the gas that waited comes once there is room, and those in which it cools and shrinks meanwhile (est.). */
    static final double LEAVES = 1, COOLS = 4;
    /** Less gas waiting than this, m³, is forgotten. */
    static final double NONE = 1;

    /**
     * The most that what a burst has given may come to in the mean over the air its place sees, m² of any matter or m⁴/s² of heat a cubic metre: a part of what a cell can say (a half float, 65504): fast air takes that of six cells over a face, and it
     * does not lie evenly (est.). A charge of 250 kg with 400 kg of fuel
     * comes to 3400 in a room of 75 m³, 96 t in the open crater to 100.
     */
    static final double DENSE = 65504 / 16.;
    /** So long after a burst its walls have gone or stay, s (est.): the server counts a strong charge beside its ticks and hands the blocks over as the front goes. */
    static final double OPENS = 1.5;

    /**
     * How much of what a burst has given by now has room at its place, 0..1. Into a nook in the rock 100 t gave all their smoke and heat before a block of it was gone: more than its cells can say, on a card infinity and then no number, which went on
     * from cell to cell. All the smoke there was gone and the air ran at 1700 to 10000 m/s for minutes. So nothing of it comes before there is room; what stays shut takes what it can hold, and the rest is lost in the rock.
     */
    static double room(MatterBlocks blocks, double x, double y, double z, Amounts given) {
        double wants = 0; for (double k : kinds(given)) wants = Math.max(wants, k / DENSE);
        return wants <= NONE ? 1 : Math.min(blocks.room(x, y, z, Math.max(3 * Math.cbrt(wants), 1), wants) / wants, 1);
    }

    /** The kinds that a cell holds a number of each. */
    private static double[] kinds(Amounts a) { return new double[] {a.soot(), a.fine(), a.coarse(), a.mist(), a.grains(), Math.abs(a.heat())}; }

    /**
     * How much of what still comes of {@code all} a place takes that has room for {@code room} of it and was given {@code was} before: together no more than it can hold. By the room alone a shut nook in the rock had its fill twice, and where the air drove
     * it together a cell lost what is more than it can say: 7 % of its soot.
     */
    static double rest(double room, Amounts all, Amounts was) {
        double[] a = kinds(all), w = kinds(was); double holds = 0, share = 1; for (double k : a) holds = Math.max(holds, room * k);
        for (int i = 0; i < a.length; i++) if (a[i] > w[i]) share = Math.min(share, (holds - w[i]) / (a[i] - w[i]));
        return Math.max(share, 0);
    }

    /** How a source stands in its room: {@code walls} ways end at a wall ({@link MatterBlocks#walls}), its gas comes {@code far} m ({@link #far}); {@code breath}: a piece of what goes on for long ({@link Matter.Event#piece}); {@code aside}, {@code age}: as its releases have them, for the gas that waited is as old as the event. */
    record Room(int walls, double far, boolean breath, boolean aside, float age) {}

    /** How far from a place under a roof the gas given there reaches, m: as far its walls are looked for. By {@link MatterBlocks#HALL} alone a cave 40 m wide was the field, and all gas of 10 t came out of its one hole at once, at 2800 m/s. */
    static double far(double gas) { return Math.max(MatterBlocks.HALL, FILLS * Math.cbrt(3 * Math.max(gas, 0) / (2 * Math.PI))); }
    /** So many radii of the half ball that gas fills (est.): a cave is seldom round. */
    private static final double FILLS = 1.5;

    /**
     * What a source standing at the place gives, on its side of the walls. New gas leaves only as fast as the openings let it, whoever else gives there in this step ({@link Vents}); what cannot waits, and comes from the place once they are
     * wider, also when the source gives nothing any more.
     *
     * @param pent gas that waits, m³
     * @param dt   length of the step, s
     * @return the gas that waits now
     */
    static double indoors(java.util.List<Release> in, MatterBlocks blocks, Room room, double x, double y, double z, double pent, double dt, Vents vents) {
        boolean inside = room.walls >= MatterBlocks.INSIDE;
        in.replaceAll(r -> { Release h = r.held(blocks, x, y, z); return inside ? h.roof() : h; });
        double fresh = 0; for (Release r : in) fresh += Math.max(r.amounts.gas(), 0);
        double old = pent > NONE ? pent * Math.min(dt / LEAVES, 1) : 0, wants = fresh + old, each = (room.breath ? BREATH : VENT) * dt;      // m³ a m²
        if (wants <= 0) return 0;
        double most = wants;
        if (room.walls == MatterBlocks.WAYS) most = 0;
        else if (inside || wants > 2 * each) {
            double from = blocks.above(x, y, z), taken = inside ? vents.taken(blocks, x, from, z, room.far) : 0;
            most = each * Math.max(blocks.opening(x, y, z, wants / each + taken, room.far) - taken, 0); if (inside) vents.take(x, from, z, Math.min(wants, most) / each);
        }
        double now = Math.min(fresh, most), late = Math.min(old, most - now);
        if (now < fresh) for (int i = 0; i < in.size(); i++) { double g = in.get(i).amounts.gas(); if (g > 0) in.set(i, in.get(i).vented(g * (now / fresh - 1))); }
        if (late > 0) {
            // so wide that the solver takes it in one part of a step (MatterEngine.parts)
            double r = Math.max(Math.cbrt(2 * late), 1.5);
            Release gas = new Release((float) x, (float) (y + 1), (float) z, Shape.ball(0, 0, 0, r), Amounts.NONE, 0, 0, ua.zentix.matter.source.Dust.EARTH, inside, room.aside, room.age).vented(late);
            in.add(gas.held(blocks, x, y, z));
        }
        return room.breath ? 0 : fresh - now + (pent > NONE ? pent - late : 0) * Math.exp(-dt / COOLS);
    }

    /**
     * What {@code e} gives in {@code real} s of the air's time while its own clock goes from age {@code from} to {@code until}: its rate then,
     * for the real time. A clock running faster burns the source out sooner and makes it no stronger. Null: nothing.
     */
    public static Release of(Emitter e, double x, double y, double z, double from, double until, double real) {
        Release r = until > from ? of(e, x, y, z, from, until) : null;
        return r == null ? null : r.times(real / (until - from));
    }

    /** The same for a burst alone in its room, with the walls counted now. */
    static double indoors(java.util.List<Release> in, MatterBlocks blocks, double x, double y, double z, double pent, double dt, float age) { return in.isEmpty() && pent <= NONE ? 0 : indoors(in, blocks, new Room(blocks.walls(x, y, z), MatterBlocks.HALL, false, false, age), x, y, z, pent, dt, new Vents()); }

    /**
     * {@code all} with those that are one place in the air given as one: a ring of lobes that has not opened yet is as many times the same ball, and each asks every cell in
     * its reach for a way to its middle.
     */
    static java.util.List<Release> joined(java.util.List<Release> all) {
        record Place(float x, float y, float z, Shape.Kind kind, double ax, double ay, double az, double radius, double inner, double height, float uneven, int seed, Dust dust, boolean roofed, boolean aside, float age) {}
        java.util.Map<Place, Release> of = new java.util.LinkedHashMap<>();
        for (Release r : all) {
            Shape s = r.shape; boolean even = r.uneven <= 0;      // an even one has no lumps for its seed to place
            of.merge(new Place(r.x, r.y, r.z, s.kind(), s.ax(), s.ay(), s.az(), s.radius(), s.inner(), s.height(), even ? 0 : r.uneven, even ? 0 : r.seed, r.dust, r.roofed, r.aside, r.age), r,
                    (a, b) -> new Release(a.x, a.y, a.z, a.shape, a.amounts.plus(b.amounts), a.uneven, a.seed, a.dust, a.roofed, a.aside, a.age));
        }
        return of.size() == all.size() ? all : new java.util.ArrayList<>(of.values());
    }

    boolean layer() { return shape.kind() == Shape.Kind.DISC || shape.kind() == Shape.Kind.RING; }

    /** The same in {@code k} times the room, about the same middle; not for a {@link #layer}. */
    Release roomier(double k) {
        boolean column = shape.kind() == Shape.Kind.COLUMN; double by = column ? Math.sqrt(k) : Math.cbrt(k);
        Shape s = new Shape(shape.kind(), shape.x(), shape.y(), shape.z(), shape.ax(), shape.ay(), shape.az(), by * shape.radius(), shape.inner(), by * shape.height());
        return new Release(x, y, z, s, amounts, uneven, seed, dust, roofed, aside, age);
    }

    Release times(double k) { return new Release(x, y, z, shape, amounts.times(k), uneven, seed, dust, roofed, aside, age); }

    /**
     * What a step of many seconds, {@code dt}, gives, where it is by the end of that: along the way the wind has taken it since, as high as its plume stands there ({@link #fitted}; in air as {@code stable} as the engine's, 1/s², no higher than Briggs' last rise).
     * Left at its source all the heat of the step was in one place, and drove jets of hundreds of m/s. What is wider than that way, or stands under a roof, stays where it is. Of gas and pushes nothing is left by then.
     */
    Release along(MatterBlocks blocks, double dt, double windX, double windZ, double stable) {
        double u = Math.max(Math.hypot(windX, windZ), .5), x = u * dt, r = shape.radius(), flux = Math.max(amounts.heat(), 0) / dt / Math.PI;
        Amounts left = new Amounts(amounts.soot(), amounts.fine(), amounts.coarse(), amounts.mist(), amounts.grains(), amounts.heat(), 0, 0, 0, 0, 0); Release here = new Release(this.x, y, z, shape, left, uneven, seed, dust, roofed, aside, age); if (roofed || 2 * r >= x) return here;
        double up = Math.min(1.6 * Math.cbrt(flux) * Math.pow(x, 2 / 3.) / u, 2.6 * Math.cbrt(flux / (u * stable))), wide = Math.max(r, .3 * up), ax = x * windX / u, az = x * windZ / u;
        if (!blocks.open(this.x, y + .5, z, this.x, y + up, z) || !blocks.open(this.x, y + .5, z, this.x + ax, y + up, z + az)) return here;
        return new Release(this.x, y, z, Shape.column(shape.x(), shape.y(), shape.z(), ax, Math.max(up, shape.ay()), az, wide), left, uneven, seed, dust, false, aside, age);
    }

    /**
     * What a step of {@code dt} s gives, born in cells {@code across} m wide in the wind {@code windX}, {@code windZ}. A hot place narrower than a cell would warm
     * all of the lowest one a little and creep along the ground. Its plume is known: at x m downwind it stands
     * 1.6·F^⅓·x^⅔/u high and .6 of that is its half-width (Briggs 1975), F its buoyancy a second over π, u the wind. So its smoke is given along that way, up
     * to where it is as wide as five cells, at most twelve cells downwind (a weak one
     * that creeps even so is left as it is, and one with a roof over that way too): the solver spreads a thinner one to that width, and it hardly rises (measured: over
     * 3.6 MW it stood 9.6 m high after 26 s in cells of 4 m, 18.7 m in cells of 1 m; given so, 16.4 m in cells of 4 m). What stands x m down the way has risen for x/u s: it gets the push its heat
     * gave it in that time, in the mean over the way half of the last.
     */
    Release fitted(MatterBlocks blocks, double across, double dt, double windX, double windZ) {
        if (shape.kind() != Shape.Kind.COLUMN || shape.ax() != 0 || shape.az() != 0 || !(amounts.heat() > 0) || 2 * shape.radius() >= across || shape.ay() <= 0) return this;
        // no more gas than its warmth makes, and no push: a plume, not a jet
        if (amounts.gas() > amounts.heat() / 9 || amounts.pushX() != 0 || amounts.pushY() != 0 || amounts.pushZ() != 0) return this;
        double u = Math.max(Math.hypot(windX, windZ), .5), rise = 1.6 * Math.cbrt(amounts.heat() / dt / Math.PI) / u;
        double x = Math.min(Math.pow(2.5 * across / .6 / rise, 1.5), 12 * across), up = rise * Math.pow(x, 2 / 3.);
        if (up <= Math.max(shape.ay(), x >= 12 * across ? 2 * across : 0)) return this;
        double foot = y + .5;
        if (!blocks.open(this.x, foot, z, this.x, y + up, z) || !blocks.open(this.x, foot, z, this.x + x * windX / u, y + up, z + x * windZ / u)) return this;
        return new Release(this.x, y, z, Shape.column(shape.x(), shape.y(), shape.z(), x * windX / u, up, x * windZ / u, shape.radius()),
                amounts.plus(Amounts.push(0, .5 * amounts.heat() * x / u, 0)), uneven, seed, dust, roofed, aside, age);
    }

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
    float volume() {
        double h = .1, r = Math.max(shape.radius(), h);
        return (float) switch (shape.kind()) {
            case BALL, JET -> 4.19 * r * r * r;
            case DISC, RING -> Math.PI * (r * r - shape.inner() * shape.inner()) * Math.max(shape.height(), h);
            case COLUMN -> Math.PI * r * r * (Math.sqrt(shape.ax() * shape.ax() + shape.ay() * shape.ay() + shape.az() * shape.az()) + r);
        };
    }

    /** @param born width of the cells it is made for, m */
    void write(ByteBuffer b, float born) {
        b.putFloat(x).putFloat(y).putFloat(z).putFloat((float) shape.radius());
        b.putFloat((float) shape.ax()).putFloat((float) shape.ay()).putFloat((float) shape.az()).putInt(shape.kind().ordinal());
        b.putFloat((float) amounts.soot()).putFloat((float) amounts.fine()).putFloat((float) amounts.coarse()).putFloat((float) amounts.heat());
        double d = amounts.fine() + amounts.coarse() + amounts.grains() * dust.damp();
        b.putFloat((float) amounts.mist()).putFloat((float) amounts.grains()).putFloat((float) (d * dust.red())).putFloat((float) (d * dust.blue()));
        b.putFloat((float) amounts.pushX()).putFloat((float) amounts.pushY()).putFloat((float) amounts.pushZ()).putFloat((float) amounts.outward());
        b.putFloat((float) shape.inner()).putFloat((float) shape.height()).putFloat(uneven).putInt(seed);
        b.putFloat((float) amounts.gas()).putFloat(born).putFloat(!roofed ? 0 : age == Float.POSITIVE_INFINITY ? 2 : 1).putFloat(Float.POSITIVE_INFINITY);
    }
}
