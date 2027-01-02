package ua.zentix.destruction.law;

import java.lang.reflect.*;
import java.util.*;

/** Any road's door, by name: -Ddoor=class. */
final class Through implements Twenty.Law {
    private final Method m;
    private final Object on;
    Through() throws Exception {
        Class<?> c = Class.forName(System.getProperty("door"));
        m = Arrays.stream(c.getDeclaredMethods()).filter(q -> q.getName().equals("lost") && q.getParameterCount() == 7).findFirst().orElseThrow();
        m.setAccessible(true);
        Object o = null;
        if (!Modifier.isStatic(m.getModifiers())) { Constructor<?> k = c.getDeclaredConstructor(); k.setAccessible(true); o = k.newInstance(); }
        on = o;
    }
    @SuppressWarnings("unchecked")
    public Collection<int[]> lost(Town t, List<int[]> at, int[] take, int[] charge, double kg, double g, double fine) {
        try { return (Collection<int[]>) m.invoke(on, t, at, take, charge, kg, g, fine); }
        catch (InvocationTargetException e) { if (e.getCause() instanceof RuntimeException r) throw r; throw new IllegalStateException(e.getCause()); }
        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }
}
