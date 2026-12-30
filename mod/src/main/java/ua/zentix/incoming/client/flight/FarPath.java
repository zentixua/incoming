package ua.zentix.incoming.client.flight;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.entity.ArrivalQueue;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.entity.Playout;
import ua.zentix.incoming.net.S2C;

import java.util.ArrayList;
import java.util.List;

/**
 * A far flight as shown: its packets ({@link S2C.FarFlights}), each of a server tick, played out by the clock of the client's entities ({@link Playout}), one place a
 * client tick. So a flight passes from entity to packets and back on one clock, what flies side by side stays so, and packets that come unevenly show no stand and no jump.
 * <p>
 * Between two packets it goes by a cubic through both places with both speeds; past the last one on at its speed and the turn or thrust the last two tell of, never past its
 * target. What a prediction was wrong by is made up little by little.
 * <p>
 * Its end lies on the same clock: it flies on to where it was hit or burst, and what is shown of that waits for it ({@link FlightTracks#landed}).
 */
final class FarPath {
    /** A far packet is of the tick it was sent in, an entity's place of the one before: a tick more behind it, and both are shown at one moment. */
    private static final double FRESH = 1;
    /** Ticks past the last packet over which it goes on with the last turn or thrust; then straight. */
    private static final double TURNS = 4;
    /** Two packets farther apart than this, ticks, tell nothing of a turn between them. */
    private static final double APART = 8;
    /** Its line passes its target nearer than this, blocks: it is about to hit it. */
    private static final double HITS = 8;
    /** Farther than this from where its packets have it, blocks, it was moved by the server: shown there at once ({@code ArrivalQueue}). */
    private static final double JUMP = 64;
    /** Its end is waited for at most so many ticks: farther behind it is drawn there at once. */
    static final double WAIT = 10;

    /** Step of the search for the moment at which it was where it is drawn, ticks. */
    private static final double LOOK = 0.25;

    /** What a packet told, and its server tick. */
    private record Node(double tick, S2C.FarFlight f) {}

    private final Playout clock = new Playout();
    /** Packets round the moment shown and later ones. */
    private final List<Node> nodes = new ArrayList<>();
    /** Server ticks heard of since the last client tick, and the last one: between packets one is taken as heard each tick, as many as the next is away. */
    private double came, newest;
    private boolean news;
    /** Client ticks since its last packet. */
    private int quiet;
    private int patience = FlightTracks.STALE;
    /** From its path to where it is drawn: blocks and degrees. */
    private Vec3 off = Vec3.ZERO;
    private float yawOff, pitchOff, rollOff;
    /** Where it ends, server ticks; infinite: not known. */
    private double end = Double.POSITIVE_INFINITY;
    private boolean gone;
    /** As shown in the last client tick. */
    @Nullable
    private S2C.FarFlight drawn;

    private FarPath() {}

    /** It begins with packet {@code f} of server tick {@code tick}. */
    private static FarPath first(double tick, S2C.FarFlight f) {
        FarPath p = new FarPath();
        p.newest = tick;
        p.came = 1;
        p.news = true;
        p.nodes.add(new Node(tick, f));
        return p;
    }

    /**
     * It was an entity of the client till now: on by that one's clock, from where it was drawn last ({@code from}), {@code since} ticks after its last own tick (none, unless the
     * packet came apart from the entity's end).
     */
    static FarPath of(double tick, S2C.FarFlight f, ArrivalQueue arrivals, S2C.FarFlight from, long since) {
        ArrivalQueue.Sample last = arrivals.latest();
        if (last == null || Double.isNaN(arrivals.shown())) return of(tick, f, null);
        FarPath p = first(tick, f);
        double v2 = f.velocity().lengthSqr();
        // the server ticks from the entity's last place to the packet: one, as a rule
        double on = v2 < 1e-6 ? 1 : Math.clamp(Math.round(f.pos().subtract(last.x(), last.y(), last.z()).dot(f.velocity()) / v2), 0, WAIT);
        p.clock.share(arrivals.clock());
        p.clock.show(tick - on - (arrivals.newest() - arrivals.shown()) + since * p.clock.rate());
        p.came = arrivals.arrived() + on;
        p.drawn = from;
        if (p.clock.shown() < tick - 0.5) p.nodes.addFirst(new Node(p.clock.shown(), from));
        p.setOff();
        return p;
    }

    /** The client had nothing of it: on by the clock of what flies near it ({@code beside}), else by its own, and not from before it left its launcher. */
    static FarPath of(double tick, S2C.FarFlight f, @Nullable FarPath beside) {
        FarPath p = first(tick, f);
        double at = tick - keeps(f);
        if (beside != null) {
            p.clock.share(beside.clock);
            if (Math.abs(tick - beside.clock.shown()) <= WAIT) at = beside.clock.shown();
        }
        p.clock.show(FlightPhase.byId(f.phase()).launching() ? Math.max(at, tick - f.phaseAge()) : at);
        return p;
    }

