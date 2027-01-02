package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.Objects;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** What a brick tells the shaders of its blocks and of how it is seen, and that none of them takes one flag for another. */
class BrickFlagsTest {
    /** A brick with its apron; {@code full(y)}: that layer is solid. */
    private static ByteBuffer layers(java.util.function.IntPredicate full) {
        int n = MatterEngine.PAD; ByteBuffer b = ByteBuffer.allocateDirect(4 * n * n * n);
        for (int z = 0; z < n; z++) for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            boolean solid = full.test(y); int at = 4 * (x + n * (y + n * z)); byte on = (byte) (solid ? 0 : 255);
            b.put(at, on).put(at + 1, (byte) (solid || y > 0 && full.test(y - 1) ? 0 : 255)).put(at + 2, on).put(at + 3, on);
        }
        return b;
    }

    @Test
    void onlyAirWithAShutFaceOverItIsUnder() {
        assertFalse(MatterEngine.under(layers(y -> false)), "open air");
        assertFalse(MatterEngine.under(layers(y -> y < 6)), "bare ground");
        assertFalse(MatterEngine.under(layers(y -> true)), "solid ground");
        assertTrue(MatterEngine.under(layers(y -> y < 3 || y == 9)), "a room");
        assertTrue(MatterEngine.under(layers(y -> y > 9)), "a roof up to the brick's top");
    }

    /** The floor of a hall has its ceiling bricks higher: taken for open land there, its air kept its heat by another law than that over it, and blew for ever. */
    @Test
    void aRoofIsARoofHoweverHigh() {
        int[] pass = {0}; Brick[] hall = new Brick[3]; for (int i = 0; i < 3; i++) { hall[i] = new Brick(i, 0, 0, i, 0, 0); if (i > 0) { hall[i - 1].near[16] = hall[i]; hall[i].near[10] = hall[i - 1]; } }
        java.util.function.BiConsumer<Brick, ByteBuffer> read = (b, of) -> { b.under = MatterEngine.under(of); b.lids(of); };
        read.accept(hall[0], layers(y -> y < 3)); read.accept(hall[1], layers(y -> false)); read.accept(hall[2], layers(y -> y > 9));
        assertFalse(hall[0].under); assertTrue(hall[0].covered(++pass[0]), "two bricks up"); assertTrue(hall[1].covered(++pass[0])); assertTrue(hall[2].covered(++pass[0]));
        read.accept(hall[2], layers(y -> false)); for (Brick b : hall) assertFalse(b.covered(++pass[0]), "the roof has gone");
        // where its level ends the coarser one knows
        Brick floor = hall[0], over = new Brick(5, 1, 0, 0, 0, 0); floor.near[16] = null; floor.parent = over; floor.octant = 0;
        read.accept(over, layers(y -> y < 2 || y == 14)); assertTrue(floor.covered(++pass[0])); read.accept(over, layers(y -> y < 5)); assertFalse(floor.covered(++pass[0]), "a face lower than its own top is none over it");
        read.accept(floor, layers(y -> true)); read.accept(over, layers(y -> y < 2 || y == 14)); assertFalse(floor.covered(++pass[0]), "solid ground");
    }

    /** Seen as its parent, clear air beside a dense cloud showed the parent's spread of that cloud: a dark scrap apart from it. */
    @Test
    void clearAirBeforeMatterIsSeenAsItself() {
        Brick b = new Brick(0, 6, 1, 1, 0, 1); b.parent = new Brick(1, 7, 0, 0, 0, 0); b.parent.grain = 0; b.empty = b.claimed = true;
        for (int i = 0; i < 40; i++) { b.smooth++; b.kept(); assertFalse(b.leaves(4), "kept before a neighbour's matter"); b.grain = b.turned(false); }
        assertEquals(0, b.grain);
        b.claimed = false; int gone = 0;
        while (true) { b.idle++; b.smooth++; b.kept(); if (b.leaves(4)) break; b.grain = b.turned(false); gone++; }
        assertEquals(Brick.PARENT, b.grain, "goes as its parent, after " + gone);
        b.empty = false; b.claimed = true; b.smooth = 1; b.kept();
        assertEquals(1, b.smooth, "even matter says no more than the parent");
    }

    /** A brick goes over to its parent's own look: half its grandparent, the parent took its place with lumps of another size at once. */
    @Test
    void aBrickGoesOnlyOverToAParentThatIsItself() {
        Brick b = new Brick(0, 6, 1, 1, 0, 1), p = b.parent = new Brick(1, 7, 0, 0, 0, 0); p.kids = 1; b.smooth = p.smooth = 30;
        assertFalse(b.leaves(20), "the parent is seen as its own parent");
        for (int i = 0; i < 4; i++) p.grain = p.turned(false);
        assertTrue(b.leaves(20)); p.kids = 0; assertEquals(1, p.turned(false), "then it may turn itself");
    }

    /** A test of the whole word made the picture ask for walls in every brick under a roof. */
    @Test
    void noShaderTakesTheWholeWordOfFlags() throws Exception {
        Pattern whole = Pattern.compile("base\\.w\\s*[=!<>]=?|\\b[aq]\\.w\\s*!=\\s*0\\b(?!\\.)");
        for (File f : Objects.requireNonNull(new File(Objects.requireNonNull(MatterGl.class.getResource("/assets/matter/shaders")).toURI()).listFiles()))
            assertFalse(whole.matcher(Files.readString(f.toPath())).find(), f.getName());
    }
}
