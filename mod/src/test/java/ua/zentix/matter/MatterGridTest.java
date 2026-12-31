package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Dust;

import java.nio.ByteBuffer;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where a strike stands on the ground there are cells of every size, whatever the ground's height. */
class MatterGridTest {
    private static MatterGrid grid(int ground) { return grid(512, ground); }
    private static MatterGrid grid(int slots, int ground) {
        return new MatterGrid(slots, new MatterBlocks() {
            @Override public float height(float x, float z) { return ground; }
            @Override public Dust kind(float x, float z) { return Dust.EARTH; }
            @Override public boolean solid(int level, int bx, int by, int bz) { return GameBlocks.under((int) ((by + 1) * MatterGrid.UP[level] * 16), ground); }
            @Override public boolean fill(int level, int bx, int by, int bz, ByteBuffer out) { return true; }
            @Override public boolean full(int x, int y, int z) { return y < ground; }
        });
    }

    /** A house of blocks one thick, 9 m high, over ground at 64, none of it read yet: the room is air, its walls and roof hold. */
    @Test
    void aRoomNotReadYetIsOpenInside() {
        GameBlocks.Open open = (x, y, z) -> y >= 64 && !(Math.max(Math.abs(x), Math.abs(z)) == 5 && y < 73 || Math.max(Math.abs(x), Math.abs(z)) <= 5 && y == 72);
        java.util.function.IntBinaryOperator top = (x, z) -> Math.max(Math.abs(x), Math.abs(z)) <= 5 ? 73 : 64;
        ByteBuffer bare = ByteBuffer.allocate(18 * 18 * 18 * 4), out = ByteBuffer.allocate(18 * 18 * 18 * 4);
        GameBlocks.estimate(0, 0, 8, 0, top, null, bare); GameBlocks.estimate(0, 0, 8, 0, top, open, out);
        assertEquals(0, air(bare, 2, 4, 2)); assertEquals(255, air(out, 2, 4, 2));
        assertEquals(255, out.get(at(2, 4, 2)) & 255, "from cell to cell in the room");
        assertEquals(0, air(out, 10, 4, 2), "the wall"); assertEquals(0, out.get(at(10, 4, 2)) & 255, "nothing passes it");
        assertEquals(0, air(out, 2, 16, 2), "the roof"); assertEquals(0, out.get(at(2, 0, 2) + 1) & 255, "the floor");
        assertEquals(255, air(out, 14, 4, 2), "the street");
    }

    /** What changed is named before the step has all its bricks: some of those go meanwhile, and others have their slots. */
    @Test
    void bricksThatWentAreNotNamedToTheCard() {
        MatterGrid g = grid(0); Brick gone = g.make(0, 0, 0, 0), stays = g.make(0, 5, 0, 0), beside = g.make(0, 6, 0, 0); List<Brick> named = List.of(gone, stays, stays);
        g.drop(gone); g.make(0, 20, 0, 0); assertNotNull(g.at[gone.slot], "its slot is another's");
        assertEquals(List.of(stays, beside), List.copyOf(g.round(named)));
    }

    /** Of a great cloud's widest bricks those deep in the rock are left out, never one with ground in it: on a flat world at the bottom, on a mountain, over a valley under it. */
    @Test
    void theWidestBricksAreNotMadeInRock() {
        assertTrue(GameBlocks.buried(0, -64, 65, 63)); assertTrue(GameBlocks.buried(0, -64, 300, 63)); assertTrue(GameBlocks.buried(-64, -64, -60, 63));
        assertFalse(GameBlocks.buried(0, -64, -60, Integer.MAX_VALUE), "a flat world's ground"); assertFalse(GameBlocks.buried(256, -64, 300, 63), "the valley under a mountain");
        for (int high = -256; high <= 512; high += 8) for (int floor : new int[]{-60, 20, 30, 65, 300}) assertEquals(GameBlocks.buried(Math.ceilDiv(high, 512) * 512, -64, floor, 63) || high <= -64, GameBlocks.buried(high, -64, floor, 63), "one in it goes with the wide one: " + high + " over " + floor);
    }