    /** Ticks it keeps behind its packets. */
    private static double keeps(S2C.FarFlight f) {
        return Playout.lag(FlightPhase.byId(f.phase()) == FlightPhase.TERMINAL) + FRESH;
    }

    private Node last() {
        return nodes.getLast();
    }

    /** Server tick of its last packet. */
    double heard() {
        return last().tick;
    }

    double shown() {
        return clock.shown();
    }

    @Nullable
    S2C.FarFlight drawn() {
        return drawn;
    }

    /** Packet {@code f} of server tick {@code tick}. */
    void hear(double tick, S2C.FarFlight f) {
        if (tick <= last().tick || tick > end) return;
        add(tick, f);
        if (f.ended()) end = tick;
        gone = false;
        news = true;
    }

    private void add(double tick, S2C.FarFlight f) {
        came += Math.max(0, tick - newest);
        newest = Math.max(newest, tick);
        nodes.add(new Node(tick, f));
        setOff();
    }

    /**
     * What has come changes the path, not the place it is drawn at. One that stood as far as was known and has flown since is not off its path but late on it: its clock goes
     * back to where it stood and makes that up at its own pace.
     */
    private void setOff() {
        if (drawn == null) return;
        S2C.FarFlight is = at(clock.shown());
        double far = drawn.pos().distanceTo(is.pos());
        if (far > is.velocity().length() / 2) {
            double shown = clock.shown();
            for (double t = shown - LOOK; t >= shown - WAIT; t -= LOOK) {
                S2C.FarFlight then = at(t);
                double d = drawn.pos().distanceTo(then.pos());
                if (d >= far - 1e-3) continue;
                far = d;
                is = then;
                clock.show(t);
            }
        }
        off = drawn.pos().subtract(is.pos());
        if (off.lengthSqr() > JUMP * JUMP) {
            off = Vec3.ZERO;
            clock.show(Math.max(clock.shown(), last().tick - keeps(last().f)));
        }
        yawOff = Mth.wrapDegrees(drawn.yaw() - is.yaw());
        pitchOff = drawn.pitch() - is.pitch();
        rollOff = Mth.wrapDegrees(drawn.roll() - is.roll());
    }

    /** Its way for the entity the client has of it now, that came at {@code at}, {@code step} blocks a tick; null: it has not been drawn yet. This path is over. */
    @Nullable
    ArrivalQueue.Way way(Vec3 at, float yRot, float xRot, Vec3 step) {
        if (drawn == null) return null;
        Node last = last();
        double comes = last.tick + Math.clamp(Math.rint(at.subtract(last.f.pos()).dot(step) / step.lengthSqr()), -WAIT, WAIT);
        if (comes > last.tick) nodes.add(new Node(comes, last.f.at(at, step, yRot, xRot, last.f.roll(), last.f.phase(), last.f.phaseAge(), false)));
        List<ArrivalQueue.Sample> places = new ArrayList<>();
        for (int k = (int) Math.clamp(Math.ceil(comes - clock.shown()) + 2, 4, Playout.MAX_QUEUE); k > 0; k--) {
            S2C.FarFlight f = at(comes - k);
            places.add(new ArrivalQueue.Sample(f.pos().x, f.pos().y, f.pos().z, f.yaw(), f.pitch()));
        }
        return new ArrivalQueue.Way(clock, clock.shown() - comes, places, drawn.pos());
    }

    /** The server sends no more of it: it ended or went out of reach since its last packet. */
    void gone() {
        gone = true;
    }

    /**
     * It ends at {@code at} ({@code there}: in that very place; else where its path passes it). True: it is not there yet, and will be in some ticks; false: it was to be there by
     * now, or is too far behind.
     */
    boolean end(Vec3 at, boolean there) {
        if (end < Double.POSITIVE_INFINITY) return true;
        Node last = last();
        Vec3 way = at.subtract(last.f.pos());
        double speed = last.f.velocity().length(), along = speed < 1e-3 ? 0 : way.dot(last.f.velocity()) / (speed * speed);
        double tick = last.tick + (speed < 1e-3 ? 1 : there && along > 0 ? way.length() / speed : along);
        if (tick <= clock.shown() || tick - clock.shown() > WAIT) return false;
        if (tick > last.tick) {
            S2C.FarFlight f = at(tick);
            add(tick, there ? f.at(at, f.velocity(), f.yaw(), f.pitch(), f.roll(), f.phase(), f.phaseAge(), true) : f);
        }
        end = tick;
        return true;
    }

    /** Its known end is at {@code at}. */
    boolean endsAt(Vec3 at) {
        return end < Double.POSITIVE_INFINITY && last().f.pos().distanceToSqr(at) < 1;
    }

    /** Its packets do not say when it is gone: it is, soon after the last one. */
    void untold() {
        patience = last().f.period() + 2;
    }

    /** Client ticks without a packet after which it is gone. */
    int patience() {
        return patience;
    }

