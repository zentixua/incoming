package ua.zentix.destruction.law;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ScratchTest {
    /** Forty falls, each a twentieth larger than the last: a few arrays serve them all, and what is asked for is empty however it was left. */
    @Test
    void fallsThatGrowShareTheirRoom() {
        Scratch own = new Scratch();
        Set<Object> bits = Collections.newSetFromMap(new IdentityHashMap<>()), sums = Collections.newSetFromMap(new IdentityHashMap<>());
        double size = 1000;
        for (int fall = 0; fall < 40; fall++, size *= 1.05) {
            int n = (int) size;
            long[] b = own.bits(n);
            double[] s = own.sums(n);
            for (int i = 0; i < n; i++) assertTrue(b[i] == 0 && s[i] == 0);
            java.util.Arrays.fill(b, -1);
            java.util.Arrays.fill(s, 1);
            bits.add(b);
            sums.add(s);
        }
        assertTrue(bits.size() <= 6 && sums.size() <= 6, bits.size() + " and " + sums.size() + " arrays");
    }
}
