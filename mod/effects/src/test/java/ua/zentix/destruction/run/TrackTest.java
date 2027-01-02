package ua.zentix.destruction.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3i;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.destruction.law.Buildings;
import ua.zentix.destruction.law.Stuffs;
import ua.zentix.destruction.law.Town;

class TrackTest {
    @BeforeAll
    static void physics() {
        Physics.load(Path.of(System.getProperty("jolt")));
    }

    static Collapse flats() {
        Collapse c = new Collapse(Buildings.flats(), 5, 3, -7, 48, 3000, 1);
        c.open();
        for (int x = 0; x < 12; x++) for (int y = 0; y < 8; y++) for (int z = 0; z < 12; z++) c.remove(x, y, z, 0, 1, -4, false);
        c.close();
        return c;
    }

    /** A piece that leans is held where it is: who came while it did saw it sink three or four blocks before the next word of it. */
    @Test
    void whoComesLaterSeesHeldPiecesHeld() {
        Collapse c = flats();
        Track t = new Track(c, b -> 1);
        Shown s = new Shown(5, 3, -7);
        int held = 0;
        for (int tick = 0; c.active() && tick < 400 && held < 5; tick++) {
            for (int i = 0; i < 3; i++) c.step();
            byte[] w = t.tick(.05f);
            c.taken();
            s.go(.05f);
            s.read(w);
            Shown late = new Shown(5, 3, -7);
            late.read(t.whole());
            for (Shown.Part p : s.parts.values()) {
                assertEquals(p.flight.held, late.parts.get(p.id).flight.held, "piece " + p.id + " at tick " + tick);
                if (p.flight.held) held++;
            }
        }
        assertTrue(held > 0);
        c.free();
    }

    /**
     * A recording run to a moment within a fall: the pieces are where they are then, and nothing touches the world on the way, which is there already. The cells to clear at the end are those
     * nothing has come to lie in: what clears each as it is left takes landed rubble away.
     */
    @Tag("manual")
    @Test
    void pastMovesPiecesAndNothingElse() {
        Collapse c = flats();
        Track t = new Track(c, b -> 1);
        Shown live = new Shown(5, 3, -7), jumped = new Shown(5, 3, -7);
        int left = 0, laid = 0, again = 0;
        Set<Vector3i> empty = new HashSet<>();
        for (int tick = 0; c.active() && tick < 400; tick++) {
            for (int i = 0; i < 3; i++) c.step();
            byte[] w = t.tick(.05f);
            c.taken();
            for (Shown s : new Shown[]{live, jumped}) {
                s.go(.05f);
                s.read(w);
            }
            left += live.left.size();
            laid += live.lies.size();
            for (int i = 0; i < live.left.size(); i++) {
                int b = live.left.getInt(i);
                empty.add(new Vector3i(live.liesX[b], live.liesY[b], live.liesZ[b]));
            }
            for (Shown.Lies l : live.lies) if (empty.remove(new Vector3i(l.x(), l.y(), l.z()))) again++;
            live.left.clear();
            live.lies.clear();
            jumped.past();
            assertTrue(jumped.left.isEmpty() && jumped.lies.isEmpty() && jumped.bits.isEmpty() && jumped.blows.isEmpty(), "tick " + tick);
        }
        assertTrue(left > 0 && laid > 0 && again > 0, "the fall had it all: " + left + " left, " + laid + " came to lie, " + again + " of them where another had stood");
        assertEquals(empty, jumped.holes.keySet());
        assertEquals(live.parts.keySet(), jumped.parts.keySet());
        for (Shown.Part p : live.parts.values()) assertEquals(p.at(new Vector3f()), jumped.parts.get(p.id).at(new Vector3f()));
        c.free();
    }

    /** What the thread that takes a packet reads of it beforehand gives the same fall as reading it in its turn. */
    @Test
    void readAheadIsTheSame() {
        Collapse c = flats();
        Track t = new Track(c, b -> c.stuff[b].name().hashCode() & 0xFFFF);
        Shown plain = new Shown(5, 3, -7), ahead = new Shown(5, 3, -7);
        int whole = 0;
        for (int tick = 0; c.active() && tick < 120; tick++) {
            for (int i = 0; i < 3; i++) c.step();
            byte[] w = t.tick(.05f);
            c.taken();
            plain.read(w);
            Shown.Ahead a = Shown.Ahead.of(w, 5, 3, -7);
            ahead.read(w, a);
            assertEquals(plain.left, ahead.left, "tick " + tick);
            assertEquals(plain.count, ahead.count);
            assertEquals(plain.parts.keySet(), ahead.parts.keySet());
            for (Shown.Part p : plain.parts.values()) {
                Shown.Part q = ahead.parts.get(p.id);
                assertTrue(Arrays.equals(p.block, q.block) && Arrays.equals(p.lx, q.lx) && Arrays.equals(p.ly, q.ly) && Arrays.equals(p.lz, q.lz));
                assertEquals(p.at(new Vector3f()), q.at(new Vector3f()));
                assertEquals(p.from, q.from);
            }
            for (int b = 0; b < plain.count; b++) assertTrue(plain.state[b] == ahead.state[b] && plain.liesX[b] == ahead.liesX[b] && plain.liesY[b] == ahead.liesY[b] && plain.liesZ[b] == ahead.liesZ[b]);
            if (a != null) for (Shown.Part p : a.whole()) if (ahead.parts.get(p.id) == p) whole++;
            plain.left.clear();
            ahead.left.clear();
        }
        assertTrue(whole > 0);
        c.free();
    }

