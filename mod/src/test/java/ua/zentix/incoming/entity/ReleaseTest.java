package ua.zentix.incoming.entity;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.guidance.BombDrop;
import ua.zentix.incoming.guidance.FlightController;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.IntToDoubleFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The B-2's bomb as drawn, frame by frame, against the B-2 as drawn ({@link Release}, {@link ArrivalQueue}), over the game's own order: a
 * server tick first sends each entity's position (of the tick before), then moves them; a bomb dropped in it is sent at once, from where
 * the B-2 stood before its step, moves from the next tick on, and that tick still sends it unmoved. The B-2 flies along +Z.
 */
class ReleaseTest {
    private static final double SPEED = 12, FROM_AIM = 145, HEIGHT = 170;
    private static final int DROP = 120, TICKS = 160;
    private static final Vec3 BAY = new Vec3(0, BombDrop.DROP_BELOW - 1.4, 0);

    /** One drawn frame: time in client ticks, the B-2 and the bomb. */
    private record Frame(double t, Vec3 plane, Vec3 bomb) {}

    private record Packet(double at, int order, Runnable run) {}

    /** A drawn entity: position after the last client tick and the one before. */
    private static final class Drawn {
        final ArrivalQueue queue = new ArrivalQueue();
        Vec3 was, is;

        void tick(Release from) {
            was = is;
            ArrivalQueue.Sample s = queue.next(0, 0, 0, 0, 0);
            if (s != null) is = new Vec3(s.x(), s.y(), s.z()).add(from == null ? Vec3.ZERO : from.offset(queue));
        }

        Vec3 at(double partial) {
            return was.lerp(is, partial);
        }
    }

    private static Vec3 plane(int moved) {
        // after the drop it climbs away
        double climb = Math.max(0, moved - DROP) * 0.8;
        return new Vec3(0, HEIGHT + climb, SPEED * moved);
    }

    private Release release;
    /** Server tick in which the client gets the B-2; 0: it had it all along. */
    private int enters;
    /** The release as the server sent it. */
    private Release sent;
    /** The B-2 and the bomb (null: not yet) as drawn after each client tick: what Flashback records. */
    private final List<Vec3> planes = new ArrayList<>(), bombs = new ArrayList<>();

    /**
     * Plays the drop; {@code start}: when server tick n runs, client ticks (one client tick is 50 ms); {@code delay}: its packets' way.
     */
    private List<Frame> play(IntToDoubleFunction start, IntToDoubleFunction delay) {
        Drawn plane = new Drawn(), bomb = new Drawn();
        plane.was = plane.is = plane(0);
        release = null;
        planes.clear();
        bombs.clear();
        Vec3 aim = new Vec3(0, 0, SPEED * (DROP - 1) + FROM_AIM);
        List<Vec3> fall = new ArrayList<>();
        Vec3 at = plane(DROP - 1).add(0, -BombDrop.DROP_BELOW, 0), step = new Vec3(0, 0, SPEED);
        FlightController fins = new FlightController(0, 0);
        double speed = SPEED;
        for (Vec3 p = at; p.y > 0; p = p.add(fins.forward().scale(speed))) {
            fall.add(p);
            speed = BombDrop.steer(fins, p, speed, aim);
        }
        List<Packet> packets = new ArrayList<>();
        double line = 0;
        int order = 0;
        for (int n = 1; n < TICKS; n++) {
            line = Math.max(line, start.applyAsDouble(n) + delay.applyAsDouble(n));
            Vec3 p = plane(n - 1);
            if (n == enters) packets.add(new Packet(line, order++, () -> plane.was = plane.is = plane(enters)));
            if (n > enters) packets.add(new Packet(line, order++, () -> plane.queue.add(sample(p))));
            if (n == DROP) packets.add(new Packet(line, order++, () -> {
                sent = new Release(1, at, p, step, BAY);
                release = begin(sent, plane, bomb);
            }));
            int k = n - DROP - 1;
            if (k >= 0 && k < fall.size()) packets.add(new Packet(line, order++, () -> bomb.queue.add(sample(fall.get(k)))));
        }
        packets.sort(Comparator.comparingDouble(Packet::at).thenComparingInt(Packet::order));
        List<Frame> frames = new ArrayList<>();
        int next = 0;
        for (int c = 1; c < TICKS * 3; c++) {
            // packets come between client ticks; frames are drawn between them too
            plane.tick(null);
            if (bomb.is != null) {
                // the bomb falls as on a last dive all the way (FlightPhase.TERMINAL)
                bomb.queue.diving(true);
                bomb.tick(release);
            }
            planes.add(plane.is);
            bombs.add(bomb.is);
            for (int f = 0; f < 4; f++) {
                while (next < packets.size() && packets.get(next).at < c + f / 4.0) packets.get(next++).run.run();
                if (bomb.is != null) frames.add(new Frame(c + f / 4.0, plane.at(f / 4.0), bomb.at(f / 4.0)));
            }
            if (next == packets.size() || bomb.queue.newest() >= fall.size() - 1) break;
        }
        end = fall.size() - 1 - bomb.queue.shown();
        return frames;
    }

