package ua.zentix.destruction.law;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Six storeys of flats and 50 kg close before a wall: its gas goes in by the hole, the more of it the nearer it lies, and what it finds inside is thrown out. */
class NearWallTest {
    private static final int W = 25, D = 13, STOREYS = 6;
    private static final int[] PANE = {10, 9}, PIER = {12, 9};

    private static long key(int x, int y, int z) { return (long) x << 40 | (long) y << 20 | z; }

    private static Map<Long, Stuff> flats() {
        Map<Long, Stuff> is = new HashMap<>();
        for (int n = 0; n < STOREYS; n++) for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            boolean side = x == 0 || z == 0 || x == W - 1 || z == D - 1, wall = side || x % 8 == 0 && z != D / 2;
            for (int k = 0; k < 3; k++) if (wall) is.put(key(x, 4 * n + k, z), side && k == 1 && (x + z) % 4 > 1 && x % 8 != 0 ? Stuffs.GLASS : Stuffs.BRICK);
            is.put(key(x, 4 * n + 3, z), n == STOREYS - 1 ? Stuffs.ROOF : Stuffs.CONCRETE);
        }
        return is;
    }

    /** What goes by what it is. {@code in}: sixteenths of a block from the middle of the block before the wall towards it. */
    private static Map<String, Integer> gone(int[] at, boolean cut, int in) {
        Map<Long, Stuff> is = flats();
        if (cut) is.remove(key(at[0], at[1], 0));
        Cells c = (x, y, z) -> y < 0 ? Stuff.UNKNOWN : x < 0 || z < 0 ? Stuff.AIR : is.getOrDefault(key(x, y, z), Stuff.AIR);
        List<int[]> l = new ArrayList<>();
        for (int y = 0; y < 4 * STOREYS; y++) for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) if (is.containsKey(key(x, y, z))) l.add(new int[]{x, y, z});
        Many m = new Many(c, new Stand(c, l.stream().mapToInt(p -> p[0]).toArray(), l.stream().mapToInt(p -> p[1]).toArray(), l.stream().mapToInt(p -> p[2]).toArray()),
                List.of(new Many.Charge(at[0], at[1], -1, 50, 0, List.of(), new Many.At(0, 0, in))), 1);
        m.work();
        Map<String, Integer> n = new HashMap<>();
        for (Blown.Gone g : m.answer()) n.merge(c.at(g.x(), g.y(), g.z()).name(), 1, Integer::sum);
        return n;
    }

    private static int walls(Map<String, Integer> n) { return n.getOrDefault("brick", 0) + n.getOrDefault("concrete", 0); }

    /** The blow of a drone: what it touched is crushed, its charge goes off a third of a metre off. */
    @Test
    void aBlowAtTheWallTakesTheRoomBehindIt() {
        for (int[] at : new int[][]{PANE, PIER}) {
            Map<String, Integer> n = gone(at, true, 3);
            assertTrue(n.getOrDefault("brick", 0) > 100 && n.getOrDefault("concrete", 0) > 100, at[0] + ": " + n);
        }
    }

    @Test
    void theNearerTheMore() {
        for (int[] at : new int[][]{PANE, PIER}) {
            int last = 0;
            for (int in : new int[]{-5, 0, 3, 7}) {
                int n = walls(gone(at, true, in));
                assertTrue(n >= last, at[0] + ", " + in + ": " + n + " after " + last);
                last = n;
            }
        }
    }

    /** With the wall whole it lies no nearer than it is thick, and a wall it touches loses as much as one it does not. */
    @Test
    void touchingAWholeWallIsNoShelter() {
        int near = walls(gone(PIER, false, 7)), off = walls(gone(PIER, false, -5));
        assertTrue(near >= 6 && near >= off - 2, near + " touching, " + off + " off");
    }
}
