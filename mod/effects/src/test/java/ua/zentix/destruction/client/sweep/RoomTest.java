package ua.zentix.destruction.client.sweep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class RoomTest {
    @Test
    void placesNeverOverlapAndNoneIsLost() {
        Random r = new Random(1);
        Room room = new Room(10_000);
        List<int[]> held = new ArrayList<>();
        int[] owner = new int[10_000];
        int sum = 0;
        for (int i = 1; i < 20_000; i++) {
            if (r.nextInt(5) < 2 && !held.isEmpty()) {
                int[] h = held.remove(r.nextInt(held.size()));
                room.back(h[0], h[1]);
                for (int k = 0; k < h[1]; k++) owner[h[0] + k] = 0;
                sum -= h[1];
            } else {
                int n = 1 + r.nextInt(200), at = room.take(n);
                assertTrue(at >= 0 || !room.fits(n) || sum + n > 5_000, "half empty and no place");
                if (at < 0) continue;
                for (int k = 0; k < n; k++) {
                    assertEquals(0, owner[at + k]);
                    owner[at + k] = i;
                }
                held.add(new int[] {at, n});
                sum += n;
            }
            assertEquals(sum, room.taken());
            assertTrue(room.end() <= 10_000);
        }
        for (int[] h : held) room.back(h[0], h[1]);
        assertEquals(0, room.end());
        assertEquals(0, room.take(10_000));
        assertFalse(room.fits(1));
        assertEquals(-1, room.take(1));
    }

    @Test
    void holesTooSmallAreOneAfterPacking() {
        Room room = new Room(100);
        for (int i = 0; i < 10; i++) room.take(10);
        for (int i = 0; i < 10; i += 2) room.back(i * 10, 10);
        assertEquals(-1, room.take(20));
        assertTrue(room.fits(50));
        room.pack();
        assertEquals(50, room.take(50));
    }
}
