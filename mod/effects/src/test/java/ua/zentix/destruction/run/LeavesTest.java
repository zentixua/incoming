package ua.zentix.destruction.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    /** All objects of the laws this one leads to, itself with them. */
    private static Set<Object> laws(Object from) throws ReflectiveOperationException {
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<Object> open = new ArrayDeque<>(List.of(from));
        while (!open.isEmpty()) {
            Object o = open.pop();
            if (!o.getClass().getName().startsWith("ua.zentix.destruction.law.") || !seen.add(o)) continue;
            for (Field f : o.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive() || f.getType().isArray()) continue;
                f.setAccessible(true);
                if (f.get(o) != null) open.add(f.get(o));
            }
        }
        return seen;
    }

    /** Their arrays of numbers half as long as the look or longer. */
    private static List<String> large(Set<Object> of, int blocks) throws ReflectiveOperationException {
        List<String> found = new ArrayList<>();
        for (Object o : of) for (Field f : o.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || !f.getType().isArray() || !f.getType().getComponentType().isPrimitive()) continue;
            f.setAccessible(true);
            if (f.get(o) != null && Array.getLength(f.get(o)) >= blocks / 2) found.add(o.getClass().getSimpleName() + "." + f.getName());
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
        Frame first = (Frame) of(c, "frame");
        Set<Object> its = laws(first);
        List<String> held = large(its, first.n);
        for (String is : new String[]{"Frame.bonds", "Reach.way", "Footing.by", "Coarse.of"}) assertTrue(held.contains(is), is + " while it is asked: " + held);
        // ground torn up under it calls for another look
        c.open();
        c.loosen(24, -1, 26);
        c.close();
        run(c, 60);
        Frame second = (Frame) of(c, "frame");
        assertNotSame(first, second);
        assertEquals(List.of(), large(its, first.n));
        its = laws(second);
        assertTrue(large(its, second.n).size() > 20, "the one that is asked now: " + large(its, second.n));
        c.free();
        assertEquals(List.of(), large(its, second.n));
    }
}
