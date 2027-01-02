package ua.zentix.fire.law;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
/** L6: every test of FireTest, here, by either law (OPT=-Dzentix.fire=new). args: part of a name. */
final class Agreed {
    public static void main(String[] a) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(3);
        Map<String, Future<String>> all = new TreeMap<>();
        for (Method m : FireTest.class.getDeclaredMethods()) if (m.isAnnotationPresent(Test.class) && (a.length == 0 || m.getName().contains(a[0]))) all.put(m.getName(), pool.submit(() -> {
            long t = System.nanoTime(); String r = "held";
            try { Constructor<FireTest> c = FireTest.class.getDeclaredConstructor(); c.setAccessible(true); m.setAccessible(true); m.invoke(c.newInstance()); }
            catch (InvocationTargetException e) { StackTraceElement at = Arrays.stream(e.getCause().getStackTrace()).filter(s -> s.getClassName().endsWith("FireTest")).findFirst().orElse(null); r = "NOT: " + e.getCause().getClass().getSimpleName() + " " + e.getCause().getMessage() + " (line " + (at == null ? "?" : at.getLineNumber()) + ")"; }
            return String.format("%-6s ms  %s", (System.nanoTime() - t) / 1000000, r); }));
        int held = 0; for (var e : all.entrySet()) { String r = e.getValue().get(); if (r.endsWith("held")) held++; System.out.printf("%-50s %s%n", e.getKey(), r); }
        System.out.println(held + " of " + all.size()); pool.shutdown();
    }
}