    /** Ground just under the surface gets no fine bricks once it was seen, and gets them again when it is dug. */
    /** Dropped, the neighbour would make it again at the next step: the cloud flashed every six steps. */
    @Test
    void aBrickANeighboursMatterIsAboutToEnterStays() {
        Brick b = new Brick(0, 0, 0, 0, 0, 1); b.smooth = 5; b.parent = new Brick(1, 1, 0, 0, 0, 2); b.parent.grain = 0;
        assertTrue(b.leaves(4)); assertFalse(b.leaves(20));
        b.claimed = true; assertFalse(b.leaves(4));
        b.idle = 6; assertTrue(b.leaves(4), "empty");
    }

    /** In the step that brings the wider levels the old smoke's bricks have parents the card does not know yet: new matter that finds no slot takes none of them, or what they hold is lost. */
    @Test
    void smokeStaysTillItsNewParentIsKnown() {
        MatterGrid g = grid(448, 64); for (int i = 0; i < 40; i++) g.make(7, i % 8, 1, i / 8); g.settle(); List<Brick> old = List.copyOf(g.levels.get(7)); for (int i = 0; g.freeSlots() > 40; i++) g.make(0, 4 * i, 8, 0); g.settle();
        assertTrue(g.deepen(true, false)); for (Brick b : old) { b.idle = 0; b.smooth = 9; } g.spare(old); for (int i = 0; i < 20; i++) g.make(0, -9 - 4 * i, 8, 0);
        for (Brick b : old) assertEquals(b, g.at[b.slot]); g.settle(); assertFalse(g.going(old).isEmpty(), "from the next step on they may go");
    }

    /** New matter that finds no slot takes that of a brick already seen as its parent, or empty, never of one still seen as itself: two to seven a step went so after a blast, and the cloud leapt. */
    @Test
    void aBrickSeenAsItselfIsNotTakenForNewMatter() {
        MatterGrid g = grid(448, 64); for (int i = 0; i < 12; i++) g.make(3, 3 * i, 1, 40); for (int i = 0; g.freeSlots() > 28; i++) g.make(0, 4 * i, 8, 0); g.settle();
        List<Brick> even = List.copyOf(g.levels.get(3)).stream().filter(b -> b.z == 40).toList(); for (Brick b : even) { b.idle = 0; b.smooth = 9; b.grain = 4; }
        g.spare(even); assertNull(g.make(0, 1, 8, 0)); for (Brick b : even) assertEquals(b, g.at[b.slot], "still seen as itself");
        for (Brick b : even) b.grain = Brick.PARENT; g.spare(even); assertNotNull(g.make(0, 1, 8, 0)); assertTrue(even.stream().anyMatch(b -> g.at[b.slot] != b), "seen as its parent it goes");
    }

    /** Old bricks told to go that finer ones beside hold are no bricks to come: counted so, the old cloud was left as fine as it was for two seconds, and the strike's cells grew for it. */
    @Test
    void whatIsHeldFromBesideIsNotCountedAsGoing() {
        MatterGrid g = grid(0); Brick fine = g.make(0, 0, 4, 0), far = g.make(1, 40, 4, 0); List<Brick> held = new java.util.ArrayList<>(); for (Brick b : g.at) if (b != null && b != fine && b.level < 4) held.add(b);
        var go = g.going(held); assertTrue(go.contains(far)); assertTrue(go.contains(far.parent), "what goes with those in it"); assertFalse(go.contains(fine.parent)); for (Brick b : go) assertTrue(b.x * 16 * MatterGrid.ACROSS[b.level] > 300, "beside the fine one: " + b.level);
        held.add(fine); assertTrue(g.going(held).contains(fine.parent), "once the fine one goes too");
    }

