package ua.zentix.laws.core;

import java.util.Arrays;

/** The door to the long runs: the class of this package, then its own words. */
final class Trial {
    public static void main(String[] a) throws Exception {
        Class.forName("ua.zentix.laws.core." + a[0]).getDeclaredMethod("main", String[].class).invoke(null, (Object) Arrays.copyOfRange(a, 1, a.length));
    }
}
