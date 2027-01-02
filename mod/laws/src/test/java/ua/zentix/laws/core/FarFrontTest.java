package ua.zentix.laws.core;

import org.junit.jupiter.api.Test;
import ua.zentix.destruction.law.Doors;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.plain.PlainFacts;
import ua.zentix.laws.seam.Front;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class FarFrontTest {
    /** A front that is worked only as far as somebody will ask says there what the whole one says, to the last bit: in towns drawn by chance, from 4 kg to a ton. */
    @Test void aFrontThatEndsSoonerSaysTheSame() {
        PlainFacts facts = new PlainFacts();
        Front front = new Doors.TheFront();
        int asked = 0, broke = 0;
        for (int seed = 0; seed < 12; seed++) {
            Scene s = Scene.town(seed, 0, 0, false);
            Random r = new Random(seed);
            int ox = r.nextInt(80), oz = r.nextInt(80), oy = r.nextInt(3);
            double kg = 4 * Math.pow(250, r.nextDouble());
            int within = 10 + r.nextInt(20);
            List<int[]> near = s.blocks.entrySet().stream().filter(e -> (e.getValue() & 0xFFFF) != 0).map(e -> new int[]{At.x(e.getKey()) - ox, At.y(e.getKey()) - oy, At.z(e.getKey()) - oz}).filter(p -> p[0] * p[0] + p[1] * p[1] + p[2] * p[2] <= within * within).toList();
            Front.Curve c = Doors.tnt(kg);
            Front.Field whole = front.run(land(facts, s, ox, oy, oz, Integer.MAX_VALUE), 0, 0, 0, c), some = front.run(land(facts, s, ox, oy, oz, within + 2), 0, 0, 0, c);
            Set<List<Integer>> a = new HashSet<>(), b = new HashSet<>();
            whole.breaks((x, y, z, q) -> a.add(List.of(x, y, z)));
            some.breaks((x, y, z, q) -> b.add(List.of(x, y, z)));
            for (int[] p : near) {
                assertEquals(a.contains(List.of(p[0], p[1], p[2])), b.contains(List.of(p[0], p[1], p[2])), "breaks in town " + seed);
                if (a.contains(List.of(p[0], p[1], p[2]))) broke++;
                for (int f = 0; f < 6; f++) { assertEquals(whole.brings(p[0], p[1], p[2], f), some.brings(p[0], p[1], p[2], f), "in town " + seed); asked++; }
            }
        }
        assertTrue(asked > 5000 && broke > 50, asked + " faces asked, " + broke + " blocks broken");
    }

    private static Front.Land land(PlainFacts facts, Scene s, int ox, int oy, int oz, int far) {
        return new Front.Land() {
            @Override public Stuff at(int x, int y, int z) {
                if (y + oy < 0) return facts.stuff(PlainFacts.SOIL);
                int c = (int) (s.blocks.getOrDefault(At.of(x + ox, y + oy, z + oz), 0L) & 0xFFFF);
                return c == 0 ? Stuff.AIR : facts.stuff(c);
            }
            @Override public int top(int x, int z) { for (int y = Scene.HIGH; y >= 0; y--) if (s.blocks.getOrDefault(At.of(x + ox, y, z + oz), 0L) != 0) return y - oy; return -1 - oy; }
            @Override public int low() { return -1 - oy; }
            @Override public int high() { return Scene.HIGH - oy; }
            @Override public int far() { return far; }
        };
    }
}
