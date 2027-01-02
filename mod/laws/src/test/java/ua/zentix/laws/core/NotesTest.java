package ua.zentix.laws.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** What is told of blocks that bent. */
class NotesTest {
    @Test void aLightPushTakesNothingBack() {
        Notes n = new Notes();
        n.bent(List.of(new Bent(1, 7, 10, .9)));
        n.bent(List.of(new Bent(2, 7, 5, .3)));
        assertEquals(List.of(), n.bent(9), "told before it was over");
        assertEquals(List.of(new Bent(1, 7, 10, .9)), n.bent(10));
        assertEquals(List.of(), n.bent(Long.MAX_VALUE), "told twice");
    }
}
