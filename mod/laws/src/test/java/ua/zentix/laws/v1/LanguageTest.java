package ua.zentix.laws.v1;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class LanguageTest {
    private static final Cause BY = Cause.of("mod", new UUID(1, 2), null);
    private static final Place AT = Place.of("world", null, 1, 2, 3);

    @Test
    void everyCallReturnsAnotherAndAmountsAddUp() {
        Gift empty = Gift.at(AT, 0, BY), a = empty.put("tnt", 2).put("tnt", 3), b = empty.put("tnt", 5);
        assertEquals(b.toString().replaceAll("\\[D@\\w+", ""), a.toString().replaceAll("\\[D@\\w+", ""));
        assertNotEquals(empty.toString(), a.toString());
    }

    @Test
    void whatIsNoNumberThrowsInTheCallThatBringsIt() {
        assertThrows(IllegalArgumentException.class, () -> Gift.at(AT, 0, BY).heat(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> Gift.at(AT, -1, BY));
        assertThrows(IllegalArgumentException.class, () -> Gift.at(AT, 0, BY).light(-1));
        assertThrows(IllegalArgumentException.class, () -> Rule.at(AT, 0, BY).times("weight", -1));
        assertThrows(IllegalArgumentException.class, () -> Place.of("world", null, Double.POSITIVE_INFINITY, 0, 0));
    }

    @Test
    void sparedIsAnsweredForThatWordAlone() {
        Cause c = BY.spares("blocks");
        assertFalse(c.may("blocks"));
        assertTrue(c.may("creatures"));
        assertTrue(BY.may("blocks"));
    }
}
