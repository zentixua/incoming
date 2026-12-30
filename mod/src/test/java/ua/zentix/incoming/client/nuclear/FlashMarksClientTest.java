package ua.zentix.incoming.client.nuclear;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.SectionMarks;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.flash.FlashChar;
import ua.zentix.incoming.nuclear.flash.FlashMarks;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

class FlashMarksClientTest {
    private static Set<List<Integer>> rebuilt(int[] was, int[] is) {
        Set<List<Integer>> out = new HashSet<>();
        FlashMarksClient.rebuilt(0, 0, was, is, (x, y, z) -> out.add(List.of(x, y, z)));
        return out;
    }

    @Test
    void onlySectionsWithMarksAreRebuiltAndNeighboursOnlyBesideThem() {
        int street = FlashChar.mark(FlashChar.key(5, 68, 5, Direction.UP), 1, 0), roof = FlashChar.mark(FlashChar.key(0, 208, 15, Direction.UP), 1, 0);
        int[] round = FlashMarksClient.round(FlashMarks.EMPTY.withChars(1, 0, new int[]{street, roof}));
        int low = 68 >> 4, high = 208 >> 4;
        assertEquals(Set.of(List.of(0, low, 0), List.of(0, high, 0), List.of(-1, high, 0), List.of(0, high, 1), List.of(-1, high - 1, 0), List.of(0, high - 1, 1)), rebuilt(new int[0], round),
                "the tower between them stays; west and south of the roof, and there the section under it");
        assertEquals(rebuilt(new int[0], round), rebuilt(round, new int[0]), "marks that go");
    }

    /** The law of one mark after another, for marks anywhere. */
    @Test
    void theTableSaysWhatEachMarkSays() {
        Random r = new Random(7);
        for (int n = 0; n < 50; n++) {
            int[] marks = new int[20];
            Set<List<Integer>> each = new HashSet<>();
            for (int i = 0; i < marks.length; i++) {
                int x = r.nextInt(16), y = r.nextInt(384) - 64, z = r.nextInt(16), s = y >> 4;
                marks[i] = FlashChar.mark(FlashChar.key(x, y, z, Direction.values()[r.nextInt(6)]), r.nextInt(8), r.nextInt(64));
                each.add(List.of(0, s, 0));
                for (int side = 0; side < 4; side++) {
                    if (!(side == 0 ? x == 0 : side == 1 ? x == 15 : side == 2 ? z == 0 : z == 15)) continue;
                    int dx = side == 0 ? -1 : side == 1 ? 1 : 0, dz = side == 2 ? -1 : side == 3 ? 1 : 0;
                    each.add(List.of(dx, s, dz));
                    if ((y & 15) == 0) each.add(List.of(dx, s - 1, dz));
                    if ((y & 15) == 15) each.add(List.of(dx, s + 1, dz));
                }
            }
            assertEquals(each, rebuilt(new int[0], FlashMarksClient.round(new FlashMarks(List.of(new FlashMarks.Layer(1, 0, marks, new int[0], new long[0]))))));
        }
    }

    /** Marks foreseen in flight have no number and no time of their flash yet; only another picture counts, and where. */
    @Test
    void foreseenMarksAreTheSameWhateverTheirNumber() {
        int street = FlashChar.mark(FlashChar.key(5, 68, 5, Direction.UP), 1, 0), roof = FlashChar.mark(FlashChar.key(0, 208, 15, Direction.UP), 1, 0), darker = FlashChar.mark(FlashChar.key(5, 68, 5, Direction.UP), 2, 0);
        FlashMarks ahead = FlashMarks.EMPTY.withChars(-1, 0, new int[]{street, roof}), now = FlashMarks.EMPTY.withChars(12, 9000, new int[]{street, roof}), other = FlashMarks.EMPTY.withChars(12, 9000, new int[]{darker, roof});
        assertEquals(true, now.looks(ahead));
        assertEquals(0, java.util.Arrays.stream(FlashMarksClient.apart(ahead, now)).filter(m -> m != 0).count());
        assertEquals(false, other.looks(ahead));
        int[] apart = FlashMarksClient.apart(ahead, other);
        assertEquals(SectionMarks.bit(0, 0, 0), apart[(68 >> 4) - FlashMarksClient.LOWEST]);
        assertEquals(0, apart[(208 >> 4) - FlashMarksClient.LOWEST]);
    }

    /** The ruins send all marks of their chunk again, less those that went with a wall: hundreds of sections were built again to look as they did. */
    @Test
    void marksSentAgainRedrawOnlyWhereTheyAreOthers() {
        int street = FlashChar.mark(FlashChar.key(5, 68, 5, Direction.UP), 1, 0), roof = FlashChar.mark(FlashChar.key(5, 200, 5, Direction.UP), 1, 0);
        FlashMarks all = FlashMarks.EMPTY.withChars(1, 0, new int[]{street, roof}), less = FlashMarks.EMPTY.withChars(1, 0, new int[]{street});
        FlashMarksClient.Held old = new FlashMarksClient.Held(all, FlashMarksClient.round(all));
        assertEquals(Set.of(), heights(old, old, all, true));
        assertEquals(Set.of(200 >> 4), heights(old, old, less, true));
        assertEquals(Set.of(200 >> 4, 68 >> 4), heights(old, old, less, false), "a layer came into sight");
        assertEquals(Set.of(200 >> 4, 68 >> 4), heights(old, null, less, true), "others came between");
    }

    private static Set<Integer> heights(FlashMarksClient.Held old, FlashMarksClient.Held before, FlashMarks now, boolean sameLayers) {
        Set<Integer> out = new HashSet<>();
        new FlashMarksClient.Received(7, new FlashMarksClient.Held(now, FlashMarksClient.round(now)), before, before == null ? new int[0] : FlashMarksClient.apart(before.marks(), now)).drawn(old, sameLayers, (x, y, z) -> out.add(y));
        return out;
    }

    /** Hundreds of chunks are marked within a few ticks: their marks are gone through where the packet is read, and the client thread is left with the table. */
    @Test
    void marksAreGoneThroughBeforeTheClientThread() {
        int mark = FlashChar.mark(FlashChar.key(5, 68, 5, Direction.UP), 1, 0);
        var rest = FlashMarksClient.receive(new S2C.NukeFlashMarks(7, new FlashMarks(List.of(new FlashMarks.Layer(1, 0, new int[]{mark}, new int[0], new long[0])))));
        assertEquals(SectionMarks.bit(0, 0, 0), rest.now().round()[(68 >> 4) - FlashMarksClient.LOWEST]);
        assertEquals(0, FlashMarksClient.chunks(), "shown in the packets' order, on the client thread");
    }
}