    /** In a battle half of all bricks held nothing, most of them coarser ones beside others that held nothing: the air next to matter needs its brick, not that brick a step of cells of its own. */
    @Test
    void anEmptyBrickHoldsNoCoarserOnesBeside() {
        MatterGrid m = grid(0), g = grid(0); Brick asked = m.margin(0, 1, 4, 1); assertEquals(MatterGrid.SHALLOW, m.births, "its parents alone"); assertNotNull(asked.parent);
        assertNull(m.get(1, 1, 2, 0)); assertTrue(m.step(asked)); assertNotNull(m.get(1, 1, 2, 0), "matter came into it"); MatterGrid s = grid(0); s.margin(0, 1, 4, 1); s.make(0, 1, 4, 1); assertNotNull(s.get(1, 1, 2, 0), "a source gives into it");
        Brick fine = g.make(0, 1, 4, 1), beside = g.get(1, 1, 2, 0); assertTrue(g.births > MatterGrid.SHALLOW); assertNotNull(beside, "matter's own brick has its step of cells"); g.settle();
        assertFalse(g.loose(beside), "not read yet"); beside.empty = true; assertFalse(g.loose(beside), "not read yet"); fine.empty = true; assertTrue(g.loose(beside)); fine.idle = -3; assertFalse(g.loose(beside), "a source gives into it"); fine.idle = 0;
        fine.empty = false; assertFalse(g.loose(beside), "matter is in it"); fine.empty = true; beside.empty = false; assertFalse(g.loose(beside), "matter beside it"); beside.empty = true; g.great = true; assertFalse(g.loose(beside), "round a cloud kilometres high");
    }

    /** An hour's smoke drifts off in the widest cells there are, beside clouds that leave but the coarse levels' own slots. The wider levels find room there while it is a sixteenth of the store, and then the store never fills with it; asked for by a
     * great burst when it was full, they had none, and the burst had no cap. */
    @Test
    void aStoreOfOldSmokeGetsWiderLevels() {
        MatterGrid late = grid(448, 64); for (int i = 0; i < 448; i++) late.make(7, i % 20, 1, i / 20); assertTrue(late.freeSlots() < 5); assertFalse(late.deepen(true, true), "too late");
        List<Brick> full = List.copyOf(late.levels.get(7)); late.settle(); int[] rounds = {0}; assertTrue(late.hand(() -> { rounds[0]++; for (Brick b : late.gone) assertNotNull(b.parent, "it has nobody to give to"); for (Brick b : late.gone) assertFalse(late.fresh.contains(b.parent), "a parent the card does not know yet"); late.settle(); }, b -> b.x));
        assertEquals(MatterGrid.LEVELS, late.deep); assertTrue(rounds[0] > 1); for (Brick b : full) assertNotNull(b.parent); for (int l = 7; l < 10; l++) for (Brick b : late.levels.get(l)) assertNotNull(b.parent, "level " + l); assertTrue(late.freeSlots() > 30, late.freeSlots() + " free");
        MatterGrid g = grid(448, 64); for (int i = 0; i < 28; i++) assertNotNull(g.make(7, i % 7, 1, i / 7)); g.settle();
        for (int i = 0; g.freeSlots() > 448 / 16 + 4; i++) g.make(0, 4 * i, 8, 0);
        List<Brick> old = List.copyOf(g.levels.get(7)); assertTrue(g.deepen(true, false), g.freeSlots() + " free"); assertEquals(MatterGrid.LEVELS, g.deep); for (Brick b : old) assertNotNull(b.parent);
        assertTrue(g.deepen(true, true), "the great burst after it");
    }