    /** Players take a block out of the cell it is told to have left: after a killed server that must not be one where a wall stands. */
    @Test
    void aBlockThatFliesOnIsTakenFromNoWall() {
        Town t = new Town().box(0, 0, 0, 4, 5, 0, Stuffs.CONCRETE);
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
        for (int left : new int[]{9, 5}) {
            // it left that place, and flies in the wall now
            int b = c.enlist(new Flying.Way(1, 2, left, 0, 0, 3 - left, 0, new Quaternionf(), new Vector3f(), new Vector3f()), 2, left, 0, Stuffs.CONCRETE);
            assertTrue(!t.at(c.fromX[b], c.fromY[b], c.fromZ[b]).solid(), "taken from the wall at " + c.fromY[b]);
        }
        c.free();
    }

    @Tag("manual")
    @Test
    void playersSeeWhatTheServerDoes() {
        Collapse c = flats();
        Track t = new Track(c, b -> c.stuff[b].name().hashCode() & 0xFFFF);
        Shown s = new Shown(5, 3, -7), late = null;
        Set<Long> there = new HashSet<>(), here = new HashSet<>();
        long all = 0;
        int most = 0, ticks = 0;
        double worst = 0, sum = 0;
        long n = 0;
        int[] second = new int[200];
        for (; c.active() && ticks < 1200; ticks++) {
            for (int i = 0; i < 3; i++) c.step();
            byte[] w = t.tick(.05f);
            for (int b : c.left) there.remove(Town.key(c.cellX(b), c.cellY(b), c.cellZ(b)));
            for (Collapse.Rest r : c.rests) there.add(Town.key(r.x(), r.y(), r.z()));
            c.taken();
            s.go(.05f);
            s.read(w);
            if (late != null) {
                late.go(.05f);
                late.read(w);
            }
            if (ticks == 60) {
                late = new Shown(5, 3, -7);
                late.read(t.whole());
                assertEquals(s.parts.keySet(), late.parts.keySet());
                for (int b = 0; b < late.count; b++) assertTrue(late.liesX[b] == s.liesX[b] && late.liesY[b] == s.liesY[b] && late.liesZ[b] == s.liesZ[b], "block " + b + " lies elsewhere for who came later");
            }
            for (int b : s.left) here.remove(Town.key(s.liesX[b], s.liesY[b], s.liesZ[b]));
            for (Shown.Lies l : s.lies) here.add(Town.key(l.x(), l.y(), l.z()));
            s.left.clear();
            s.lies.clear();
            all += w.length;
            most = Math.max(most, w.length);
            second[ticks / 20] += w.length;
            assertEquals(c.pieces.size(), s.parts.size());
            for (Piece p : c.pieces) {
                Shown.Part q = s.parts.get(p.id);
                assertTrue(Arrays.equals(p.block, q.block) && Arrays.equals(p.lx, q.lx));
                double off = q.flight.at.distance(p.at);
                worst = Math.max(worst, off);
                sum += off;
                n++;
            }
        }
        System.out.printf("%d ticks, %d blocks: %d KB in all, busiest second %d KB, busiest tick %d KB; error %.2f on average, %.2f at worst%n", ticks, c.count, all / 1024, Arrays.stream(second).max().getAsInt() / 1024,
                most / 1024, sum / n, worst);
        assertEquals(there, here);
        assertTrue(worst < .3);
        c.free();
    }

    @Test
    void numbersComeBack() {
        Random r = new Random(3);
        Wire w = new Wire();
        Quaternionf[] q = new Quaternionf[50];
        for (int i = 0; i < 50; i++) {
            q[i] = new Quaternionf(r.nextFloat() - .5f, r.nextFloat() - .5f, r.nextFloat() - .5f, r.nextFloat() - .5f).normalize();
            w.turn(q[i]);
            w.signed(i * i * (i % 2 == 0 ? 1 : -1));
            w.bits(i & 7, 3);
            w.flush();
            w.speed(new Vector3f(i - 25, .1f * i, 0));
        }
        Wire v = new Wire(w.done());
        for (int i = 0; i < 50; i++) {
            Quaternionf t = new Quaternionf();
            v.turn(t, true);
            assertEquals(1, Math.abs(t.dot(q[i])), 1e-4);
            assertEquals(i * i * (i % 2 == 0 ? 1 : -1), v.signed());
            assertEquals(i & 7, v.bits(3));
            v.align();
            Vector3f s = new Vector3f();
            v.speed(s, true);
            assertEquals(i - 25, s.x, .4);
        }
    }

    @Test
    void aBrokenPacketIsRefused() {
        Collapse c = flats();
        c.step();
        byte[] w = new Track(c, b -> 1).tick(.05f);
        c.free();
        assertThrows(IllegalStateException.class, () -> new Shown(5, 3, -7).read(Arrays.copyOf(w, w.length / 2)));
        Random r = new Random(1);
        for (int i = 0; i < 300; i++) {
            byte[] bad = w.clone();
            for (int k = 0; k < 3; k++) bad[r.nextInt(Math.min(400, bad.length))] = (byte) r.nextInt();
            try {
                new Shown(5, 3, -7).read(bad);
            } catch (IllegalStateException fine) {
                // refused, not a crash of another kind
            }
        }
    }
}
