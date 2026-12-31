package ua.zentix.destruction.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ua.zentix.destruction.law.Buildings;
import ua.zentix.destruction.law.Frame;

/** A look nobody asks any more points at none of its large arrays: dead and old it would keep a gigabyte of them from the collector in a great raid ({@link Frame#leave}). */
class LeavesTest {
    @BeforeAll
    static void physics() {
        Physics.load(Path.of(System.getProperty("jolt")));
    }

    private static Object of(Object o, String name) throws ReflectiveOperationException {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    /** Arrays of numbers of a thousand and more that the laws' objects lead to from here. */
    private static List<String> large(Object from) throws ReflectiveOperationException {
        List<String> found = new ArrayList<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<Object> open = new ArrayDeque<>(List.of(from));
        while (!open.isEmpty()) {
            Object o = open.pop();
            if (!seen.add(o) || !o.getClass().getName().startsWith("ua.zentix.destruction.law.")) continue;
            for (Field f : o.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                f.setAccessible(true);
                Object is = f.get(o);
                if (is == null) continue;
                if (!is.getClass().isArray()) open.add(is);
                else if (Array.getLength(is) >= 1000) found.add(o.getClass().getSimpleName() + "." + f.getName());
            }
        }
        return found;
    }

    private static void run(Collapse c, int steps) {
        for (int i = 0; i < steps; i++) c.step();
    }

    @Test
    void aLookThatIsOverPointsAtNothingLarge() throws ReflectiveOperationException {
        Collapse c = new Collapse(Buildings.quarter(9, 4, 30), 24, 0, 24, 48, 3000, 1);
        c.open();
        c.remove(24, 3, 24, 0, 0, 0, false);
        c.close();
        run(c, 30);
        Object first = of(c, "frame"), coarse = of(first, "coarse");
        assertTrue(large(first).size() > 30, "while it is asked: " + large(first));
        assertNotNull(coarse);
        // ground torn up under it calls for another look
        c.open();
        c.loosen(24, -1, 26);
        c.close();
        run(c, 60);
        Object second = of(c, "frame");
        assertNotSame(first, second);
        assertEquals(List.of(), large(first));
        assertEquals(List.of(), large(coarse));
        assertTrue(large(second).size() > 20, "the one that is asked now: " + large(second));
        c.free();
        assertEquals(List.of(), large(second));
    }
}
