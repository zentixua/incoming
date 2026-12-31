package ua.zentix.destruction.law;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class StoreTest {
    @Test
    void whatIsGivenBackIsTakenAsGoodAsNew() {
        Store s = new Store(1 << 20);
        int[] a = new int[20_000];
        Arrays.fill(a, 7);
        s.back(a, null);
        assertNotSame(a, s.ints(12_000), "too long for so few");
        assertNotSame(a, s.ints(20_001), "too short");
        int[] b = s.ints(18_000);
        assertSame(a, b);
        for (int i = 0; i < 18_000; i++) assertEquals(0, b[i]);
        assertNotSame(a, s.ints(18_000), "somebody has it");
    }

    @Test
    void itKeepsNoMoreThanItMay() {
        Store s = new Store(200_000);
        double[] old = new double[12_500], last = new double[12_500];
        s.back(old);
        s.back(last);
        s.back(new int[10_000]);
        assertSame(last, s.doubles(12_500));
        assertNotSame(old, s.doubles(12_500));
        s.back(last);
        s.clear();
        assertNotSame(last, s.doubles(12_500));
    }

    /** A look in the arrays of a larger one, with all that lay in them, against one in new arrays: what every bond bears and what stands is the same to the last bit. */
    @Test
    void aLookInUsedArraysIsTheSame() {
        Store s = new Store(1 << 30);
        look(Buildings.quarter(9, 4, 33), s).leave();
        Town t = Buildings.quarter(9, 4, 30);
        Frame fresh = look(t, Store.NONE), used = look(t, s);
        assertTrue(used.bears.length > fresh.bears.length, "in used arrays: " + used.bears.length + " for " + fresh.bears.length);
        assertArrayEquals(fresh.bears, Arrays.copyOf(used.bears, fresh.bears.length));
        assertArrayEquals(fresh.u, Arrays.copyOf(used.u, fresh.n));
        assertArrayEquals(fresh.here, Arrays.copyOf(used.here, fresh.n));
        assertArrayEquals(fresh.on, Arrays.copyOf(used.on, fresh.on.length));
        assertEquals(fresh.loose.size(), used.loose.size());
    }

    /** Falls on different threads give to one store and take from it, look after look. */
    @Test
    void looksAtOnceDoNotMeet() {
        Store s = new Store(1 << 30);
        Town t = Buildings.quarter(4, 3, 24);
        Frame fresh = look(t, Store.NONE);
        long wrong = IntStream.range(0, 24).parallel().filter(k -> {
            Frame f = look(t, s);
            boolean same = Arrays.equals(fresh.bears, 0, fresh.bears.length, f.bears, 0, fresh.bears.length) && Arrays.equals(fresh.u, 0, fresh.n, f.u, 0, fresh.n);
            f.leave();
            return !same;
        }).count();
        assertEquals(0, wrong);
    }

    private static Frame look(Town t, Store s) {
        Frame f = Frame.around(t, new int[]{24}, new int[]{0}, new int[]{24}, 1, 48, false, s);
        for (int y = 0; y < 3; y++) for (int z = 20; z < 34; z++) for (int x = 20; x < 28; x++) f.remove(x, y, z);
        for (int k = 0; k < 6; k++) f.step(.05);
        return f;
    }
}
