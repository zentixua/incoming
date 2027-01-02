package ua.zentix.destruction.law;

import java.util.*;

/** What the twenty call of an older trial. */
final class Trial {
    static List<int[]> blocks(Town t, int x0, int y0, int z0, int x1, int y1, int z1) {
        List<int[]> l = new ArrayList<>();
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = y0; y <= y1; y++) if (t.at(x, y, z).form() != Stuff.Form.VOID) l.add(new int[]{x, y, z});
        return l;
    }
    static List<int[]> blocks(Town t) {
        return blocks(t, -10, 0, -10, 90, 200, 90);
    }
    static Town storeys(int how) {
        Town t = new Town();
        for (int s = 0; s < 5; s++) {
            int y = 5 * s;
            for (int x = 0; x <= 15; x += 5) for (int z = 0; z <= 10; z += 5) t.box(x, y, z, x, y + 3, z, Stuffs.CONCRETE);
            t.box(0, y + 4, 0, 15, y + 4, 10, Stuffs.CONCRETE);
            for (int z : new int[]{0, 10}) for (int k = 1; k <= 4; k++) {
                if (how == 1) {
                    t.set(5 + k, y + k - 1, z, Stuffs.CONCRETE);
                    if (k < 4) t.set(5 + k, y + k, z, Stuffs.CONCRETE);
                }
                if (how == 2) t.box(5 + k, y, z, 5 + k, y + 3, z, Stuffs.CONCRETE);
            }
        }
        return t;
    }
}