    /** Client ticks since its last packet. */
    int quiet() {
        return quiet;
    }

    /** A client tick on: where it is shown now (its last place has {@code ended}); null: it is not there any more. */
    @Nullable
    S2C.FarFlight next() {
        if (gone && clock.shown() >= last().tick) return null;
        S2C.FarFlight f = last().f;
        if (!news) {
            double rate = clock.rate(), next = end < Double.POSITIVE_INFINITY ? Double.POSITIVE_INFINITY : last().tick + f.period() - 1;
            double more = Math.min(rate, next - newest);
            if (more > 1e-6) {
                came += more;
                newest += more;
            }
        }
        quiet = news ? 0 : quiet + 1;
        clock.count(came, newest, news);
        news = false;
        came = 0;
        clock.go(newest, t -> keeps(f), 0, false);
        clock.ticked();
        off = off.scale(Playout.EASE);
        yawOff *= (float) Playout.EASE;
        pitchOff *= (float) Playout.EASE;
        rollOff *= (float) Playout.EASE;
        boolean over = clock.shown() >= end;
        if (over) clock.show(end);
        while (nodes.size() > 2 && nodes.get(1).tick <= clock.shown()) nodes.removeFirst();
        S2C.FarFlight is = at(clock.shown());
        return drawn = is.at(over ? is.pos() : is.pos().add(off), is.velocity(), is.yaw() + yawOff, is.pitch() + pitchOff, is.roll() + rollOff, is.phase(), is.phaseAge(), over);
    }

    /** The flight at server tick {@code t} by its packets. */
    private S2C.FarFlight at(double t) {
        Node a = nodes.getFirst(), b = null;
        for (Node n : nodes) {
            if (n.tick > t) {
                b = n;
                break;
            }
            a = n;
        }
        if (b == a) return moved(a, t, Vec3.ZERO);
        if (b == null) {
            int i = nodes.indexOf(a);
            return moved(a, t, i > 0 ? turn(nodes.get(i - 1), a) : Vec3.ZERO);
        }
        double dt = b.tick - a.tick, k = (t - a.tick) / dt;
        Vec3 p = a.f.pos(), q = b.f.pos(), va = a.f.velocity(), vb = b.f.velocity(), way = q.subtract(p);
        Vec3 pos = p.lerp(q, k), mean = va.add(vb).scale(dt / 2);
        // speeds that do not explain the way between them (a mount, a craft): straight
        if (mean.distanceTo(way) <= 0.25 * way.length() + 1) {
            // a packet's velocity is the way of its last tick: half a tick ago
            Vec3 half = turn(a, b).scale(0.5), da = va.add(half).scale(dt).subtract(way), db = vb.add(half).scale(dt).subtract(way);
            pos = pos.add(da.scale(k * (1 - k) * (1 - k))).subtract(db.scale(k * k * (1 - k)));
        }
        double since = b.tick - b.f.phaseAge();
        boolean later = a.f.phase() == b.f.phase() || t >= since;
        S2C.FarFlight f = later ? b.f : a.f;
        int age = Math.max(0, (int) Math.round(later ? b.f.phaseAge() - (b.tick - t) : a.f.phaseAge() + (t - a.tick)));
        float g = (float) k;
        return f.at(pos, va.lerp(vb, k), Mth.rotLerp(g, a.f.yaw(), b.f.yaw()), Mth.lerp(g, a.f.pitch(), b.f.pitch()), Mth.rotLerp(g, a.f.roll(), b.f.roll()), f.phase(), age, false);
    }

    /** What its velocity gains a tick between two packets. */
    private static Vec3 turn(Node a, Node b) {
        double dt = b.tick - a.tick;
        return dt > APART ? Vec3.ZERO : b.f.velocity().subtract(a.f.velocity()).scale(1 / dt);
    }

    /** Before the first packet or past the last: on by its velocity and what that gains a tick, not past the target it is about to hit (one it flies by or circles is no end). */
    private static S2C.FarFlight moved(Node n, double t, Vec3 gains) {
        S2C.FarFlight f = n.f;
        double dt = t - n.tick, v2 = f.velocity().lengthSqr();
        if (dt > 0 && v2 > 1e-9) {
            Vec3 aim = f.aim().subtract(f.pos());
            double toAim = aim.dot(f.velocity()) / v2;
            if (toAim >= 0 && aim.distanceTo(f.velocity().scale(toAim)) < HITS) dt = Math.min(dt, toAim);
        }
        double turns = Math.clamp(dt, 0, TURNS);
        Vec3 v = f.velocity().add(gains.scale(turns)), pos = f.pos().add(f.velocity().scale(dt)).add(gains.scale(turns * (turns + 1) / 2 + turns * (dt - turns)));
        return f.at(pos, v, f.yaw(), f.pitch(), f.roll(), f.phase(), Math.max(0, f.phaseAge() + (int) Math.round(t - n.tick)), false);
    }
}
