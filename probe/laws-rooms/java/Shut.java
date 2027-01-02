package ua.zentix.destruction.law;
import java.util.*;
/** What an attacker broke, kept: a charge below the floor of the worked air, and one shut in a block or a small room of obsidian inside a brick house. Lost by the new and the older form, steps of the air, heat that is missing. */
final class Shut {
    public static void main(String[] a) {
        Town pit = new Town();
        pit.house(0, 0, 5, 5, 3, Stuffs.BOARDS, Stuffs.BOARDS);
        Cells open = (x, y, z) -> y < 0 && y > -4 && x < 0 && x > -6 ? Stuff.AIR : pit.at(x, y, z);
        say("a pit beside a hut, charge 2 under the ground, 19 kg", open, Trial.blocks(pit), new int[]{-3, -2, 2}, 19);
        for (int wide = 0; wide < 3; wide++) {
            Town t = Home.house(Stuffs.BRICK, Stuffs.BRICK, Stuffs.CONCRETE);
            t.box(2, 0, 3, 4 + wide, 2 + wide, 5 + wide, Stuffs.FIRM).box(3, 1, 4, 3 + wide, 1 + wide, 4 + wide, Stuff.AIR);
            say("shut in obsidian, a room of " + (wide + 1) + " blocks each way, 19 kg", t, Trial.blocks(t), new int[]{3, 1, 4}, 19);
        }
        more();
    }
    /** A charge set into a block of a wall, of a floor and of obsidian; and a house whose every block is listed twice. */
    private static void more() {
        for (Object[] h : Home.OF) {
            Town t = (Town) h[1];
            List<int[]> at = Trial.blocks(t), twice = new ArrayList<>(at);
            twice.addAll(at);
            System.out.printf(Locale.ROOT, "%s, every block listed twice, 4 kg: new form %d lost, older %d, listed once %d%n", h[0], Blown.burst(t, twice, 4, 1, 5, 4).size(), Older.burst(t, twice, 4, 1, 5, 4).size(), Blown.burst(t, at, 4, 1, 5, 4).size());
            int[] wall = null;
            for (int[] p : at) if (p[1] == 1 && t.at(p[0], p[1], p[2]).solid() && (wall == null || p[0] < wall[0] || p[0] == wall[0] && Math.abs(p[2] - 5) < Math.abs(wall[2] - 5))) wall = p;
            for (double kg : new double[]{1, 4, 19}) System.out.printf(Locale.ROOT, "%s, %.0f kg set into the wall's block at %d %d %d: %d lost; the same a block inside %d, a block outside %d%n", h[0], kg, wall[0], wall[1], wall[2], Blown.burst(t, at, wall[0], wall[1], wall[2], kg).size(), Blown.burst(t, at, wall[0] + 1, wall[1], wall[2], kg).size(), Blown.burst(t, at, wall[0] - 1, wall[1], wall[2], kg).size());
        }
    }
    static void say(String n, Cells t, List<int[]> at, int[] c, double kg) {
        Stand s = Blown.stand(t, at);
        long z = System.nanoTime();
        Blown r = new Blown(t, s, c, kg, 1);
        double ms = (System.nanoTime() - z) / 1e6;
        s.blow(r.broken, r.px, r.pz);
        System.out.printf(Locale.ROOT, "%s: new form %d lost, older %d; %.2f s of play in %d steps, %.0f ms; heat missing %.1e%n", n, s.lost(), Older.burst(t, at, c[0], c[1], c[2], kg).size(), r.end, r.steps, ms, (r.given - r.paid - r.after) / Math.max(1, r.given));
    }
}
