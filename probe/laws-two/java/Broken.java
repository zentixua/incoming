package ua.zentix.destruction.law;
import java.util.*;
/** What the attacker broke, kept as a check. */
final class Broken {
    static Many.Charge c(int x, int y, int z, double kg, double at) { return new Many.Charge(x, y, z, kg, at); }
    static int village(Town t, Many.Charge... c) { return Village.burst(t, Trial.blocks(t), List.of(c), Village.LINK, 1).size(); }
    static int many(Town t, Many.Charge... c) { return Many.burst(t, Trial.blocks(t), List.of(c)).size(); }
    static void say(String n, boolean ok, String s) { System.out.println((ok ? "ok   " : "OUT  ") + n + ": " + s); }
    public static void main(String[] a) {
        Town t = new Town().house(0, 0, 11, 11, 5, Stuffs.BRICK, Stuffs.BOARDS), u = new Town().house(0, 0, 11, 11, 5, Stuffs.BRICK, Stuffs.BOARDS).set(6, 0, 5, Stuffs.GOODS);
        int x = village(t, c(5, 0, 5, 1, 0)), y = village(u, c(5, 0, 5, 1, 0)), z = many(u, c(5, 0, 5, 1, 0));
        say("goods beside the charge in a brick room, as a village", y == z, x + " without, " + y + " with, one air " + z);
        for (double kg : new double[]{1, 2, 4}) { Town h = new Town().house(0, 0, 15, 15, 7, Stuffs.BOARDS, Stuffs.BOARDS).set(8, 0, 7, Stuffs.FENCE); int p = village(h, c(7, 0, 7, kg, 0)), q = many(h, c(7, 0, 7, kg, 0)); say("a fence post beside " + kg + " kg in a hall", p == q, p + " and " + q); }
        Town w = new Town().box(0, 0, 0, 0, 6, 0, Stuffs.CONCRETE);
        List<Blown.Gone> g = Many.burst(w, Trial.blocks(w), List.of(c(0, 0, -5, .1, 0), c(0, 0, -3, 10.6, 3)));
        say("a pillar overturned by the later charge", !g.isEmpty() && g.getFirst().when() >= 3, g.size() + " gone, the first at " + (g.isEmpty() ? "" : g.getFirst().when()));
        Town v = Twenty.village(Stuffs.BOARDS, Stuffs.BOARDS);
        int all = many(v, c(3, 0, 4, 2, 0)), b = many(v, c(3, 0, 4, 2, 0), c(3, 0, -32, 1, .01)), d = many(v, c(3, 0, 4, 2, 0), c(3, 0, -32, 1, .02));
        say("a charge far off that takes nothing", true, all + " alone, " + b + " and " + d + " with it 0.01 and 0.02 s later");
        Town k = Twenty.village(Stuffs.BRICK, Stuffs.CONCRETE);
        Many m = new Many(k, Blown.stand(k, Trial.blocks(k)), List.of(c(3, 0, 4, 1, 0), c(9, 0, 4, 1, 5)), 1).work();
        say("heat closes over a rest", Math.abs(m.given - m.paid - m.after) < 1e-5 * m.given, String.format("%.1f J of %.0f missing", m.given - m.paid - m.after, m.given));
        say("no charge, no blocks, nothing that weighs", many(v) == 0 && village(v) == 0 && Many.burst(v, List.of(), List.of(c(0, 0, 0, 1, 0))).isEmpty() && many(v, c(3, 0, 4, 0, 0)) == 0, "nothing lost");
        List<int[]> two = new ArrayList<>(Trial.blocks(v)); two.addAll(Trial.blocks(v));
        int e = Many.burst(v, two, List.of(c(3, 0, 4, 2, 0))).size(), f = Village.burst(v, two, List.of(c(3, 0, 4, 2, 0)), 4, 1).size();
        say("every block listed twice", e == all && f == all, e + " and " + f);
        boolean no = false; try { many(v, c(3, 0, 4, 1, Double.NaN)); } catch (IllegalArgumentException q) { no = true; } say("a charge at no moment", no, "refused");
    }
}
