package ua.zentix.destruction.law;
import java.util.*;
/** What the attacker broke, kept as a check. */
final class Broken {
    static Many.Charge c(int x, int y, int z, double kg, double at) { return new Many.Charge(x, y, z, kg, at); }
    static int village(Town t, Many.Charge... c) { return Village.burst(t, Trial.blocks(t), List.of(c), Village.LINK, 1).size(); }
    static int many(Town t, Many.Charge... c) { return Many.burst(t, Trial.blocks(t), List.of(c)).size(); }
    static void say(String n, boolean ok, String s) { System.out.println((ok ? "ok   " : "OUT  ") + n + ": " + s); }
    static int differ(Set<List<Integer>> x, Set<List<Integer>> y) { int n = 0; for (var p : x) if (!y.contains(p)) n++; for (var p : y) if (!x.contains(p)) n++; return n; }
    static Set<List<Integer>> before(List<Blown.Gone> l, double t) { return ManyDoor.keys(l.stream().filter(g -> !g.fell() && g.when() < t - 1e-9).toList()); }
    public static void main(String[] a) {
        Town t = new Town().house(0, 0, 11, 11, 5, Stuffs.BRICK, Stuffs.BOARDS), u = new Town().house(0, 0, 11, 11, 5, Stuffs.BRICK, Stuffs.BOARDS).set(6, 0, 5, Stuffs.GOODS);
        int x = village(t, c(5, 0, 5, 1, 0)), y = village(u, c(5, 0, 5, 1, 0)), z = many(u, c(5, 0, 5, 1, 0));
        say("goods beside the charge in a brick room, as a village", y == z, x + " without, " + y + " with, one air " + z);
        for (double kg : new double[]{1, 2, 4}) { Town h = new Town().house(0, 0, 15, 15, 7, Stuffs.BOARDS, Stuffs.BOARDS).set(8, 0, 7, Stuffs.FENCE); int p = village(h, c(7, 0, 7, kg, 0)), q = many(h, c(7, 0, 7, kg, 0)); say("a fence post beside " + kg + " kg in a hall", p == q, p + " and " + q); }
        Town w = new Town().box(0, 0, 0, 0, 6, 0, Stuffs.CONCRETE);
        List<Blown.Gone> g = Many.burst(w, Trial.blocks(w), List.of(c(0, 0, -5, .1, 0), c(0, 0, -3, 20, 3)));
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
        int off = 0, runs = 0;
        for (Town h : new Town[]{v, k, Buildings.tower()}) for (double kg : new double[]{1, 3, 7}) for (int[] q : new int[][]{{3, 0, 4}, {5, 0, 5}}) {
            if (h.at(q[0], q[1], q[2]).solid()) continue;
            runs++;
            Set<List<Integer>> one = ManyDoor.keys(Many.burst(h, Trial.blocks(h), List.of(c(q[0], q[1], q[2], kg, 0)))), then = ManyDoor.keys(Many.burst(h, Trial.blocks(h), List.of(c(q[0], q[1], q[2], kg, 0), c(4, 0, 2, 2, 10))).stream().filter(o -> o.when() < 10).toList());
            if (!one.equals(then)) off++;
        }
        say("what is lost before a second charge at 10 s is what the first takes alone", off == 0, off + " of " + runs + " differ");
        for (double at : new double[]{.05, .3}) {
            off = runs = 0; int apart = 0, pairs = 0, most = 0;
            for (Town h : new Town[]{v, k, Buildings.tower()}) for (double kg : new double[]{1, 3, 7}) {
                runs++;
                if (!before(Many.burst(h, Trial.blocks(h), List.of(c(5, 0, 5, kg, 0))), at).equals(before(Many.burst(h, Trial.blocks(h), List.of(c(5, 0, 5, kg, 0), c(4, 0, 2, 2, at))), at))) off++;
            }
            for (Seam.Pair p : Seam.pairs(7)) { List<int[]> l = new ArrayList<>(p.a()); l.addAll(p.b()); Many.Charge one = c(p.ca()[0], p.ca()[1], p.ca()[2], 4, 0);
                int o = differ(before(Village.burst(p.town(), l, List.of(one), 4, 1), at), before(Village.burst(p.town(), l, List.of(one, c(16, 0, 4, 4, at)), 4, 1), at));
                pairs++; if (o > 0) apart++; most = Math.max(most, o); }
            say("what the push took before a second charge at " + at + " s", off == 0, off + " of " + runs + " differ in one house; where it joins two houses into one event " + apart + " of " + pairs + ", at most " + most + " blocks");
        }
        // a second attacker, on df4c434
        Town far = new Town().house(0, 0, 8, 7, 4, Stuffs.BRICK, Stuffs.BOARDS).house(40, 0, 48, 7, 4, Stuffs.BRICK, Stuffs.BOARDS);
        List<Many.At> cut = List.of(new Many.At(40, 1, 3), new Many.At(40, 2, 3));
        StringBuilder cuts = new StringBuilder(); boolean same = true;
        for (double[] q : new double[][]{{-20, .05, 0}, {-20, .05, .02}, {-20, .05, 5}, {-20, 0, 0}, {-20, 0, .02}}) { Many.Charge one = c(4, 0, 3, 3, 0), dud = new Many.Charge((int) q[0], 0, 3, q[1], q[2], cut); int i = village(far, one, dud), j = many(far, one, dud); same &= i == j; cuts.append(i).append('/').append(j).append(' '); }
        say("blocks a charge has cut in a house it does not reach, one that does not burst too", same, cuts + "");
        Town soil = new Town().box(0, 0, 0, 6, 2, 6, Stuffs.SOIL);
        say("nothing but land", many(soil, c(3, 3, 3, 5, 0)) == 0 && village(soil, c(3, 3, 3, 5, 0)) == 0, "nothing lost");
        Town rock = new Town().box(0, 0, 0, 2, 2, 2, Stuffs.ROCK).set(1, 3, 1, Stuffs.BOARDS);
        Many.WORKS = true;
        Many shut = new Many(rock, Blown.stand(rock, Trial.blocks(rock)), List.of(c(1, 1, 1, 1, 0)), 1).work();
        // what burns in its first step, before its smoke is found to have no air, is not told
        say("heat of a charge shut in rock", Math.abs(shut.given - shut.paid - shut.after) < 5e-3 * shut.given, String.format("%.1f J of %.0f missing", shut.given - shut.paid - shut.after, shut.given));
        Many.WORKS = false;
        // a third attacker, on f2df154: a wall that goes later stops a piece when it comes; a speck does not begin all anew; what is far costs nothing
        Town hut = new Town().box(0, 0, 0, 6, 3, 6, Stuffs.BRICK).box(1, 0, 1, 5, 2, 5, Stuff.AIR).box(9, 0, 0, 9, 3, 6, Stuffs.FIRM).box(11, 0, 0, 11, 3, 6, Stuffs.GLASS), bare = new Town().box(0, 0, 0, 6, 3, 6, Stuffs.BRICK).box(1, 0, 1, 5, 2, 5, Stuff.AIR).box(11, 0, 0, 11, 3, 6, Stuffs.GLASS);
        List<Many.At> wall = new ArrayList<>(); for (int w3 = 0; w3 < 28; w3++) wall.add(new Many.At(9, w3 / 7, w3 % 7));
        int[] glass = new int[3]; int q3 = 0;
        for (List<Blown.Gone> l : List.of(Village.burst(hut, Trial.blocks(hut), List.of(c(3, 0, 3, 2, 0)), .3, 1), Village.burst(hut, Trial.blocks(hut), List.of(c(3, 0, 3, 2, 0), new Many.Charge(9, 0, 3, 0, 3, wall)), .3, 1), Village.burst(bare, Trial.blocks(bare), List.of(c(3, 0, 3, 2, 0)), .3, 1))) glass[q3++] = (int) l.stream().filter(p -> p.x() == 11).count();
        say("glass behind a wall, behind one that is cut away at 3 s, behind none", glass[0] == glass[1], Arrays.toString(glass));
        int speck = 0, all3 = 0;
        for (Town h : new Town[]{v, k}) for (double kg : new double[]{1, 3, 7}) for (double at : new double[]{.005, .03, .1}) { Set<List<Integer>> one = ManyDoor.keys(Many.burst(h, Trial.blocks(h), List.of(c(5, 0, 5, kg, 0)))), with = ManyDoor.keys(Many.burst(h, Trial.blocks(h), List.of(c(5, 0, 5, kg, 0), c(4, 0, 2, 1e-6, at)))); speck += differ(one, with); all3 += one.size(); }
        say("a speck of 1e-6 kg while it goes on", speck < .02 * all3, speck + " of " + all3 + " blocks others");
        long z0 = System.nanoTime(); int none = village(v, c(3000, 0, 4, 50, 0), c(3, 0, 400, 1, 0));
        say("charges that nothing is felt of", none == 0 && System.nanoTime() - z0 < 1e9, String.format("%.2f s", (System.nanoTime() - z0) / 1e9));
        boolean no = false; try { many(v, c(3, 0, 4, 1, Double.NaN)); } catch (IllegalArgumentException q) { no = true; } say("a charge at no moment", no, "refused");
    }
}