    /** A cloud kilometres high over a strike's: what stands goes on, under parents of its own, and nothing coarse is left for the strike after it. */
    @Test
    void theCoarsestLevelsComeAndGoWithTheEventThatNeedsThem() {
        MatterGrid g = grid(64); List<Brick> all = new java.util.ArrayList<>();
        for (int[] at : new int[][]{{0, 7}, {-1, 8}, {300, 9}, {-5000, 7}}) all.add(g.make(0, at[0], at[1], -at[0]));
        assertEquals(0, g.levels.get(MatterGrid.SHALLOW).size()); int before = g.births; g.settle();
        assertTrue(g.deepen(true, true)); assertEquals(MatterGrid.LEVELS, g.deep); assertTrue(g.births > before);
        for (Brick b : all) {
            Brick k = b; assertEquals(b, g.get(0, b.x, b.y, b.z));
            for (int l = 0; l < MatterGrid.LEVELS - 1; l++) {
                assertEquals(l, k.level); Brick up = k.parent; assertEquals(k, up.child[k.octant]);
                double s = MatterGrid.ACROSS[l], u = MatterGrid.UP[l], w = MatterGrid.ACROSS[l + 1], v = MatterGrid.UP[l + 1];
                assertTrue(up.x * w <= k.x * s && (up.x + 1) * w >= (k.x + 1) * s && up.y * v <= k.y * u && (up.y + 1) * v >= (k.y + 1) * u && up.z * w <= k.z * s && (up.z + 1) * w >= (k.z + 1) * s);
                k = up;
            }
            assertNull(k.parent);
        }
        for (Brick b : g.levels.get(MatterGrid.SHALLOW - 1)) assertTrue(g.dirty[b.slot], "the card hears of its parent");
        for (List<Brick> l : g.levels) for (Brick b : l) { int kids = 0; for (Brick k : b.child) if (k != null) kids++; assertEquals(kids, b.kids); }
        assertFalse(g.deepen(false, false), "matter is still there"); assertEquals(MatterGrid.LEVELS, g.deep);
        for (List<Brick> l : g.levels) for (Brick b : List.copyOf(l)) g.drop(b);
        assertTrue(g.deepen(false, false)); assertEquals(MatterGrid.SHALLOW, g.deep);
        Brick b = g.make(0, 0, 7, 0); while (b.parent != null) b = b.parent; assertEquals(MatterGrid.SHALLOW - 1, b.level);
    }

    /** Round a detonation's cloud no cell lies beside one two sizes finer: the mean of the cloud would show in it. */
    @Test
    void theCoarsestLevelsStepByOneToo() {
        MatterGrid g = grid(-9000); Brick early = g.make(3, 0, 3, 0); g.settle(); assertTrue(g.deepen(true, true)); g.make(3, -1, 4, 1);
        assertTrue(early.kids == 0); int asked = 0;
        for (int l = 0; l < MatterGrid.LEVELS - 1; l++) for (Brick b : g.levels.get(l)) {
            int up = MatterGrid.ratioUp(l);
            for (int[] e : new int[][]{{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}}) {
                asked++; int x = b.x + e[0] >> 1, y = up == 2 ? b.y + e[1] >> 1 : b.y + e[1], z = b.z + e[2] >> 1;
                if (up == 1 && e[1] != 0) continue;       // cells as high as these: the same step
                assertNotNull(g.get(l + 1, x, y, z), "beside " + l + ": " + b.x + " " + b.y + " " + b.z);
            }
        }
        assertTrue(asked > 100);
    }

    /** Parents for all or for none: half a tree would leave bricks nobody averages. */
    @Test
    void aFullGridWaitsForItsCoarsestLevels() {
        MatterGrid g = grid(64); for (int i = 0; g.freeSlots() > 5; i++) g.make(7, 40 * i, 0, 0);
        assertFalse(g.deepen(true, true)); assertEquals(MatterGrid.SHALLOW, g.deep); assertEquals(0, g.levels.get(MatterGrid.SHALLOW).size());
    }

    @Test
    void aBrickFullOfBlocksIsNotMadeAgainUntilItIsDug() {
        MatterGrid g = grid(64); Brick b = g.make(0, 0, 7, 0); assertNotNull(b); int free = g.freeSlots();
        b.full = true; g.drop(b); assertEquals(free + 1, g.freeSlots());
        assertNull(g.make(0, 0, 7, 0)); assertNotNull(g.make(0, 0, 8, 0), "the air over it");
        g.opened(0, 0, 7, 0); assertNotNull(g.make(0, 0, 7, 0));
        b = g.get(0, 0, 7, 0); b.full = true; g.drop(b);
        for (int i = 0; i < MatterGrid.REMEMBERED + 20; i++) g.pass();
        assertNotNull(g.make(0, 0, 7, 0), "it is looked at again");
    }

