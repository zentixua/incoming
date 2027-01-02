package ua.zentix.destruction.law;
import java.util.*;
/** Memory a house asks for, MB, by its parts. */
final class Takes {
    public static void main(String[] a) {
        com.sun.management.ThreadMXBean m = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long me = Thread.currentThread().threadId();
        for (double kg : new double[]{1, 19}) for (int t = 0; t < 2; t++) {
            Town w = (Town) Home.OF[1][1];
            long x0 = m.getThreadAllocatedBytes(me); Stand s = Blown.stand(w, Houses.BLOCKS.get(w));
            long x1 = m.getThreadAllocatedBytes(me); Blown b = new Blown(w, s, new int[]{4, 1, 5}, kg, 1, false);
            long x2 = m.getThreadAllocatedBytes(me); b.on(.0822); long x3 = m.getThreadAllocatedBytes(me); b.on(.084); long x4 = m.getThreadAllocatedBytes(me); b.on(99); long x5 = m.getThreadAllocatedBytes(me); b.answer(); long x6 = m.getThreadAllocatedBytes(me);
            if (t == 1) System.out.printf("%.0f kg: stand %.1f, begin %.1f, to the large cells %.1f, making them %.1f, after %.1f, answer %.1f%n", kg, (x1 - x0) / 1e6, (x2 - x1) / 1e6, (x3 - x2) / 1e6, (x4 - x3) / 1e6, (x5 - x4) / 1e6, (x6 - x5) / 1e6);
        }
    }
}
