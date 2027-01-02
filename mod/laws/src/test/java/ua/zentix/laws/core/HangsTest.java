package ua.zentix.laws.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.*;
import java.util.function.LongFunction;
import org.junit.jupiter.api.Test;
import ua.zentix.base.api.Material;
import ua.zentix.destruction.law.Stuff;

class HangsTest {
    private static final Stuff BRICK = Stuff.of(Material.BRICK, 1), SOIL = Stuff.of(Material.SOIL, 1);

    /** The plain way: everything in sets, sorted by who is higher. */
    private static List<Long> plainly(LongFunction<Stuff> land, Collection<Long> from) {
        SortedSet<Long> in = new TreeSet<>(Hangs.ORDER);
        ArrayDeque<Long> q = new ArrayDeque<>();
        for (long a : from) if (Hangs.built(land.apply(a)) && in.add(a)) q.add(a);
        while (!q.isEmpty()) {
            long a = q.poll();
            for (int k = 0; k < 27; k++) {
                int x = k / 9 - 1, y = k / 3 % 3 - 1, z = k % 3 - 1;
                long b = At.of(At.x(a) + x, At.y(a) + y, At.z(a) + z);
                if (x * x + y * y + z * z <= 2 && Hangs.built(land.apply(b)) && in.add(b)) q.add(b);
            }
        }
        return List.copyOf(in);
    }

    @Test
    void findsWhatTouchesByFaceOrEdgeOnEachSideOfNoughtAndFarOut() {
        Random dice = new Random(7);
        for (int n = 0; n < 60; n++) {
            int ox = n % 3 == 0 ? -4 : n % 3 == 1 ? 29_999_000 : -29_999_000, oy = n % 2 == 0 ? -64 : 300, oz = -ox;
            Map<Long, Stuff> is = new HashMap<>();
            for (int k = 0; k < 40 + 12 * n; k++) is.put(At.of(ox + dice.nextInt(12), oy + dice.nextInt(12), oz + dice.nextInt(12)), dice.nextInt(5) == 0 ? SOIL : BRICK);
            LongFunction<Stuff> land = a -> is.getOrDefault(a, Stuff.AIR);
            List<Long> from = new ArrayList<>(is.keySet()).subList(0, 1 + dice.nextInt(4)), want = plainly(land, from);
            assertEquals(want, Hangs.together(land, from));
            Step s = new Step(null, 1, Set.of(), List.of());
            assertEquals(want, s.together(land, from));
            assertEquals(want, s.together(a -> { if (!is.containsKey(a) || is.get(a) == SOIL) return land.apply(a); throw new AssertionError("found already"); }, from));
        }
    }
}
