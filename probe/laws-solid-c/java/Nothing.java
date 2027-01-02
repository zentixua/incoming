package ua.zentix.destruction.law;
import java.util.*;
/** A listed block that by its data bears nothing (one the law does not know) stands as it was found, and the proof of that comes to an end. */
final class Nothing {
    public static void main(String[] a) throws Exception {
        Thread w = new Thread(() -> {
            Town t = new Town();
            t.set(0, 0, 0, Stuff.UNKNOWN);
            t.set(0, 1, 0, Stuffs.BRICK);
            Stand s = new Stand(t, new int[2], new int[]{0, 1}, new int[2]);
            s.settle();
            System.out.println("brick on a block unknown to the law: " + (s.here[0] && s.here[1] ? "stands" : "FALLS"));
        });
        w.setDaemon(true);
        w.start();
        w.join(5000);
        if (w.isAlive()) System.out.println("brick on a block unknown to the law: NEVER ENDS");
    }
}