    /** Under a roof the estimate of blocks not read yet is solid: such a brick stays, and what was read decides. */
    @Test
    void anEstimateNeverMakesABrickFull() {
        ByteBuffer cells = ByteBuffer.allocate(18 * 18 * 18 * 4);
        Brick fine = new Brick(0, 0, 0, 0, 0, 1), coarse = new Brick(1, 2, 0, 0, 0, 2);
        MatterGrid.read(fine, false, cells); org.junit.jupiter.api.Assertions.assertFalse(fine.full, "a guess");
        MatterGrid.read(coarse, true, cells); org.junit.jupiter.api.Assertions.assertFalse(coarse.full, "a room may show in finer cells");
        MatterGrid.read(fine, true, cells); org.junit.jupiter.api.Assertions.assertTrue(fine.full);
        cells.put(at(15, 0, 3) + 3, (byte) 1); MatterGrid.read(fine, true, cells); org.junit.jupiter.api.Assertions.assertFalse(fine.full, "one cell of air");
    }

    /** What was read when a place was dug is not let go of before its brick is made. */
    @Test
    void aDugPlaceKeepsTheBlocksItWasNamedWith() {
        int[] released = {0};
        MatterGrid g = new MatterGrid(512, new MatterBlocks() {
            @Override public float height(float x, float z) { return 0; }
            @Override public Dust kind(float x, float z) { return Dust.EARTH; }
            @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
            @Override public boolean fill(int level, int bx, int by, int bz, ByteBuffer out) { return true; }
            @Override public boolean full(int x, int y, int z) { return false; }
            @Override public void release(int level, int bx, int by, int bz) { released[0]++; }
        });
        Brick b = g.make(0, 0, 0, 0); b.full = true; g.drop(b); g.opened(0, 0, 0, 0); assertEquals(0, released[0]);
        assertNotNull(g.make(0, 0, 0, 0)); for (int i = 0; i < 2 * MatterGrid.REMEMBERED; i++) g.pass();
        assertEquals(0, released[0], "the brick holds them now");
        b = g.get(0, 0, 0, 0); b.full = true; g.drop(b); g.forget(); assertNotNull(g.make(0, 0, 0, 0), "a clean start");
    }

    /** Every brick with a point of the shape is kept, those in the corners of its box and in a ring's hole are not. */
    @Test
    void aRoundShapeTakesTheBricksItMeets() {
        float[] ball = {3, 10, -5, 20, 1, 0}, ring = {3, 0, -5, 40, 0, 25};
        java.util.Random r = new java.util.Random(1);
        for (float[] s : new float[][] {ball, ring}) for (int i = 0; i < 20000; i++) {
            float x = s[0] + (r.nextFloat() - .5f) * 100, y = s[1] + (r.nextFloat() - .5f) * 60, z = s[2] + (r.nextFloat() - .5f) * 100;
            double across = Math.hypot(x - s[0], z - s[2]);
            boolean in = s == ball ? Math.hypot(across, y - s[1]) <= 20 : across <= 40 && across >= 25;
            if (in) org.junit.jupiter.api.Assertions.assertTrue(MatterEngine.meets((float) Math.floor(x / 8) * 8, (float) Math.floor(y / 8) * 8, (float) Math.floor(z / 8) * 8, 8, 8, s), x + " " + y + " " + z);
        }
        org.junit.jupiter.api.Assertions.assertFalse(MatterEngine.meets(16, 24, 8, 8, 8, ball), "a corner of the box");
        org.junit.jupiter.api.Assertions.assertFalse(MatterEngine.meets(0, 0, -8, 8, 8, ring), "the hole");
    }

