package ua.zentix.incoming.client.nuclear;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.flash.FlashChar;
import ua.zentix.incoming.nuclear.flash.FlashMarks;

class FlashMarksClientTest {
    @Test
    void onlySectionsWithMarksAreRebuiltAndNeighboursOnlyBesideThem() {
        int street = FlashChar.mark(FlashChar.key(5, 64, 5, Direction.UP), 1, 0), roof = FlashChar.mark(FlashChar.key(0, 200, 15, Direction.UP), 1, 0);
        var sections = FlashMarksClient.sections(FlashMarks.EMPTY.withChars(1, 0, new int[]{street, roof}));
        assertEquals(2, sections.size(), "the tower between them stays: " + sections);
        assertEquals(0, sections.get(64 >> 4));
        assertEquals(1 | 8, sections.get(200 >> 4), "west and south");
    }
}
