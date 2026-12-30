package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.blast.client.LandBlast;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;
import ua.zentix.scene.Scene;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Dust lies on hard ground once: a wave takes what it reaches and finds there, whoever tells of it and when. The whole way of it, a shut yard included: the lab's scene {@code swept}. */
class SweptTest {
    private static final Map<Dust, Scene.Lies> LIES = Map.of(Dust.EARTH, Scene.Lies.LOOSE, Dust.GREY, Scene.Lies.SETTLED);
    private static final double LAY = .0012 * 107;

    /** Paving with what stands on it; dust lies on the floor at 0, as the game answers under leaves, a bridge or the ceiling of the Nether. */
    private static MatterBlocks street(CoveredTest.Full full) {
        return new MatterBlocks() {
            @Override public float height(float x, float z) { return 0; }
            @Override public Dust kind(float x, float z) { return Dust.GREY; }
            @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
            @Override public boolean fill(int level, int bx, int by, int bz, ByteBuffer out) { return true; }
            @Override public boolean full(int x, int y, int z) { return y < 0 || full.at(x, y, z); }
        };
    }

    private static final MatterBlocks OPEN = street((x, y, z) -> false);

    private static Front wave(double kg) { return LandBlast.wave(LIES, kg, 0, .5); }

    /** What the wave lifts from its map's cells, as {@link Waves} reads them, m². */
    private static double lifts(MatterBlocks ground, Front law, double from, Swept.Share share, float x, float z) {
        float outer = (float) law.outer(), cell = 2 * outer / Waves.SIDE; double sum = 0;
        for (int j = 0; j < Waves.SIDE; j++) for (int i = 0; i < Waves.SIDE; i++) {
            float dx = (i + .5f) * cell - outer, dz = (j + .5f) * cell - outer; double r = Math.hypot(dx, dz);
            if (r < outer) sum += Waves.patch(ground, law, x, from, z, share, x + dx, z + dz, cell, r, 0).fine() * cell * cell;
        }
        return sum;
    }

    private static double lifts(Swept swept, Front law, double born, float x, float z) { return lifts(OPEN, law, Double.NaN, swept.share(born, 0, 0), x, z); }

    /** However many charges go off there, all their waves lift no more than lay under them; a day later it lies there again. The first one's map is that of a wave that asks nobody, to the bit. */
    @Test
    void aStreetIsSweptOnce() {
        for (double kg : new double[]{8, 19.2, 500, 2400, 5000}) {
            Front law = wave(kg); Swept street = new Swept(); double alone = lifts(OPEN, law, Double.NaN, null, 0, 0), one = lifts(street, law, 5, 0, 0), more = 0;
            assertEquals(alone, one, "the first finds all");
            for (int i = 0; i < 9; i++) more += lifts(street, law, 5.05 + .05 * i, 0, 0);
            double lay = Math.PI * law.outer() * law.outer() * LAY; assertTrue(one + more <= 1.02 * lay && more < 2.5 * one, kg + " kg: " + one + ", 9 more " + more + " of " + lay);
            assertEquals(alone, lifts(street, law, 6, 2.2f * (float) law.outer(), 0), .03 * alone, "beside it");
            assertEquals(alone, lifts(street, law, 3000, 0, 0), 1e-9 * alone, "it has settled again");
            // a joiner's clock begins at 0: what he is told of was before
            Swept joined = new Swept(); lifts(joined, law, -50, 0, 0); assertTrue(lifts(joined, law, 20, 0, 0) < .6 * alone); assertEquals(alone, lifts(joined, law, 1300, 0, 0), 1e-9 * alone);
        }
    }

    /** Soil gives as much to every wave. */
    @Test
    void thereIsAlwaysMoreSoil() {
        Front law = wave(19.2); Swept swept = new Swept(); double all = 0;
        for (int i = 0; i < 2; i++) { Waves.Patch p = Waves.patch(new MatterBlocks() {
            @Override public float height(float x, float z) { return 0; }
            @Override public Dust kind(float x, float z) { return Dust.EARTH; }
            @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
            @Override public boolean fill(int level, int bx, int by, int bz, ByteBuffer out) { return true; }
            @Override public boolean full(int x, int y, int z) { return y < 0; }
        }, law, 0, Double.NaN, 0, swept.share(i, 0, 0), 5, 5, 1, 7, 0); if (i == 0) all = p.fine(); else assertEquals(all, p.fine()); }
        assertTrue(all > 0);
    }

