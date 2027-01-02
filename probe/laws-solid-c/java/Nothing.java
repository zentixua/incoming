package ua.zentix.destruction.law;
import java.util.*;
/** A listed block that by its data bears nothing (one the law does not know) stands as it was found, and the proof of that comes to an end. */
final class Nothing {
    private static void ask(String what, Object... of) throws Exception {
        Thread w = new Thread(() -> {
            Town t = new Town();
            int n = of.length / 4;
            int[][] at = new int[3][n];
            for (int i = 0; i < n; i++) { for (int k = 0; k < 3; k++) at[k][i] = (int) of[4 * i + k]; t.set(at[0][i], at[1][i], at[2][i], (Stuff) of[4 * i + 3]); }
            Stand s = new Stand(t, at[0], at[1], at[2]);
            s.settle();
            int fell = 0;
            for (boolean b : s.here) if (!b) fell++;
            System.out.println(what + ": " + (fell == 0 ? "stands" : fell + " FALL"));
        });
        w.setDaemon(true);
        w.start();
        w.join(5000);
        if (w.isAlive()) System.out.println(what + ": NEVER ENDS");
    }
    public static void main(String[] a) throws Exception {
        ask("brick on a block unknown to the law", 0, 0, 0, Stuff.UNKNOWN, 0, 1, 0, Stuffs.BRICK);
        Object[] o = new Object[4 * 12];
        int k = 0;
        for (Object[] b : new Object[][]{{6, 2, 2, Stuffs.SOIL}, {6, 0, 10, Stuffs.DOOR}, {6, 1, 10, Stuffs.DOOR}, {6, 2, 10, Stuffs.DOOR}}) for (Object x : b) o[k++] = x;
        for (int z = 2; z < 10; z++) for (Object x : new Object[]{6, 3, z, Stuffs.ROOF}) o[k++] = x;
        ask("soil with nothing but a roof over it", o);
        ask("soil under the middle of a floor on two walls", 0, 0, 0, Stuffs.BRICK, 0, 1, 0, Stuffs.BRICK, 1, 1, 0, Stuffs.BRICK, 2, 1, 0, Stuffs.BRICK, 2, 0, 0, Stuffs.BRICK, 1, 0, 0, Stuffs.SOIL, 0, 2, 0, Stuffs.BRICK, 2, 2, 0, Stuffs.BRICK);
    }
}
