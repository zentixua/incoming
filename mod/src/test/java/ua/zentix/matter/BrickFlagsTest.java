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

    /** A brick that was told of changed blocks goes by its own pressure until the one over it is told too, and knows a solution later that it did: taken twice, or not at all, what the parent pushes with would be a kick. */
    @Test
    void aBrickGoesAloneOnlyWhileItsParentHasNotHeardWhatItWasTold() {
        Brick b = new Brick(0, 1, 0, 0, 0, 1), p = b.parent = new Brick(1, 2, 0, 0, 0, 0); p.told = 1; b.told = 2; int plain = b.flags();
        assertFalse(b.hears(true), "nothing changed"); assertEquals(plain, b.flags());
        p.told = 3; assertFalse(b.hears(false), "blocks changed elsewhere in the parent: what this brick was told is older"); assertEquals(plain, b.flags());
        b.told = 4; assertTrue(b.hears(false)); assertEquals(plain | 8, b.flags(), "it knows more than its parent");
        assertTrue(b.hears(false)); assertEquals(plain | 24, b.flags(), "and did as the pressure was solved last"); assertFalse(b.hears(false), "the card is told once");
        p.told = 5; assertTrue(b.hears(true)); assertEquals(plain | 16, b.flags(), "its own pressure is still the whole of it");
        assertTrue(b.hears(true)); assertEquals(plain, b.flags()); assertFalse(b.hears(true));
    }

    /** A test of the whole word made the picture ask for walls in every brick under a roof. */
    @Test
    void noShaderTakesTheWholeWordOfFlags() throws Exception {
        Pattern whole = Pattern.compile("base\\.w\\s*[=!<>]=?|\\b[aq]\\.w\\s*!=\\s*0\\b(?!\\.)");
        for (File f : Objects.requireNonNull(new File(Objects.requireNonNull(MatterGl.class.getResource("/assets/matter/shaders")).toURI()).listFiles()))
            assertFalse(whole.matcher(Files.readString(f.toPath())).find(), f.getName());
    }
}
