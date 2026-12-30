package ua.zentix.destruction.run;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class ChangedTest {
    @Test
    void cellsKeepTheirPlaceOnEverySideOfTheWorld() {
        Changed c = new Changed();
        Map<String, Integer> kept = new HashMap<>();
        SplittableRandom r = new SplittableRandom(1);
        for (int k = 0; k < 3000; k++) {
            int far = k % 3 == 0 ? 29_999_000 : 40, x = r.nextInt(-far, far), y = r.nextInt(-64, 320), z = r.nextInt(-far, far);
            assertEquals(kept.getOrDefault(x + " " + y + " " + z, Changed.NONE), c.put(x, y, z, k));
            kept.put(x + " " + y + " " + z, k);
            assertEquals(k, c.get(x, y, z));
        }
        Map<String, Integer> found = new HashMap<>();
        c.each((x, y, z, was) -> {
            found.put(x + " " + y + " " + z, was);
            return was % 2 == 0 ? Changed.NONE : was;
        });
        assertEquals(kept, found);
        int[] left = new int[1];
        c.each((x, y, z, was) -> {
            left[0]++;
            return was;
        });
        assertEquals(kept.values().stream().filter(v -> v % 2 != 0).count(), left[0]);
    }
}