    /** A blast in a hall takes nothing from the street outside, and the next one there finds all of it; trees, a bridge or a ceiling over the street do not hide it from the account. */
    @Test
    void onlyWhatAWaveReachesIsTaken() {
        Front law = wave(19.2); double alone = lifts(OPEN, law, Double.NaN, null, 0, 0);
        MatterBlocks hall = street((x, y, z) -> y < 12 && Math.abs(x) < 8 && Math.abs(z) < 8 && !(y < 10 && Math.abs(x) < 7 && Math.abs(z) < 7)); Swept swept = new Swept();
        double in = lifts(hall, law, 1, swept.share(0, 0, 0), 0, 0); assertTrue(in < .5 * alone, "in the hall " + in + " of " + alone);
        double beyond = lifts(hall, law, Double.NaN, null, 70, 0); assertEquals(beyond, lifts(hall, law, Double.NaN, swept.share(1, 0, 0), 70, 0), .01 * beyond);
        MatterBlocks trees = street((x, y, z) -> y >= 6 && y < 9); Swept under = new Swept();
        double first = lifts(trees, law, Double.NaN, under.share(0, 0, 0), 0, 0), next = lifts(trees, law, Double.NaN, under.share(1, 0, 0), 0, 0); assertTrue(next < .6 * first, "under trees " + first + ", then " + next);
    }

    /** All that a row of strikes lifts is as much whichever is told of first, and told anew it is no more. */
    @Test
    void theOrderOfTellingMakesNoDust() {
        Front law = wave(19.2); double[] sum = new double[2]; Swept twice = new Swept();
        for (int turn = 0; turn < 2; turn++) {
            Swept swept = new Swept(); for (int i = 0; i < 6; i++) { int k = turn == 0 ? i : 5 - i; sum[turn] += lifts(swept, law, 10 * k, 12 * k, 0); }
        }
        assertEquals(sum[0], sum[1], .01 * sum[0], "newest first");
        List<Swept.Share> told = new ArrayList<>(); double again = 0;
        for (int k = 5; k >= 0; k--) { Swept.Share s = twice.share(10 * k, 0, 0); told.add(s); lifts(OPEN, law, Double.NaN, s, 12 * k, 0); }
        told.forEach(Swept.Share::back);
        for (int k = 0; k < 6; k++) again += lifts(twice, law, 10 * k, 12 * k, 0);
        assertEquals(sum[0], again, 1e-3 * sum[0], "told anew");
    }

    /** A strike that was over before one came has taken its dust all the same: the next lifts what it lifts for those who were there. */
    @Test
    void whatNobodySawIsGoneToo() {
        for (double high : new double[]{0, 20}) {
            Front law = LandBlast.wave(LIES, 50, high, .5); Swept there = new Swept(), late = new Swept(); lifts(there, law, 0, 0, 0); double left = lifts(there, law, 30, 9, 0), alone = lifts(OPEN, law, Double.NaN, null, 9, 0);
            late.share(0, 0, 0).unseen(law, 0, Double.NaN, 0); double found = lifts(late, law, 30, 9, 0);
            assertEquals(left, found, .06 * alone, high + " m up"); assertTrue(left < .7 * alone, left + " of " + alone);
        }
    }

    /** The cells of a great charge are wider than a square: none between them is passed over, and another wave finds nothing there (past the first distance, up to which none lifts anything). */
    @Test
    void wideCellsPassNoSquareOver() {
        Front law = wave(5000); Swept swept = new Swept(); lifts(swept, law, 0, 0, 0); Swept.Share next = swept.share(1, 0, 0); double wants = LAY;
        for (int i = -10; i < 10; i++) for (int j = -10; j < 10; j++) if (Math.hypot(4 * i + 2, 4 * j + 2) > law.r()[0] + 6) assertTrue(next.take(OPEN, Dust.GREY, 4 * i + 2, 0, 4 * j + 2, 1, wants, wants) < .01 * wants, i + " " + j);
    }

    /** A clock set back by a lagging server forgets nothing; one of another time does. */
    @Test
    void theClockOfAnotherTime() {
        Front law = wave(19.2); Swept swept = new Swept(); swept.at(1000); double alone = lifts(swept, law, 1000, 0, 0);
        swept.at(999); assertTrue(lifts(swept, law, 999, 0, 0) < .6 * alone); swept.at(500); assertEquals(alone, lifts(swept, law, 500, 0, 0));
    }
}
