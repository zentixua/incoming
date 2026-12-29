package ua.zentix.incoming.entity;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;

/**
 * Projectile positions from server to client, played out on the server's clock. The server sends a position each server
 * tick it moved the projectile, so the n-th position received is the projectile at the n-th server tick: positions are
 * numbered as they come, whenever they come. They come unevenly: in either of two adjacent client ticks (the server falls
 * behind and catches up; Flashback recordings store them by client tick too), or after a stall of 0.5–0.8 s all at once
 * (a full TCP window, a server pause). The projectile shows the server tick the playout clock is at (between two
 * received positions, the line between them), and the clock moves at the server's rate whatever arrived this tick
 * ({@link #rate}): even steps, so the trail laid from its positions is even (a projectile moved as positions arrive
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
    static final int MAX_QUEUE = 40, MAX_DEBT = 4, MAX_PREDICT = 20;
    static final double JUMP = 64;
    /** Ticks behind the place it came at from which a projectile may go on ({@link #join}): one that was an entity a moment ago is drawn by that one's clock still. */
    static final int BACK = 4;
    /** Server ticks the clock keeps behind the last received position: arrival jitter over the internet (60–250 ms). */
    static final double LAG = 2;
    /**
     * On the last dive none, counted before the tick's step, so a tick goes by prediction past that position: the server sends none for the tick it detonates in, and the blast is
     * shown as it comes. With a lag the body flew into its own fireball. The dive is straight enough for a tick of prediction to err by less than a block.
     */
    static final double DIVE_LAG = 0;
    /** Share of the server rate by which the clock speeds up or slows down per tick of distance from {@link #LAG} or {@link #DIVE_LAG}. */
    static final double PULL = 0.05;
    /** Least and most of the server rate the clock runs at while it pulls. */
    static final double SLOWEST = 0.95, FASTEST = 1.5;
    /**
     * Client ticks over which the server's rate is counted ({@link #rate}): long against a tick's jitter and a stall (a tick
     * without a position counted over a few ticks slows the projectile by a fifth for them).
     */
    static final int RATE_TICKS = 200;

    /** Position and rotation: x, y, z, yaw, pitch. */
    public record Sample(double x, double y, double z, float yRot, float xRot) {}

    /** Received positions from server tick {@link #first} on (the one shown and later). */
    private final ArrayDeque<Sample> queue = new ArrayDeque<>();
    /** Server tick (count of received positions) of the queue's first entry. */
    private long first;
    /** Server ticks received (the next position's number). */
    private long received;
    /** The playout clock: server tick shown, fractional; NaN — not started. */
    private double shown = Double.NaN;
    /** Server ticks per client tick, as positions arrived ({@link #RATE_TICKS}; 1 until a quarter of them have passed). */
    private double rate = 1;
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
    /** Client ticks counted, up to {@link #RATE_TICKS}. */
    private int ticks;
    /**
     * The clock is predicting through a stall: from the second tick running without a position until the late positions
     * pass it (they may come over several ticks).
     */
    private boolean stalled;
    /** The server's rate when the stall began: the quiet ticks are no measure of it (the late burst makes them up). */
    private double pace = 1;
    /** Positions that arrived in each of the last {@link #RATE_TICKS} client ticks, and their sum. */
    private final int[] counts = new int[RATE_TICKS];
    private int counted, countAt;
    /** Positions arrived since the last client tick; client ticks running with none; client ticks running with some. */
    private int arrived, quiet, steady;
    /** The positions before the quiet spell stood still: its prediction stood. */
    private boolean still;
    /** Last received position and the one before it: their difference is the prediction step. */
    @Nullable
    private Sample last, before;

    /** Whether it is on its last leg, down to where it bursts: over some two seconds the clock then gains its lag. */
    public void diving(boolean yes) {
        lag = yes ? DIVE_LAG : LAG;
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
        shown = Math.clamp(ahead, -BACK, MAX_DEBT);
        joined = at;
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
        boolean come = Double.isNaN(carrier.shown);
        queue.clear();
        before = new Sample(at.x() - 2 * step.x, at.y() - 2 * step.y, at.z() - 2 * step.z, at.yRot(), at.xRot());
        last = new Sample(at.x() - step.x, at.y() - step.y, at.z() - step.z, at.yRot(), at.xRot());
        queue.add(before);
        queue.add(last);
        first = -2;
        received = 0;
        shown = Math.min(0, now);
        late = Math.max(0, now);
        // as far behind its own last position as the carrier is behind the carrier's, wherever each one's packets stand
        carried = carrier.lag + (newest() - shown) - (come ? 0 : carrier.newest() - carrier.shown);
        rate = carrier.rate;
        pace = carrier.pace;
        ticks = carrier.ticks;
        System.arraycopy(carrier.counts, 0, counts, 0, RATE_TICKS);
        counted = carrier.counted;
        countAt = carrier.countAt;
        arrived = carrier.arrived;
        quiet = carrier.quiet;
        steady = carrier.steady;
        stalled = carrier.stalled;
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
            shown = Double.NaN;
            carried = Double.NaN;
            stalled = false;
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
        long newest = received - 1;
        int came = arrived;
        arrived = 0;
        if (came > 0 && quiet > MAX_PREDICT) restart();
        quiet = came > 0 ? 0 : quiet + 1;
        if (came == 0) still = before == null || (before.x() == last.x() && before.y() == last.y() && before.z() == last.z());
        steady = came > 0 ? steady + 1 : 0;
        boolean stall = quiet >= 2 || (stalled && steady < 2 && !Double.isNaN(shown) && newest < shown);
        // the server's rate: positions per client tick over the last RATE_TICKS (a stall's burst makes up its quiet ticks)
        counted += came - counts[countAt];
        counts[countAt] = came;
        countAt = (countAt + 1) % RATE_TICKS;
        if (ticks < RATE_TICKS) ticks++;
        if (ticks >= RATE_TICKS / 4) rate = (double) counted / ticks;
        if (!stalled) pace = rate;
        if (Double.isNaN(shown)) {
            // the first position, or the first after a jump: shown as it comes
            shown = newest;
        } else if (release != null && carrier != null && carrier.before == null) {
            // the carrier, with one position, stands and its clock runs: so does this one, on that clock
            if (!Double.isNaN(carrier.shown)) shown = carrier.shown - left;
            stalled = stall;
            return at(0, newest);
        } else if (recorded && carrier != null) {
            // recorded in the same ticks as the carrier's: shown as far behind the last one as the carrier is, which has ticked already
            // (one that has gone before its first tick has no clock: the last one)
            shown = Double.isNaN(carrier.shown) ? newest : newest - (carrier.newest() - carrier.shown);
            carried = carrier.lag;
            carrier = null;
        } else {
            double behind = newest - shown, was = shown;
            if (behind > MAX_QUEUE) shown = newest - lag;
            // through a stall the server's projectile flies on at its rate: no pull toward positions that have not come
            else {
                double keeps = lag(shown);
                shown += stall ? pace : Math.max(rate, 0) * Math.clamp(1 + PULL * (behind - keeps), SLOWEST, FASTEST);
                // the lag a released entity gives up on its way to its own clock
                shown += Math.max(0, keeps - lag(shown));
            }
            // else the clock runs no more than MAX_DEBT past the last position (a slower server); a clock already past that
            // holds where it is (a hitch without a burst): never backward
            // released, it stands where its carrier does, held back as far past the carrier's own last position
            shown = Math.min(shown, Math.max(newest + (stall ? MAX_PREDICT : MAX_DEBT) - ahead(was), was));
        }
        stalled = stall;
        while (queue.size() > 2 && first + 1 < Math.floor(shown)) {
            queue.poll();
            first++;
        }
        return at(shown, newest);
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
            shown = Double.NaN;
        }
        stalled = false;
        rate = pace = 1;
        ticks = 0;
        counted = 0;
        java.util.Arrays.fill(counts, 0);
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
        return shown;
    }

    /** Last received position (where the projectile is heading); null if none arrived. */
    @Nullable
    public Sample latest() {
        return last;
    }
}
