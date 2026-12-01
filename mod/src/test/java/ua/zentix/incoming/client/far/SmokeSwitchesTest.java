package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rig's diagnostic switches ({@code incoming.smoke.off}): parsed as listed, nothing changes unset. */
class SmokeSwitchesTest {
    @Test
    void parsesTheList() {
        assertEquals(new SmokeSwitches(true, false, true, false, false, false), SmokeSwitches.parse("merge, Conceal"));
        assertEquals(new SmokeSwitches(true, true, true, true, true, true), SmokeSwitches.parse("all"));
        assertEquals(new SmokeSwitches(true, true, true, true, true, true), SmokeSwitches.parse("unbounded"));
        assertFalse(SmokeSwitches.parse("").any());
        assertEquals("-", SmokeSwitches.NONE.label());
        assertEquals("fit+share", SmokeSwitches.parse("share,fit").label());
    }

    @Test
    void unsetChangesNothing() {
        System.clearProperty(SmokeSwitches.PROPERTY);
        assertEquals(SmokeSwitches.NONE, SmokeSwitches.frame());
    }

    @Test
    void fixedOrderKeysStayBehindEveryEffectAndApart() {
        float a = SmokeSwitches.orderKey(1), b = SmokeSwitches.orderKey(2);
        assertTrue(a >= 1e5f && a < 2e5f && b >= 1e5f && b < 2e5f && a != b);
    }

    /** With merging and the fill share off, a mature raid over the budget plans at level 0 and share 1. */
    @Test
    void switchesReachThePlan() throws java.io.IOException {
        System.setProperty(SmokeSwitches.PROPERTY, "merge,share");
        try {
            MatureRaidJitterTest.run(150, 150, 0, 1, 3, false, false);
            assertEquals(0, SmokePuffs.lastLevel());
            assertEquals(1, SmokePuffs.lastShare(), 1e-12);
        } finally {
            System.clearProperty(SmokeSwitches.PROPERTY);
            SmokeSwitches.frame();
        }
    }
}
