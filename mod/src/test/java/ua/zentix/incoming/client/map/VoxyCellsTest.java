package ua.zentix.incoming.client.map;

import me.cortex.voxy.common.world.WorldEngine;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Voxy's world is held open while it is read, and one that has closed is left alone. */
class VoxyCellsTest {
    @Test
    void theWorldIsHeldWhileItIsRead() {
        VoxyCells.engine(null);
        WorldEngine world = new WorldEngine();
        assertTrue(VoxyCells.enter(world));
        assertEquals(1, world.refs);
        VoxyCells.leave(world);
        assertEquals(0, world.refs);
        world.live = false;
        assertFalse(VoxyCells.enter(world));
        assertEquals(0, world.refs);
    }
}
