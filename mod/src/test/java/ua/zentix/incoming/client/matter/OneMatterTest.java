package ua.zentix.incoming.client.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.Matter;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OneMatterTest {
    /** A second engine took the first one's ground for its own without a word, and the first read its walls by the second's laws. */
    @Test
    void aSecondMatterIsRefusedAndToldWhoseTheFirstIs() {
        assertNotNull(MatterGame.MATTER);
        String why = assertThrows(IllegalStateException.class, () -> new Matter(new OurSurroundings())).getMessage();
        assertTrue(why.contains(OurSurroundings.class.getName()), why);
    }
}
