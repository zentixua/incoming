package ua.zentix.destruction.law;
import java.util.*;
/** All that was lost and when, to the last bit, in T2's scenes: for a change that must change nothing. Args: seed. */
final class Bits {
    public static void main(String[] a) {
        List<Mark.Scene> sc = Mark.scenes(Long.decode("0x" + a[0]));
        sc.parallelStream().map(q -> { StringBuilder b = new StringBuilder(q.name()); for (double kg : new double[]{1.3, 5, 17}) { int h = 1, n = 0; for (Blown.Gone g : Blown.burst(q.town(), q.at(), q.charge()[0], q.charge()[1], q.charge()[2], kg)) { h = 31 * h + Objects.hash(g.x(), g.y(), g.z(), g.when(), g.fell()); n++; } b.append("  ").append(n).append(' ').append(Integer.toHexString(h)); } return b.toString(); }).forEachOrdered(System.out::println);
    }
}