    /** Sources look for walls only below the highest cell or face that is not wholly open: the apron counts, a thin door too. */
    @Test
    void nothingStandsOverTheClearHeight() {
        ByteBuffer b = ByteBuffer.allocateDirect(18 * 18 * 18 * 4).order(java.nio.ByteOrder.nativeOrder()); while (b.hasRemaining()) b.put((byte) 255);
        b.clear(); Brick low = new Brick(0, 0, 0, 2, 0, 0); float up = MatterGrid.UP[0];
        assertEquals(Float.NEGATIVE_INFINITY, MatterEngine.clear(low, b), "all air");
        b.put(at(3, -1, 16) + 3, (byte) 0); assertEquals(32 * up, MatterEngine.clear(low, b), "ground in the apron");
        b.put(at(5, 6, 7), (byte) 254); assertEquals((32 + 7) * up, MatterEngine.clear(low, b), "a face a little shut");
        b.put(at(-1, 16, 0) + 1, (byte) 0); assertEquals((32 + 17) * up, MatterEngine.clear(low, b), "the top of the apron");
        assertEquals(Float.POSITIVE_INFINITY, low.clear, "not read yet: look");
    }

    /** A look is stopped by a face that is wholly shut, not by a cell that the ground cuts: its low face stands at a cell's foot, one at a side up to its top. */
    @Test
    void noFaceIsShutOverTheShutHeight() {
        ByteBuffer b = ByteBuffer.allocateDirect(18 * 18 * 18 * 4).order(java.nio.ByteOrder.nativeOrder()); while (b.hasRemaining()) b.put((byte) 255);
        b.clear(); Brick low = new Brick(0, 0, 0, 2, 0, 0); float up = MatterGrid.UP[0];
        for (int k = 0; k < 3; k++) b.put(at(5, 9, 7) + k, (byte) 1); assertEquals(Float.NEGATIVE_INFINITY, MatterEngine.shut(low, b), "cut by the ground, yet open");
        b.put(at(3, 4, 16) + 1, (byte) 0); assertEquals((32 + 4) * up, MatterEngine.shut(low, b), "ground under a cell");
        b.put(at(3, 4, 2), (byte) 0); assertEquals((32 + 5) * up, MatterEngine.shut(low, b), "a wall beside it"); b.put(at(3, 6, 2) + 2, (byte) 0); assertEquals((32 + 7) * up, MatterEngine.shut(low, b));
        assertEquals(Float.POSITIVE_INFINITY, low.shut, "not read yet: look");
    }

    private static int at(int x, int y, int z) { return (((z + 1) * 18 + y + 1) * 18 + x + 1) * 4; }
    private static int air(ByteBuffer b, int x, int y, int z) { return b.get(at(x, y, z) + 3) & 255; }

    /** Ground at 64 to 87, the usual, stands just over a brick of 4 m cells. */
    @Test
    void theSurfaceHasFineCellsAtAnyHeight() {
        for (int ground = -60; ground <= 320; ground++) for (int level = 0; level < 3; level++) {
            int y = Math.floorDiv(ground, (int) (MatterGrid.UP[level] * 16));
            for (int x = -1; x <= 0; x++) for (int z = -1; z <= 0; z++) assertNotNull(grid(ground).make(level, x, y, z), "level " + level + " at " + ground);
        }
    }

    /** With every slot taken new matter gets the slot of a brick named spare; one that matter came to since, or that others hang on, stays. */
    @Test
    void aSpareBrickGivesWayToNewMatter() {
        MatterGrid g = grid(0); int x = 0; while (g.make(0, x, 0, 0) != null) x += 2;
        int refused = g.refused; assertNull(g.make(0, 0, 0, 40)); org.junit.jupiter.api.Assertions.assertTrue(g.refused > refused);
        java.util.List<Brick> named = new java.util.ArrayList<>(g.levels.get(0)); Brick fed = named.get(0), parent = named.get(1).parent;
        for (Brick b : named) b.idle = 1;
        parent.idle = 1; named.add(0, parent); g.spare(named); fed.idle = 0;
        assertNotNull(g.make(0, 0, 0, 40));
        assertEquals(fed, g.at[fed.slot], "matter came since"); assertEquals(parent, g.at[parent.slot], "finer cells hang on it");
        org.junit.jupiter.api.Assertions.assertTrue(g.freeSlots() <= g.slots / 16 + 4, "no more go than the new place takes");
    }
}
