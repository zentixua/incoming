package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Shape;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Hundreds of strikes at once: nothing they give is lost, and an engine that goes keeps no blocks. */
class MatterRaidTest {
    private static Release release(double soot, int seed) { return new Release(seed, 64, 0, Shape.ball(0, 0, 0, 2), Amounts.matter(soot, 0, 0, 0), 0, seed, Dust.EARTH, false); }

    private static double soot(List<Release> l) { return l.stream().mapToDouble(r -> r.amounts().soot()).sum(); }

    /** 300 strikes of seven sources, a third of them needing six parts of a step that has one: all of it comes out, never more than a step takes. */
    @Test
    void aStepWithoutPlaceForAllOwesTheRest() {
        List<Release> now = new ArrayList<>(), owed = new ArrayList<>(); for (int i = 0; i < 2100; i++) now.add(release(1, i));
        double given = 0; int steps = 0;
        while (!now.isEmpty()) {
            double[] parts = new double[now.size()]; for (int i = 0; i < parts.length; i++) parts[i] = now.get(i).seed() % 3 == 0 ? 6 * now.get(i).amounts().soot() : 1;
            List<Release> part = MatterEngine.share(now, parts, 1, owed);
            assertTrue(part.size() <= MatterEngine.MOST); given += soot(part); now = owed; owed = new ArrayList<>(); assertTrue(++steps < 40, "it ends");
        }
        assertEquals(2100, given, 1e-6);
    }

    /**
     * A layer on the ground gives the same in each of a step's parts, and owes the rest. A burst comes whole in however few parts there are, in as much more room: given bit by bit
     * beside a great cloud it lost its throw to the air round it and lay as a heap.
     */
    @Test
    void aBurstComesWholeAndALayerOwes() {
        Release layer = new Release(0, 64, 0, Shape.disc(0, 0, 0, 5, 1), Amounts.matter(6, 0, 0, 0), 0, 1, Dust.EARTH, false);
        List<Release> owed = new ArrayList<>(), part = MatterEngine.share(List.of(layer, release(2, 2)), new double[]{6, 1}, 2, owed);
        assertEquals(1 + 1, soot(part), 1e-9); assertEquals(4, soot(owed), 1e-9);
        owed.clear(); part = MatterEngine.share(List.of(release(6, 1)), new double[]{6}, 2, owed);
        assertEquals(List.of(), owed); assertEquals(6, 2 * soot(part), 1e-9); assertEquals(3, part.getFirst().volume() / release(6, 1).volume(), 1e-6);
    }

    @Test
    void aStrikeWaitsWhereAStepIsFull() {
        assertTrue(Matter.fits(1000, 24, 1024)); assertFalse(Matter.fits(1000, 25, 1024));
        assertTrue(Matter.fits(1024, 0, 1000), "one that gives nothing is not held up");
        assertTrue(Matter.fits(0, 2000, 1024), "one too big for any step is not held up for ever");
    }

    /** A sleep, a rejoin or another setting makes a new engine over the same blocks: the old one's bricks are not read for ever. */
    @Test
    void anEngineThatGoesLetsGoOfItsBlocks() {
        Set<List<Integer>> asked = new HashSet<>();
        MatterGrid g = new MatterGrid(512, new MatterBlocks() {
            @Override public float height(float x, float z) { return 64; }
            @Override public Dust kind(float x, float z) { return Dust.EARTH; }
            @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
            @Override public boolean fill(int level, int bx, int by, int bz, ByteBuffer out) { return true; }
            @Override public boolean full(int x, int y, int z) { return false; }
            @Override public void release(int level, int bx, int by, int bz) { assertTrue(asked.remove(Arrays.asList(level, bx, by, bz)), "asked once, let go once"); }
        });
        g.make(0, 0, 8, 0); g.make(0, 5, 8, 0);
        for (Brick b : g.at) if (b != null) asked.add(Arrays.asList(b.level, b.x, b.y, b.z));
        Brick full = g.get(0, 5, 8, 0); full.full = true; g.drop(full);
        assertTrue(asked.size() > 8); g.release(); assertEquals(Set.of(), asked);
    }
}
