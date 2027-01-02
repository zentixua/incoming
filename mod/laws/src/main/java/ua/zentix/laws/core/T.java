package ua.zentix.laws.core;

/** TEMPORARY trace. */
public final class T {
    private T() {}
    public static final boolean ON = Boolean.getBoolean("zentix.t");
    public static volatile int tick;
    public static volatile long flash;
    private static final long ZERO = System.nanoTime();
    public static void say(String what) { if (ON) System.err.println(String.format(java.util.Locale.ROOT, "@T tick %d ms %d [%s] %s", tick, (System.nanoTime() - ZERO) / 1_000_000, Thread.currentThread().getName(), what)); }
}