    /** The bomb comes to a client ({@link Release#begin}). */
    private static Release begin(Release sent, Drawn plane, Drawn bomb) {
        double now = sent.clock(plane.is), before = sent.clock(plane.was);
        Release shown = sent.learned(now);
        if (!bomb.queue.release(sample(sent.at()), sent.velocity(), plane.queue, now)) {
            // the client does not know the B-2's clock: the bomb where the server puts it
            bomb.was = bomb.is = sent.at();
            return null;
        }
        bomb.is = shown.beside(now);
        bomb.was = shown.beside(before);
        return shown;
    }

    /**
     * The last {@link #play} seen in a Flashback replay: its server sends the bomb where the first server did, with the same release, then each
     * tick both places as they were drawn; {@code wait}: client ticks between the bomb and its first place.
     */
    private List<Frame> replay(double phase, int wait) {
        List<Vec3> planes = new ArrayList<>(this.planes), bombs = new ArrayList<>(this.bombs);
        Drawn plane = new Drawn(), bomb = new Drawn();
        plane.was = plane.is = planes.getFirst();
        Release shown = null;
        List<Frame> frames = new ArrayList<>();
        for (int c = 0; c < planes.size() + wait; c++) {
            plane.tick(null);
            if (bomb.is != null) {
                bomb.queue.diving(true);
                bomb.tick(shown);
            }
            for (int f = 0; f < 4; f++) {
                if (f == (int) (phase * 4)) {
                    if (c < planes.size() && bombs.get(c) != null && shown == null) shown = begin(sent, plane, bomb);
                    int n = c - wait;
                    if (n >= 0) {
                        plane.queue.add(sample(planes.get(n)));
                        if (bombs.get(n) != null) bomb.queue.add(sample(bombs.get(n)));
                    }
                }
                if (bomb.is != null) frames.add(new Frame(c + f / 4.0, plane.at(f / 4.0), bomb.at(f / 4.0)));
            }
        }
        return frames;
    }

    /** Server ticks the bomb is shown short of its last place as that place comes. */
    private double end;

    private static ArrivalQueue.Sample sample(Vec3 p) {
        return new ArrivalQueue.Sample(p.x, p.y, p.z, 0, 0);
    }

    /** It leaves the bay: there from the first frame, going with the B-2, then down from it, never ahead of its nose nor hanging behind. */
    private void leavesTheBay(String name, List<Frame> frames, double uneven) {
        StringBuilder all = new StringBuilder(name);
        for (Frame f : frames.subList(0, 40)) all.append(String.format(Locale.ROOT, " %.2f:(%.1f %.1f)", f.t, f.bomb.y - f.plane.y, f.bomb.z - f.plane.z));
        Frame first = frames.getFirst();
        assertEquals(0, first.bomb.z - first.plane.z, 0.5, "first frame along the B-2 — " + all);
        assertEquals(-1.4, first.bomb.y - first.plane.y, 0.3, "first frame under the belly — " + all);
        double below = Double.POSITIVE_INFINITY;
        for (int i = 0; i < 24; i++) {
            Frame f = frames.get(i);
            double y = f.bomb.y - f.plane.y;
            // near the aircraft; half its length is 9 to 10 blocks
            boolean near = y > -12;
            if (near) assertEquals(0, f.bomb.z - f.plane.z, 4.5, "beside the bay, frame " + i + " — " + all);
            assertTrue(y <= below + 1e-6, "falls away, frame " + i + " — " + all);
            below = y;
            if (i == 0 || !near) continue;
            Frame g = frames.get(i - 1);
            double bomb = (f.bomb.z - g.bomb.z) / (f.t - g.t), plane = (f.plane.z - g.plane.z) / (f.t - g.t);
            assertEquals(plane, bomb, SPEED * uneven, "the B-2's own speed, frame " + i + " — " + all);
        }
        Frame last = frames.get(47);
        assertTrue(last.bomb.y - last.plane.y < -8, "it did fall — " + all);
    }

