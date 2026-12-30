package ua.zentix.incoming.entity;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Projectile positions from server to client, played out on the server's clock. The server sends a position each server
 * tick it moved the projectile, so the n-th position received is the projectile at the n-th server tick: positions are
 * numbered as they come, whenever they come. They come unevenly: in either of two adjacent client ticks (the server falls
 * behind and catches up; Flashback recordings store them by client tick too), or after a stall of 0.5–0.8 s all at once
 * (a full TCP window, a server pause). The projectile shows the server tick the playout clock is at (between two
 * received positions, the line between them), and the clock ({@link Playout}) moves at the server's rate whatever
 * arrived this tick: even steps, so the trail laid from its positions is even (a projectile moved as positions arrive
 * stands through a stall and then jumps, and its trail lays the still ticks' matter in one bead and a gap).
 * <p>
 * Past the last received position the clock runs on by its last step (prediction): within {@link #MAX_DEBT} ticks while
 * positions keep coming (a server slower than 20 ticks/s, whose rate the clock follows), up to {@link #MAX_PREDICT}
 * through a stall (no position for two ticks running: the server's projectile flies on, and its positions arrive later
 * in a burst), then the projectile stands. A stall ends when the late positions pass the clock or positions come two ticks
 * running; a clock then still ahead (a server hitch skips its ticks, no burst follows) holds until positions reach it.
 * The clock keeps {@link #LAG} ticks behind the last received position (none on the last dive, {@link #diving}), a little faster when further behind, a little
 * slower when ahead; more than {@link #MAX_QUEUE} ticks behind (a client freeze) it skips to {@link #LAG}. A position
 * farther than {@link #JUMP} from the previous one (materialization, teleport) applies immediately and restarts the clock. A
 * position after a quiet spell longer than {@link #MAX_PREDICT} restarts the rate, and the clock too where the projectile
 * stood through it (a round on its launcher: the server sends a still entity's position every 60 ticks).
 * <p>
 * A projectile the client gets in mid-flight goes on from where it was seen ({@link #join}); what a carrier released in flight starts on the
 * carrier's clock and passes to its own ({@link #release}).
 */
public final class ArrivalQueue {
    static final int MAX_QUEUE = Playout.MAX_QUEUE, MAX_DEBT = Playout.MAX_DEBT, MAX_PREDICT = Playout.MAX_PREDICT;
    static final double JUMP = 64;
    /**
     * Ticks behind the place it came at from which a projectile may go on ({@link #join}): what is drawn by the clock is behind it by the lag, and on an uneven line by
     * as much more as that came early.
     */
    static final int BACK = 8;
    static final double LAG = Playout.LAG;

    /** Position and rotation: x, y, z, yaw, pitch. */
    public record Sample(double x, double y, double z, float yRot, float xRot) {}

    /** Received positions from server tick {@link #first} on (the one shown and later). */
    private final ArrayDeque<Sample> queue = new ArrayDeque<>();
    /** Server tick (count of received positions) of the queue's first entry. */
    private long first;
    /** Server ticks received (the next position's number). */
    private long received;
    /** The playout clock, in server ticks (the count of positions). */
    private final Playout clock = new Playout();
    /** Ticks behind the last received position that the clock keeps now. */
    private double lag = LAG;
    /** Released from a carrier: ticks behind the last received position that keep it on the carrier's clock; NaN — not released. */
    private double carried = Double.NaN;
    /** Released from a carrier shown past the release already: ticks past it, made up in the place it is drawn at ({@link Release#late}). */
    private double late;
    /** Released, its first position yet to come: the carrier's clock and the point of release; null — no longer. */
    @Nullable
    private ArrivalQueue carrier;
    @Nullable
    private Sample release;
    /** Come in flight ({@link #join}), its first position yet to come: where it came; null — no longer. */
    @Nullable
    private Sample joined;
    /** The carrier's last received position at the release: its server tick there. */
    private long left;
    /** Released in a replay, whose positions are those a client drew ({@link #recorded}). */
    private boolean recorded;
    /** Positions arrived since the last client tick. */
    private int arrived;
    /** The positions before the quiet spell stood still: its prediction stood. */
    private boolean still;
    /** Last received position and the one before it: their difference is the prediction step. */
    @Nullable
    private Sample last, before;

    /** Where it was shown last past the last received position, by prediction; null: it was not. What that was wrong by, blocks, is made up little by little ({@link Playout#EASE}). */
    @Nullable
    private Sample predicted;
    private Vec3 wrong = Vec3.ZERO;

    /** Whether it is on its last leg, down to where it bursts: over some two seconds the clock then gains its lag. */
    public void diving(boolean yes) {
        lag = Playout.lag(yes);
    }

    /**
     * The client gets a projectile that is already flying (from a far flight, or into its view) at {@code at}, {@code step} blocks a tick: that place is server
     * tick 0, and the clock starts {@code ahead} ticks from it, where the projectile was drawn till now, and goes on at once by prediction.
     * Without it the projectile stood till its second position, which comes one or two ticks later: the server first sends the place it came at once more.
     */
    void join(Sample at, Vec3 step, double ahead) {
        queue.clear();
        for (int k = BACK; k > 0; k--) queue.add(before = new Sample(at.x() - k * step.x, at.y() - k * step.y, at.z() - k * step.z, at.yRot(), at.xRot()));
        last = at;
        queue.add(last);
        first = -BACK;
        received = 1;
        clock.shown = Math.clamp(ahead, -BACK, MAX_DEBT);
        joined = at;
    }

    /** From its path to where the far view drew it as it came, and its clock then ({@link #comeInFlight}). */
    private Vec3 cameOff = Vec3.ZERO;
    private double cameAt;
    /** It came into view flying: in its last dive it hurries ({@link Playout#HURRY}). */
    private boolean cameIn;

    /** What the far view drew farther than this, blocks, from the nearest place the clock may start at is not made up, but jumped over: the server has moved it. */
    private static final double SEEN_OFF = 8;

    /**
     * How a far flight was shown till the client got an entity of it: its clock, the moment shown ({@code shown}: server ticks from the place the entity came at, negative before
     * it), its places at the server ticks before that one, the last a tick before, and where it is drawn.
     */
    public record Way(Playout clock, double shown, List<Sample> places, Vec3 drawn) {
        /** Of one known only by where it is drawn: straight on. */
        public static Way straight(Vec3 at, float yRot, float xRot, Vec3 step, Vec3 drawn) {
            List<Sample> places = new ArrayList<>();
            for (int k = BACK; k > 0; k--) places.add(new Sample(at.x - k * step.x, at.y - k * step.y, at.z - k * step.z, yRot, xRot));
            return new Way(new Playout(), Math.clamp(drawn.subtract(at).dot(step) / step.lengthSqr(), -BACK, MAX_DEBT), places, drawn);
        }
    }

    /**
     * It came flying to {@code at}, {@code step} blocks a tick, from a far flight as a rule ({@code way}; null: it was drawn nowhere). It goes on along that flight's own way and by
     * its clock, however far behind the server that is (a client that drops ticks: tens), without a stop and without a jump; what it was drawn off that way is made up over
     * {@link Release#SEAT_TICKS}. Where it is shown now.
     */
    Vec3 comeInFlight(Vec3 at, float yRot, float xRot, Vec3 step, @Nullable Way way) {
        join(new Sample(at.x, at.y, at.z, yRot, xRot), step, 0);
        if (way == null || way.places.isEmpty()) return at;
        queue.clear();
        queue.addAll(way.places);
        before = way.places.getLast();
        queue.add(last);
        first = -way.places.size();
        clock.share(way.clock);
        clock.shown = Math.clamp(way.shown, first, MAX_DEBT);
        Sample on = at(clock.shown, 0);
        Vec3 is = new Vec3(on.x(), on.y(), on.z()), off = way.drawn.subtract(is);
        cameOff = off.lengthSqr() > SEEN_OFF * SEEN_OFF ? Vec3.ZERO : off;
        cameAt = clock.shown;
        cameIn = true;
        return is.add(cameOff);
    }

    /** What is left of where it came off its path. */
    Vec3 cameOff() {
        return Release.offset(cameOff, clock.shown - cameAt);
    }

    /**
     * Released in flight by a carrier shown by {@code carrier}: takes over its clock (rate, stall), at {@code now} server ticks
     * after the release (above 0 it leaves as it comes, at 0, and is drawn those ticks further on: {@link Release#late}), and passes to its own lag by {@link Release#own}. Server tick 0 is the point of release {@code at}: the
     * first position the server sends (a new entity's position unmoved, a tick after its spawn); before it the entity flew with
     * the carrier, {@code step} blocks a tick. A carrier that has only just come stands till its second position, and what it released
     * with it ({@link #next}). False: it was released too long ago or too far ahead to go by the carrier.
     */
    boolean release(Sample at, Vec3 step, ArrivalQueue carrier, double now) {
        if (!(Math.abs(now) <= MAX_QUEUE)) return false;
        boolean come = Double.isNaN(carrier.clock.shown);
        queue.clear();
        before = new Sample(at.x() - 2 * step.x, at.y() - 2 * step.y, at.z() - 2 * step.z, at.yRot(), at.xRot());
        last = new Sample(at.x() - step.x, at.y() - step.y, at.z() - step.z, at.yRot(), at.xRot());
        queue.add(before);
        queue.add(last);
        first = -2;
        received = 0;
        clock.shown = Math.min(0, now);
        late = Math.max(0, now);
        // as far behind its own last position as the carrier is behind the carrier's, wherever each one's packets stand
        carried = carrier.lag + (newest() - clock.shown) - (come ? 0 : carrier.newest() - carrier.clock.shown);
        clock.share(carrier.clock);
        arrived = carrier.arrived;
        still = false;
        this.carrier = carrier;
        left = carrier.newest();
        release = at;
        recorded = false;
        return true;
    }

    /**
     * Whether the positions are those a client drew, not the server's: a replay (Flashback) keeps every entity's place as the recording
     * client showed it, a tick at a time. A server's first position is the point of release itself; a recorded one is on the carrier, with
     * the place on it and the clock already in it, and only the replay's own lag is left to share with the carrier.
     */
    boolean recorded() {
        return recorded;
    }

    /** The first position after a release tells a server from a recording, whose path before it is counted from that position. */
    private void began(Sample s) {
        Sample at = release, step = last;
        release = null;
        if (at == null || step == null || distance(s, at) < Release.SAME_PLACE) {
            carrier = null;
            return;
        }
        recorded = true;
        double x = at.x() - step.x(), y = at.y() - step.y(), z = at.z() - step.z();
        queue.clear();
        before = new Sample(s.x() - 2 * x, s.y() - 2 * y, s.z() - 2 * z, s.yRot(), s.xRot());
        last = new Sample(s.x() - x, s.y() - y, s.z() - z, s.yRot(), s.xRot());
        queue.add(before);
        queue.add(last);
        first = -2;
        received = 0;
    }

    private static double distance(Sample a, Sample b) {
        return Math.abs(a.x() - b.x()) + Math.abs(a.y() - b.y()) + Math.abs(a.z() - b.z());
    }

    /** Ticks behind the last received position the clock keeps at server tick {@code t}: the carrier's just after a release, then its own. */
    private double lag(double t) {
        return Double.isNaN(carried) ? lag : carried + (lag - carried) * Release.own(t);
    }

    /**
     * Ticks a released entity at its clock {@code t} is nearer to the limit of its prediction than the clock says: it is drawn {@link #late}
     * further on ({@link Release#offset(double)}), and its first position comes a tick after the carrier's of the same moment.
     */
    private double ahead(double t) {
        return Double.isNaN(carried) || recorded ? 0 : (late - 1) * (1 - Release.own(t));
    }

    /** A position packet arrived. */
    public void add(Sample s) {
        if (release != null) began(s);
        if (joined != null) {
            boolean again = distance(s, joined) < Release.SAME_PLACE;
            joined = null;
            if (again) {
                arrived++;
                return;
            }
        }
        if (last != null && distance(s, last) > JUMP) {
            queue.clear();
            carrier = null;
            first = received;
            clock.shown = Double.NaN;
            carried = Double.NaN;
            clock.settle();
            predicted = null;
            wrong = Vec3.ZERO;
            before = null;
            last = null;
        }
        before = last;
        last = s;
        if (queue.isEmpty()) first = received;
        queue.add(s);
        // a projectile not ticked (a frozen world) keeps no more than the clock can reach
        if (queue.size() > MAX_QUEUE + MAX_PREDICT) {
            queue.poll();
            first++;
        }
        received++;
        arrived++;
    }

    /**
     * Where the projectile goes this client tick from {@code x, y, z}: the server tick the playout clock reaches, or null
     * to stay still.
     */
    @Nullable
    public Sample next(double x, double y, double z, float yRot, float xRot) {
        if (last == null) return null;
        if (predicted != null && arrived > 0 && Double.isNaN(carried) && !Double.isNaN(clock.shown)) {
            Sample is = at(clock.shown, received - 1);
            wrong = new Vec3(predicted.x() - is.x(), predicted.y() - is.y(), predicted.z() - is.z());
            if (wrong.lengthSqr() > JUMP * JUMP) wrong = Vec3.ZERO;
        }
        Sample s = played();
        boolean own = Double.isNaN(carried) && !Double.isNaN(clock.shown);
        wrong = own ? wrong.scale(Playout.EASE) : Vec3.ZERO;
        if (own && wrong.lengthSqr() > 1e-6) s = new Sample(s.x() + wrong.x, s.y() + wrong.y, s.z() + wrong.z, s.yRot(), s.xRot());
        predicted = own && before != null && clock.shown > newest() ? s : null;
        return s;
    }

    /** The place the clock comes to this client tick. */
    private Sample played() {
        long newest = received - 1;
        int came = arrived;
        arrived = 0;
        if (came > 0 && clock.lost()) restart();
        // one that stood is sent seldom: its quiet ticks tell nothing of the server's rate once it moves
        else if (came > 0 && still && before != null && distance(before, last) > 0) clock.restart();
        if (came > 0) still = false;
        if (came == 0) still = before == null || (before.x() == last.x() && before.y() == last.y() && before.z() == last.z());
        clock.count(came, newest, came > 0);
        if (Double.isNaN(clock.shown)) {
            // the first position, or the first after a jump: shown as it comes
            clock.shown = newest;
        } else if (release != null && carrier != null && carrier.before == null) {
            // the carrier, with one position, stands and its clock runs: so does this one, on that clock
            if (!Double.isNaN(carrier.clock.shown)) clock.shown = carrier.clock.shown - left;
            clock.ticked();
            return at(0, newest);
        } else if (recorded && carrier != null) {
            // recorded in the same ticks as the carrier's: shown as far behind the last one as the carrier is, which has ticked already
            // (one that has gone before its first tick has no clock: the last one)
            clock.shown = Double.isNaN(carrier.clock.shown) ? newest : newest - (carrier.newest() - carrier.clock.shown);
            carried = carrier.lag;
            carrier = null;
        } else {
            // released, it stands where its carrier does, held back as far past the carrier's own last position
            clock.go(newest, this::lag, ahead(clock.shown), cameIn && lag == Playout.lag(true));
        }
        clock.ticked();
        while (queue.size() > 2 && first + 1 < Math.floor(clock.shown)) {
            queue.poll();
            first++;
        }
        return at(clock.shown, newest);
    }

    /**
     * After a quiet spell the rate is counted anew (the spell is no measure of it). A projectile that stood through it (a round on
     * its launcher) is shown at the newest position at once; one that flew on (a hitch whose ticks the server skipped) keeps its
     * clock, which holds until the positions reach it.
     */
    private void restart() {
        if (still) {
            while (queue.size() > 1) {
                queue.poll();
                first++;
            }
            clock.shown = Double.NaN;
            predicted = null;
            wrong = Vec3.ZERO;
        }
        clock.restart();
    }

    /** The projectile at server tick t: between received positions, or past the last one by its last step. */
    private Sample at(double t, long newest) {
        if (t >= newest) {
            Sample s = last;
            if (before == null || t == newest) return s;
            double k = t - newest;
            return new Sample(s.x() + (s.x() - before.x()) * k, s.y() + (s.y() - before.y()) * k, s.z() + (s.z() - before.z()) * k,
                    s.yRot(), s.xRot());
        }
        long i = (long) Math.floor(t);
        Sample a = null, b = null;
        long n = first;
        for (Sample s : queue) {
            if (n == i) a = s;
            if (n == i + 1) {
                b = s;
                break;
            }
            n++;
        }
        if (a == null && !Double.isNaN(carried) && before != null && queue.size() > 1 && first == -2) {
            // on the carrier, before its first known place: back along the carrier's flight
            var it = queue.iterator();
            Sample s = it.next(), next = it.next();
            double k = t - first;
            return new Sample(s.x() + (next.x() - s.x()) * k, s.y() + (next.y() - s.y()) * k, s.z() + (next.z() - s.z()) * k, s.yRot(), s.xRot());
        }
        if (a == null) return b != null ? b : queue.peekFirst();
        if (b == null) return a;
        double k = t - i;
        if (k == 0) return a;
        return new Sample(a.x() + (b.x() - a.x()) * k, a.y() + (b.y() - a.y()) * k, a.z() + (b.z() - a.z()) * k,
                k < 0.5 ? a.yRot() : b.yRot(), k < 0.5 ? a.xRot() : b.xRot());
    }

    /** Server tick of the last received position (the count of positions received, less one); −1 if none arrived. */
    public long newest() {
        return received - 1;
    }

    /** The playout clock: the server tick shown, fractional; NaN before the first position. */
    public double shown() {
        return clock.shown;
    }

    public Playout clock() {
        return clock;
    }

    /** Positions that came since the last client tick. */
    public int arrived() {
        return arrived;
    }

    /** Last received position (where the projectile is heading); null if none arrived. */
    @Nullable
    public Sample latest() {
        return last;
    }
}
