package ua.zentix.destruction.law;
import java.lang.reflect.*;
import java.util.*;
/** For trials that look inside. */
final class Spent {
    static Object get(Object o, String f) { try { Field q = o.getClass().getDeclaredField(f); q.setAccessible(true); return q.get(o); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); } }
}