    @Test
    void bombLeavesTheBay() {
        for (double phase = 0.05; phase < 1; phase += 0.15) {
            double p = phase;
            leavesTheBay("even, phase " + p, play(n -> n + p, n -> 1), 0.2);
        }
    }

    /** One server tick late by 150 ms, and the ones after it at once till it has caught up: before, at and after the drop. */
    @Test
    void bombLeavesTheBayAtALateTick() {
        for (int late = DROP - 4; late <= DROP + 4; late++) {
            int l = late;
            leavesTheBay("late tick " + (l - DROP), play(n -> n >= l && n < l + 3 ? l + 3 : n, n -> 1.3), 0.2);
        }
    }

    @Test
    void bombLeavesTheBayOverUnevenPackets() {
        for (int seed = 0; seed < 60; seed++) {
            java.util.Random r = new java.util.Random(seed);
            double[] way = r.doubles(TICKS).map(x -> 1 + 1.6 * x).toArray();
            leavesTheBay("seed " + seed, play(n -> n, n -> way[n]), 0.25);
        }
    }

    /** A stall of 0.6 s about the drop: the bomb comes in the burst after it; it leaves then, and makes up the ticks. */
    @Test
    void bombLeavesTheBayAfterAStall() {
        for (int from = DROP - 11; from <= DROP; from += 3) {
            int f = from;
            leavesTheBay("stall from " + (f - DROP), play(n -> n, n -> n >= f && n < f + 12 ? f + 12 - n + 1 : 1), 0.4);
        }
    }

    /**
     * The B-2 came into the client's sight some ticks before the drop, on a server at its pace and on slow ones: its clock has only begun,
     * or runs at the full rate, not yet counted, up to its limit past the last position and stands there. Never is the bomb ahead of it.
     */
    @Test
    void bombLeavesTheBayOfABomberJustCome() {
        for (int before : new int[] {1, 2, 3, 4, 6, 10, 15, 20, 24, 30, 40, 60}) for (double tick : new double[] {1, 1.25, 1.65, 2}) for (double phase = 0.05; phase < 1; phase += 0.15) {
            enters = DROP - before;
            double p = phase;
            List<Frame> frames = play(n -> tick * n + p, n -> 1);
            String name = "came " + before + " ticks before, " + tick + " client ticks each, phase " + p;
            Frame first = frames.getFirst();
            assertEquals(0, first.bomb.z - first.plane.z, 0.5, name + ": first frame along the B-2");
            assertEquals(-1.4, first.bomb.y - first.plane.y, 0.3, name + ": first frame under the belly");
            for (Frame f : frames) {
                double y = f.bomb.y - f.plane.y, z = f.bomb.z - f.plane.z;
                if (y > -12) assertTrue(z < 4.5 && z > -12, name + ": " + z + " along the B-2, " + y + " below, at " + f.t);
            }
        }
    }

    /** A server at 10 ticks a second. */
    @Test
    void bombLeavesTheBayOfASlowServer() {
        leavesTheBay("slow", play(n -> 2 * n, n -> 1), 0.2);
    }

    /** A replay holds what the recording client drew: the bomb leaves the bay in it too, of an even game and of one with uneven packets. */
    @Test
    void bombLeavesTheBayInAReplay() {
        for (double phase = 0; phase < 1; phase += 0.25) {
            for (int wait = 0; wait <= 1; wait++) {
                play(n -> n + 0.3, n -> 1);
                leavesTheBay("replay, phase " + phase + ", wait " + wait, replay(phase, wait), 0.25);
                for (int seed = 0; seed < 20; seed++) {
                    java.util.Random r = new java.util.Random(seed);
                    double[] way = r.doubles(TICKS).map(x -> 1 + 1.6 * x).toArray();
                    play(n -> n, n -> way[n]);
                    leavesTheBay("replay of seed " + seed + ", phase " + phase + ", wait " + wait, replay(phase, wait), 0.3);
                }
            }
        }
    }

