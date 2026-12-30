package ua.zentix.incoming.client;

import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuinsAheadTest {
    /** Houses kept from the eye are shown by the server's word alone, never by time: over a slow line it is asked now and then. */
    @Test
    void theServerIsAskedNowAndThen() {
        assertFalse(RuinsAhead.asks(159, 160, false, Long.MIN_VALUE), "the ruins may still come by themselves");
        assertTrue(RuinsAhead.asks(100, 160, true, Long.MIN_VALUE), "nobody waits for them here any more");
        int asked = 0;
        long last = Long.MIN_VALUE;
        for (long now = 100; now < 100 + 20 * 60; now++) if (RuinsAhead.asks(now, 160, false, last)) {
            asked++;
            last = now;
        }
        assertEquals(19, asked, "a minute over a slow line");
    }

    /** What is kept from the eye holds its world with all its chunks: it goes when that world is left, and stays when only the renderer is made anew. */
    @Test
    void hiddenChunksGoWithTheirWorld() throws ReflectiveOperationException {
        ClientLevel world = world();
        RuinsAhead.HIDDEN.put(0L, new RuinsAhead.Said(world, null, 0, 1));
        RuinsAhead.gone(null, world);
        assertEquals(1, RuinsAhead.HIDDEN.size(), "the renderer alone is new");
        RuinsAhead.gone(null, null);
        assertTrue(RuinsAhead.HIDDEN.isEmpty(), "the world is left");
    }

    private static ClientLevel world() throws ReflectiveOperationException {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return (ClientLevel) ((sun.misc.Unsafe) field.get(null)).allocateInstance(ClientLevel.class);
    }

    /** The land a flash has burnt keeps no world: it was left in memory with all its chunks, in the menu and beside the next one. */
    @Test
    void burntLandDoesNotHoldItsWorld() throws ReflectiveOperationException, InterruptedException {
        ClientLevel world = world();
        FlashBurn.begin(world);
        var left = new java.lang.ref.WeakReference<>(world);
        world = null;
        for (int i = 0; i < 50 && left.get() != null; i++) {
            System.gc();
            Thread.sleep(20);
        }
        assertTrue(left.get() == null, "still held");
    }

    /** A chunk still in the making as its world is left is not kept for a frame that never comes. */
    @Test
    void whatIsFinishedAfterItsWorldIsLeftIsNotKept() {
        Finished<String> made = new Finished<>();
        int begun = made.begin();
        made.add(begun, "in time");
        assertEquals("in time", made.poll());
        made.drop();
        made.add(begun, "too late");
        assertTrue(made.isEmpty());
        made.add(made.begin(), "of the next world");
        assertEquals("of the next world", made.poll());
    }
}
