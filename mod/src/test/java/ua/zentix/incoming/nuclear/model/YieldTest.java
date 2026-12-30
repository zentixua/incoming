package ua.zentix.incoming.nuclear.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class YieldTest {
    @Test
    void burstHeight() {
        assertEquals(590, Yield.optimalBurstHeight(15), 10);
        assertEquals(2400, Yield.optimalBurstHeight(1000), 1e-9);
    }
}