    /** It comes to its own clock by the end of its fall: shown at its last place about as the blast comes. */
    @Test
    void bombPassesToItsOwnClock() {
        play(n -> n + 0.5, n -> 1);
        assertTrue(end < 0.5, "short of its last place by " + end + " ticks");
    }

    /**
     * A spent booster leaves the tail after its missile's step of that tick, and slower: from the first frame it is at the tail and falls
     * behind, at no moment ahead of it.
     */
    @Test
    void boosterLeavesTheTail() {
        double v = 4;
        for (double phase = 0.05; phase < 1; phase += 0.3) {
            Drawn missile = new Drawn(), booster = new Drawn();
            Vec3 step = new Vec3(0, 0, v), tail = new Vec3(0, -0.5, -3);
            missile.was = missile.is = Vec3.ZERO;
            Release out = new Release(1, step.scale(DROP).add(tail), step.scale(DROP), step, Vec3.ZERO);
            for (int c = 1; c < DROP + 40; c++) {
                missile.tick(null);
                if (booster.is != null) booster.tick(out);
                for (int f = 0; f < 4; f++) {
                    // server tick c, its packets a tick on their way
                    if (f == (int) Math.ceil(phase * 4) % 4 && c > 1) {
                        int n = c - 1;
                        missile.queue.add(sample(step.scale(n - 1)));
                        if (n > DROP) booster.queue.add(sample(out.at().add(step.scale(0.55 * (n - 1 - DROP)))));
                        if (n == DROP) {
                            assertTrue(booster.queue.release(sample(out.at()), step, missile.queue, out.clock(missile.is)));
                            booster.is = out.beside(out.clock(missile.is));
                            booster.was = out.beside(out.clock(missile.was));
                        }
                    }
                    if (booster.is == null) continue;
                    double behind = booster.at(f / 4.0).z - missile.at(f / 4.0).z;
                    assertTrue(behind < tail.z + 0.3, "ahead of the tail, tick " + (c - DROP) + ": " + behind);
                    if (c < DROP + 3) assertEquals(tail.z, behind, 0.3, "at the tail, tick " + (c - DROP));
                }
            }
            assertTrue(booster.is.z - missile.is.z < -30, "left behind");
        }
    }

    /** The server sends a new entity's data twice, at its spawn and a tick later: it stays shown as it was released. */
    @Test
    void toldAgainItIsShownAsBefore() {
        Release shown = new Release(1, new Vec3(0, 96, 24), new Vec3(0, 100, 24), new Vec3(0, 0, 12), BAY, 3);
        assertSame(shown, Release.told(shown, shown.save(), null, new ArrivalQueue()));
    }

    /** In a replay the B-2 may be gone before its first tick, the bomb's places come all the same: it is shown at them. */
    @Test
    void recordedBombWithoutItsBombersClock() {
        ArrivalQueue bomb = new ArrivalQueue();
        assertTrue(bomb.release(sample(new Vec3(0, 96, 24)), new Vec3(0, 0, 12), new ArrivalQueue(), 0));
        bomb.add(sample(new Vec3(0, 98, 0)));
        bomb.add(sample(new Vec3(0, 98, 12)));
        ArrivalQueue.Sample s = bomb.next(0, 0, 0, 0, 0);
        assertEquals(12, s.z(), 1e-9);
        assertEquals(98, s.y(), 1e-9);
    }

    /** Before the first packet of its own: on the carrier's line, back from the release and on past it. */
    @Test
    void clockCountsFromTheRelease() {
        Release r = new Release(1, new Vec3(0, 96, 24), new Vec3(0, 100, 24), new Vec3(0, 0, 12), BAY);
        assertEquals(-2, r.clock(new Vec3(0, 100, 0)), 1e-9);
        assertEquals(new Vec3(0, 98.6, 0), r.beside(-2));
        assertEquals(new Vec3(0, 96, 24 + 12 * 16), r.beside(16));
        assertTrue(r.fresh(new Vec3(0, 96, 24)));
        assertTrue(!r.fresh(new Vec3(0, 96, 36)), "a client that got it later shows it where it is");
    }
}
